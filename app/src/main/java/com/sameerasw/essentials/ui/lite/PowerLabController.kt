package com.sameerasw.essentials.ui.lite

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import com.sameerasw.essentials.utils.ShellUtils

data class DisplayPowerState(
    val physicalDensity: Int,
    val overrideDensity: Int?,
    val forcePeak120Hz: Boolean,
    val screenTimeoutMs: Int,
    val batterySaverOn: Boolean,
    val batterySaverTriggerPct: Int,
)

data class RadioSignalSnapshot(
    val operatorName: String,
    val dataTech: String,
    val nrBand: String,
    val rsrpDbm: String,
    val sinrDb: String,
    val wifiSummary: String,
    val captivePortalEnabled: Boolean,
)

data class ManagedAppEntry(
    val packageName: String,
    val uid: Int,
    val label: String,
    val isFrozen: Boolean,
    val isBgNetBlocked: Boolean,
)

enum class AuditAppOp(val opName: String, val label: String) {
    READ_CLIPBOARD("READ_CLIPBOARD", "Clipboard"),
    WAKE_LOCK("WAKE_LOCK", "Wake lock"),
    RUN_ANY_IN_BACKGROUND("RUN_ANY_IN_BACKGROUND", "Background"),
    SCHEDULE_EXACT_ALARM("SCHEDULE_EXACT_ALARM", "Exact alarms"),
}

object PowerLabController {
    private val physDensityRegex = Regex("""Physical density:\s*(\d+)""")
    private val overrideDensityRegex = Regex("""Override density:\s*(\d+)""")
    private val opAlphaRegex = Regex("""mOperatorAlphaLong=([^,\}]+)""")
    private val dataTechRegex = Regex("""getRilDataRadioTechnology=\d+\(([^)]+)\)""")
    private val nrBandRegex = Regex("""mBands\s*=\s*\[([^\]]+)\]""")
    private val nrRsrpRegex = Regex("""ssRsrp\s*=\s*(-?\d+)""")
    private val nrSinrRegex = Regex("""ssSinr\s*=\s*(-?\d+)""")
    private val lteRsrpRegex = Regex("""mLte=CellSignalStrengthLte:[^\n]*?rsrp=(-?\d+)""")

    // --- Display DPI, Refresh Rate, Screen Timeout & Battery Saver ---

    fun readDisplayPowerState(context: Context): DisplayPowerState {
        var physical = context.resources.displayMetrics.densityDpi
        var overrideDpi: Int? = null
        if (ShellUtils.hasPermission(context)) {
            val wm = ShellUtils.runCommandWithOutput(context, "wm density", "Power lab", notifyOnError = false).orEmpty()
            physDensityRegex.find(wm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { physical = it }
            overrideDensityRegex.find(wm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { overrideDpi = it }
        }

        val minRate = runCatching { Settings.System.getFloat(context.contentResolver, "min_refresh_rate", 0f) }.getOrDefault(0f)
        val timeoutMs = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000) }.getOrDefault(60_000)
        val lowPower = runCatching { Settings.Global.getInt(context.contentResolver, "low_power", 0) == 1 }.getOrDefault(false)
        val triggerPct = runCatching { Settings.Global.getInt(context.contentResolver, "low_power_trigger_level", 0) }.getOrDefault(0)

        return DisplayPowerState(
            physicalDensity = physical,
            overrideDensity = overrideDpi,
            forcePeak120Hz = minRate >= 119f,
            screenTimeoutMs = timeoutMs,
            batterySaverOn = lowPower,
            batterySaverTriggerPct = triggerPct,
        )
    }

