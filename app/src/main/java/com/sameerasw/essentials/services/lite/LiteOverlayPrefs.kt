package com.sameerasw.essentials.services.lite

import android.content.Context
import androidx.core.content.edit

enum class StatusBarZone(val key: String, val label: String) {
    LEFT("left", "Left"),
    CENTER("center", "Center"),
    RIGHT("right", "Right"),
}

enum class TapGesture(val key: String, val label: String) {
    SINGLE("single", "Single tap"),
    DOUBLE("double", "Double tap"),
    LONG("long", "Long press"),
}

enum class StatusBarAction(val key: String, val label: String) {
    NONE("none", "None"),
    LOCK_SCREEN("lock_screen", "Lock screen"),
    SCREENSHOT("screenshot", "Take screenshot"),
    FLASHLIGHT("flashlight", "Toggle flashlight"),
    MEDIA_PLAY_PAUSE("media_play_pause", "Play / Pause media"),
    MEDIA_NEXT("media_next", "Next track"),
    TOGGLE_MOBILE_DATA("toggle_mobile_data", "Toggle Mobile Data"),
    TOGGLE_4G_5G("toggle_4g_5g", "Switch 4G / 5G"),
    NOTIFICATIONS("notifications", "Expand notifications"),
    QUICK_SETTINGS("quick_settings", "Expand Quick Settings"),
    TOGGLE_DOZE("toggle_doze", "Force Deep Doze"),
    RECENTS("recents", "Recent apps"),
    ;

    companion object {
        fun fromKey(key: String?): StatusBarAction =
            entries.firstOrNull { it.key == key } ?: NONE
    }
}

object LiteOverlayPrefs {
    private const val PREFS_NAME = "lite_overlay_prefs"
    private const val KEY_ISLAND_ENABLED = "island_enabled"
    private const val KEY_ISLAND_MEDIA = "island_media"
    private const val KEY_ISLAND_CHARGING = "island_charging"
    private const val KEY_ISLAND_RINGER = "island_ringer"
    private const val KEY_STATUS_BAR_TAPS_ENABLED = "status_bar_taps_enabled"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isIslandEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ISLAND_ENABLED, false)

    fun setIslandEnabled(context: Context, enabled: Boolean) =
        prefs(context).edit { putBoolean(KEY_ISLAND_ENABLED, enabled) }

    fun isIslandMediaEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ISLAND_MEDIA, true)

    fun setIslandMediaEnabled(context: Context, enabled: Boolean) =
        prefs(context).edit { putBoolean(KEY_ISLAND_MEDIA, enabled) }

    fun isIslandChargingEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ISLAND_CHARGING, true)

    fun setIslandChargingEnabled(context: Context, enabled: Boolean) =
        prefs(context).edit { putBoolean(KEY_ISLAND_CHARGING, enabled) }

    fun isIslandRingerEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ISLAND_RINGER, true)

    fun setIslandRingerEnabled(context: Context, enabled: Boolean) =
        prefs(context).edit { putBoolean(KEY_ISLAND_RINGER, enabled) }

    fun isStatusBarTapsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_STATUS_BAR_TAPS_ENABLED, false)

    fun setStatusBarTapsEnabled(context: Context, enabled: Boolean) =
        prefs(context).edit { putBoolean(KEY_STATUS_BAR_TAPS_ENABLED, enabled) }

    fun getAction(context: Context, zone: StatusBarZone, gesture: TapGesture): StatusBarAction {
        val k = "sb_${zone.key}_${gesture.key}"
        val defaultAction =
            when {
                zone == StatusBarZone.LEFT && gesture == TapGesture.DOUBLE -> StatusBarAction.SCREENSHOT
                zone == StatusBarZone.CENTER && gesture == TapGesture.DOUBLE -> StatusBarAction.LOCK_SCREEN
                zone == StatusBarZone.RIGHT && gesture == TapGesture.DOUBLE -> StatusBarAction.FLASHLIGHT
                zone == StatusBarZone.CENTER && gesture == TapGesture.LONG -> StatusBarAction.MEDIA_PLAY_PAUSE
                else -> StatusBarAction.NONE
            }
        val stored = prefs(context).getString(k, null)
        return if (stored == null) defaultAction else StatusBarAction.fromKey(stored)
    }

    fun setAction(context: Context, zone: StatusBarZone, gesture: TapGesture, action: StatusBarAction) {
        prefs(context).edit { putString("sb_${zone.key}_${gesture.key}", action.key) }
    }
}
