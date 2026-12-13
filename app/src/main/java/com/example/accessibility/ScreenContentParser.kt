package com.example.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.example.model.ExtractedAttachment
import com.example.model.ExtractedMessage

data class ScreenSnapshot(
    val sourcePackage: String,
    val channelTitle: String,
    val messages: List<ExtractedMessage>,
    val attachments: List<ExtractedAttachment>,
    val fingerprint: String,
    val reachedTopBanner: Boolean
)

object ScreenContentParser {

    private val URL_REGEX = Regex(
        """(?i)\b((?:https?://|www\.|wa\.me/|t\.me/|bit\.ly/|drive\.google\.com/|docs\.google\.com/|dropbox\.com/)[^\s<>"{}|\\^`\[\]]+)"""
    )

    private val ATTACHMENT_FILE_REGEX = Regex(
        """(?i)\b([\w\-. ()]{2,80}\.(?:pdf|docx?|xlsx?|pptx?|csv|zip|rar|7z|mp4|mov|mp3|m4a|wav|apk|png|jpe?g|webp))\b"""
    )

    private val TIME_ONLY_REGEX = Regex("""^\d{1,2}:\d{2}(?:\s?[APap][Mm])?$""")

    private val TOP_BANNER_PHRASES = listOf(
        "you created this broadcast",
        "you created this channel",
        "this channel has added privacy",
        "messages and calls are end-to-end encrypted",
        "channel created",
        "created this broadcast",
        "beginning of broadcast",
        "start of broadcast channel",
        "you joined this channel",
        "followers can't see your phone number"
    )

    private val HEADER_VIEW_ID_HINTS = listOf(
        "conversation_contact_name",
        "channel_name",
        "toolbar_title",
        "action_bar_title",
        "newsletter_name",
        "contact_name"
    )

    private val ATTACHMENT_VIEW_ID_HINTS = listOf(
        "document_title",
        "file_name",
        "document_info",
        "link_preview_title",
        "link_preview_url",
        "url",
        "media_caption",
        "attachment"
    )

    private val IGNORED_UI_LABELS = setOf(
        "navigate up",
        "more options",
        "search",
        "call",
        "video call",
        "voice call",
        "attach",
        "camera",
        "emoji",
        "send",
        "message",
        "type a message",
        "follow",
        "following",
        "mute",
        "unmute",
        "back",
        "forward",
        "share",
        "react",
        "updates",
        "chats",
        "calls",
        "communities"
    )

    fun parseWindow(
        root: AccessibilityNodeInfo,
        screenHeightPx: Int,
        ownPackageName: String
    ): ScreenSnapshot {
        val pkg = root.packageName?.toString().orEmpty()
        val headerCutoffY = (screenHeightPx * 0.14f).toInt().coerceAtLeast(160)
        val footerCutoffY = (screenHeightPx * 0.91f).toInt().coerceAtLeast(screenHeightPx - 140)

        var detectedTitle = ""
        var reachedTop = false

        data class RawTextBlock(
            val top: Int,
            val left: Int,
            val text: String,
            val viewId: String,
            val isAttachmentHint: Boolean
        )

        val blocks = mutableListOf<RawTextBlock>()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 48) return
            if (!node.isVisibleToUser) return

            val viewId = node.viewIdResourceName.orEmpty().lowercase()
            val rect = Rect()
            node.getBoundsInScreen(rect)

            val rawText = node.text?.toString()?.trim().orEmpty()
            val rawDesc = node.contentDescription?.toString()?.trim().orEmpty()

