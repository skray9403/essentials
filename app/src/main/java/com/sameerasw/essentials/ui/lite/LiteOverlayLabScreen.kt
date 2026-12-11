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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sameerasw.essentials.services.lite.CameraRingColorMode
import com.sameerasw.essentials.services.lite.IslandStyle
import com.sameerasw.essentials.services.lite.IslandTapBehavior
import com.sameerasw.essentials.services.lite.LiteOverlayAccessibilityService
import com.sameerasw.essentials.services.lite.LiteOverlayPrefs
import com.sameerasw.essentials.services.lite.StatusBarAction
import com.sameerasw.essentials.services.lite.StatusBarZone
import com.sameerasw.essentials.services.lite.TapGesture
import kotlin.math.roundToInt

private val AUTO_HIDE_OPTIONS =
    listOf(
        2000L to "2s",
        3500L to "3.5s",
        5000L to "5s",
        0L to "Stay",
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiteOverlayLabTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var serviceRunning by remember { mutableStateOf(LiteOverlayAccessibilityService.isServiceRunning(context)) }

    // Dynamic Island state
    var islandEnabled by remember { mutableStateOf(LiteOverlayPrefs.isIslandEnabled(context)) }
    var islandMedia by remember { mutableStateOf(LiteOverlayPrefs.isIslandMediaEnabled(context)) }
    var islandCharging by remember { mutableStateOf(LiteOverlayPrefs.isIslandChargingEnabled(context)) }
    var islandRinger by remember { mutableStateOf(LiteOverlayPrefs.isIslandRingerEnabled(context)) }
    var islandBluetooth by remember { mutableStateOf(LiteOverlayPrefs.isIslandBluetoothEnabled(context)) }
    var islandHeadset by remember { mutableStateOf(LiteOverlayPrefs.isIslandHeadsetEnabled(context)) }
    var islandStyle by remember { mutableStateOf(LiteOverlayPrefs.getIslandStyle(context)) }
    var islandTapBehavior by remember { mutableStateOf(LiteOverlayPrefs.getIslandTapBehavior(context)) }
    var islandY by remember { mutableIntStateOf(LiteOverlayPrefs.getIslandYOffsetDp(context)) }
    var islandX by remember { mutableIntStateOf(LiteOverlayPrefs.getIslandXOffsetDp(context)) }
    var islandWidth by remember { mutableIntStateOf(LiteOverlayPrefs.getIslandWidthDp(context)) }
    var islandCorner by remember { mutableIntStateOf(LiteOverlayPrefs.getIslandCornerDp(context)) }
    var islandAutoHide by remember { mutableLongStateOf(LiteOverlayPrefs.getIslandAutoHideMs(context)) }

    // Camera Ring state
    var ringEnabled by remember { mutableStateOf(LiteOverlayPrefs.isCameraRingEnabled(context)) }
    var ringOnCharge by remember { mutableStateOf(LiteOverlayPrefs.isCameraRingOnCharge(context)) }
    var ringOnVolume by remember { mutableStateOf(LiteOverlayPrefs.isCameraRingOnVolume(context)) }
    var ringColorMode by remember { mutableStateOf(LiteOverlayPrefs.getCameraRingColorMode(context)) }
    var ringDiam by remember { mutableIntStateOf(LiteOverlayPrefs.getCameraRingDiameterDp(context)) }
    var ringStroke by remember { mutableIntStateOf(LiteOverlayPrefs.getCameraRingStrokeDp(context)) }
    var ringY by remember { mutableIntStateOf(LiteOverlayPrefs.getCameraRingYOffsetDp(context)) }
    var ringX by remember { mutableIntStateOf(LiteOverlayPrefs.getCameraRingXOffsetDp(context)) }

    // Status bar taps state
    var statusBarTapsEnabled by remember { mutableStateOf(LiteOverlayPrefs.isStatusBarTapsEnabled(context)) }
    var selectedZone by rememberSaveable { mutableStateOf(StatusBarZone.CENTER) }
    var actionRefreshTick by remember { mutableIntStateOf(0) }
    var appPickerTarget by remember { mutableStateOf<Pair<StatusBarZone, TapGesture>?>(null) }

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

    if (appPickerTarget != null) {
        val (zone, gesture) = appPickerTarget!!
        LaunchAppPickerDialog(
            onDismiss = { appPickerTarget = null },
            onSelect = { pkg ->
                LiteOverlayPrefs.setLaunchAppPackage(context, zone, gesture, pkg)
                actionRefreshTick++
                appPickerTarget = null
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Zero-event Accessibility service status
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
                                text = "0 accessibility events · native Views · detaches when idle",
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

        // 2. Dynamic Island — Looks, Position, Duration & Triggers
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
                            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = "Dynamic Island",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text(
                                    text = "Looks, position & when it opens",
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

                    // Pill Style selector
                    Text(
                        text = "Look & style",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        IslandStyle.entries.forEachIndexed { idx, style ->
                            val shapes =
                                when (idx) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    IslandStyle.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                            ToggleButton(
                                checked = islandStyle == style,
                                onCheckedChange = {
                                    islandStyle = style
                                    LiteOverlayPrefs.setIslandStyle(context, style)
                                },
                                shapes = shapes,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(style.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    CompactIntSlider(
                        label = "Vertical offset (Y)",
                        value = islandY,
                        valueText = "${islandY} dp",
                        range = 0f..36f,
                        onChange = {
                            islandY = it
                            LiteOverlayPrefs.setIslandYOffsetDp(context, it)
                        },
                    )
                    CompactIntSlider(
                        label = "Horizontal nudge (X)",
                        value = islandX,
                        valueText = "${islandX} dp",
                        range = -32f..32f,
                        onChange = {
                            islandX = it
                            LiteOverlayPrefs.setIslandXOffsetDp(context, it)
                        },
                    )
                    CompactIntSlider(
                        label = "Pill width",
                        value = islandWidth,
                        valueText = "${islandWidth} dp",
                        range = 180f..340f,
                        onChange = {
                            islandWidth = it
                            LiteOverlayPrefs.setIslandWidthDp(context, it)
                        },
                    )
                    CompactIntSlider(
                        label = "Corner radius",
                        value = islandCorner,
                        valueText = "${islandCorner} dp",
                        range = 12f..34f,
                        onChange = {
                            islandCorner = it
                            LiteOverlayPrefs.setIslandCornerDp(context, it)
                        },
                    )

                    // Auto-hide timer
                    Text(
                        text = "Auto-hide timer",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        AUTO_HIDE_OPTIONS.forEachIndexed { idx, (ms, label) ->
                            val shapes =
                                when (idx) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    AUTO_HIDE_OPTIONS.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                            ToggleButton(
                                checked = islandAutoHide == ms,
                                onCheckedChange = {
                                    islandAutoHide = ms
                                    LiteOverlayPrefs.setIslandAutoHideMs(context, ms)
                                },
                                shapes = shapes,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }

                    // Tap behavior picker
                    var tapMenuOpen by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().clickable { tapMenuOpen = true },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("When pill tapped", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(islandTapBehavior.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        DropdownMenu(expanded = tapMenuOpen, onDismissRequest = { tapMenuOpen = false }) {
                            IslandTapBehavior.entries.forEach { beh ->
                                DropdownMenuItem(
                                    text = { Text(beh.label) },
                                    onClick = {
                                        tapMenuOpen = false
                                        islandTapBehavior = beh
                                        LiteOverlayPrefs.setIslandTapBehavior(context, beh)
                                    },
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    Text(
                        text = "When it opens",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OverlayToggleRow(
                        title = "Now playing media",
                        subtitle = "Album art + expandable Prev / Play / Next",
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
                        subtitle = "Battery % when charger connects or unplugs",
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
                        subtitle = "Silent, Vibrate, or Ring switches",
                        checked = islandRinger,
                        enabled = islandEnabled,
                        onCheckedChange = {
                            islandRinger = it
                            LiteOverlayPrefs.setIslandRingerEnabled(context, it)
                            LiteOverlayAccessibilityService.syncIfRunning()
                        },
                    )
                    OverlayToggleRow(
                        title = "Bluetooth devices",
                        subtitle = "Shows device name on connect / disconnect",
                        checked = islandBluetooth,
                        enabled = islandEnabled,
                        onCheckedChange = {
                            islandBluetooth = it
                            LiteOverlayPrefs.setIslandBluetoothEnabled(context, it)
                        },
                    )
                    OverlayToggleRow(
                        title = "Wired / USB audio",
                        subtitle = "Shows pill when USB DAC or headset plugs in",
                        checked = islandHeadset,
                        enabled = islandEnabled,
                        onCheckedChange = {
                            islandHeadset = it
                            LiteOverlayPrefs.setIslandHeadsetEnabled(context, it)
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
                        Text("  Preview Dynamic Island")
                    }
                }
            }
        }

        // 3. Camera Ring Progress Bar card
        item(key = "camera_ring_card") {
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
                            Icon(Icons.Rounded.Camera, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = "Camera ring progress",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text(
                                    text = "Native Canvas arc around camera cutout · 0% idle CPU",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = ringEnabled,
                            onCheckedChange = { checked ->
                                ringEnabled = checked
                                LiteOverlayPrefs.setCameraRingEnabled(context, checked)
                                LiteOverlayAccessibilityService.syncIfRunning()
                            },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        CameraRingColorMode.entries.forEachIndexed { idx, mode ->
                            val shapes =
                                when (idx) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    CameraRingColorMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                            ToggleButton(
                                checked = ringColorMode == mode,
                                onCheckedChange = {
                                    ringColorMode = mode
                                    LiteOverlayPrefs.setCameraRingColorMode(context, mode)
                                    LiteOverlayAccessibilityService.syncIfRunning()
                                },
                                shapes = shapes,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(mode.label, maxLines = 1)
                            }
                        }
                    }

                    OverlayToggleRow(
                        title = "Battery ring while charging",
                        subtitle = "Shows live charge % arc around punch-hole, hides on unplug",
                        checked = ringOnCharge,
                        enabled = ringEnabled,
                        onCheckedChange = {
                            ringOnCharge = it
                            LiteOverlayPrefs.setCameraRingOnCharge(context, it)
                            LiteOverlayAccessibilityService.syncIfRunning()
                        },
                    )
                    OverlayToggleRow(
                        title = "Volume ring on volume keys",
                        subtitle = "Brief arc around camera when adjusting media/ring volume",
                        checked = ringOnVolume,
                        enabled = ringEnabled,
                        onCheckedChange = {
                            ringOnVolume = it
                            LiteOverlayPrefs.setCameraRingOnVolume(context, it)
                        },
                    )

                    CompactIntSlider(
                        label = "Ring diameter",
                        value = ringDiam,
                        valueText = "${ringDiam} dp",
                        range = 20f..48f,
                        onChange = {
                            ringDiam = it
                            LiteOverlayPrefs.setCameraRingDiameterDp(context, it)
                        },
                    )
                    CompactIntSlider(
                        label = "Stroke thickness",
                        value = ringStroke,
                        valueText = "${ringStroke} dp",
                        range = 2f..6f,
                        onChange = {
                            ringStroke = it
                            LiteOverlayPrefs.setCameraRingStrokeDp(context, it)
                        },
                    )
                    CompactIntSlider(
                        label = "Ring Y offset",
                        value = ringY,
                        valueText = "${ringY} dp",
                        range = 0f..24f,
                        onChange = {
                            ringY = it
                            LiteOverlayPrefs.setCameraRingYOffsetDp(context, it)
                        },
                    )
                    CompactIntSlider(
                        label = "Ring X nudge",
                        value = ringX,
                        valueText = "${ringX} dp",
                        range = -16f..16f,
                        onChange = {
                            ringX = it
                            LiteOverlayPrefs.setCameraRingXOffsetDp(context, it)
                        },
                    )

                    FilledTonalButton(
                        onClick = {
                            if (!LiteOverlayAccessibilityService.previewRingIfRunning()) {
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
                        Text("  Test camera ring sweep")
                    }
                }
            }
        }

        // 4. Status Bar Left / Center / Right Tap Zones card (23 actions + Launch app)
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
                            Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = "Status bar tap zones",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text(
                                    text = "Left · Center · Right (23 actions + launch any app)",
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

                    KeyedActionRows(
                        zone = selectedZone,
                        refreshKey = actionRefreshTick,
                        onActionSelected = { gesture, action ->
                            LiteOverlayPrefs.setAction(context, selectedZone, gesture, action)
                            actionRefreshTick++
                            if (action == StatusBarAction.LAUNCH_APP) {
                                appPickerTarget = selectedZone to gesture
                            }
                        },
                        onPickApp = { gesture ->
                            appPickerTarget = selectedZone to gesture
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactIntSlider(
    label: String,
    value: Int,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range,
        )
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
private fun KeyedActionRows(
    zone: StatusBarZone,
    refreshKey: Int,
    onActionSelected: (TapGesture, StatusBarAction) -> Unit,
    onPickApp: (TapGesture) -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TapGesture.entries.forEach { gesture ->
            val currentAction =
                remember(zone, gesture, refreshKey) {
                    LiteOverlayPrefs.getAction(context, zone, gesture)
                }
            val launchPkg =
                remember(zone, gesture, refreshKey) {
                    LiteOverlayPrefs.getLaunchAppPackage(context, zone, gesture)
                }
            val launchLabel =
                remember(launchPkg) {
                    if (launchPkg == null) {
                        null
                    } else {
                        runCatching {
                            val ai = context.packageManager.getApplicationInfo(launchPkg, 0)
                            context.packageManager.getApplicationLabel(ai).toString()
                        }.getOrDefault(launchPkg)
                    }
                }
            var menuExpanded by remember { mutableStateOf(false) }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                text =
                                    if (currentAction == StatusBarAction.LAUNCH_APP && launchLabel != null) {
                                        "App: $launchLabel"
                                    } else {
                                        currentAction.label
                                    },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                        modifier = Modifier.heightIn(max = 360.dp),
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

                if (currentAction == StatusBarAction.LAUNCH_APP) {
                    TextButton(
                        onClick = { onPickApp(gesture) },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(if (launchLabel == null) "Choose app…" else "Change app ($launchLabel)")
                    }
                }
            }
        }
    }
}

@Composable
private fun LaunchAppPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val launchableApps =
        remember {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(mainIntent, 0)
                .map { ri ->
                    val pkg = ri.activityInfo.packageName
                    val label = ri.loadLabel(pm).toString()
                    pkg to label
                }.distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }
    val filtered =
        remember(query, launchableApps) {
            val q = query.trim()
            if (q.isEmpty()) launchableApps
            else launchableApps.filter { it.second.contains(q, ignoreCase = true) || it.first.contains(q, ignoreCase = true) }
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose app to launch") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search apps…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.first }) { (pkg, label) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clickable { onSelect(pkg) },
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
