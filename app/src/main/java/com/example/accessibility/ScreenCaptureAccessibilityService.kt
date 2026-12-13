package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.data.SettingsRepository
import com.example.model.CaptureState
import com.example.model.ExtractedAttachment
import com.example.model.ExtractedMessage
import com.example.model.ProcessingStage
import com.example.pdf.BroadcastDigestProcessor
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val TAG = "BriefCastA11yService"

class ScreenCaptureAccessibilityService : AccessibilityService(), CaptureCommandTarget {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var captureJob: Job? = null
    private val stopScrollRequested = AtomicBoolean(false)

    private val settingsRepository by lazy { SettingsRepository(applicationContext) }
    private val digestProcessor by lazy { BroadcastDigestProcessor(applicationContext) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        CaptureCoordinator.attachAccessibilityService(this)
        Log.d(TAG, "BriefCast Accessibility Service connected.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive by design: we never inspect screen content until the user clicks Extract.
    }

    override fun onInterrupt() {
        cancelCapture()
    }

    override fun onDestroy() {
        CaptureCoordinator.detachAccessibilityService(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun beginCapture(autoScrollToTop: Boolean) {
        if (captureJob?.isActive == true) {
            return
        }
        stopScrollRequested.set(false)
        captureJob = serviceScope.launch {
            runCapturePipeline(autoScrollToTop = autoScrollToTop)
        }
    }

    override fun stopScrollAndGenerateNow() {
        stopScrollRequested.set(true)
    }

    override fun cancelCapture() {
        stopScrollRequested.set(false)
        captureJob?.cancel()
        captureJob = null
        CaptureCoordinator.resetToIdle()
    }

    private suspend fun runCapturePipeline(autoScrollToTop: Boolean) {
        try {
            val settings = settingsRepository.currentSettings()
            val screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1200)
            val screenWidth = resources.displayMetrics.widthPixels.coerceAtLeast(720)

            // Wait briefly so the expanded floating trackball menu collapses cleanly before reading.
            delay(220L)

            val initialRoot = resolveTargetRootWindow()
            if (initialRoot == null) {
                CaptureCoordinator.updateState(
                    CaptureState.Error("Could not read the active screen window. Open a WhatsApp broadcast channel and tap Extract again.")
                )
                return
            }

            val firstSnapshot = ScreenContentParser.parseWindow(
                root = initialRoot,
                screenHeightPx = screenHeight,
                ownPackageName = packageName
            )

            var channelTitle = firstSnapshot.channelTitle
            val sourcePackage = firstSnapshot.sourcePackage
            val orderedMessages = ArrayDeque<ExtractedMessage>()
            val seenMessageKeys = HashSet<String>()
            val collectedAttachments = LinkedHashMap<String, ExtractedAttachment>()

            fun mergeSnapshot(snapshot: ScreenSnapshot, prependOlder: Boolean): Int {
                if (snapshot.channelTitle.isNotBlank() &&
                    channelTitle.startsWith("Captured")
                ) {
                    channelTitle = snapshot.channelTitle
                }

                snapshot.attachments.forEach { att ->
                    collectedAttachments.putIfAbsent(att.url.lowercase(), att)
                }

                val novelMessages = snapshot.messages.filter { msg ->
                    val key = normalizeMessageKey(msg.text)
                    key.isNotBlank() && seenMessageKeys.add(key)
                }

                if (novelMessages.isEmpty()) return 0

                if (prependOlder) {
                    // Prepend in reverse order so top-most message in the newly revealed viewport sits first
                    for (i in novelMessages.indices.reversed()) {
                        orderedMessages.addFirst(novelMessages[i])
                    }
                } else {
                    novelMessages.forEach { orderedMessages.addLast(it) }
                }
                return novelMessages.size
            }

            mergeSnapshot(firstSnapshot, prependOlder = false)

            var scrollStepsTaken = 0
            var unchangedCount = 0
            var lastFingerprint = firstSnapshot.fingerprint

            CaptureCoordinator.updateState(
                CaptureState.Scrolling(
                    channelTitle = channelTitle,
                    sourcePackage = sourcePackage,
                    scrollStep = 0,
                    maxScrollSteps = if (autoScrollToTop) settings.maxScrollSteps else 1,
                    capturedMessageCount = orderedMessages.size,
                    attachmentCount = collectedAttachments.size,
                    statusNote = if (autoScrollToTop) "Scrolling upward to top of broadcast..." else "Captured visible screen"
                )
            )

            if (autoScrollToTop && !firstSnapshot.reachedTopBanner) {
                while (scrollStepsTaken < settings.maxScrollSteps && !stopScrollRequested.get()) {
                    val root = resolveTargetRootWindow() ?: break

                    val scrolledViaAction = tryNodeScrollBackward(root)
                    if (!scrolledViaAction) {
                        performScrollUpGesture(screenWidth, screenHeight)
                    }

                    scrollStepsTaken += 1
                    delay(settings.scrollDelayMs)

                    val afterRoot = resolveTargetRootWindow() ?: break
                    val snapshot = ScreenContentParser.parseWindow(
                        root = afterRoot,
                        screenHeightPx = screenHeight,
                        ownPackageName = packageName
                    )

                    val addedCount = mergeSnapshot(snapshot, prependOlder = true)
                    val sameScreen = snapshot.fingerprint == lastFingerprint || snapshot.fingerprint.isBlank()

                    if (sameScreen && addedCount == 0) {
                        // If node action didn't move the list, try a direct swipe gesture once before counting as top
                        if (scrolledViaAction && unchangedCount == 0) {
                            performScrollUpGesture(screenWidth, screenHeight)
                            delay(settings.scrollDelayMs)
                            val retryRoot = resolveTargetRootWindow()
                            if (retryRoot != null) {
                                val retrySnap = ScreenContentParser.parseWindow(
                                    root = retryRoot,
                                    screenHeightPx = screenHeight,
                                    ownPackageName = packageName
                                )
                                val retryAdded = mergeSnapshot(retrySnap, prependOlder = true)
                                if (retrySnap.fingerprint != lastFingerprint || retryAdded > 0) {
                                    lastFingerprint = retrySnap.fingerprint
                                    unchangedCount = 0
                                    CaptureCoordinator.updateState(
                                        CaptureState.Scrolling(
                                            channelTitle = channelTitle,
                                            sourcePackage = sourcePackage,
                                            scrollStep = scrollStepsTaken,
                                            maxScrollSteps = settings.maxScrollSteps,
                                            capturedMessageCount = orderedMessages.size,
                                            attachmentCount = collectedAttachments.size,
                                            statusNote = "Scrolling to top • step $scrollStepsTaken"
                                        )
                                    )
                                    if (retrySnap.reachedTopBanner) break
                                    continue
                                }
                            }
                        }
                        unchangedCount += 1
                    } else {
                        unchangedCount = 0
                        lastFingerprint = snapshot.fingerprint
                    }

                    val note = when {
                        snapshot.reachedTopBanner -> "Reached top of broadcast!"
                        unchangedCount >= 2 -> "Verifying top of channel..."
                        else -> "Scrolling to top • step $scrollStepsTaken"
                    }

                    CaptureCoordinator.updateState(
                        CaptureState.Scrolling(
                            channelTitle = channelTitle,
                            sourcePackage = sourcePackage,
                            scrollStep = scrollStepsTaken,
                            maxScrollSteps = settings.maxScrollSteps,
                            capturedMessageCount = orderedMessages.size,
                            attachmentCount = collectedAttachments.size,
                            statusNote = note
                        )
                    )

                    if (snapshot.reachedTopBanner || unchangedCount >= 3) {
                        break
                    }
                }
            }

            CaptureCoordinator.updateState(
                CaptureState.Processing(
                    channelTitle = channelTitle,
                    messageCount = orderedMessages.size,
                    attachmentCount = collectedAttachments.size,
                    stage = ProcessingStage.PREPARING
                )
            )

            digestProcessor.processCapturedBroadcast(
                channelTitle = channelTitle,
                sourcePackage = sourcePackage,
                messages = orderedMessages.toList(),
                attachments = collectedAttachments.values.toList(),
                scrollStepsTaken = scrollStepsTaken
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected capture failure", e)
            CaptureCoordinator.updateState(
                CaptureState.Error(e.localizedMessage ?: "Screen extraction failed unexpectedly.")
            )
        }
    }

    private fun resolveTargetRootWindow(): AccessibilityNodeInfo? {
        val allWindows = windows
        if (!allWindows.isNullOrEmpty()) {
            // Prefer non-system, non-overlay application windows (WhatsApp or any foreground app, including BriefCast Practice Channel)
            val appWindows = allWindows.filter { win ->
                win.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    win.root != null &&
                    win.root?.packageName?.toString() != "com.android.systemui"
            }

            // If another app (like WhatsApp) is open behind our overlay, prioritize it over our own package
            val externalApp = appWindows.firstOrNull { win ->
                val pkg = win.root?.packageName?.toString()
                pkg != null && pkg != packageName
            }
            if (externalApp?.root != null) {
                return externalApp.root
            }

            val activeApp = appWindows.firstOrNull { it.isActive } ?: appWindows.firstOrNull()
            if (activeApp?.root != null) {
                return activeApp.root
            }
        }
        return rootInActiveWindow
    }

    private fun tryNodeScrollBackward(root: AccessibilityNodeInfo): Boolean {
        val scrollable = ScreenContentParser.findPrimaryScrollableNode(root) ?: return false
        return runCatching {
            scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
        }.getOrDefault(false)
    }

    private suspend fun performScrollUpGesture(screenWidth: Int, screenHeight: Int): Boolean {
        // Drag finger downward in the horizontal center so the chat list scrolls UP toward older messages at the top.
        val centerX = screenWidth * 0.50f
        val startY = screenHeight * 0.27f
        val endY = screenHeight * 0.77f

        val path = Path().apply {
            moveTo(centerX, startY)
            lineTo(centerX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 340L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        return suspendCancellableCoroutine { continuation ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) continuation.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) continuation.resume(false)
                    }
                },
                null
            )
            if (!dispatched && continuation.isActive) {
                continuation.resume(false)
            }
        }
    }

    private fun normalizeMessageKey(text: String): String =
        text.lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(180)
}
