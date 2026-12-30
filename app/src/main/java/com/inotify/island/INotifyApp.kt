package com.inotify.island

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import com.inotify.island.data.PrefsManager

class INotifyApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createServiceChannels()
    }

    private fun createServiceChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            SERVICE_CHANNEL_ID,
            getString(R.string.channel_service_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = getString(R.string.channel_service_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)

        val testChannel = NotificationChannel(
            TEST_CHANNEL_ID,
            getString(R.string.channel_test_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.channel_test_desc)
        }
        manager.createNotificationChannel(testChannel)
    }

    companion object {
        const val SERVICE_CHANNEL_ID = "inotify_overlay_service"
        const val TEST_CHANNEL_ID = "inotify_test_alerts"

        fun isDarkMode(context: Context): Boolean {
            val prefs = PrefsManager.getInstance(context)
            return when (prefs.themeMode) {
                PrefsManager.THEME_DARK -> true
                PrefsManager.THEME_LIGHT -> false
                else -> {
                    val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    mask == Configuration.UI_MODE_NIGHT_YES
                }
            }
        }
    }
}
