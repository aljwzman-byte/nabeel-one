package com.inotify.island.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import com.inotify.island.INotifyApp
import com.inotify.island.R
import com.inotify.island.audio.SoundEngine
import com.inotify.island.data.AlertKind
import com.inotify.island.data.NotificationItem
import com.inotify.island.data.PrefsManager
import com.inotify.island.ui.MainActivity
import com.inotify.island.ui.view.DynamicIslandOverlay
import com.inotify.island.ui.view.GlassBannerOverlay
import com.inotify.island.util.PermissionHelper
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Lightweight foreground overlay service using pure Android SDK APIs.
 */
class IosOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: PrefsManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var bannerOverlay: GlassBannerOverlay? = null
    private var islandOverlay: DynamicIslandOverlay? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        prefs = PrefsManager.getInstance(this)
        startForegroundSafely()
        ensureOverlays()
        syncIdleIslandVisibility()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafely()

        when (intent?.action) {
            ACTION_STOP -> {
                hideAll()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_SETTINGS -> {
                ensureOverlays()
                syncIdleIslandVisibility()
            }
            ACTION_PREVIEW_BANNER -> {
                presentNotification(
                    buildDemoItem(
                        appName = "واتساب",
                        title = "أحمد محمد",
                        body = "هلا والله! شفت تصميم الإشعارات الجديد؟ طالع رهيب زي الآيفون ✨",
                        accent = Color.parseColor("#25D366"),
                        kind = AlertKind.MESSAGE
                    ),
                    overrideStyle = PrefsManager.STYLE_BANNER
                )
            }
            ACTION_PREVIEW_ISLAND -> {
                presentNotification(
                    buildDemoItem(
                        appName = "تيليجرام",
                        title = "مجموعة التصميم",
                        body = "تم إرسال صورة جديدة عالية الدقة 🎨",
                        accent = Color.parseColor("#26A5E4"),
                        kind = AlertKind.MESSAGE
                    ),
                    overrideStyle = PrefsManager.STYLE_ISLAND
                )
            }
            ACTION_PREVIEW_CALL -> {
                presentNotification(
                    buildDemoItem(
                        appName = "الهاتف",
                        title = "مكالمة واردة • سارة",
                        body = "جاري الرنين... اضغط للرد",
                        accent = Color.parseColor("#34C759"),
                        kind = AlertKind.CALL
                    ),
                    overrideStyle = PrefsManager.STYLE_ISLAND
                )
            }
            ACTION_PREVIEW_MEDIA -> {
                presentNotification(
                    buildDemoItem(
                        appName = "الموسيقى",
                        title = "موسيقى هادئة",
                        body = "جلسة تركيز مسائية • 1:42 / 3:50",
                        accent = Color.parseColor("#FA2D48"),
                        kind = AlertKind.MEDIA
                    ),
                    overrideStyle = PrefsManager.STYLE_ISLAND
                )
            }
            ACTION_DRAIN_QUEUE -> drainPendingQueue()
            else -> {
                drainPendingQueue()
                syncIdleIslandVisibility()
            }
        }
        return START_STICKY
    }

    private fun drainPendingQueue() {
        while (pendingQueue.isNotEmpty()) {
            val item = pendingQueue.poll() ?: break
            presentNotification(item)
        }
    }

    private fun presentNotification(item: NotificationItem, overrideStyle: Int? = null) {
        if (!PermissionHelper.canDrawOverlays(this)) return
        ensureOverlays()

        mainHandler.post {
            SoundEngine.playAlert(this, prefs.soundPreset, forcePlay = item.isPreview)

            val style = overrideStyle ?: prefs.displayStyle
            when (style) {
                PrefsManager.STYLE_BANNER -> bannerOverlay?.show(item)
                PrefsManager.STYLE_ISLAND -> islandOverlay?.showAlert(item)
                else -> {
                    if (item.kind == AlertKind.CALL || item.kind == AlertKind.MEDIA) {
                        islandOverlay?.showAlert(item)
                    } else {
                        islandOverlay?.showCompactPulse(item)
                        bannerOverlay?.show(item)
                    }
                }
            }
        }
    }

    private fun ensureOverlays() {
        if (!PermissionHelper.canDrawOverlays(this)) return
        if (islandOverlay == null) {
            islandOverlay = DynamicIslandOverlay(this, windowManager, prefs)
        }
        if (bannerOverlay == null) {
            bannerOverlay = GlassBannerOverlay(
                context = this,
                windowManager = windowManager,
                prefs = prefs,
                onDismissOriginal = { key ->
                    if (prefs.syncDismiss) {
                        IosNotificationListenerService.cancelOriginalNotification(key)
                    }
                }
            )
        }
    }

    private fun syncIdleIslandVisibility() {
        mainHandler.post {
            if (prefs.serviceEnabled && prefs.islandAlwaysVisible &&
                (prefs.displayStyle == PrefsManager.STYLE_ISLAND || prefs.displayStyle == PrefsManager.STYLE_BOTH)
            ) {
                islandOverlay?.showIdlePill()
            } else {
                islandOverlay?.hideIdlePill()
            }
        }
    }

    private fun hideAll() {
        mainHandler.post {
            bannerOverlay?.dismissImmediate()
            islandOverlay?.removeCompletely()
            bannerOverlay = null
            islandOverlay = null
        }
    }

    private fun buildDemoItem(
        appName: String,
        title: String,
        body: String,
        accent: Int,
        kind: AlertKind
    ): NotificationItem {
        val openIntent = PendingIntent.getActivity(
            this,
            appName.hashCode(),
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationItem(
            id = UUID.randomUUID().toString(),
            key = null,
            packageName = packageName,
            appName = appName,
            title = title,
            body = body,
            timestamp = System.currentTimeMillis(),
            appIcon = getDrawable(R.mipmap.ic_launcher),
            avatar = null,
            contentIntent = openIntent,
            replyAction = null,
            accentColor = accent,
            kind = kind,
            isPreview = true
        )
    }

    private fun startForegroundSafely() {
        val notification = buildServiceNotification()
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

    private fun buildServiceNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, INotifyApp.SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_island)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(getString(R.string.service_notification_text))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        hideAll()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 4010
        const val ACTION_START = "com.inotify.island.ACTION_START"
        const val ACTION_STOP = "com.inotify.island.ACTION_STOP"
        const val ACTION_REFRESH_SETTINGS = "com.inotify.island.ACTION_REFRESH_SETTINGS"
        const val ACTION_DRAIN_QUEUE = "com.inotify.island.ACTION_DRAIN_QUEUE"
        const val ACTION_PREVIEW_BANNER = "com.inotify.island.ACTION_PREVIEW_BANNER"
        const val ACTION_PREVIEW_ISLAND = "com.inotify.island.ACTION_PREVIEW_ISLAND"
        const val ACTION_PREVIEW_CALL = "com.inotify.island.ACTION_PREVIEW_CALL"
        const val ACTION_PREVIEW_MEDIA = "com.inotify.island.ACTION_PREVIEW_MEDIA"

        private val pendingQueue = ConcurrentLinkedQueue<NotificationItem>()

        fun start(context: Context) {
            if (!PermissionHelper.canDrawOverlays(context)) return
            val intent = Intent(context, IosOverlayService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, IosOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun refreshSettings(context: Context) {
            if (!PermissionHelper.canDrawOverlays(context)) return
            val intent = Intent(context, IosOverlayService::class.java).apply {
                action = ACTION_REFRESH_SETTINGS
            }
            context.startForegroundService(intent)
        }

        fun enqueue(context: Context, item: NotificationItem) {
            pendingQueue.add(item)
            val intent = Intent(context, IosOverlayService::class.java).apply {
                action = ACTION_DRAIN_QUEUE
            }
            context.startForegroundService(intent)
        }

        fun triggerPreview(context: Context, action: String) {
            if (!PermissionHelper.canDrawOverlays(context)) return
            val intent = Intent(context, IosOverlayService::class.java).apply {
                this.action = action
            }
            context.startForegroundService(intent)
        }
    }
}
