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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
    val title: String,
    val icon: ImageVector,
) {
    TWEAKS("Tweaks", "Essentials", Icons.Rounded.Tune),
    OPTIMIZER("Optimize", "App optimizer", Icons.Rounded.Bolt),
    TILES("Tiles", "Tiles & tools", Icons.Rounded.GridView),
    SETTINGS("Settings", "Settings", Icons.Rounded.Settings),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiteEssentialsShell(
    viewModel: MainViewModel,
    onNavigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedDest by rememberSaveable { mutableStateOf(LiteDestination.TWEAKS) }
    var selectedFilter by rememberSaveable { mutableStateOf(LiteFeaturePolicy.TweakFilter.ALL) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val allowedFeatures =
        remember {
            FeatureRegistry.ALL_FEATURES.filter {
                LiteFeaturePolicy.isAllowed(it) && LiteFeaturePolicy.isLeafFeature(it)
            }
        }

    val tweaksFeatures = remember(allowedFeatures) {
        allowedFeatures.filter { LiteFeaturePolicy.sectionFor(it) == LiteFeaturePolicy.HubSection.TWEAKS }
    }
    val tilesFeatures = remember(allowedFeatures) {
        allowedFeatures.filter { LiteFeaturePolicy.sectionFor(it) == LiteFeaturePolicy.HubSection.TILES }
    }
    val toolsFeatures = remember(allowedFeatures) {
        allowedFeatures.filter { LiteFeaturePolicy.sectionFor(it) == LiteFeaturePolicy.HubSection.TOOLS }
    }

    val openFeature: (Feature) -> Unit = { feature ->
        onNavigate(Destinations.featureRoute(feature.id))
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val mainScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
            Scaffold(
                modifier = scaffoldModifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    LargeFlexibleTopAppBar(
                        title = {
                            Text(
                                text = selectedDest.title,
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
                                        contentDescription = if (searchOpen) "Close search" else "Search",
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
                                    onClick = {
                                        selectedDest = dest
                                        if (dest == LiteDestination.SETTINGS) {
                                            searchOpen = false
                                            searchQuery = ""
                                        }
                                    },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label, maxLines = 1) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                ) {
                    AnimatedVisibility(visible = searchOpen && selectedDest != LiteDestination.SETTINGS) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search ${selectedDest.label.lowercase()}…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                    AnimatedContent(
                        targetState = selectedDest,
                        transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                        label = "lite_nav_content",
                        modifier = Modifier.fillMaxSize(),
                    ) { dest ->
                        when (dest) {
                            LiteDestination.TWEAKS -> {
                                TweaksTabContent(
                                    viewModel = viewModel,
                                    features = tweaksFeatures,
                                    selectedFilter = selectedFilter,
                                    onFilterChange = { selectedFilter = it },
                                    searchQuery = searchQuery,
                                    onFeatureClick = openFeature,
                                )
                            }

                            LiteDestination.OPTIMIZER -> {
                                var subTab by rememberSaveable { mutableStateOf(0) }
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                                    ) {
                                        ToggleButton(
                                            checked = subTab == 0,
                                            onCheckedChange = { subTab = 0 },
                                            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("ART", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        ToggleButton(
                                            checked = subTab == 1,
                                            onCheckedChange = { subTab = 1 },
                                            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Audio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        ToggleButton(
                                            checked = subTab == 2,
                                            onCheckedChange = { subTab = 2 },
                                            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Island", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        ToggleButton(
                                            checked = subTab == 3,
                                            onCheckedChange = { subTab = 3 },
                                            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Lab", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    when (subTab) {
                                        0 -> AppOptimizerTab(searchQuery = searchQuery, modifier = Modifier.weight(1f))
                                        1 -> AudioPowerLabTab(modifier = Modifier.weight(1f))
                                        2 -> LiteOverlayLabTab(modifier = Modifier.weight(1f))
                                        else -> PowerLabTab(modifier = Modifier.weight(1f))
                                    }
                                }
                            }

                            LiteDestination.TILES -> {
                                TilesAndToolsTabContent(
                                    viewModel = viewModel,
                                    tiles = tilesFeatures,
                                    tools = toolsFeatures,
                                    searchQuery = searchQuery,
                                    onFeatureClick = openFeature,
                                )
                            }

                            LiteDestination.SETTINGS -> {
                                LiteSettingsTabContent(
                                    viewModel = viewModel,
                                    onOpenFullSettings = { onNavigate(AppRoute.TabPage(DIYTabs.SETTINGS)) },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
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
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    mainScaffold(Modifier.widthIn(max = 760.dp).fillMaxSize())
                }
            }
        } else {
            mainScaffold(Modifier.fillMaxSize())
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TweaksTabContent(
    viewModel: MainViewModel,
    features: List<Feature>,
    selectedFilter: LiteFeaturePolicy.TweakFilter,
    onFilterChange: (LiteFeaturePolicy.TweakFilter) -> Unit,
    searchQuery: String,
    onFeatureClick: (Feature) -> Unit,
) {
    val context = LocalContext.current
    val filtered =
        remember(features, selectedFilter, searchQuery) {
            features.filter { feature ->
                val matchesFilter =
                    selectedFilter == LiteFeaturePolicy.TweakFilter.ALL ||
                        LiteFeaturePolicy.tweakFilterFor(feature) == selectedFilter
                val title = context.getString(feature.title)
                val matchesSearch =
                    searchQuery.isBlank() ||
                        title.contains(searchQuery, ignoreCase = true) ||
                        feature.id.contains(searchQuery, ignoreCase = true)
                matchesFilter && matchesSearch
            }
        }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "readiness_card") {
            SystemReadinessHeroCard(viewModel = viewModel)
        }

        item(key = "tweak_filters") {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                val filters = LiteFeaturePolicy.TweakFilter.entries
                filters.forEachIndexed { index, filter ->
                    ToggleButton(
                        checked = selectedFilter == filter,
                        onCheckedChange = { onFilterChange(filter) },
                        shapes =
                            when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                filters.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                    ) {
                        Text(filter.label)
                    }
                }
            }
        }

        item(key = "tweaks_header") {
            SectionHeadingRow(title = "System tweaks", count = filtered.size)
        }

        itemsIndexed(
            items = filtered,
            key = { _, feature -> feature.id },
        ) { index, feature ->
            ExpressiveFeatureRow(
                feature = feature,
                viewModel = viewModel,
                shape = segmentedItemShape(index, filtered.size),
                onClick = { onFeatureClick(feature) },
            )
        }

        item(key = "tweaks_spacer") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun TilesAndToolsTabContent(
    viewModel: MainViewModel,
    tiles: List<Feature>,
    tools: List<Feature>,
    searchQuery: String,
    onFeatureClick: (Feature) -> Unit,
) {
    val context = LocalContext.current
    val filteredTiles =
        remember(tiles, searchQuery) {
            tiles.filter { f ->
                searchQuery.isBlank() ||
                    context.getString(f.title).contains(searchQuery, ignoreCase = true) ||
                    f.id.contains(searchQuery, ignoreCase = true)
            }
        }
    val filteredTools =
        remember(tools, searchQuery) {
            tools.filter { f ->
                searchQuery.isBlank() ||
                    context.getString(f.title).contains(searchQuery, ignoreCase = true) ||
                    f.id.contains(searchQuery, ignoreCase = true)
            }
        }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (filteredTiles.isNotEmpty()) {
            item(key = "tiles_header") {
                SectionHeadingRow(title = "Quick settings tiles", count = filteredTiles.size)
            }
            itemsIndexed(
                items = filteredTiles,
                key = { _, f -> "tile_${f.id}" },
            ) { index, feature ->
                ExpressiveFeatureRow(
                    feature = feature,
                    viewModel = viewModel,
                    shape = segmentedItemShape(index, filteredTiles.size),
                    onClick = { onFeatureClick(feature) },
                )
            }
        }

        if (filteredTools.isNotEmpty()) {
            item(key = "tools_header") {
                Spacer(Modifier.height(4.dp))
                SectionHeadingRow(title = "Utilities", count = filteredTools.size)
            }
            itemsIndexed(
                items = filteredTools,
                key = { _, f -> "tool_${f.id}" },
            ) { index, feature ->
                ExpressiveFeatureRow(
                    feature = feature,
                    viewModel = viewModel,
                    shape = segmentedItemShape(index, filteredTools.size),
                    onClick = { onFeatureClick(feature) },
                )
            }
        }

        item(key = "tiles_spacer") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LiteSettingsTabContent(
    viewModel: MainViewModel,
    onOpenFullSettings: () -> Unit,
) {
    val context = LocalContext.current
    val isPitchBlack by viewModel.isPitchBlackThemeEnabled

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "settings_readiness") {
            SystemReadinessHeroCard(viewModel = viewModel)
        }

        item(key = "settings_appearance_heading") {
            SectionHeadingRow(title = "Appearance", count = null)
        }

        item(key = "settings_appearance_group") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Surface(
                    shape = segmentedItemShape(0, 2),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(segmentedItemShape(0, 2))
                            .clickable { viewModel.setPitchBlackThemeEnabled(!isPitchBlack, context) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Pitch-black dark theme",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Switch(
                            checked = isPitchBlack,
                            onCheckedChange = null,
                        )
                    }
                }

                Surface(
                    shape = segmentedItemShape(1, 2),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(segmentedItemShape(1, 2))
                            .clickable { onOpenFullSettings() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Backup and app settings",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        item(key = "settings_about") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Essentials Lite",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Zero blur · Zero accessibility service · Zero overlays · Zero background jobs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SystemReadinessHeroCard(viewModel: MainViewModel) {
    val context = LocalContext.current
    val hasSecure by viewModel.isWriteSecureSettingsEnabled
    val hasShizuku by viewModel.isShizukuPermissionGranted
    val hasNotif by viewModel.isNotificationListenerEnabled
    val allReady = hasSecure && hasShizuku && hasNotif

    Surface(
        shape = RoundedCornerShape(24.dp),
        color =
            if (allReady) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        contentColor =
            if (allReady) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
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
                    imageVector = if (allReady) Icons.Rounded.CheckCircle else Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = if (allReady) "System access ready" else "System access",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReadinessPill("Secure settings", hasSecure, Icons.Rounded.VerifiedUser)
                ReadinessPill("Shizuku", hasShizuku, Icons.Rounded.Terminal)
                ReadinessPill("Notifications", hasNotif, Icons.Rounded.NotificationsActive)
            }

            if (!allReady) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasShizuku) {
                        FilledTonalButton(
                            onClick = { viewModel.requestShizukuPermission() },
                        ) {
                            Text("Connect Shizuku")
                        }
                    }
                    if (!hasNotif) {
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                        ) {
                            Text("Allow notifications")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessPill(
    label: String,
    ready: Boolean,
    icon: ImageVector,
) {
    Surface(
        shape = CircleShape,
        color =
            if (ready) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
        contentColor =
            if (ready) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SectionHeadingRow(
    title: String,
    count: Int?,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        if (count != null) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ExpressiveFeatureRow(
    feature: Feature,
    viewModel: MainViewModel,
    shape: Shape,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val rawTitle = stringResource(feature.title)
    val title = remember(feature.id, rawTitle) { LiteFeaturePolicy.conciseTitle(feature.id, rawTitle) }
    val badge = remember(feature.id) { LiteFeaturePolicy.shortTierBadge(feature) }
    val isEnabled = feature.isEnabled(viewModel)
    val canToggle = feature.isToggleEnabled(viewModel, context)

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 1.dp)
                .clip(shape)
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(feature.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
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
                if (!badge.isNullOrBlank()) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            if (feature.showToggle) {
                Switch(
                    checked = isEnabled,
                    enabled = canToggle,
                    onCheckedChange = { checked ->
                        if (canToggle) {
                            feature.onToggle(viewModel, context, checked)
                        } else {
                            Toast.makeText(context, "Grant required access first", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
    }
}

private fun segmentedItemShape(index: Int, count: Int): Shape =
    when {
        count <= 1 -> RoundedCornerShape(16.dp)
        index == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
        index == count - 1 -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
        else -> RoundedCornerShape(4.dp)
    }
