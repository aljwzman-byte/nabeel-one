package com.inotify.island.ui.view

import android.annotation.SuppressLint
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.inotify.island.R
import com.inotify.island.data.NotificationItem
import com.inotify.island.data.PrefsManager
import com.inotify.island.util.TimeFormatter
import kotlin.math.abs

/**
 * Floating iOS-style Glassmorphism notification banner displayed over other apps.
 * Supports dark/light glass adaptation, swipe-up dismiss, expand/collapse,
 * tap-to-open, and inline quick reply via RemoteInput.
 */
class GlassBannerOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val prefs: PrefsManager,
    private val onDismissOriginal: (String?) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val iosInterpolator = PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)

    private var rootView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var currentItem: NotificationItem? = null
    private var isExpanded = false
    private var isReplyOpen = false
    private var dismissRunnable: Runnable? = null

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    fun show(item: NotificationItem) {
        currentItem = item
        isExpanded = false
        isReplyOpen = false
        cancelAutoDismiss()

        val existing = rootView
        if (existing != null) {
            bindContent(existing, item)
            updateWindowPosition()
            existing.animate().cancel()
            existing.translationY = -dp(24).toFloat()
            existing.scaleX = 0.94f
            existing.scaleY = 0.94f
            existing.alpha = 0.65f
            existing.animate()
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(300L)
                .setInterpolator(iosInterpolator)
                .start()
            scheduleAutoDismiss()
            return
        }

        val inflater = LayoutInflater.from(context)
        val view = inflater.inflate(R.layout.overlay_ios_banner, null)
        val params = createLayoutParams(focusable = false)

        bindContent(view, item)
        attachTouchAndActions(view)

        rootView = view
        layoutParams = params

        view.alpha = 0f
        view.translationY = -dp(96).toFloat()
        view.scaleX = 0.92f
        view.scaleY = 0.92f

        runCatching {
            windowManager.addView(view, params)
            view.animate()
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(420L)
                .setInterpolator(iosInterpolator)
                .start()
            scheduleAutoDismiss()
        }.onFailure {
            rootView = null
            layoutParams = null
        }
    }

    private fun bindContent(view: View, item: NotificationItem) {
        val card = view.findViewById<LinearLayout>(R.id.bannerCard)
        val iconView = view.findViewById<ImageView>(R.id.bannerAppIcon)
        val appNameView = view.findViewById<TextView>(R.id.bannerAppName)
        val timeView = view.findViewById<TextView>(R.id.bannerTime)
        val titleView = view.findViewById<TextView>(R.id.bannerTitle)
        val bodyView = view.findViewById<TextView>(R.id.bannerBody)
        val replyBtn = view.findViewById<TextView>(R.id.btnBannerReply)
        val dismissBtn = view.findViewById<TextView>(R.id.btnBannerDismiss)
        val actionsRow = view.findViewById<View>(R.id.bannerActionsRow)
        val replyRow = view.findViewById<View>(R.id.bannerReplyRow)
        val handle = view.findViewById<View>(R.id.bannerHandle)

        val dark = isDarkTheme()
        applyGlassStyle(card, dark)

        val primaryText = if (dark) Color.parseColor("#FFFFFF") else Color.parseColor("#111318")
        val secondaryText = if (dark) Color.parseColor("#D1D5DB") else Color.parseColor("#3C3C43")
        val mutedText = if (dark) Color.parseColor("#9CA3AF") else Color.parseColor("#6E6E73")
        val handleColor = if (dark) Color.parseColor("#55FFFFFF") else Color.parseColor("#33000000")
        val pillBg = if (dark) Color.parseColor("#2AFFFFFF") else Color.parseColor("#1A000000")

        titleView.setTextColor(primaryText)
        bodyView.setTextColor(secondaryText)
        appNameView.setTextColor(mutedText)
        timeView.setTextColor(mutedText)
        handle.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(4).toFloat()
            setColor(handleColor)
        }

        val btnDrawable = {
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(pillBg)
            }
        }
        replyBtn.background = btnDrawable()
        replyBtn.setTextColor(primaryText)
        dismissBtn.background = btnDrawable()
        dismissBtn.setTextColor(if (dark) Color.parseColor("#FF6961") else Color.parseColor("#D70015"))

        val replyInput = view.findViewById<EditText>(R.id.etBannerReply)
        replyInput.setTextColor(primaryText)
        replyInput.setHintTextColor(mutedText)
        replyInput.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(if (dark) Color.parseColor("#26FFFFFF") else Color.parseColor("#16000000"))
        }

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
                outline.setRoundRect(0, 0, view.width, view.height, dp(11).toFloat())
            }
        }

        appNameView.text = item.appName
        timeView.text = TimeFormatter.formatRelativeArabic(item.timestamp)
        titleView.text = item.title

        if (prefs.privacyMode && !item.isPreview) {
            bodyView.text = context.getString(R.string.privacy_hidden_message)
        } else {
            bodyView.text = item.body.ifBlank { item.appName }
        }
        bodyView.maxLines = 2
        bodyView.visibility = View.VISIBLE

        val canReply = item.replyAction != null
        replyBtn.visibility = if (canReply) View.VISIBLE else View.GONE
        actionsRow.visibility = View.GONE
        replyRow.visibility = View.GONE
    }

    private fun applyGlassStyle(card: LinearLayout, dark: Boolean) {
        val alpha = ((prefs.glassOpacity.coerceIn(55, 98) / 100f) * 255).toInt()
        val topColor = if (dark) {
            Color.argb(alpha, 34, 36, 44)
        } else {
            Color.argb(alpha, 250, 251, 255)
        }
        val bottomColor = if (dark) {
            Color.argb((alpha * 0.94f).toInt(), 20, 22, 28)
        } else {
            Color.argb((alpha * 0.95f).toInt(), 234, 238, 248)
        }
        val strokeColor = if (dark) {
            Color.argb(72, 255, 255, 255)
        } else {
            Color.argb(165, 255, 255, 255)
        }

        card.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topColor, bottomColor)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(26).toFloat()
            setStroke(dp(1), strokeColor)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachTouchAndActions(view: View) {
        val card = view.findViewById<LinearLayout>(R.id.bannerCard)
        val bodyView = view.findViewById<TextView>(R.id.bannerBody)
        val actionsRow = view.findViewById<View>(R.id.bannerActionsRow)
        val replyRow = view.findViewById<View>(R.id.bannerReplyRow)
        val replyBtn = view.findViewById<TextView>(R.id.btnBannerReply)
        val dismissBtn = view.findViewById<TextView>(R.id.btnBannerDismiss)
        val replyInput = view.findViewById<EditText>(R.id.etBannerReply)
        val sendBtn = view.findViewById<ImageButton>(R.id.btnBannerSendReply)

        var startY = 0f
        var dragging = false
        var longPressed = false
        val longPressRunnable = Runnable {
            if (!dragging && !isExpanded) {
                longPressed = true
                expandBanner(bodyView, actionsRow)
            }
        }

        card.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startY = event.rawY
                    dragging = false
                    longPressed = false
                    cancelAutoDismiss()
                    mainHandler.postDelayed(longPressRunnable, 420L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - startY
                    if (abs(dy) > dp(8)) {
                        dragging = true
                        mainHandler.removeCallbacks(longPressRunnable)
                    }
                    if (dy < 0) {
                        view.translationY = dy
                        view.alpha = (1f + dy / dp(170)).coerceIn(0.25f, 1f)
                    } else if (dy > dp(24) && !isExpanded) {
                        expandBanner(bodyView, actionsRow)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    val dy = event.rawY - startY
                    if (dy < -dp(48)) {
                        dismissAnimated(removeOriginal = true)
                    } else if (!dragging && !longPressed) {
                        openOriginalAndDismiss()
                    } else if (dragging) {
                        view.animate()
                            .translationY(0f)
                            .alpha(1f)
                            .setDuration(220L)
                            .setInterpolator(iosInterpolator)
                            .start()
                        if (!isReplyOpen && !isExpanded) scheduleAutoDismiss()
                    }
                    true
                }
                else -> false
            }
        }

        replyBtn.setOnClickListener {
            isReplyOpen = true
            cancelAutoDismiss()
            replyRow.visibility = View.VISIBLE
            setFocusable(true)
            replyInput.requestFocus()
            val imm = context.getSystemService(InputMethodManager::class.java)
            imm?.showSoftInput(replyInput, InputMethodManager.SHOW_IMPLICIT)
        }

        dismissBtn.setOnClickListener {
            dismissAnimated(removeOriginal = true)
        }

        val submitReply = {
            val message = replyInput.text?.toString()?.trim().orEmpty()
            val item = currentItem
            if (message.isNotEmpty() && item?.replyAction != null) {
                sendQuickReply(item, message)
                replyInput.setText("")
            }
            hideKeyboard(replyInput)
            setFocusable(false)
            dismissAnimated(removeOriginal = false)
        }

        sendBtn.setOnClickListener { submitReply() }
        replyInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitReply()
                true
            } else {
                false
            }
        }
    }

    private fun expandBanner(bodyView: TextView, actionsRow: View) {
        isExpanded = true
        bodyView.maxLines = 8
        actionsRow.visibility = View.VISIBLE
        cancelAutoDismiss()
    }

    private fun sendQuickReply(item: NotificationItem, message: String) {
        val action = item.replyAction ?: return
        val remoteInputs = action.remoteInputs ?: return
        val fillInIntent = Intent()
        val bundle = Bundle()
        for (ri in remoteInputs) {
            bundle.putCharSequence(ri.resultKey, message)
        }
        RemoteInput.addResultsToIntent(remoteInputs, fillInIntent, bundle)
        runCatching {
            action.actionIntent.send(context, 0, fillInIntent)
            Toast.makeText(context, context.getString(R.string.reply_sent_toast), Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.reply_failed_toast), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openOriginalAndDismiss() {
        val item = currentItem
        runCatching {
            item?.contentIntent?.send()
        }
        dismissAnimated(removeOriginal = false)
    }

    private fun dismissAnimated(removeOriginal: Boolean) {
        cancelAutoDismiss()
        val view = rootView ?: return
        val key = currentItem?.key
        view.animate().cancel()
        view.animate()
            .translationY(-dp(110).toFloat())
            .scaleX(0.92f)
            .scaleY(0.92f)
            .alpha(0f)
            .setDuration(260L)
            .setInterpolator(iosInterpolator)
            .withEndAction {
                removeViewSafely()
                if (removeOriginal && key != null) {
                    onDismissOriginal(key)
                }
            }
            .start()
    }

    fun dismissImmediate() {
        cancelAutoDismiss()
        removeViewSafely()
    }

    private fun removeViewSafely() {
        val view = rootView ?: return
        runCatching { windowManager.removeView(view) }
        rootView = null
        layoutParams = null
        currentItem = null
        isExpanded = false
        isReplyOpen = false
    }

    private fun setFocusable(focusable: Boolean) {
        val view = rootView ?: return
        val params = layoutParams ?: return
        params.flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun hideKeyboard(view: View) {
        val imm = context.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun updateWindowPosition() {
        val view = rootView ?: return
        val params = layoutParams ?: return
        params.y = dp(prefs.topOffsetDp + 6)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun createLayoutParams(focusable: Boolean): WindowManager.LayoutParams {
        val flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(prefs.topOffsetDp + 6)
        }
    }

    private fun scheduleAutoDismiss() {
        cancelAutoDismiss()
        val runnable = Runnable { dismissAnimated(removeOriginal = false) }
        dismissRunnable = runnable
        mainHandler.postDelayed(runnable, prefs.displayDurationMs)
    }

    private fun cancelAutoDismiss() {
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
    }

    private fun isDarkTheme(): Boolean {
        return when (prefs.themeMode) {
            PrefsManager.THEME_DARK -> true
            PrefsManager.THEME_LIGHT -> false
            else -> {
                val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                mask == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
