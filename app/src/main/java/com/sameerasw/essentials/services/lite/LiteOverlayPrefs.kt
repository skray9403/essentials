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

enum class IslandStyle(val key: String, val label: String) {
    OLED_BLACK("oled", "OLED"),
    OLED_MONET_BORDER("monet_ring", "Monet ring"),
    MATERIAL_TONAL("tonal", "Tonal"),
    ;

    companion object {
        fun fromKey(key: String?): IslandStyle = entries.firstOrNull { it.key == key } ?: OLED_BLACK
    }
}

enum class IslandTapBehavior(val key: String, val label: String) {
    EXPAND_CONTROLS("expand", "Expand media controls"),
    OPEN_APP("open_app", "Open active media app"),
    PLAY_PAUSE("play_pause", "Play / Pause media"),
    DISMISS("dismiss", "Dismiss pill"),
    ;

    companion object {
        fun fromKey(key: String?): IslandTapBehavior = entries.firstOrNull { it.key == key } ?: EXPAND_CONTROLS
    }
}

enum class CameraRingColorMode(val key: String, val label: String) {
    MONET_ACCENT("monet", "Monet"),
    BATTERY_TIERED("battery", "Battery"),
    PURE_WHITE("white", "White"),
    ;

    companion object {
        fun fromKey(key: String?): CameraRingColorMode = entries.firstOrNull { it.key == key } ?: MONET_ACCENT
    }
}

enum class StatusBarAction(val key: String, val label: String) {
    NONE("none", "None"),
    LOCK_SCREEN("lock_screen", "Lock screen"),
    SCREENSHOT("screenshot", "Take screenshot"),
    FLASHLIGHT("flashlight", "Toggle flashlight"),
    MEDIA_PLAY_PAUSE("media_play_pause", "Play / Pause media"),
    MEDIA_NEXT("media_next", "Next track"),
    MEDIA_PREV("media_prev", "Previous track"),
    VOLUME_UP("volume_up", "Volume up"),
    VOLUME_DOWN("volume_down", "Volume down"),
    CYCLE_SOUND_MODE("cycle_sound_mode", "Cycle Ring / Vibrate / Silent"),
    TOGGLE_MOBILE_DATA("toggle_mobile_data", "Toggle Mobile Data"),
    TOGGLE_4G_5G("toggle_4g_5g", "Switch 4G / 5G"),
    TOGGLE_WIRELESS_ADB("toggle_wireless_adb", "Toggle Wireless ADB"),
    TOGGLE_AUTO_ROTATE("toggle_auto_rotate", "Toggle Auto-rotate"),
    TOGGLE_DARK_THEME("toggle_dark_theme", "Toggle Dark theme"),
    NOTIFICATIONS("notifications", "Expand notifications"),
    QUICK_SETTINGS("quick_settings", "Expand Quick Settings"),
    TOGGLE_DOZE("toggle_doze", "Force Deep Doze"),
    RECENTS("recents", "Recent apps"),
    HOME("home", "Go Home"),
    BACK("back", "Back"),
    POWER_DIALOG("power_dialog", "Power menu"),
    LAUNCH_APP("launch_app", "Launch app…"),
    ;

    companion object {
        fun fromKey(key: String?): StatusBarAction = entries.firstOrNull { it.key == key } ?: NONE
    }
}

object LiteOverlayPrefs {
    private const val PREFS_NAME = "lite_overlay_prefs"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Dynamic Island toggles
    fun isIslandEnabled(context: Context): Boolean = prefs(context).getBoolean("island_enabled", false)
    fun setIslandEnabled(context: Context, v: Boolean) = prefs(context).edit { putBoolean("island_enabled", v) }

    fun isIslandMediaEnabled(context: Context): Boolean = prefs(context).getBoolean("island_media", true)
    fun setIslandMediaEnabled(context: Context, v: Boolean) = prefs(context).edit { putBoolean("island_media", v) }

    fun isIslandChargingEnabled(context: Context): Boolean = prefs(context).getBoolean("island_charging", true)
    fun setIslandChargingEnabled(context: Context, v: Boolean) = prefs(context).edit { putBoolean("island_charging", v) }

    fun isIslandRingerEnabled(context: Context): Boolean = prefs(context).getBoolean("island_ringer", true)
    fun setIslandRingerEnabled(context: Context, v: Boolean) = prefs(context).edit { putBoolean("island_ringer", v) }

    fun isIslandBluetoothEnabled(context: Context): Boolean = prefs(context).getBoolean("island_bluetooth", true)
    fun setIslandBluetoothEnabled(context: Context, v: Boolean) = prefs(context).edit { putBoolean("island_bluetooth", v) }

    fun isIslandHeadsetEnabled(context: Context): Boolean = prefs(context).getBoolean("island_headset", true)
    fun setIslandHeadsetEnabled(context: Context, v: Boolean) = prefs(context).edit { putBoolean("island_headset", v) }

    // Dynamic Island looks & position
    fun getIslandStyle(context: Context): IslandStyle =
        IslandStyle.fromKey(prefs(context).getString("island_style", IslandStyle.OLED_BLACK.key))
    fun setIslandStyle(context: Context, v: IslandStyle) = prefs(context).edit { putString("island_style", v.key) }

