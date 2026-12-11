package com.sameerasw.essentials.services.tiles

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.quicksettings.TileService
import android.telephony.SubscriptionManager
import androidx.core.content.edit
import com.sameerasw.essentials.utils.ShellUtils

object MobileDataNetworkController {
    private const val PREFS = "essentials_prefs"
    private const val KEY_LAST_5G = "mobile_data_network_last_5g"

    private const val NR_BIT: Long = 1L shl 19 // 524288
    private const val DEFAULT_4G_MASK: Long = 326655L
    private const val DEFAULT_5G_MASK: Long = DEFAULT_4G_MASK or NR_BIT // 850943

    private val TOKEN_TO_BIT = mapOf(
        "GPRS" to (1L shl 0),
        "EDGE" to (1L shl 1),
        "UMTS" to (1L shl 2),
        "CDMA" to (1L shl 3),
        "CDMA - EvDo rev. 0" to (1L shl 4),
        "CDMA - EvDo rev. A" to (1L shl 5),
        "CDMA - 1xRTT" to (1L shl 6),
        "HSDPA" to (1L shl 7),
        "HSUPA" to (1L shl 8),
        "HSPA" to (1L shl 9),
        "iDEN" to (1L shl 10),
        "CDMA - EvDo rev. B" to (1L shl 11),
        "LTE" to (1L shl 12),
        "CDMA - eHRPD" to (1L shl 13),
        "HSPA+" to (1L shl 14),
        "GSM" to (1L shl 15),
        "TD_SCDMA" to (1L shl 16),
        "IWLAN" to (1L shl 17),
        "LTE_CA" to (1L shl 18),
        "NR" to NR_BIT,
    )

    data class State(
        val dataEnabled: Boolean,
        val is5gEnabled: Boolean,
        val mask: Long,
    )

    fun isDataEnabled(context: Context): Boolean {
        val cr = context.contentResolver
        val defaultSubId =
            try {
                SubscriptionManager.getDefaultDataSubscriptionId()
            } catch (_: Exception) {
                SubscriptionManager.INVALID_SUBSCRIPTION_ID
            }
        if (defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            val subVal =
                try {
                    Settings.Global.getInt(cr, "mobile_data$defaultSubId")
                } catch (_: Settings.SettingNotFoundException) {
                    -1
                } catch (_: Exception) {
                    -1
                }
            if (subVal == 0 || subVal == 1) return subVal == 1
        }
        return try {
            Settings.Global.getInt(cr, "mobile_data", 1) == 1
        } catch (_: Exception) {
            true
        }
    }

    fun read(context: Context): State {
        val dataOn = isDataEnabled(context)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val output =
            ShellUtils.runCommandWithOutput(
                context,
                "cmd phone get-allowed-network-types-for-users",
                "Mobile data",
                notifyOnError = false,
            )

        if (!output.isNullOrBlank() && output.contains("LTE")) {
            val tokens = output.lineSequence().firstOrNull().orEmpty().split("|").map { it.trim() }
            var mask = 0L
            for (token in tokens) {
                TOKEN_TO_BIT[token]?.let { mask = mask or it }
            }
            if (mask == 0L) mask = DEFAULT_5G_MASK
            val has5g = (mask and NR_BIT) != 0L
            prefs.edit { putBoolean(KEY_LAST_5G, has5g) }
            return State(dataEnabled = dataOn, is5gEnabled = has5g, mask = mask)
        }

        val cached5g = prefs.getBoolean(KEY_LAST_5G, true)
        return State(
            dataEnabled = dataOn,
            is5gEnabled = cached5g,
            mask = if (cached5g) DEFAULT_5G_MASK else DEFAULT_4G_MASK,
        )
    }

    fun toggleMobileData(context: Context): State {
        val current = read(context)
        val targetDataOn = !current.dataEnabled
        ShellUtils.runCommand(
            context,
            if (targetDataOn) "svc data enable" else "svc data disable",
            "Mobile data",
        )
        return current.copy(dataEnabled = targetDataOn)
    }

    fun set5gEnabled(
        context: Context,
        enable5g: Boolean,
        notifyOnError: Boolean = false,
    ): State {
        val current = read(context)
        val baseMask = if (current.mask != 0L) current.mask else DEFAULT_4G_MASK
        val newMask = if (enable5g) (baseMask or NR_BIT) else (baseMask and NR_BIT.inv())
        if (current.is5gEnabled != enable5g || current.mask != newMask) {
            ShellUtils.runCommandWithOutput(
                context,
                "cmd phone set-allowed-network-types-for-users $newMask",
                "Mobile data",
                notifyOnError = notifyOnError,
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_LAST_5G, enable5g)
        }
        requestTileRefresh(context)
        return current.copy(is5gEnabled = enable5g, mask = newMask)
    }

    fun toggle4g5g(context: Context): State {
        val current = read(context)
        return set5gEnabled(context, !current.is5gEnabled, notifyOnError = true)
    }

    fun requestTileRefresh(context: Context) {
        try {
            TileService.requestListeningState(
                context,
                ComponentName(context, MobileDataNetworkTileService::class.java),
            )
        } catch (_: Exception) {
        }
    }
}
