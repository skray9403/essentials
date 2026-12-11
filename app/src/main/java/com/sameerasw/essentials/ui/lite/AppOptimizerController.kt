package com.sameerasw.essentials.ui.lite

import android.content.Context
import android.content.pm.ApplicationInfo
import com.sameerasw.essentials.utils.ShellUtils

enum class CompileMode(
    val cliFlag: String,
    val shortLabel: String,
) {
    SPEED_PROFILE("speed-profile", "Profile"),
    SPEED("speed", "Speed"),
}

data class AppOptItem(
    val packageName: String,
    val label: String,
    val currentStatus: String,
    val reason: String,
    val isOptimized: Boolean,
    val selectedMode: CompileMode,
)

object AppOptimizerController {
    private val pkgHeaderRegex = Regex("""^\s*\[([A-Za-z0-9_.-]+)\]\s*$""")
    private val statusRegex = Regex("""\[status=([^\]]+)\]""")
    private val reasonRegex = Regex("""\[reason=([^\]]+)\]""")

    fun loadApps(context: Context): List<AppOptItem> {
        val pm = context.packageManager
        val installed =
            pm.getInstalledApplications(0)
                .filter { app ->
                    val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val isUpdatedSystem = (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                    !isSystem || isUpdatedSystem || app.packageName == context.packageName
                }

        val dexoptMap = parseDexoptStatus(context)

        return installed
            .map { app ->
                val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrDefault(app.packageName)
                val (status, reason) = dexoptMap[app.packageName] ?: ("unknown" to "")
                val optimized = status == "speed" || status == "speed-profile"
                val defaultMode = if (status == "speed") CompileMode.SPEED else CompileMode.SPEED_PROFILE
                AppOptItem(
                    packageName = app.packageName,
                    label = label,
                    currentStatus = status,
                    reason = reason,
                    isOptimized = optimized,
                    selectedMode = defaultMode,
                )
            }.sortedWith(compareBy<AppOptItem> { it.isOptimized }.thenBy { it.label.lowercase() })
    }

    private fun parseDexoptStatus(context: Context): Map<String, Pair<String, String>> {
        if (!ShellUtils.hasPermission(context)) return emptyMap()
        val raw =
            ShellUtils.runCommandWithOutput(
                context,
                "dumpsys package dexopt",
                "App optimizer",
                notifyOnError = false,
            ) ?: return emptyMap()

        val result = HashMap<String, Pair<String, String>>(256)
        var currentPkg: String? = null
        for (line in raw.lineSequence()) {
            val headerMatch = pkgHeaderRegex.matchEntire(line)
            if (headerMatch != null) {
                currentPkg = headerMatch.groupValues[1]
                continue
            }
            val pkg = currentPkg ?: continue
            if (line.contains("[status=")) {
                val status = statusRegex.find(line)?.groupValues?.getOrNull(1)?.trim() ?: continue
                val reason = reasonRegex.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (!result.containsKey(pkg)) {
                    result[pkg] = status to reason
                }
            }
        }
        return result
    }

    fun compilePackage(
        context: Context,
        packageName: String,
        mode: CompileMode,
    ): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        val out =
            ShellUtils.runCommandWithOutput(
                context,
                "cmd package compile -m ${mode.cliFlag} -f $packageName",
                "App optimizer",
                notifyOnError = false,
            )
        return out?.contains("Success", ignoreCase = true) == true
    }

    fun trimCaches(context: Context): Boolean {
        if (!ShellUtils.hasPermission(context)) return false
        ShellUtils.runCommand(context, "pm trim-caches 999G", "App optimizer")
        return true
    }
}
