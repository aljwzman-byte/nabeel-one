package com.inotify.island.service

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.inotify.island.data.AlertKind
import com.inotify.island.data.NotificationItem
import com.inotify.island.data.NotificationRepository
import com.inotify.island.data.PrefsManager
import com.inotify.island.util.PermissionHelper
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Intercepts real Android notifications and forwards them to IosOverlayService
 * to be rendered as iOS glass banners and/or Dynamic Island alerts.
 */
class IosNotificationListenerService : NotificationListenerService() {

    private val recentSignatures = ConcurrentHashMap<String, Long>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        instanceRef = WeakReference(this)
        val prefs = PrefsManager.getInstance(this)
        if (prefs.serviceEnabled && PermissionHelper.canDrawOverlays(this)) {
            IosOverlayService.start(this)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val prefs = PrefsManager.getInstance(this)
        if (!prefs.serviceEnabled) return
        if (sbn.packageName == packageName) return
        if (!prefs.isAppAllowed(sbn.packageName)) return

        val notification = sbn.notification ?: return

        // Skip summary container notifications to prevent double banners
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val isCall = notification.category == Notification.CATEGORY_CALL
        val isMedia = notification.category == Notification.CATEGORY_TRANSPORT ||
            notification.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true

        // Skip silent persistent system notifications unless it's a call or media player
        if (sbn.isOngoing && !isCall && !isMedia) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()

        val body = when {
            !bigText.isNullOrBlank() -> bigText
            !text.isNullOrBlank() -> text
            !subText.isNullOrBlank() -> subText
            else -> ""
        }

        if (title.isBlank() && body.isBlank()) return

        // Deduplicate rapid identical updates within 1.8 seconds
        val signature = "${sbn.packageName}|$title|$body"
        val now = System.currentTimeMillis()
        val lastSeen = recentSignatures[signature]
        if (lastSeen != null && (now - lastSeen) < 1800L && !isCall) {
            return
        }
        recentSignatures[signature] = now
        if (recentSignatures.size > 120) {
            recentSignatures.entries.removeIf { now - it.value > 15_000L }
        }

        val appInfo = runCatching {
            packageManager.getApplicationInfo(sbn.packageName, 0)
        }.getOrNull()
        val appName = appInfo?.let {
            runCatching { packageManager.getApplicationLabel(it).toString() }.getOrNull()
        } ?: sbn.packageName
        val appIcon: Drawable? = runCatching {
            packageManager.getApplicationIcon(sbn.packageName)
        }.getOrNull()

        val avatar = extractLargeIcon(notification)
        val replyAction = notification.actions?.firstOrNull { action ->
            !action.remoteInputs.isNullOrEmpty()
        }

        val accentColor = if (notification.color != Notification.COLOR_DEFAULT && notification.color != 0) {
            notification.color
        } else {
            defaultAccentForApp(sbn.packageName)
        }

        val kind = when {
            isCall -> AlertKind.CALL
            isMedia -> AlertKind.MEDIA
            else -> AlertKind.MESSAGE
        }

        val item = NotificationItem(
            id = UUID.randomUUID().toString(),
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = title.ifBlank { appName },
            body = body,
            timestamp = sbn.postTime.takeIf { it > 0 } ?: now,
            appIcon = appIcon,
            avatar = avatar,
            contentIntent = notification.contentIntent,
            replyAction = replyAction,
            accentColor = accentColor,
            kind = kind
        )

        NotificationRepository.add(item)

        if (PermissionHelper.canDrawOverlays(this)) {
            IosOverlayService.enqueue(this, item)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.key?.let { NotificationRepository.removeByKey(it) }
    }

    @Suppress("DEPRECATION")
    private fun extractLargeIcon(notification: Notification): Bitmap? {
        return runCatching {
            val icon: Icon? = notification.getLargeIcon()
            if (icon != null) {
                val drawable = icon.loadDrawable(this) ?: return null
                drawableToBitmap(drawable, 128)
            } else {
                notification.largeIcon
            }
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, size: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: size
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: size
        val bitmap = Bitmap.createBitmap(w.coerceAtMost(size), h.coerceAtMost(size), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun defaultAccentForApp(pkg: String): Int {
        return when {
            pkg.contains("whatsapp", ignoreCase = true) -> Color.parseColor("#25D366")
            pkg.contains("telegram", ignoreCase = true) -> Color.parseColor("#26A5E4")
            pkg.contains("instagram", ignoreCase = true) -> Color.parseColor("#E1306C")
            pkg.contains("facebook", ignoreCase = true) || pkg.contains("orca", ignoreCase = true) -> Color.parseColor("#0084FF")
            pkg.contains("snapchat", ignoreCase = true) -> Color.parseColor("#FFFC00")
            pkg.contains("youtube", ignoreCase = true) -> Color.parseColor("#FF0033")
            pkg.contains("twitter", ignoreCase = true) || pkg.contains("x.", ignoreCase = true) -> Color.parseColor("#1DA1F2")
            pkg.contains("gmail", ignoreCase = true) || pkg.contains("mail", ignoreCase = true) -> Color.parseColor("#EA4335")
            else -> Color.parseColor("#0A84FF")
        }
    }

    fun dismissOriginal(key: String?) {
        if (key.isNullOrBlank()) return
        runCatching { cancelNotification(key) }
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<IosNotificationListenerService>? = null

        fun getInstance(): IosNotificationListenerService? = instanceRef?.get()

        fun cancelOriginalNotification(key: String?) {
            instanceRef?.get()?.dismissOriginal(key)
        }
    }
}
