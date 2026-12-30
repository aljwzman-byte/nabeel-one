package com.inotify.island.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.inotify.island.data.PrefsManager
import com.inotify.island.util.PermissionHelper

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val prefs = PrefsManager.getInstance(context)
            if (prefs.serviceEnabled && PermissionHelper.canDrawOverlays(context)) {
                IosOverlayService.start(context)
            }
        }
    }
}
