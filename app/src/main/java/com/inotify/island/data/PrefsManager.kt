package com.inotify.island.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Centralized SharedPreferences wrapper for all iNotify Island settings.
 */
class PrefsManager private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var serviceEnabled: Boolean
        get() = prefs.getBoolean(KEY_SERVICE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SERVICE_ENABLED, value).apply()

    /** STYLE_BANNER, STYLE_ISLAND, or STYLE_BOTH */
    var displayStyle: Int
        get() = prefs.getInt(KEY_DISPLAY_STYLE, STYLE_BOTH)
        set(value) = prefs.edit().putInt(KEY_DISPLAY_STYLE, value).apply()

    /** THEME_SYSTEM, THEME_LIGHT, or THEME_DARK */
    var themeMode: Int
        get() = prefs.getInt(KEY_THEME_MODE, THEME_SYSTEM)
        set(value) = prefs.edit().putInt(KEY_THEME_MODE, value).apply()

    /** Sound preset ID */
    var soundPreset: String
        get() = prefs.getString(KEY_SOUND_PRESET, SOUND_TRI_TONE) ?: SOUND_TRI_TONE
        set(value) = prefs.edit().putString(KEY_SOUND_PRESET, value).apply()

    var vibrationEnabled: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VIBRATION_ENABLED, value).apply()

    /** Duration in milliseconds before auto-dismissing overlay */
    var displayDurationMs: Long
        get() = prefs.getLong(KEY_DURATION_MS, 4500L)
        set(value) = prefs.edit().putLong(KEY_DURATION_MS, value.coerceIn(2000L, 10000L)).apply()

    /** Vertical offset in dp from top edge (helpful for punch-hole cameras) */
    var topOffsetDp: Int
        get() = prefs.getInt(KEY_TOP_OFFSET_DP, 8)
        set(value) = prefs.edit().putInt(KEY_TOP_OFFSET_DP, value.coerceIn(0, 48)).apply()

    /** Glass background opacity percentage (55..98) */
    var glassOpacity: Int
        get() = prefs.getInt(KEY_GLASS_OPACITY, 82)
        set(value) = prefs.edit().putInt(KEY_GLASS_OPACITY, value.coerceIn(55, 98)).apply()

    /** Keep compact Dynamic Island pill visible at top when idle */
    var islandAlwaysVisible: Boolean
        get() = prefs.getBoolean(KEY_ISLAND_ALWAYS_VISIBLE, false)
        set(value) = prefs.edit().putBoolean(KEY_ISLAND_ALWAYS_VISIBLE, value).apply()

    /** Hide message body text on overlay for privacy */
    var privacyMode: Boolean
        get() = prefs.getBoolean(KEY_PRIVACY_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_PRIVACY_MODE, value).apply()

    /** Cancel original status bar notification after user dismisses overlay */
    var syncDismiss: Boolean
        get() = prefs.getBoolean(KEY_SYNC_DISMISS, true)
        set(value) = prefs.edit().putBoolean(KEY_SYNC_DISMISS, value).apply()

    /** If true, only packages in allowedApps trigger overlay; otherwise all except blockedApps */
    var useAllowList: Boolean
        get() = prefs.getBoolean(KEY_USE_ALLOW_LIST, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_ALLOW_LIST, value).apply()

    var blockedApps: Set<String>
        get() = prefs.getStringSet(KEY_BLOCKED_APPS, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_BLOCKED_APPS, value).apply()

    fun isAppAllowed(packageName: String): Boolean {
        return !blockedApps.contains(packageName)
    }

    fun setAppAllowed(packageName: String, allowed: Boolean) {
        val updated = blockedApps.toMutableSet()
        if (allowed) {
            updated.remove(packageName)
        } else {
            updated.add(packageName)
        }
        blockedApps = updated
    }

    companion object {
        private const val PREFS_NAME = "inotify_island_prefs"

        private const val KEY_SERVICE_ENABLED = "service_enabled"
        private const val KEY_DISPLAY_STYLE = "display_style"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_SOUND_PRESET = "sound_preset"
        private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
        private const val KEY_DURATION_MS = "duration_ms"
        private const val KEY_TOP_OFFSET_DP = "top_offset_dp"
        private const val KEY_GLASS_OPACITY = "glass_opacity"
        private const val KEY_ISLAND_ALWAYS_VISIBLE = "island_always_visible"
        private const val KEY_PRIVACY_MODE = "privacy_mode"
        private const val KEY_SYNC_DISMISS = "sync_dismiss"
        private const val KEY_USE_ALLOW_LIST = "use_allow_list"
        private const val KEY_BLOCKED_APPS = "blocked_apps"

        const val STYLE_BANNER = 0
        const val STYLE_ISLAND = 1
        const val STYLE_BOTH = 2

        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        const val SOUND_TRI_TONE = "tri_tone"
        const val SOUND_NOTE = "note"
        const val SOUND_AURORA = "aurora"
        const val SOUND_BOUNCE = "bounce"
        const val SOUND_SILENT = "silent"

        @Volatile
        private var instance: PrefsManager? = null

        fun getInstance(context: Context): PrefsManager {
            return instance ?: synchronized(this) {
                instance ?: PrefsManager(context).also { instance = it }
            }
        }
    }
}
