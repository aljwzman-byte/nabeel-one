package com.inotify.island.ui.view

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.inotify.island.R
import com.inotify.island.data.AlertKind
import com.inotify.island.data.NotificationItem
import com.inotify.island.data.PrefsManager
import kotlin.math.abs

/**
 * Floating pure-black Dynamic Island pill that smoothly morphs between:
 * - IDLE (optional always-visible compact notch pill)
 * - COMPACT_PULSE (icon + glowing dot/waveform when banner is active)
 * - EXPANDED (full notification, incoming call, or live media card)
 */
class DynamicIslandOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val prefs: PrefsManager
) {
    private enum class Mode { HIDDEN, IDLE, COMPACT, EXPANDED }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val springInterpolator = PathInterpolator(0.20f, 1.15f, 0.35f, 1.0f)
    private val smoothInterpolator = PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)

    private var rootView: View? = null
    private var pillContainer: LinearLayout? = null
    private var compactRow: View? = null
    private var expandedRow: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var mode = Mode.HIDDEN
    private var currentItem: NotificationItem? = null
    private var autoCollapseRunnable: Runnable? = null
    private var sizeAnimator: ValueAnimator? = null

    @SuppressLint("InflateParams")
    private fun ensureAttached(): View? {
        rootView?.let { return it }

        val inflater = LayoutInflater.from(context)
        val view = inflater.inflate(R.layout.overlay_dynamic_island, null)
        pillContainer = view.findViewById(R.id.islandPill)
        compactRow = view.findViewById(R.id.islandCompactRow)
        expandedRow = view.findViewById(R.id.islandExpandedRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(prefs.topOffsetDp)
        }

        attachInteractions(view)

        return runCatching {
            windowManager.addView(view, params)
            rootView = view
            layoutParams = params
            view
        }.getOrNull()
    }

    fun showIdlePill() {
        val view = ensureAttached() ?: return
        syncTopOffset()
        if (mode == Mode.EXPANDED || mode == Mode.COMPACT) return
        mode = Mode.IDLE
        currentItem = null
        compactRow?.visibility = View.GONE
        expandedRow?.visibility = View.GONE
        view.visibility = View.VISIBLE
        view.alpha = 1f
        morphTo(widthDp = 112, heightDp = 32, cornerDp = 16, accentRingColor = Color.TRANSPARENT)
    }

    fun hideIdlePill() {
        if (mode == Mode.IDLE) {
            removeCompletely()
        }
    }

    fun showCompactPulse(item: NotificationItem) {
        val view = ensureAttached() ?: return
        syncTopOffset()
        currentItem = item
        mode = Mode.COMPACT
        cancelAutoCollapse()

        val compactIcon = view.findViewById<ImageView>(R.id.islandCompactIcon)
        val compactWave = view.findViewById<WaveformView>(R.id.islandCompactWave)
        val compactDot = view.findViewById<View>(R.id.islandCompactDot)

        if (item.appIcon != null) {
            compactIcon.setImageDrawable(item.appIcon)
        } else {
            compactIcon.setImageResource(R.drawable.ic_stat_island)
        }
        compactWave.setBarColor(item.accentColor)
        compactWave.startAnimating()
        compactDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(item.accentColor)
        }

        expandedRow?.visibility = View.GONE
        compactRow?.visibility = View.VISIBLE
        view.visibility = View.VISIBLE
        view.alpha = 1f

        morphTo(widthDp = 168, heightDp = 36, cornerDp = 18, accentRingColor = adjustAlpha(item.accentColor, 110))
        scheduleCollapse(durationMs = prefs.displayDurationMs)
    }

    fun showAlert(item: NotificationItem) {
        val view = ensureAttached() ?: return
        syncTopOffset()
        currentItem = item
        mode = Mode.EXPANDED
        cancelAutoCollapse()

        val iconView = view.findViewById<ImageView>(R.id.islandExpandedIcon)
        val titleView = view.findViewById<TextView>(R.id.islandExpandedTitle)
        val bodyView = view.findViewById<TextView>(R.id.islandExpandedBody)
        val badgeView = view.findViewById<TextView>(R.id.islandExpandedBadge)
        val waveView = view.findViewById<WaveformView>(R.id.islandExpandedWave)

        if (item.avatar != null) {
            iconView.setImageBitmap(item.avatar)
        } else if (item.appIcon != null) {
            iconView.setImageDrawable(item.appIcon)
        } else {
            iconView.setImageResource(R.drawable.ic_stat_island)
        }
        iconView.clipToOutline = true
        iconView.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }

        titleView.text = item.title
        bodyView.text = if (prefs.privacyMode && !item.isPreview) {
            context.getString(R.string.privacy_hidden_message)
        } else {
            item.body.ifBlank { item.appName }
        }

        val showWave = item.kind == AlertKind.CALL || item.kind == AlertKind.MEDIA
        waveView.visibility = if (showWave) View.VISIBLE else View.GONE
        if (showWave) {
            waveView.setBarColor(item.accentColor)
            waveView.startAnimating()
        } else {
            waveView.stopAnimating()
        }

        badgeView.text = when (item.kind) {
            AlertKind.CALL -> "مكالمة"
            AlertKind.MEDIA -> "تشغيل"
            else -> item.appName
        }
        badgeView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor(adjustAlpha(item.accentColor, 65))
        }
        badgeView.setTextColor(Color.WHITE)

        compactRow?.visibility = View.GONE
        expandedRow?.visibility = View.VISIBLE
        expandedRow?.alpha = 0f
        view.visibility = View.VISIBLE
        view.alpha = 1f

        val maxW = (context.resources.displayMetrics.widthPixels - dp(24)).coerceAtMost(dp(384))
        morphToPx(
            targetW = maxW,
            targetH = dp(82),
            cornerPx = dp(36).toFloat(),
            accentRingColor = adjustAlpha(item.accentColor, 140)
        )
        expandedRow?.animate()?.alpha(1f)?.setDuration(260L)?.setStartDelay(90L)?.start()

        val duration = if (item.kind == AlertKind.CALL) 7500L else prefs.displayDurationMs
        scheduleCollapse(durationMs = duration)
    }

    private fun morphTo(widthDp: Int, heightDp: Int, cornerDp: Int, accentRingColor: Int) {
        morphToPx(dp(widthDp), dp(heightDp), dp(cornerDp).toFloat(), accentRingColor)
    }

    private fun morphToPx(targetW: Int, targetH: Int, cornerPx: Float, accentRingColor: Int) {
        val pill = pillContainer ?: return
        sizeAnimator?.cancel()

        val startW = pill.layoutParams.width.takeIf { it > 0 } ?: dp(112)
        val startH = pill.layoutParams.height.takeIf { it > 0 } ?: dp(32)

        pill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerPx
            setColor(Color.parseColor("#FF050507"))
            setStroke(dp(1), if (accentRingColor != Color.TRANSPARENT) accentRingColor else Color.parseColor("#2AFFFFFF"))
        }

        sizeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380L
            interpolator = if (targetH > startH) springInterpolator else smoothInterpolator
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val lp = pill.layoutParams
                lp.width = (startW + (targetW - startW) * f).toInt()
                lp.height = (startH + (targetH - startH) * f).toInt()
                pill.layoutParams = lp
            }
            start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachInteractions(view: View) {
        var startY = 0f
        var dragged = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    dragged = false
                    cancelAutoCollapse()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - startY
                    if (abs(dy) > dp(10)) dragged = true
                    if (dy < -dp(28)) {
                        collapseOrHide()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        when (mode) {
                            Mode.COMPACT -> currentItem?.let { showAlert(it) }
                            Mode.EXPANDED -> {
                                runCatching { currentItem?.contentIntent?.send() }
                                collapseOrHide()
                            }
                            else -> Unit
                        }
                    } else if (mode == Mode.EXPANDED || mode == Mode.COMPACT) {
                        scheduleCollapse(prefs.displayDurationMs)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun scheduleCollapse(durationMs: Long) {
        cancelAutoCollapse()
        val runnable = Runnable { collapseOrHide() }
        autoCollapseRunnable = runnable
        mainHandler.postDelayed(runnable, durationMs)
    }

    private fun cancelAutoCollapse() {
        autoCollapseRunnable?.let { mainHandler.removeCallbacks(it) }
        autoCollapseRunnable = null
    }

    private fun collapseOrHide() {
        cancelAutoCollapse()
        rootView?.findViewById<WaveformView>(R.id.islandExpandedWave)?.stopAnimating()
        rootView?.findViewById<WaveformView>(R.id.islandCompactWave)?.stopAnimating()
        if (prefs.islandAlwaysVisible && prefs.serviceEnabled) {
            mode = Mode.HIDDEN
            showIdlePill()
        } else {
            removeCompletely()
        }
    }

    fun removeCompletely() {
        cancelAutoCollapse()
        sizeAnimator?.cancel()
        val view = rootView ?: return
        view.findViewById<WaveformView>(R.id.islandExpandedWave)?.stopAnimating()
        view.findViewById<WaveformView>(R.id.islandCompactWave)?.stopAnimating()
        runCatching { windowManager.removeView(view) }
        rootView = null
        pillContainer = null
        compactRow = null
        expandedRow = null
        layoutParams = null
        currentItem = null
        mode = Mode.HIDDEN
    }

    private fun syncTopOffset() {
        val view = rootView ?: return
        val params = layoutParams ?: return
        params.y = dp(prefs.topOffsetDp)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun adjustAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
