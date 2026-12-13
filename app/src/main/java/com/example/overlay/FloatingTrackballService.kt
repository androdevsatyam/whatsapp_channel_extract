package com.example.overlay

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.accessibility.CaptureCoordinator
import com.example.accessibility.SystemPermissionHelper
import com.example.data.SettingsRepository
import com.example.model.CaptureState
import com.example.pdf.PdfActionsHelper
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FloatingTrackballService : Service() {

    companion object {
        private const val OVERLAY_CHANNEL_ID = "briefcast_trackball_overlay"
        private const val NOTIFICATION_ID = 1042
        private const val ACTION_STOP = "com.example.overlay.ACTION_STOP"

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingTrackballService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingTrackballService::class.java))
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var rootContainer: LinearLayout? = null
    private var trackballOrb: TrackballOrbView? = null
    private var expandedPanel: LinearLayout? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settingsRepository by lazy { SettingsRepository(applicationContext) }

    private var isMenuExpanded = false
    private var isDockedRight = true
    private var currentCaptureState: CaptureState = CaptureState.Idle
    private var restingOpacity = 0.92f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        startOverlayForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        buildOverlayHierarchy()
        CaptureCoordinator.setOverlayActive(true)

        serviceScope.launch {
            CaptureCoordinator.captureState.collectLatest { state ->
                currentCaptureState = state
                updateOverlayForState(state)
            }
        }

        serviceScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                restingOpacity = settings.trackballOpacity
                rootContainer?.alpha = if (isMenuExpanded || currentCaptureState !is CaptureState.Idle) 1f else restingOpacity
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        CaptureCoordinator.setOverlayActive(false)
        serviceScope.cancel()
        rootContainer?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        rootContainer = null
        super.onDestroy()
    }

    private fun startOverlayForeground() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                OVERLAY_CHANNEL_ID,
                getString(R.string.notification_channel_overlay),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingTrackballService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, OVERLAY_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("BriefCast Trackball Active")
            .setContentText("Open a WhatsApp broadcast channel and tap the floating ball to extract.")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Hide Trackball", stopPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildOverlayHierarchy() {
        val metrics = resources.displayMetrics
        val orbSizePx = dp(60)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = metrics.widthPixels - orbSizePx - dp(12)
            y = (metrics.heightPixels * 0.42f).toInt()
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F7141E1A"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#44F5A623"))
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
            elevation = dp(8).toFloat()
        }

        val orb = TrackballOrbView(this).apply {
            layoutParams = LinearLayout.LayoutParams(orbSizePx, orbSizePx)
            contentDescription = "BriefCast Floating Extract Trackball"
        }

        setupOrbTouchListener(orb)

        // Default docked on right: panel on left of orb
        container.addView(panel)
        container.addView(orb)

        rootContainer = container
        trackballOrb = orb
        expandedPanel = panel

        windowManager.addView(container, layoutParams)
        updateOverlayForState(CaptureCoordinator.captureState.value)
    }

    private fun setupOrbTouchListener(orb: TrackballOrbView) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false
        val touchSlop = dp(8).toFloat()

        orb.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    orb.setPressedState(true)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!isDragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        isDragging = true
                        if (isMenuExpanded) {
                            isMenuExpanded = false
                            expandedPanel?.visibility = View.GONE
                        }
                    }
                    if (isDragging) {
                        val metrics = resources.displayMetrics
                        layoutParams.x = (initialX + dx.toInt()).coerceIn(0, metrics.widthPixels - dp(60))
                        layoutParams.y = (initialY + dy.toInt()).coerceIn(dp(44), metrics.heightPixels - dp(120))
                        safeUpdateWindowLayout()
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    orb.setPressedState(false)
                    if (isDragging) {
                        snapOrbToNearestEdge()
                    } else {
                        toggleExpandedPanel()
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun snapOrbToNearestEdge() {
        val metrics = resources.displayMetrics
        val orbWidth = dp(64)
        val centerX = layoutParams.x + orbWidth / 2
        val targetRight = centerX >= metrics.widthPixels / 2
        isDockedRight = targetRight
        val targetX = if (targetRight) metrics.widthPixels - orbWidth - dp(8) else dp(8)

        reorderContainerForEdge()

        ValueAnimator.ofInt(layoutParams.x, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                layoutParams.x = animator.animatedValue as Int
                safeUpdateWindowLayout()
            }
            start()
        }
    }

    private fun reorderContainerForEdge() {
        val container = rootContainer ?: return
        val orb = trackballOrb ?: return
        val panel = expandedPanel ?: return
        container.removeAllViews()
        val panelLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            if (isDockedRight) marginEnd = dp(8) else marginStart = dp(8)
        }
        panel.layoutParams = panelLp
        if (isDockedRight) {
            container.addView(panel)
            container.addView(orb)
        } else {
            container.addView(orb)
            container.addView(panel)
        }
    }

    private fun toggleExpandedPanel() {
        isMenuExpanded = !isMenuExpanded
        if (isMenuExpanded) {
            reorderContainerForEdge()
            rebuildPanelContent(currentCaptureState)
            expandedPanel?.visibility = View.VISIBLE
            rootContainer?.alpha = 1f
            // Keep expanded panel cleanly inside horizontal viewport
            if (isDockedRight) {
                val metrics = resources.displayMetrics
                layoutParams.x = (metrics.widthPixels - dp(276)).coerceAtLeast(dp(8))
            }
        } else {
            expandedPanel?.visibility = View.GONE
            rootContainer?.alpha = if (currentCaptureState is CaptureState.Idle) restingOpacity else 1f
            if (isDockedRight) {
                val metrics = resources.displayMetrics
                layoutParams.x = metrics.widthPixels - dp(68)
            }
        }
        safeUpdateWindowLayout()
    }

    private fun collapsePanel() {
        if (!isMenuExpanded) return
        isMenuExpanded = false
        expandedPanel?.visibility = View.GONE
        rootContainer?.alpha = if (currentCaptureState is CaptureState.Idle) restingOpacity else 1f
        if (isDockedRight) {
            val metrics = resources.displayMetrics
            layoutParams.x = metrics.widthPixels - dp(68)
        }
        safeUpdateWindowLayout()
    }

    private fun updateOverlayForState(state: CaptureState) {
        val orb = trackballOrb ?: return
        when (state) {
            is CaptureState.Idle -> {
                orb.setVisualMode(OrbMode.IDLE, badgeText = null)
                rootContainer?.alpha = if (isMenuExpanded) 1f else restingOpacity
            }

            is CaptureState.Scrolling -> {
                orb.setVisualMode(
                    OrbMode.SCROLLING,
                    badgeText = if (state.capturedMessageCount > 0) "${state.capturedMessageCount}" else "↑"
                )
                rootContainer?.alpha = 1f
            }

            is CaptureState.Processing -> {
                orb.setVisualMode(OrbMode.PROCESSING, badgeText = "AI")
                rootContainer?.alpha = 1f
            }

            is CaptureState.Completed -> {
                orb.setVisualMode(OrbMode.COMPLETED, badgeText = "PDF")
                rootContainer?.alpha = 1f
                if (!isMenuExpanded) {
                    toggleExpandedPanel()
                }
            }

            is CaptureState.Error -> {
                orb.setVisualMode(OrbMode.ERROR, badgeText = "!")
                rootContainer?.alpha = 1f
                if (!isMenuExpanded) {
                    toggleExpandedPanel()
                }
            }
        }

        if (isMenuExpanded) {
            rebuildPanelContent(state)
            safeUpdateWindowLayout()
        }
    }

    private fun rebuildPanelContent(state: CaptureState) {
        val panel = expandedPanel ?: return
        panel.removeAllViews()

        when (state) {
            is CaptureState.Idle -> {
                val a11yReady = SystemPermissionHelper.isAccessibilityServiceEnabled(this)
                panel.addView(makeHeaderText("BRIEFCAST TRACKBALL"))
                if (!a11yReady) {
                    panel.addView(makeSubText("Enable Accessibility Service to auto-scroll & extract."))
                    panel.addView(makeActionChip("Enable Accessibility", primary = true) {
                        collapsePanel()
                        startActivity(SystemPermissionHelper.accessibilitySettingsIntent())
                    })
                } else {
                    panel.addView(makeActionChip("Extract & Scroll to Top", primary = true) {
                        collapsePanel()
                        CaptureCoordinator.triggerAutoScrollExtract()
                    })
                    panel.addView(makeActionChip("Snap Current Screen", primary = false) {
                        collapsePanel()
                        CaptureCoordinator.triggerSingleScreenExtract()
                    })
                }
                panel.addView(makeMiniRow(
                    leftLabel = "Library",
                    onLeft = {
                        collapsePanel()
                        openMainApp(null)
                    },
                    rightLabel = "Hide",
                    onRight = { stopSelf() }
                ))
            }

            is CaptureState.Scrolling -> {
                panel.addView(makeHeaderText("AUTO-SCROLLING TO TOP"))
                panel.addView(
                    makeSubText(
                        "${state.channelTitle}\nStep ${state.scrollStep}/${state.maxScrollSteps} • ${state.capturedMessageCount} msgs • ${state.attachmentCount} links"
                    )
                )
                panel.addView(makeActionChip("Stop & Build PDF Now", primary = true) {
                    CaptureCoordinator.stopScrollingAndGeneratePdf()
                })
                panel.addView(makeActionChip("Cancel Capture", primary = false) {
                    collapsePanel()
                    CaptureCoordinator.cancelActiveCapture()
                })
            }

            is CaptureState.Processing -> {
                panel.addView(makeHeaderText("BUILDING PDF DIGEST"))
                panel.addView(
                    makeSubText(
                        "${state.channelTitle}\n${state.stage.label}...\n${state.messageCount} msgs • ${state.attachmentCount} links"
                    )
                )
            }

            is CaptureState.Completed -> {
                panel.addView(makeHeaderText("PDF DIGEST READY"))
                panel.addView(
                    makeSubText(
                        "${state.channelTitle}\n${state.messageCount} msgs • ${state.attachmentCount} attachment links"
                    )
                )
                panel.addView(makeActionChip("Open PDF Now", primary = true) {
                    collapsePanel()
                    PdfActionsHelper.openPdf(this, state.pdfFilePath)
                })
                panel.addView(makeMiniRow(
                    leftLabel = "View Summary",
                    onLeft = {
                        collapsePanel()
                        openMainApp(state.digestId)
                    },
                    rightLabel = "Done",
                    onRight = {
                        CaptureCoordinator.resetToIdle()
                        collapsePanel()
                    }
                ))
            }

            is CaptureState.Error -> {
                panel.addView(makeHeaderText("CAPTURE NOTICE"))
                panel.addView(makeSubText(state.message))
                if (state.savedPdfFilePath != null) {
                    panel.addView(makeActionChip("Open Saved PDF", primary = true) {
                        collapsePanel()
                        PdfActionsHelper.openPdf(this, state.savedPdfFilePath)
                    })
                    panel.addView(makeMiniRow(
                        leftLabel = "View in App",
                        onLeft = {
                            collapsePanel()
                            openMainApp(state.savedDigestId)
                        },
                        rightLabel = "Dismiss",
                        onRight = {
                            CaptureCoordinator.resetToIdle()
                            collapsePanel()
                        }
                    ))
                } else {
                    if (!SystemPermissionHelper.isAccessibilityServiceEnabled(this)) {
                        panel.addView(makeActionChip("Open Accessibility", primary = true) {
                            CaptureCoordinator.resetToIdle()
                            collapsePanel()
                            startActivity(SystemPermissionHelper.accessibilitySettingsIntent())
                        })
                    }
                    panel.addView(makeActionChip("Dismiss", primary = false) {
                        CaptureCoordinator.resetToIdle()
                        collapsePanel()
                    })
                }
            }
        }
    }

    private fun makeHeaderText(title: String): TextView = TextView(this).apply {
        text = title
        setTextColor(Color.parseColor("#FFD28A"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setPadding(0, 0, 0, dp(4))
    }

    private fun makeSubText(body: String): TextView = TextView(this).apply {
        text = body
        setTextColor(Color.parseColor("#E3ECE7"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        maxWidth = dp(200)
        setPadding(0, 0, 0, dp(8))
    }

    private fun makeActionChip(label: String, primary: Boolean, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.WHITE else Color.parseColor("#DCE7E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(if (primary) Color.parseColor("#146C43") else Color.parseColor("#23332C"))
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(12), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
            setOnClickListener { onClick() }
        }

    private fun makeMiniRow(
        leftLabel: String,
        onLeft: () -> Unit,
        rightLabel: String,
        onRight: () -> Unit
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(6)
        }
        val leftBtn = makeActionChip(leftLabel, primary = false, onClick = onLeft).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(4)
            }
        }
        val rightBtn = makeActionChip(rightLabel, primary = false, onClick = onRight).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(4)
            }
        }
        addView(leftBtn)
        addView(rightBtn)
    }

    private fun openMainApp(digestId: Long?) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (digestId != null) {
                putExtra(MainActivity.EXTRA_OPEN_DIGEST_ID, digestId)
            }
        }
        startActivity(intent)
    }

    private fun safeUpdateWindowLayout() {
        val container = rootContainer ?: return
        runCatching { windowManager.updateViewLayout(container, layoutParams) }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    private enum class OrbMode { IDLE, SCROLLING, PROCESSING, COMPLETED, ERROR }

    /**
     * Custom Canvas-drawn tactile Android trackball orb with radial shading,
     * outer amber signal ring, center glyph, and live counter badge.
     */
    private class TrackballOrbView(context: Context) : View(context) {
        private var mode: OrbMode = OrbMode.IDLE
        private var badgeText: String? = null
        private var isPressedOrb = false

        private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        private val spherePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5A623")
        }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1300")
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        fun setVisualMode(newMode: OrbMode, badgeText: String?) {
            this.mode = newMode
            this.badgeText = badgeText
            invalidate()
        }

        fun setPressedState(pressed: Boolean) {
            isPressedOrb = pressed
            scaleX = if (pressed) 0.93f else 1f
            scaleY = if (pressed) 0.93f else 1f
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = (minOf(width, height) / 2f) - 10f

            val (innerColor, outerColor, ringColor) = when (mode) {
                OrbMode.IDLE -> Triple(
                    Color.parseColor("#1D8A56"),
                    Color.parseColor("#0B3D26"),
                    Color.parseColor("#F5A623")
                )
                OrbMode.SCROLLING -> Triple(
                    Color.parseColor("#F5A623"),
                    Color.parseColor("#A35500"),
                    Color.parseColor("#FFF0CC")
                )
                OrbMode.PROCESSING -> Triple(
                    Color.parseColor("#2B7B85"),
                    Color.parseColor("#123F45"),
                    Color.parseColor("#7FD5DF")
                )
                OrbMode.COMPLETED -> Triple(
                    Color.parseColor("#24A161"),
                    Color.parseColor("#0B4F2C"),
                    Color.parseColor("#B5F5D4")
                )
                OrbMode.ERROR -> Triple(
                    Color.parseColor("#D6453D"),
                    Color.parseColor("#7A1B16"),
                    Color.parseColor("#F9DEDC")
                )
            }

            // Trackball 3D radial highlight
            spherePaint.shader = RadialGradient(
                cx - radius * 0.28f,
                cy - radius * 0.28f,
                radius * 1.25f,
                innerColor,
                outerColor,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius, spherePaint)

            // Subtle crisp ring
            outerRingPaint.color = ringColor
            canvas.drawCircle(cx, cy, radius - 2f, outerRingPaint)

            // Center glyph
            when (mode) {
                OrbMode.IDLE -> {
                    // Document + broadcast pulse lines
                    val docHalfW = radius * 0.32f
                    val docHalfH = radius * 0.36f
                    canvas.drawRoundRect(
                        RectF(cx - docHalfW, cy - docHalfH, cx + docHalfW, cy + docHalfH),
                        6f,
                        6f,
                        glyphPaint
                    )
                    canvas.drawLine(cx - docHalfW * 0.5f, cy - docHalfH * 0.25f, cx + docHalfW * 0.5f, cy - docHalfH * 0.25f, glyphPaint)
                    canvas.drawLine(cx - docHalfW * 0.5f, cy + docHalfH * 0.15f, cx + docHalfW * 0.25f, cy + docHalfH * 0.15f, glyphPaint)
                }

                OrbMode.SCROLLING -> {
                    // Upward auto-scroll arrow
                    val arrowH = radius * 0.36f
                    canvas.drawLine(cx, cy + arrowH, cx, cy - arrowH, glyphPaint)
                    canvas.drawLine(cx - arrowH * 0.7f, cy - arrowH * 0.2f, cx, cy - arrowH, glyphPaint)
                    canvas.drawLine(cx + arrowH * 0.7f, cy - arrowH * 0.2f, cx, cy - arrowH, glyphPaint)
                }

                OrbMode.PROCESSING -> {
                    // AI sparkle / arcs
                    val r = radius * 0.34f
                    canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -70f, 220f, false, glyphPaint)
                }

                OrbMode.COMPLETED -> {
                    // Checkmark
                    val s = radius * 0.32f
                    canvas.drawLine(cx - s, cy, cx - s * 0.2f, cy + s * 0.8f, glyphPaint)
                    canvas.drawLine(cx - s * 0.2f, cy + s * 0.8f, cx + s, cy - s * 0.7f, glyphPaint)
                }

                OrbMode.ERROR -> {
                    val s = radius * 0.32f
                    canvas.drawLine(cx, cy - s, cx, cy + s * 0.35f, glyphPaint)
                    canvas.drawPoint(cx, cy + s * 0.85f, glyphPaint)
                }
            }

            // Live badge pill in top-right corner
            val label = badgeText
            if (!label.isNullOrBlank()) {
                val pillH = 34f
                val textW = badgeTextPaint.measureText(label)
                val pillW = (textW + 18f).coerceAtLeast(34f)
                val right = width - 4f
                val top = 2f
                canvas.drawRoundRect(
                    RectF(right - pillW, top, right, top + pillH),
                    pillH / 2f,
                    pillH / 2f,
                    badgeBgPaint
                )
                val textY = top + (pillH / 2f) - ((badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f)
                canvas.drawText(label, right - pillW / 2f, textY, badgeTextPaint)
            }
        }
    }
}