    fun getIslandTapBehavior(context: Context): IslandTapBehavior =
        IslandTapBehavior.fromKey(prefs(context).getString("island_tap_behavior", IslandTapBehavior.EXPAND_CONTROLS.key))
    fun setIslandTapBehavior(context: Context, v: IslandTapBehavior) =
        prefs(context).edit { putString("island_tap_behavior", v.key) }

    fun getIslandYOffsetDp(context: Context): Int = prefs(context).getInt("island_y_dp", 6)
    fun setIslandYOffsetDp(context: Context, v: Int) = prefs(context).edit { putInt("island_y_dp", v.coerceIn(0, 36)) }

    fun getIslandXOffsetDp(context: Context): Int = prefs(context).getInt("island_x_dp", 0)
    fun setIslandXOffsetDp(context: Context, v: Int) = prefs(context).edit { putInt("island_x_dp", v.coerceIn(-32, 32)) }

    fun getIslandWidthDp(context: Context): Int = prefs(context).getInt("island_width_dp", 272)
    fun setIslandWidthDp(context: Context, v: Int) = prefs(context).edit { putInt("island_width_dp", v.coerceIn(180, 340)) }

    fun getIslandCornerDp(context: Context): Int = prefs(context).getInt("island_corner_dp", 24)
    fun setIslandCornerDp(context: Context, v: Int) = prefs(context).edit { putInt("island_corner_dp", v.coerceIn(12, 34)) }

    /** 0L means keep visible while media is playing. */
    fun getIslandAutoHideMs(context: Context): Long = prefs(context).getLong("island_autohide_ms", 3500L)
    fun setIslandAutoHideMs(context: Context, v: Long) = prefs(context).edit { putLong("island_autohide_ms", v) }

    // Camera Ring Progress Bar
    fun isCameraRingEnabled(context: Context): Boolean = prefs(context).getBoolean("cam_ring_enabled", false)
    fun setCameraRingEnabled(context: Context, v: Boolean) = prefs(context).edit { putBoolean("cam_ring_enabled", v) }

    fun isCameraRingOnCharge(context: Context): Boolean = prefs(context).getBoolean("cam_ring_charge", true)
    fun setCameraRingOnCharge(context: Context, v: Boolean) = prefs(context).edit { putBoolean("cam_ring_charge", v) }

    fun isCameraRingOnVolume(context: Context): Boolean = prefs(context).getBoolean("cam_ring_volume", false)
    fun setCameraRingOnVolume(context: Context, v: Boolean) = prefs(context).edit { putBoolean("cam_ring_volume", v) }

    fun getCameraRingDiameterDp(context: Context): Int = prefs(context).getInt("cam_ring_diam_dp", 30)
    fun setCameraRingDiameterDp(context: Context, v: Int) = prefs(context).edit { putInt("cam_ring_diam_dp", v.coerceIn(20, 48)) }

    fun getCameraRingStrokeDp(context: Context): Int = prefs(context).getInt("cam_ring_stroke_dp", 3)
    fun setCameraRingStrokeDp(context: Context, v: Int) = prefs(context).edit { putInt("cam_ring_stroke_dp", v.coerceIn(2, 6)) }

    fun getCameraRingYOffsetDp(context: Context): Int = prefs(context).getInt("cam_ring_y_dp", 6)
    fun setCameraRingYOffsetDp(context: Context, v: Int) = prefs(context).edit { putInt("cam_ring_y_dp", v.coerceIn(0, 24)) }

    fun getCameraRingXOffsetDp(context: Context): Int = prefs(context).getInt("cam_ring_x_dp", 0)
    fun setCameraRingXOffsetDp(context: Context, v: Int) = prefs(context).edit { putInt("cam_ring_x_dp", v.coerceIn(-16, 16)) }

    fun getCameraRingColorMode(context: Context): CameraRingColorMode =
        CameraRingColorMode.fromKey(prefs(context).getString("cam_ring_color", CameraRingColorMode.MONET_ACCENT.key))
    fun setCameraRingColorMode(context: Context, v: CameraRingColorMode) =
        prefs(context).edit { putString("cam_ring_color", v.key) }

    // Status bar tap zones
    fun isStatusBarTapsEnabled(context: Context): Boolean = prefs(context).getBoolean("status_bar_taps_enabled", false)
    fun setStatusBarTapsEnabled(context: Context, v: Boolean) =
        prefs(context).edit { putBoolean("status_bar_taps_enabled", v) }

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

    fun getLaunchAppPackage(context: Context, zone: StatusBarZone, gesture: TapGesture): String? =
        prefs(context).getString("sb_app_${zone.key}_${gesture.key}", null)

    fun setLaunchAppPackage(context: Context, zone: StatusBarZone, gesture: TapGesture, pkg: String?) {
        prefs(context).edit {
            if (pkg.isNullOrBlank()) remove("sb_app_${zone.key}_${gesture.key}")
            else putString("sb_app_${zone.key}_${gesture.key}", pkg)
        }
    }
}
