package com.inotify.island.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatter {

    fun formatRelativeArabic(timestampMs: Long): String {
        val diff = System.currentTimeMillis() - timestampMs
        val seconds = diff / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24

        return when {
            seconds < 45 -> "الآن"
            minutes < 2 -> "منذ دقيقة"
            minutes < 11 -> "منذ $minutes دقائق"
            minutes < 60 -> "منذ $minutes دقيقة"
            hours < 2 -> "منذ ساعة"
            hours < 11 -> "منذ $hours ساعات"
            hours < 24 -> "منذ $hours ساعة"
            days < 2 -> "أمس"
            else -> SimpleDateFormat("d MMM، h:mm a", Locale("ar")).format(Date(timestampMs))
        }
    }

    fun formatClockTime(timestampMs: Long): String {
        return SimpleDateFormat("h:mm a", Locale("ar")).format(Date(timestampMs))
    }
}
