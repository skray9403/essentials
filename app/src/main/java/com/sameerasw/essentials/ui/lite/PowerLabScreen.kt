package com.sameerasw.essentials.ui.lite

import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shortcut
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AppManagerMode(val label: String) {
    FREEZER("Freezer"),
    NET_LIMIT("Net limit"),
    APPOPS("AppOps"),
    LOCALE("Locale"),
}

private val TIMEOUT_PRESETS =
    listOf(
        15_000 to "15s",
        30_000 to "30s",
        120_000 to "2m",
        600_000 to "10m",
        1_800_000 to "30m",
    )

private val SAVER_TRIGGERS =
    listOf(
        0 to "Off",
        15 to "15%",
        20 to "20%",
        30 to "30%",
        50 to "50%",
    )

private val LOCALE_PRESETS =
    listOf(
        "" to "System default",
        "en-US" to "English (US)",
        "en-IN" to "English (IN)",
        "hi-IN" to "Hindi",
        "ja-JP" to "Japanese",
        "de-DE" to "German",
        "es-ES" to "Spanish",
        "fr-FR" to "French",
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PowerLabTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayState by remember { mutableStateOf<DisplayPowerState?>(null) }
    var signalState by remember { mutableStateOf<RadioSignalSnapshot?>(null) }
    var apps by remember { mutableStateOf<List<ManagedAppEntry>>(emptyList()) }
    var appMode by rememberSaveable { mutableStateOf(AppManagerMode.FREEZER) }
    var selectedOp by rememberSaveable { mutableStateOf(AuditAppOp.READ_CLIPBOARD) }
    var allowedForOp by remember { mutableStateOf<Set<String>>(emptySet()) }
    var appSearch by rememberSaveable { mutableStateOf("") }

    // 10-second safety countdown when changing DPI
    var pendingDpiRevertPrev by remember { mutableStateOf<Int?>(null) }
    var dpiDialogOpen by remember { mutableStateOf(false) }
    var dpiCountdown by remember { mutableIntStateOf(10) }

    fun reloadAll() {
        scope.launch {
            displayState = withContext(Dispatchers.IO) { PowerLabController.readDisplayPowerState(context) }
            signalState = withContext(Dispatchers.IO) { PowerLabController.readRadioSignal(context) }
            apps = withContext(Dispatchers.IO) { PowerLabController.loadManagedApps(context) }
            allowedForOp = withContext(Dispatchers.IO) { PowerLabController.queryAllowedForAppOp(context, selectedOp) }
        }
    }

    LaunchedEffect(Unit) { reloadAll() }
    LaunchedEffect(selectedOp) {
        allowedForOp = withContext(Dispatchers.IO) { PowerLabController.queryAllowedForAppOp(context, selectedOp) }
    }

    LaunchedEffect(dpiDialogOpen) {
        if (!dpiDialogOpen) return@LaunchedEffect
        dpiCountdown = 10
        while (dpiCountdown > 0 && dpiDialogOpen) {
            delay(1000L)
            dpiCountdown--
        }
        if (dpiDialogOpen) {
            dpiDialogOpen = false
            withContext(Dispatchers.IO) { PowerLabController.setDisplayDensity(context, pendingDpiRevertPrev) }
            displayState = withContext(Dispatchers.IO) { PowerLabController.readDisplayPowerState(context) }
            Toast.makeText(context, "DPI automatically reverted", Toast.LENGTH_SHORT).show()
        }
    }

    if (dpiDialogOpen) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Keep new display DPI?") },
            text = { Text("Reverting automatically in $dpiCountdown seconds if you don't confirm.") },
            confirmButton = {
                FilledTonalButton(onClick = { dpiDialogOpen = false }) { Text("Keep") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        dpiDialogOpen = false
                        scope.launch {
                            withContext(Dispatchers.IO) { PowerLabController.setDisplayDensity(context, pendingDpiRevertPrev) }
                            displayState = withContext(Dispatchers.IO) { PowerLabController.readDisplayPowerState(context) }
                        }
                    },
                ) { Text("Revert now") }
            },
        )
    }

    val filteredApps =
        remember(apps, appSearch, appMode, allowedForOp) {
            val q = appSearch.trim()
            val base =
                if (appMode == AppManagerMode.APPOPS) {
                    apps.sortedByDescending { allowedForOp.contains(it.packageName) }
                } else {
                    apps
                }
            if (q.isEmpty()) base.take(40)
            else base.filter { it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true) }.take(40)
        }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Display DPI, Refresh Rate, Timeout & Battery Saver
        item(key = "display_power_card") {
            val st = displayState
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.DisplaySettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = "Display, timeout & saver",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text(
                                    text =
                                        if (st != null) {
                                            "DPI ${st.overrideDensity ?: st.physicalDensity} (stock ${st.physicalDensity})"
                                        } else {
                                            "Reading display state…"
                                        },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        FilledTonalIconButton(onClick = { reloadAll() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                        }
                    }

                    // DPI presets with 10s safety revert
                    val dpiChoices = listOf(380 to "Large", 420 to "Stock", 450 to "Compact", 480 to "Dense")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        dpiChoices.forEachIndexed { idx, (dpi, label) ->
                            val activeDpi = st?.overrideDensity ?: st?.physicalDensity
                            val shapes =
                                when (idx) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    dpiChoices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                            ToggleButton(
                                checked = activeDpi == dpi,
                                onCheckedChange = {
                                    val prev = st?.overrideDensity
                                    scope.launch {
                                        val ok =
                                            withContext(Dispatchers.IO) {
                                                PowerLabController.setDisplayDensity(
                                                    context,
                                                    if (dpi == st?.physicalDensity) null else dpi,
                                                )
                                            }
                                        if (ok) {
                                            pendingDpiRevertPrev = prev
                                            dpiDialogOpen = true
                                            displayState = withContext(Dispatchers.IO) { PowerLabController.readDisplayPowerState(context) }
                                        } else {
                                            Toast.makeText(context, "Connect Shizuku first", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shapes = shapes,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    // Force 120 Hz toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Force peak 120 Hz", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text("Disable 60 Hz drop-down (Adaptive when off)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = st?.forcePeak120Hz == true,
                            onCheckedChange = { force ->
                                scope.launch {
                                    withContext(Dispatchers.IO) { PowerLabController.setForce120Hz(context, force) }
                                    displayState = withContext(Dispatchers.IO) { PowerLabController.readDisplayPowerState(context) }
                                }
                            },
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    // Screen timeout presets
                    Text("Screen timeout", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TIMEOUT_PRESETS.forEach { (ms, label) ->
                            FilterChip(
                                selected = st?.screenTimeoutMs == ms,
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { PowerLabController.setScreenTimeoutMs(context, ms) }
                                        displayState = withContext(Dispatchers.IO) { PowerLabController.readDisplayPowerState(context) }
                                    }
                                },
                                label = { Text(label) },
                            )
                        }
                    }

                    // Battery saver + auto trigger %
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Battery Saver", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text("Auto-trigger: ${if ((st?.batterySaverTriggerPct ?: 0) == 0) "Off" else "${st?.batterySaverTriggerPct}%"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = st?.batterySaverOn == true,
                            onCheckedChange = { on ->
                                scope.launch {
                                    withContext(Dispatchers.IO) { PowerLabController.setBatterySaver(context, on) }
                                    displayState = withContext(Dispatchers.IO) { PowerLabController.readDisplayPowerState(context) }
                                }
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SAVER_TRIGGERS.forEach { (pct, label) ->
                            FilterChip(
                                selected = st?.batterySaverTriggerPct == pct,
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { PowerLabController.setBatterySaverTriggerPct(context, pct) }
                                        displayState = withContext(Dispatchers.IO) { PowerLabController.readDisplayPowerState(context) }
                                    }
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }

        // 2. Live 5G NR & Wi-Fi Signal Lab
        item(key = "radio_signal_card") {
            val sig = signalState
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.CellTower, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                text = "5G NR & Wi-Fi signal lab",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = if (sig != null) "${sig.operatorName} · ${sig.dataTech} · Band ${sig.nrBand}" else "Loading radio telemetry…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (sig != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Cellular: RSRP ${sig.rsrpDbm} · SINR ${sig.sinrDb}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Wi-Fi: ${sig.wifiSummary}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Captive portal check", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Turn off to stop Wi-Fi 'No internet' popups", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = sig.captivePortalEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { PowerLabController.setCaptivePortalEnabled(context, enabled) }
                                        signalState = withContext(Dispatchers.IO) { PowerLabController.readRadioSignal(context) }
                                    }
                                },
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { PowerLabController.bounceWifi(context) }
                                        Toast.makeText(context, "Bouncing Wi-Fi…", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Bounce Wi-Fi") }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { PowerLabController.bounceMobileData(context) }
                                        Toast.makeText(context, "Bouncing mobile data…", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Bounce 5G data") }
                        }
                    }
                }
            }
        }

        // 3. Hidden Pixel System Shortcuts Hub
        item(key = "hidden_shortcuts_card") {
            val shortcuts =
                listOf(
                    Triple("Phone Info (*#*#4636#*#*)", "com.android.phone/com.android.phone.settings.RadioInfo", true),
                    Triple("Running Services", "com.android.settings/com.android.settings.SubSettings", false),
                    Triple("Notification History", "android.settings.NOTIFICATION_HISTORY", false),
                    Triple("Default Apps", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, false),
                    Triple("Developer Options", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, false),
                    Triple("Usage / Standby", Settings.ACTION_USAGE_ACCESS_SETTINGS, false),
                )
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Shortcut, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Hidden Pixel shortcuts",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        shortcuts.forEach { (label, target, isComp) ->
                            FilledTonalButton(
                                onClick = {
                                    val launched =
                                        if (label == "Running Services") {
                                            PowerLabController.launchHiddenShortcut(
                                                context,
                                                "com.android.settings/com.android.settings.Settings\$DevRunningServicesActivity",
                                                isComponent = true,
                                            )
                                        } else {
                                            PowerLabController.launchHiddenShortcut(context, target, isComponent = isComp)
                                        }
                                    if (!launched) {
                                        Toast.makeText(context, "Shortcut unavailable on this build", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // 4. Unified Per-App Power Manager: Freezer | Net Limit | AppOps | Locale
        item(key = "app_power_manager_header") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            imageVector =
                                when (appMode) {
                                    AppManagerMode.FREEZER -> Icons.Rounded.AcUnit
                                    AppManagerMode.NET_LIMIT -> Icons.Rounded.WifiOff
                                    AppManagerMode.APPOPS -> Icons.Rounded.Security
                                    AppManagerMode.LOCALE -> Icons.Rounded.Language
                                },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(
                                text = "Per-app power & privacy",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text =
                                    when (appMode) {
                                        AppManagerMode.FREEZER -> "Freeze apps (0 RAM, 0 wakelocks) or Unfreeze & open"
                                        AppManagerMode.NET_LIMIT -> "Block background data via netpolicy (VPN-free)"
                                        AppManagerMode.APPOPS -> "Revoke hidden clipboard, wakelock & background ops"
                                        AppManagerMode.LOCALE -> "Force per-app language override"
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        AppManagerMode.entries.forEachIndexed { idx, mode ->
                            val shapes =
                                when (idx) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    AppManagerMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                            ToggleButton(
                                checked = appMode == mode,
                                onCheckedChange = { appMode = mode },
                                shapes = shapes,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (appMode == AppManagerMode.APPOPS) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AuditAppOp.entries.forEach { op ->
                                FilterChip(
                                    selected = selectedOp == op,
                                    onClick = { selectedOp = op },
                                    label = { Text(op.label) },
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = appSearch,
                        onValueChange = { appSearch = it },
                        placeholder = { Text("Filter apps…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        items(filteredApps, key = { "${appMode.name}_${it.packageName}" }) { item ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(item.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    when (appMode) {
                        AppManagerMode.FREEZER -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (item.isFrozen) {
                                    FilledTonalButton(
                                        onClick = {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { PowerLabController.unfreezeAndLaunch(context, item.packageName) }
                                                apps = withContext(Dispatchers.IO) { PowerLabController.loadManagedApps(context) }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(" Open")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { PowerLabController.setAppFrozen(context, item.packageName, true) }
                                                apps = withContext(Dispatchers.IO) { PowerLabController.loadManagedApps(context) }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    ) { Text("Freeze") }
                                }
                            }
                        }

                        AppManagerMode.NET_LIMIT -> {
                            Switch(
                                checked = item.isBgNetBlocked,
                                onCheckedChange = { block ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            PowerLabController.setBgNetworkBlocked(context, item.uid, item.packageName, block)
                                        }
                                        apps = withContext(Dispatchers.IO) { PowerLabController.loadManagedApps(context) }
                                    }
                                },
                            )
                        }

                        AppManagerMode.APPOPS -> {
                            val allowed = allowedForOp.contains(item.packageName)
                            Switch(
                                checked = allowed,
                                onCheckedChange = { newAllowed ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            PowerLabController.setAppOpMode(context, item.packageName, selectedOp, newAllowed)
                                        }
                                        allowedForOp = withContext(Dispatchers.IO) { PowerLabController.queryAllowedForAppOp(context, selectedOp) }
                                    }
                                },
                            )
                        }

                        AppManagerMode.LOCALE -> {
                            var menuOpen by remember { mutableStateOf(false) }
                            Box {
                                FilledTonalButton(
                                    onClick = { menuOpen = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) { Text("Set locale") }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    LOCALE_PRESETS.forEach { (tag, name) ->
                                        DropdownMenuItem(
                                            text = { Text(name) },
                                            onClick = {
                                                menuOpen = false
                                                scope.launch {
                                                    withContext(Dispatchers.IO) { PowerLabController.setAppLocale(context, item.packageName, tag) }
                                                    Toast.makeText(context, "${item.label} → $name", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
