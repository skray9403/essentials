package com.sameerasw.essentials.ui.lite

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sameerasw.essentials.services.lite.LiteOverlayAccessibilityService
import com.sameerasw.essentials.services.lite.LiteOverlayPrefs
import com.sameerasw.essentials.services.lite.StatusBarAction
import com.sameerasw.essentials.services.lite.StatusBarZone
import com.sameerasw.essentials.services.lite.TapGesture

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiteOverlayLabTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var serviceRunning by remember { mutableStateOf(LiteOverlayAccessibilityService.isServiceRunning(context)) }
    var islandEnabled by remember { mutableStateOf(LiteOverlayPrefs.isIslandEnabled(context)) }
    var islandMedia by remember { mutableStateOf(LiteOverlayPrefs.isIslandMediaEnabled(context)) }
    var islandCharging by remember { mutableStateOf(LiteOverlayPrefs.isIslandChargingEnabled(context)) }
    var islandRinger by remember { mutableStateOf(LiteOverlayPrefs.isIslandRingerEnabled(context)) }
    var statusBarTapsEnabled by remember { mutableStateOf(LiteOverlayPrefs.isStatusBarTapsEnabled(context)) }
    var selectedZone by rememberSaveable { mutableStateOf(StatusBarZone.CENTER) }
    var actionRefreshTick by remember { mutableStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    serviceRunning = LiteOverlayAccessibilityService.isServiceRunning(context)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Zero-event Accessibility service card
        item(key = "overlay_service_status") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color =
                    if (serviceRunning) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = if (serviceRunning) Icons.Rounded.CheckCircle else Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            tint =
                                if (serviceRunning) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            modifier = Modifier.size(26.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (serviceRunning) "Overlay engine active" else "Enable zero-event overlay engine",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color =
                                    if (serviceRunning) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = "0 accessibility events · no window scraping · native View pill",
                                style = MaterialTheme.typography.bodySmall,
                                color =
                                    if (serviceRunning) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (serviceRunning) "Accessibility" else "Enable service")
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Media access")
                        }
                    }
                }
            }
        }

        // 2. Dynamic Island card
        item(key = "dynamic_island_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column {
                                Text(
                                    text = "Dynamic Island",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text(
                                    text = "Detaches completely when idle · 0% idle GPU",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = islandEnabled,
                            onCheckedChange = { checked ->
                                islandEnabled = checked
                                LiteOverlayPrefs.setIslandEnabled(context, checked)
                                LiteOverlayAccessibilityService.syncIfRunning()
                            },
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    OverlayToggleRow(
                        title = "Now playing media",
                        subtitle = "Shows album art + tap pill for Prev / Play / Next",
                        checked = islandMedia,
                        enabled = islandEnabled,
                        onCheckedChange = {
                            islandMedia = it
                            LiteOverlayPrefs.setIslandMediaEnabled(context, it)
                            LiteOverlayAccessibilityService.syncIfRunning()
                        },
                    )
                    OverlayToggleRow(
                        title = "Charging status",
                        subtitle = "Brief pill when charger connects or disconnects",
                        checked = islandCharging,
                        enabled = islandEnabled,
                        onCheckedChange = {
                            islandCharging = it
                            LiteOverlayPrefs.setIslandChargingEnabled(context, it)
                            LiteOverlayAccessibilityService.syncIfRunning()
                        },
                    )
                    OverlayToggleRow(
                        title = "Sound / ringer mode",
                        subtitle = "Shows Silent, Vibrate, or Ring switches",
                        checked = islandRinger,
                        enabled = islandEnabled,
                        onCheckedChange = {
                            islandRinger = it
                            LiteOverlayPrefs.setIslandRingerEnabled(context, it)
                            LiteOverlayAccessibilityService.syncIfRunning()
                        },
                    )

                    FilledTonalButton(
                        onClick = {
                            if (!LiteOverlayAccessibilityService.previewIfRunning()) {
                                Toast.makeText(
                                    context,
                                    "Enable 'Essentials Lite Overlay' in Accessibility first",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Test Dynamic Island pill")
                    }
                }
            }
        }

        // 3. Status Bar Left / Center / Right Tap Zones card
        item(key = "status_bar_taps_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TouchApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column {
                                Text(
                                    text = "Status bar tap zones",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text(
                                    text = "Left · Center · Right (swipe down still opens shade)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = statusBarTapsEnabled,
                            onCheckedChange = { checked ->
                                statusBarTapsEnabled = checked
                                LiteOverlayPrefs.setStatusBarTapsEnabled(context, checked)
                                LiteOverlayAccessibilityService.syncIfRunning()
                            },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        StatusBarZone.entries.forEachIndexed { idx, zone ->
                            val shapes =
                                when (idx) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    StatusBarZone.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                            ToggleButton(
                                checked = selectedZone == zone,
                                onCheckedChange = { selectedZone = zone },
                                shapes = shapes,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(zone.label)
                            }
                        }
                    }

                    // Action pickers for Single / Double / Long press on the selected zone
                    keyedActionRows(
                        zone = selectedZone,
                        refreshKey = actionRefreshTick,
                        onActionSelected = { gesture, action ->
                            LiteOverlayPrefs.setAction(context, selectedZone, gesture, action)
                            actionRefreshTick++
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun keyedActionRows(
    zone: StatusBarZone,
    refreshKey: Int,
    onActionSelected: (TapGesture, StatusBarAction) -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TapGesture.entries.forEach { gesture ->
            val currentAction = remember(zone, gesture, refreshKey) {
                LiteOverlayPrefs.getAction(context, zone, gesture)
            }
            var menuExpanded by remember { mutableStateOf(false) }

            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { menuExpanded = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${zone.label} · ${gesture.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = currentAction.label,
                            style = MaterialTheme.typography.labelLarge,
                            color =
                                if (currentAction == StatusBarAction.NONE) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                        )
                    }
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    StatusBarAction.entries.forEach { action ->
                        DropdownMenuItem(
                            text = { Text(action.label) },
                            onClick = {
                                menuExpanded = false
                                onActionSelected(gesture, action)
                            },
                        )
                    }
                }
            }
        }
    }
}