    fun setDisplayDensity(context: Context, dpi: Int?): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        val cmd = if (dpi == null) "wm density reset" else "wm density $dpi"
        ShellUtils.runCommand(context, cmd, "Display DPI")
        return true
    }

    fun setForce120Hz(context: Context, force: Boolean): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        val minVal = if (force) "120.0" else "0.0"
        ShellUtils.runCommand(context, "settings put system min_refresh_rate $minVal && settings put system peak_refresh_rate 120.0", "Refresh rate")
        return true
    }

    fun setScreenTimeoutMs(context: Context, ms: Int): Boolean {
        val ok = runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
        }.getOrDefault(false)
        if (!ok && ShellUtils.hasPermission(context)) {
            ShellUtils.runCommand(context, "settings put system screen_off_timeout $ms", "Screen timeout")
            return true
        }
        return ok
    }

    fun setBatterySaver(context: Context, enabled: Boolean): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        ShellUtils.runCommand(context, "settings put global low_power ${if (enabled) 1 else 0}", "Battery saver")
        return true
    }

    fun setBatterySaverTriggerPct(context: Context, pct: Int): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        ShellUtils.runCommand(context, "settings put global low_power_trigger_level $pct", "Battery saver")
        return true
    }

    // --- 5G NR & Wi-Fi Signal Lab ---

    fun readRadioSignal(context: Context): RadioSignalSnapshot {
        var operator = "Unknown"
        var tech = "No service"
        var band = "—"
        var rsrp = "—"
        var sinr = "—"

        if (ShellUtils.hasPermission(context)) {
            val raw = ShellUtils.runCommandWithOutput(context, "dumpsys telephony.registry", "Signal lab", notifyOnError = false).orEmpty()
            val activeServiceLine = raw.lineSequence().firstOrNull { it.contains("mServiceState=") && it.contains("IN_SERVICE") }
            if (activeServiceLine != null) {
                opAlphaRegex.find(activeServiceLine)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it != "null" && it.isNotBlank() }?.let { operator = it }
                dataTechRegex.find(activeServiceLine)?.groupValues?.getOrNull(1)?.trim()?.let { tech = it }
                nrBandRegex.find(activeServiceLine)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { band = "n$it" }
            }
            val sigLine = raw.lineSequence().firstOrNull { it.contains("mSignalStrength=") && !it.contains("ssRsrp = 2147483647") }
                ?: raw.lineSequence().firstOrNull { it.contains("mSignalStrength=") }
            if (sigLine != null) {
                val nrR = nrRsrpRegex.find(sigLine)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (nrR != null && nrR in -150..-30) {
                    rsrp = "$nrR dBm"
                } else {
                    val lteR = lteRsrpRegex.find(sigLine)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (lteR != null && lteR in -150..-30) rsrp = "$lteR dBm"
                }
                val nrS = nrSinrRegex.find(sigLine)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (nrS != null && nrS in -30..50) sinr = "$nrS dB"
            }
        }

        val wifiSummary =
            runCatching {
                val wm = context.applicationContext.getSystemService(WifiManager::class.java)
                @Suppress("DEPRECATION")
                val info = wm?.connectionInfo
                if (wm?.isWifiEnabled == true && info != null && info.networkId != -1) {
                    val freqGhz =
                        when {
                            info.frequency >= 5900 -> "6 GHz"
                            info.frequency >= 4900 -> "5 GHz"
                            info.frequency >= 2400 -> "2.4 GHz"
                            else -> "${info.frequency} MHz"
                        }
                    "$freqGhz · ${info.linkSpeed} Mbps · ${info.rssi} dBm"
                } else if (wm?.isWifiEnabled == true) {
                    "Wi-Fi on (not connected)"
                } else {
                    "Wi-Fi off"
                }
            }.getOrDefault("Unavailable")

        val captivePortal = runCatching { Settings.Global.getInt(context.contentResolver, "captive_portal_mode", 1) != 0 }.getOrDefault(true)

        return RadioSignalSnapshot(
            operatorName = operator,
            dataTech = tech,
            nrBand = band,
            rsrpDbm = rsrp,
            sinrDb = sinr,
            wifiSummary = wifiSummary,
            captivePortalEnabled = captivePortal,
        )
    }

    fun setCaptivePortalEnabled(context: Context, enabled: Boolean): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        ShellUtils.runCommand(context, "settings put global captive_portal_mode ${if (enabled) 1 else 0}", "Signal lab")
        return true
    }

    fun bounceWifi(context: Context): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        ShellUtils.runCommand(context, "svc wifi disable && sleep 1 && svc wifi enable", "Signal lab")
        return true
    }

    fun bounceMobileData(context: Context): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        ShellUtils.runCommand(context, "svc data disable && sleep 1 && svc data enable", "Signal lab")
        return true
    }

    fun isStrictMeteredEnabled(context: Context): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        val out = ShellUtils.runCommandWithOutput(
            context,
            "cmd netpolicy get restrict-background",
            "Metered 4G",
            notifyOnError = false,
        ).orEmpty()
        return out.contains("enabled", ignoreCase = true)
    }

    fun setStrictMeteredEnabled(context: Context, enabled: Boolean): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        ShellUtils.runCommand(
            context,
            "cmd netpolicy set restrict-background ${if (enabled) "true" else "false"}",
            "Metered 4G",
        )
        return true
    }

    // --- App Freezer + VPN-Free Network Limiter + AppOps Auditor + Per-App Locale ---

    fun loadManagedApps(context: Context): List<ManagedAppEntry> {
        val pm = context.packageManager
        val installed =
            pm.getInstalledApplications(0)
                .filter { app ->
                    val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    !isSystem && app.packageName != context.packageName
                }

        val disabledPkgs = mutableSetOf<String>()
        val netBlockedUids = mutableSetOf<Int>()

        if (ShellUtils.hasPermission(context)) {
            ShellUtils.runCommandWithOutput(context, "pm list packages -d -3", "App freezer", notifyOnError = false)
                ?.lineSequence()
                ?.forEach { line ->
                    if (line.startsWith("package:")) disabledPkgs.add(line.removePrefix("package:").trim())
                }

            val rawNet = ShellUtils.runCommandWithOutput(context, "cmd netpolicy list restrict-background-blacklist", "Net limiter", notifyOnError = false).orEmpty()
            Regex("""\b(\d{4,6})\b""").findAll(rawNet).forEach { m ->
                m.groupValues[1].toIntOrNull()?.let { netBlockedUids.add(it) }
            }
        }

        return installed
            .map { app ->
                val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrDefault(app.packageName)
                ManagedAppEntry(
                    packageName = app.packageName,
                    uid = app.uid,
                    label = label,
                    isFrozen = !app.enabled || disabledPkgs.contains(app.packageName),
                    isBgNetBlocked = netBlockedUids.contains(app.uid),
                )
            }.sortedWith(compareByDescending<ManagedAppEntry> { it.isFrozen || it.isBgNetBlocked }.thenBy { it.label.lowercase() })
    }

    fun setAppFrozen(context: Context, packageName: String, freeze: Boolean): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        val cmd = if (freeze) "pm disable-user --user 0 $packageName" else "pm enable $packageName"
        ShellUtils.runCommand(context, cmd, "App freezer")
        return true
    }

    fun unfreezeAndLaunch(context: Context, packageName: String): Boolean {
        if (ShellUtils.hasPermission(context)) {
            ShellUtils.runCommandWithOutput(context, "pm enable $packageName", "App freezer", notifyOnError = false)
        }
        val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    fun setBgNetworkBlocked(context: Context, uid: Int, packageName: String, block: Boolean): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        val netCmd =
            if (block) {
                "cmd netpolicy add restrict-background-blacklist $uid"
            } else {
                "cmd netpolicy remove restrict-background-blacklist $uid"
            }
        val opCmd = "cmd appops set $packageName RUN_IN_BACKGROUND ${if (block) "ignore" else "allow"}"
        ShellUtils.runCommand(context, "$netCmd && $opCmd", "Net limiter")
        return true
    }

    fun queryAllowedForAppOp(context: Context, op: AuditAppOp): Set<String> {
        if (!ShellUtils.hasPermission(context)) return emptySet()
        val raw = ShellUtils.runCommandWithOutput(context, "cmd appops query-op --user 0 ${op.opName} allow", "AppOps auditor", notifyOnError = false).orEmpty()
        return raw.lineSequence().map { it.trim() }.filter { it.isNotBlank() && it.contains(".") }.toSet()
    }

    fun setAppOpMode(context: Context, packageName: String, op: AuditAppOp, allow: Boolean): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        val mode = if (allow) "allow" else "ignore"
        ShellUtils.runCommand(context, "cmd appops set $packageName ${op.opName} $mode", "AppOps auditor")
        return true
    }

    fun setAppLocale(context: Context, packageName: String, localeTag: String): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        val cmd =
            if (localeTag.isBlank()) {
                "cmd locale set-app-locales $packageName --locales empty"
            } else {
                "cmd locale set-app-locales $packageName --locales $localeTag"
            }
        ShellUtils.runCommand(context, cmd, "App locale")
        return true
    }

    fun launchHiddenShortcut(context: Context, actionOrComponent: String, isComponent: Boolean = false): Boolean {
        return runCatching {
            val intent =
                if (isComponent) {
                    val parts = actionOrComponent.split("/")
                    Intent().setClassName(parts[0], parts[1]).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                } else {
                    Intent(actionOrComponent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(intent)
            true
        }.getOrElse {
            if (isComponent && ShellUtils.hasPermission(context)) {
                ShellUtils.runCommand(context, "am start -n $actionOrComponent", "System shortcut")
                true
            } else {
                false
            }
        }
    }
}
