package com.inotify.island.data

import android.app.Notification
import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable

enum class AlertKind {
    MESSAGE,
    CALL,
    MEDIA,
    DEMO
}

data class NotificationItem(
    val id: String,
    val key: String?,
    val packageName: String,
    val appName: String,
    val title: String,
    val body: String,
    val timestamp: Long,
    val appIcon: Drawable?,
    val avatar: Bitmap?,
    val contentIntent: PendingIntent?,
    val replyAction: Notification.Action?,
    val accentColor: Int,
    val kind: AlertKind = AlertKind.MESSAGE,
    val isPreview: Boolean = false
)
