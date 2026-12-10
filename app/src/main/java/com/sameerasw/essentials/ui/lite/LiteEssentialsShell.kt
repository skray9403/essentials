package com.sameerasw.essentials.ui.lite

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sameerasw.essentials.domain.DIYTabs
import com.sameerasw.essentials.domain.model.Feature
import com.sameerasw.essentials.domain.registry.FeatureRegistry
import com.sameerasw.essentials.domain.registry.LiteFeaturePolicy
import com.sameerasw.essentials.ui.navigation.AppRoute
import com.sameerasw.essentials.ui.navigation.Destinations
import com.sameerasw.essentials.viewmodels.MainViewModel

private enum class LiteDestination(
    val label: String,
    val icon: ImageVector,
) {
    TWEAKS("Tweaks", Icons.Rounded.Tune),
    TILES("Tiles", Icons.Rounded.GridView),
    TOOLS("Tools", Icons.Rounded.Build),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

@Composable
fun LiteEssentialsShell(
    viewModel: MainViewModel,
    onNavigate: (AppRoute) -> Unit,
) {
    val context = LocalContext.current
    var selectedDest by rememberSaveable { mutableStateOf(LiteDestination.TWEAKS) }
    var selectedFilter by rememberSaveable { mutableStateOf(LiteFeaturePolicy.TweakFilter.ALL) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val allAllowedFeatures =
        remember(context) {
            FeatureRegistry
                .getFilteredFeatures(context, includeUnsupported = false, includeLegacy = false)
                .filter { LiteFeaturePolicy.isLeafFeature(it) }
        }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                WideNavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    LiteDestination.entries.forEach { dest ->
                        WideNavigationRailItem(
                            railExpanded = false,
                            selected = selectedDest == dest,
                            onClick = { selectedDest = dest },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }

            Scaffold(
                modifier =
                    Modifier
                        .weight(1f)
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    LargeFlexibleTopAppBar(
                        title = {
                            Text(
                                text =
                                    when (selectedDest) {
                                        LiteDestination.TWEAKS -> "Essentials"
                                        LiteDestination.TILES -> "Quick settings"
                                        LiteDestination.TOOLS -> "Tools"
                                        LiteDestination.SETTINGS -> "Settings"
                                    },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        actions = {
                            if (selectedDest != LiteDestination.SETTINGS) {
                                IconButton(
                                    onClick = {
                                        searchOpen = !searchOpen
                                        if (!searchOpen) searchQuery = ""
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = if (searchOpen) "Close search" else "Search features",
                                    )
                                }
                            }
                        },
                        scrollBehavior = scrollBehavior,
                        colors =
                            TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        ShortNavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            LiteDestination.entries.forEach { dest ->
                                ShortNavigationBarItem(
                                    selected = selectedDest == dest,
                                    onClick = { selectedDest = dest },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .widthIn(max = 680.dp),
                    ) {
                        AnimatedVisibility(visible = searchOpen && selectedDest != LiteDestination.SETTINGS) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                placeholder = { Text("Search tweaks, tiles, tools") },
                                singleLine = true,
                                shape = RoundedCornerShape(28.dp),
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                        }
                                    }
                                },
                            )
                        }

                        AnimatedContent(
                            targetState = selectedDest,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "lite_dest_switch",
                        ) { dest ->
                            when (dest) {
                                LiteDestination.TWEAKS ->
                                    TweaksPane(
                                        features =
                                            allAllowedFeatures
                                                .filter { LiteFeaturePolicy.sectionFor(it) == LiteFeaturePolicy.HubSection.TWEAKS }
                                                .filter {
                                                    selectedFilter == LiteFeaturePolicy.TweakFilter.ALL ||
                                                        LiteFeaturePolicy.tweakFilterFor(it) == selectedFilter
                                                }
                                                .filterByQuery(searchQuery, context),
                                        selectedFilter = selectedFilter,
                                        onSelectFilter = { selectedFilter = it },
                                        viewModel = viewModel,
                                        onOpenFeature = { feature ->
                                            onNavigate(Destinations.featureRoute(feature.id))
                                        },
                                    )

                                LiteDestination.TILES ->
                                    TilesPane(
                                        features =
                                            allAllowedFeatures
                                                .filter { LiteFeaturePolicy.sectionFor(it) == LiteFeaturePolicy.HubSection.TILES }
                                                .filterByQuery(searchQuery, context),
                                        viewModel = viewModel,
                                        onOpenFeature = { feature ->
                                            onNavigate(Destinations.featureRoute(feature.id))
                                        },
                                    )

                                LiteDestination.TOOLS ->
                                    ToolsPane(
                                        features =
                                            allAllowedFeatures
                                                .filter { LiteFeaturePolicy.sectionFor(it) == LiteFeaturePolicy.HubSection.TOOLS }
                                                .filterByQuery(searchQuery, context),
                                        viewModel = viewModel,
                                        onOpenFeature = { feature ->
                                            onNavigate(Destinations.featureRoute(feature.id))
                                        },
                                        onNavigate = onNavigate,
                                    )

                                LiteDestination.SETTINGS ->
                                    LiteSettingsPane(
                                        viewModel = viewModel,
                                        onOpenAdvancedSettings = {
                                            onNavigate(AppRoute.TabPage(DIYTabs.SETTINGS))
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

private fun List<Feature>.filterByQuery(
    query: String,
    context: android.content.Context,
): List<Feature> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return this
    return filter { feature ->
        val rawTitle = runCatching { context.getString(feature.title) }.getOrDefault(feature.id)
        val cleanTitle = LiteFeaturePolicy.conciseTitle(feature.id, rawTitle)
        cleanTitle.contains(trimmed, ignoreCase = true) ||
            feature.id.contains(trimmed, ignoreCase = true)
    }
}

@Composable
private fun TweaksPane(
    features: List<Feature>,
    selectedFilter: LiteFeaturePolicy.TweakFilter,
    onSelectFilter: (LiteFeaturePolicy.TweakFilter) -> Unit,
    viewModel: MainViewModel,
    onOpenFeature: (Feature) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "readiness_hero") {
            SystemReadinessHero(viewModel = viewModel)
        }

        item(key = "filter_group") {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                val filters = LiteFeaturePolicy.TweakFilter.entries
                filters.forEachIndexed { index, filter ->
                    val shapes =
                        when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            filters.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        }
                    ToggleButton(
                        checked = selectedFilter == filter,
                        onCheckedChange = { onSelectFilter(filter) },
                        shapes = shapes,
                    ) {
                        Text(filter.label, maxLines = 1)
                    }
                }
            }
        }

        item(key = "tweaks_header") {
            SectionHeading(title = "System tweaks", count = features.size)
        }

        itemsIndexed(features, key = { _, f -> f.id }) { index, feature ->
            SegmentedFeatureRow(
                feature = feature,
                index = index,
                count = features.size,
                viewModel = viewModel,
                onClick = { onOpenFeature(feature) },
            )
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TilesPane(
    features: List<Feature>,
    viewModel: MainViewModel,
    onOpenFeature: (Feature) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "tiles_header") {
            Box(modifier = Modifier.padding(bottom = 10.dp)) {
                SectionHeading(title = "Quick settings tiles", count = features.size)
            }
        }

        itemsIndexed(features, key = { _, f -> f.id }) { index, feature ->
            SegmentedFeatureRow(
                feature = feature,
                index = index,
                count = features.size,
                viewModel = viewModel,
                onClick = { onOpenFeature(feature) },
            )
        }

        item(key = "tiles_bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ToolsPane(
    features: List<Feature>,
    viewModel: MainViewModel,
    onOpenFeature: (Feature) -> Unit,
    onNavigate: (AppRoute) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "automation_shortcuts") {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = { onNavigate(AppRoute.TabPage(DIYTabs.DIY)) },
                    modifier = Modifier.weight(1f),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Automations", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { onNavigate(AppRoute.TabPage(DIYTabs.MODES)) },
                    modifier = Modifier.weight(1f),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Modes", maxLines = 1)
                }
            }
        }

        item(key = "tools_header") {
            Box(modifier = Modifier.padding(bottom = 10.dp)) {
                SectionHeading(title = "Tools and sync", count = features.size)
            }
        }

        itemsIndexed(features, key = { _, f -> f.id }) { index, feature ->
            SegmentedFeatureRow(
                feature = feature,
                index = index,
                count = features.size,
                viewModel = viewModel,
                onClick = { onOpenFeature(feature) },
            )
        }

        item(key = "tools_bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun LiteSettingsPane(
    viewModel: MainViewModel,
    onOpenAdvancedSettings: () -> Unit,
) {
    val context = LocalContext.current
    val pitchBlack by viewModel.isPitchBlackThemeEnabled

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "settings_readiness") {
            SystemReadinessHero(viewModel = viewModel)
        }

        item(key = "appearance_heading") {
            SectionHeading(title = "Appearance", count = null)
        }

        item(key = "pitch_black_row") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Switch) {
                            viewModel.setPitchBlackThemeEnabled(!pitchBlack, context)
                        },
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pitch-black dark theme",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = pitchBlack,
                        onCheckedChange = null,
                    )
                }
            }
        }

        item(key = "advanced_settings_btn") {
            FilledTonalButton(
                onClick = onOpenAdvancedSettings,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text("Open backup and app settings")
            }
        }

        item(key = "lite_profile_badge") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Essentials Lite",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Tier 1 & 2 only · No accessibility service · No overlays",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemReadinessHero(viewModel: MainViewModel) {
    val context = LocalContext.current
    val shizukuGranted by viewModel.isShizukuPermissionGranted
    val shizukuAvailable by viewModel.isShizukuAvailable
    val secureGranted by viewModel.isWriteSecureSettingsEnabled
    val notifGranted by viewModel.isNotificationListenerEnabled
    val rootGranted by viewModel.isRootPermissionGranted

    val allReady = (shizukuGranted || rootGranted) && secureGranted && notifGranted
    val containerColor =
        if (allReady) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primaryContainer
    val contentColor =
        if (allReady) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (allReady) Icons.Rounded.CheckCircle else Icons.Rounded.Terminal,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = if (allReady) "System access ready" else "System access",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusChip(label = "Secure settings", active = secureGranted)
                StatusChip(label = if (rootGranted) "Root" else "Shizuku", active = shizukuGranted || rootGranted)
                StatusChip(label = "Notifications", active = notifGranted)
            }

            if (!allReady) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!shizukuGranted && !rootGranted) {
                        Button(
                            onClick = {
                                if (shizukuAvailable) {
                                    viewModel.requestShizukuPermission()
                                } else {
                                    Toast.makeText(context, "Start Shizuku first", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text("Connect Shizuku")
                        }
                    }
                    if (!secureGranted && (shizukuGranted || rootGranted)) {
                        Button(
                            onClick = {
                                val ok = viewModel.grantWriteSecureSettingsWithShizuku(context)
                                viewModel.check(context)
                                Toast.makeText(
                                    context,
                                    if (ok) "Secure settings granted" else "Grant failed",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text("Grant secure settings")
                        }
                    }
                    if (!notifGranted) {
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Allow notifications")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(
    label: String,
    active: Boolean,
) {
    Surface(
        shape = CircleShape,
        color =
            if (active) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            },
        contentColor =
            if (active) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (active) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun SectionHeading(
    title: String,
    count: Int?,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun segmentedShape(
    index: Int,
    count: Int,
): Shape =
    when {
        count <= 1 -> RoundedCornerShape(16.dp)
        index == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
        index == count - 1 -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
        else -> RoundedCornerShape(4.dp)
    }

@Composable
private fun SegmentedFeatureRow(
    feature: Feature,
    index: Int,
    count: Int,
    viewModel: MainViewModel,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val rawTitle = stringResource(feature.title)
    val title = remember(feature.id, rawTitle) { LiteFeaturePolicy.conciseTitle(feature.id, rawTitle) }
    val enabled = feature.isEnabled(viewModel)
    val toggleEnabled = feature.isToggleEnabled(viewModel, context)
    val badge = remember(feature.id) { LiteFeaturePolicy.shortTierBadge(feature) }
    val shape = segmentedShape(index, count)

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = CircleShape,
                color =
                    if (enabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                contentColor =
                    if (enabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = feature.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge != null) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            if (feature.showToggle) {
                Switch(
                    checked = enabled,
                    enabled = toggleEnabled,
                    onCheckedChange = { checked ->
                        feature.onToggle(viewModel, context, checked)
                    },
                )
            }
        }
    }
}