            // Skip empty or off-screen nodes
            if (rect.bottom > 0 && rect.top < screenHeightPx) {
                // Check header title first
                if (detectedTitle.isBlank() && rawText.length in 2..80 &&
                    (HEADER_VIEW_ID_HINTS.any { it in viewId } || (rect.top < headerCutoffY && rect.bottom <= headerCutoffY + 80))
                ) {
                    val lower = rawText.lowercase()
                    if (lower !in IGNORED_UI_LABELS &&
                        !TIME_ONLY_REGEX.matches(rawText) &&
                        !lower.endsWith("followers") &&
                        !lower.startsWith("last seen")
                    ) {
                        detectedTitle = rawText
                    }
                }

                // Gather candidate text from node
                val combinedText = when {
                    rawText.isNotBlank() -> rawText
                    rawDesc.isNotBlank() &&
                        rawDesc.lowercase() !in IGNORED_UI_LABELS &&
                        (URL_REGEX.containsMatchIn(rawDesc) || ATTACHMENT_FILE_REGEX.containsMatchIn(rawDesc) || rawDesc.length > 24) -> rawDesc
                    else -> ""
                }

                if (combinedText.isNotBlank() && rect.top >= headerCutoffY - 24 && rect.top < footerCutoffY) {
                    val lower = combinedText.lowercase()
                    if (TOP_BANNER_PHRASES.any { it in lower }) {
                        reachedTop = true
                    }
                    if (lower !in IGNORED_UI_LABELS &&
                        combinedText != detectedTitle &&
                        !isNoiseNode(combinedText)
                    ) {
                        val isAttachHint = ATTACHMENT_VIEW_ID_HINTS.any { it in viewId } ||
                            ATTACHMENT_FILE_REGEX.containsMatchIn(combinedText) ||
                            URL_REGEX.containsMatchIn(combinedText)
                        blocks.add(
                            RawTextBlock(
                                top = rect.top,
                                left = rect.left,
                                text = combinedText,
                                viewId = viewId,
                                isAttachmentHint = isAttachHint
                            )
                        )
                    }
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    traverse(child, depth + 1)
                }
            }
        }

        traverse(root, 0)

        val sortedBlocks = blocks
            .sortedWith(compareBy<RawTextBlock> { it.top }.thenBy { it.left })
            .distinctBy { it.text.trim().lowercase() }

        val extractedMessages = mutableListOf<ExtractedMessage>()
        val extractedAttachments = linkedMapOf<String, ExtractedAttachment>()

        // Group adjacent lines that belong to the same broadcast card (within ~90px vertically)
        var currentLines = mutableListOf<String>()
        var currentTimeHint = ""
        var currentAttachments = mutableListOf<ExtractedAttachment>()
        var lastBottomApprox = -1000

        fun flushCurrentMessage() {
            val body = currentLines.joinToString("\n").trim()
            if (body.isNotBlank() || currentAttachments.isNotEmpty()) {
                extractedMessages.add(
                    ExtractedMessage(
                        text = if (body.isNotBlank()) body else currentAttachments.joinToString(", ") { it.label },
                        timestampHint = currentTimeHint,
                        attachments = currentAttachments.toList()
                    )
                )
            }
            currentLines = mutableListOf()
            currentTimeHint = ""
            currentAttachments = mutableListOf()
        }

        for (block in sortedBlocks) {
            val text = block.text.trim()
            if (TIME_ONLY_REGEX.matches(text)) {
                currentTimeHint = text
                continue
            }

            val foundUrls = extractUrls(text)
            val foundFiles = extractFileNames(text)

            val shouldStartNewGroup = currentLines.isNotEmpty() &&
                (block.top - lastBottomApprox > 110)

            if (shouldStartNewGroup) {
                flushCurrentMessage()
            }

            currentLines.add(text)
            lastBottomApprox = block.top

            foundUrls.forEach { url ->
                val normalized = normalizeUrl(url)
                val attachment = ExtractedAttachment(
                    label = inferLabelFromUrl(normalized, foundFiles.firstOrNull()),
                    type = inferAttachmentType(normalized, foundFiles.firstOrNull()),
                    url = normalized,
                    contextNote = text.take(140)
                )
                extractedAttachments.putIfAbsent(normalized.lowercase(), attachment)
                if (currentAttachments.none { it.url.equals(normalized, ignoreCase = true) }) {
                    currentAttachments.add(attachment)
                }
            }

            // Detect named file attachments (e.g. "Q4_Report.pdf • 2.4 MB") even when no explicit URL is printed in the same node
            if (foundUrls.isEmpty() && foundFiles.isNotEmpty()) {
                foundFiles.forEach { fileName ->
                    val key = "file:${fileName.lowercase()}"
                    val attachment = ExtractedAttachment(
                        label = fileName,
                        type = inferAttachmentType(fileName, fileName),
                        url = "WhatsApp Broadcast Attachment (open in channel to download: $fileName)",
                        contextNote = text.take(140)
                    )
                    extractedAttachments.putIfAbsent(key, attachment)
                    if (currentAttachments.none { it.label.equals(fileName, ignoreCase = true) }) {
                        currentAttachments.add(attachment)
                    }
                }
            }
        }
        flushCurrentMessage()

        val fallbackTitle = when {
            detectedTitle.isNotBlank() -> detectedTitle
            pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b" -> "WhatsApp Broadcast Channel"
            pkg == ownPackageName -> "BriefCast Practice Channel"
            pkg.isNotBlank() -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() } + " Feed"
            else -> "Captured Broadcast"
        }

        val fingerprint = sortedBlocks
            .take(14)
            .joinToString("|") { it.text.take(60) }

        return ScreenSnapshot(
            sourcePackage = pkg,
            channelTitle = fallbackTitle,
            messages = extractedMessages,
            attachments = extractedAttachments.values.toList(),
            fingerprint = fingerprint,
            reachedTopBanner = reachedTop
        )
    }

    fun findPrimaryScrollableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var bestNode: AccessibilityNodeInfo? = null
        var bestArea = 0

        fun visit(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 40) return
            if (!node.isVisibleToUser) return

            val canScrollBackward = node.actionList.any {
                it.id == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (node.isScrollable || canScrollBackward) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val area = rect.width().coerceAtLeast(0) * rect.height().coerceAtLeast(0)
                val isTallEnough = rect.height() > 260
                if (isTallEnough && area > bestArea) {
                    bestArea = area
                    bestNode = node
                }
            }

            for (i in 0 until node.childCount) {
                visit(node.getChild(i), depth + 1)
            }
        }

        visit(root, 0)
        return bestNode
    }

    private fun isNoiseNode(text: String): Boolean {
        if (text.length <= 1) return true
        if (text.all { !it.isLetterOrDigit() }) return true
        // Skip pure reaction counter pills like "👍 1.2K" or "42"
        if (Regex("""^[\p{So}\p{Cs}\s]*\d+(?:\.\d+)?[KkMm]?$""").matches(text)) return true
        return false
    }

    fun extractUrls(text: String): List<String> =
        URL_REGEX.findAll(text).map { it.value.trimEnd('.', ',', ';', ')', ']') }.distinct().toList()

    private fun extractFileNames(text: String): List<String> =
        ATTACHMENT_FILE_REGEX.findAll(text).map { it.groupValues[1].trim() }.distinct().toList()

    private fun normalizeUrl(raw: String): String =
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            raw
        } else {
            "https://$raw"
        }

    private fun inferAttachmentType(urlOrName: String, fileName: String?): String {
        val target = (fileName ?: urlOrName).lowercase()
        return when {
            target.contains(".pdf") -> "PDF"
            target.contains(".doc") || target.contains("docs.google.com/document") -> "DOC"
            target.contains(".xls") || target.contains(".csv") || target.contains("docs.google.com/spreadsheets") -> "SHEET"
            target.contains(".ppt") || target.contains("docs.google.com/presentation") -> "SLIDE"
            target.contains(".zip") || target.contains(".rar") || target.contains(".7z") -> "ARCHIVE"
            target.contains(".mp4") || target.contains(".mov") || target.contains("youtu") -> "VIDEO"
            target.contains(".mp3") || target.contains(".wav") || target.contains(".m4a") -> "AUDIO"
            target.contains(".png") || target.contains(".jpg") || target.contains(".jpeg") || target.contains(".webp") -> "IMAGE"
            target.contains("drive.google.com") || target.contains("dropbox.com") -> "FILE"
            else -> "LINK"
        }
    }

    private fun inferLabelFromUrl(url: String, fallbackFileName: String?): String {
        if (!fallbackFileName.isNullOrBlank()) return fallbackFileName
        val cleaned = url.removePrefix("https://").removePrefix("http://").removePrefix("www.")
        val lastSegment = cleaned.substringAfterLast('/', "").substringBefore('?')
        return if (lastSegment.length in 3..64 && lastSegment.contains('.')) {
            lastSegment
        } else {
            cleaned.substringBefore('/').ifBlank { "Shared Resource" }
        }
    }
}
