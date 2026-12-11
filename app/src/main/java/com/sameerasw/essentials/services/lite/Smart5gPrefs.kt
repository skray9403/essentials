package com.sameerasw.essentials.services.lite

import android.content.Context
import androidx.core.content.edit

data class Smart5gConfig(
    val enabled: Boolean = false,
    val boostThresholdKbps: Int = 2048,
    val boostHoldSec: Int = 15,
    val idleDropSec: Int = 90,
    val idleThresholdKbps: Int = 300,
    val dropOnScreenOff: Boolean = true,
    val dropOnWifi: Boolean = true,
    val skipDuringCall: Boolean = true,
    val autoMeteredOn4g: Boolean = false,
)

object Smart5gPrefs {
    private const val PREFS = "essentials_smart5g_prefs"

    fun load(context: Context): Smart5gConfig {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Smart5gConfig(
            enabled = p.getBoolean("enabled", false),
            boostThresholdKbps = p.getInt("boost_threshold_kbps", 2048),
            boostHoldSec = p.getInt("boost_hold_sec", 15),
            idleDropSec = p.getInt("idle_drop_sec", 90),
            idleThresholdKbps = p.getInt("idle_threshold_kbps", 300),
            dropOnScreenOff = p.getBoolean("drop_on_screen_off", true),
            dropOnWifi = p.getBoolean("drop_on_wifi", true),
            skipDuringCall = p.getBoolean("skip_during_call", true),
            autoMeteredOn4g = p.getBoolean("auto_metered_on_4g", false),
        )
    }

    fun save(context: Context, config: Smart5gConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("enabled", config.enabled)
            putInt("boost_threshold_kbps", config.boostThresholdKbps)
            putInt("boost_hold_sec", config.boostHoldSec)
            putInt("idle_drop_sec", config.idleDropSec)
            putInt("idle_threshold_kbps", config.idleThresholdKbps)
            putBoolean("drop_on_screen_off", config.dropOnScreenOff)
            putBoolean("drop_on_wifi", config.dropOnWifi)
            putBoolean("skip_during_call", config.skipDuringCall)
            putBoolean("auto_metered_on_4g", config.autoMeteredOn4g)
        }
    }
}
