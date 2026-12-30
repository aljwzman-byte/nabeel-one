package com.inotify.island.ui

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.WindowInsetsController

/**
 * Tiny helper for iOS-style colors, rounded cards, segmented pills, and status bar tinting
 * without AppCompat or Material libraries.
 */
object UiStyle {

    class Palette(val isDark: Boolean) {
        val bg = if (isDark) Color.parseColor("#000000") else Color.parseColor("#F2F2F7")
        val card = if (isDark) Color.parseColor("#1C1C1E") else Color.parseColor("#FFFFFF")
        val pillTrack = if (isDark) Color.parseColor("#2C2C2E") else Color.parseColor("#E5E5EA")
        val divider = if (isDark) Color.parseColor("#2AFFFFFF") else Color.parseColor("#1A000000")
        val textPrimary = if (isDark) Color.parseColor("#FFFFFF") else Color.parseColor("#111318")
        val textSecondary = if (isDark) Color.parseColor("#AEAEB2") else Color.parseColor("#5A6070")
        val textTertiary = if (isDark) Color.parseColor("#7C7C80") else Color.parseColor("#8E8E93")
        val blue = if (isDark) Color.parseColor("#0A84FF") else Color.parseColor("#007AFF")
        val blueSoft = if (isDark) Color.parseColor("#2E0A84FF") else Color.parseColor("#1A007AFF")
        val greenText = if (isDark) Color.parseColor("#30D158") else Color.parseColor("#1F8A3A")
        val greenSoft = if (isDark) Color.parseColor("#2630D158") else Color.parseColor("#1E34C759")
        val orangeText = if (isDark) Color.parseColor("#FF9F0A") else Color.parseColor("#B86400")
        val orangeSoft = if (isDark) Color.parseColor("#26FF9F0A") else Color.parseColor("#20FF9500")
        val red = if (isDark) Color.parseColor("#FF453A") else Color.parseColor("#FF3B30")
        val previewGlassBg = if (isDark) Color.parseColor("#CC24262E") else Color.parseColor("#E8FFFFFF")
        val previewGlassStroke = if (isDark) Color.parseColor("#55FFFFFF") else Color.parseColor("#DDFFFFFF")
    }

    fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    fun roundRect(
        context: Context,
        fillColor: Int,
        radiusDp: Int,
        strokeColor: Int = Color.TRANSPARENT,
        strokeDp: Int = 0
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, radiusDp).toFloat()
            setColor(fillColor)
            if (strokeDp > 0 && strokeColor != Color.TRANSPARENT) {
                setStroke(dp(context, strokeDp), strokeColor)
            }
        }
    }

    @Suppress("DEPRECATION")
    fun applySystemBars(activity: Activity, palette: Palette) {
        val window = activity.window
        window.statusBarColor = palette.bg
        window.navigationBarColor = palette.bg
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (palette.isDark) 0 else mask, mask)
        } else {
            val decor = window.decorView
            decor.systemUiVisibility = if (palette.isDark) {
                decor.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            } else {
                decor.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
        }
    }
}
