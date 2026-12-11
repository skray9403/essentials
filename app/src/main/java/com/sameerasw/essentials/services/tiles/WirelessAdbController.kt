package com.sameerasw.essentials.services.tiles

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import android.service.quicksettings.TileService
import com.sameerasw.essentials.utils.PermissionUtils
import com.sameerasw.essentials.utils.ShellUtils
import java.net.Inet4Address

object WirelessAdbController {
    data class State(
        val enabled: Boolean,
        val ipAddress: String?,
        val port: String?,
    ) {
        val endpoint: String?
            get() = if (!ipAddress.isNullOrBlank() && !port.isNullOrBlank()) "$ipAddress:$port" else ipAddress
    }

    fun isEnabled(context: Context): Boolean =
        try {
            Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1
        } catch (_: Exception) {
            false
        }

    fun getWifiIpv4(context: Context): String? {
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
            val active = cm.activeNetwork ?: return null
            val caps = cm.getNetworkCapabilities(active)
            if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
            val props = cm.getLinkProperties(active) ?: return null
            props.linkAddresses
                .map { it.address }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.hostAddress
        } catch (_: Exception) {
            null
        }
    }

    fun getWirelessPort(context: Context): String? {
        if (!ShellUtils.hasPermission(context)) return null
        val prop =
            ShellUtils.runCommandWithOutput(
                context,
                "getprop service.adb.tls.port",
                "Wireless ADB",
                notifyOnError = false,
            )?.trim()
        if (!prop.isNullOrBlank() && prop.all { it.isDigit() } && prop != "0") {
            return prop
        }
        val fallback =
            ShellUtils.runCommandWithOutput(
                context,
                "getprop service.adb.tcp.port",
                "Wireless ADB",
                notifyOnError = false,
            )?.trim()
        return fallback?.takeIf { it.isNotBlank() && it.all { c -> c.isDigit() } && it != "0" && it != "-1" }
    }

    fun read(context: Context): State {
        val enabled = isEnabled(context)
        val ip = if (enabled) getWifiIpv4(context) else null
        val port = if (enabled) getWirelessPort(context) else null
        return State(enabled = enabled, ipAddress = ip, port = port)
    }

    fun toggle(context: Context): State {
        val target = !isEnabled(context)
        val value = if (target) 1 else 0
        var written = false
        if (PermissionUtils.canWriteSecureSettings(context)) {
            written =
                try {
                    Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", value)
                } catch (_: Exception) {
                    false
                }
        }
        if (!written && ShellUtils.hasPermission(context)) {
            ShellUtils.runCommand(context, "settings put global adb_wifi_enabled $value", "Wireless ADB")
        }
        requestTileRefresh(context)
        return State(
            enabled = target,
            ipAddress = if (target) getWifiIpv4(context) else null,
            port = if (target) getWirelessPort(context) else null,
        )
    }

    fun copyEndpointToClipboard(context: Context): String? {
        val state = read(context)
        val endpoint = state.endpoint ?: return null
        val cmd = "adb connect $endpoint"
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("Wireless ADB", cmd))
        return cmd
    }

    fun requestTileRefresh(context: Context) {
        try {
            TileService.requestListeningState(
                context,
                ComponentName(context, WirelessAdbTileService::class.java),
            )
        } catch (_: Exception) {
        }
    }
}
