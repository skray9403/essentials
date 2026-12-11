package com.sameerasw.essentials.ui.lite

import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.runtime.collectAsState
import com.sameerasw.essentials.services.AppOptimizerService
import com.sameerasw.essentials.services.OptimizerJobItem
import com.sameerasw.essentials.utils.ShellUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class OptimizerFilter(val label: String) {
    ALL("All"),
    UNOPTIMIZED("Needs compile"),
    OPTIMIZED("Optimized"),
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppOptimizerTab(
    searchQuery: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasShizuku = remember(context) { ShellUtils.hasPermission(context) }

    var apps by remember { mutableStateOf<List<AppOptItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var filter by remember { mutableStateOf(OptimizerFilter.ALL) }
    var localSearch by remember { mutableStateOf("") }

    // Per-app mode choice (speed vs speed-profile) & batch selection
    val modeOverrides = remember { mutableStateMapOf<String, CompileMode>() }
    val selectedPkgs = remember { mutableStateMapOf<String, Boolean>() }

    val runState by AppOptimizerService.state.collectAsState()
    val isRunning = runState.isRunning
    val progressFraction = runState.progressFraction
    val progressLabel = runState.currentLabel

    fun reload() {
        scope.launch {
            isLoading = true
            val loaded = withContext(Dispatchers.IO) { AppOptimizerController.loadApps(context) }
            apps = loaded
            loaded.forEach { item ->
                if (!modeOverrides.containsKey(item.packageName)) {
                    modeOverrides[item.packageName] = item.selectedMode
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { reload() }
    LaunchedEffect(runState.completionToken) {
        val msg = runState.lastFinishedMessage
        if (runState.completionToken > 0L && !runState.isRunning && msg != null) {
            selectedPkgs.clear()
            reload()
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val effectiveQuery = (if (searchQuery.isNotBlank()) searchQuery else localSearch).trim()
    val filteredApps =
        remember(apps, filter, effectiveQuery) {
            apps.filter { item ->
                val matchesFilter =
                    when (filter) {
                        OptimizerFilter.ALL -> true
                        OptimizerFilter.UNOPTIMIZED -> !item.isOptimized
                        OptimizerFilter.OPTIMIZED -> item.isOptimized
                    }
                val matchesQuery =
                    effectiveQuery.isBlank() ||
                        item.label.contains(effectiveQuery, ignoreCase = true) ||
                        item.packageName.contains(effectiveQuery, ignoreCase = true) ||
                        item.currentStatus.contains(effectiveQuery, ignoreCase = true)
                matchesFilter && matchesQuery
            }
        }

    val optimizedCount = remember(apps) { apps.count { it.isOptimized } }
    val unoptimizedCount = remember(apps) { apps.count { !it.isOptimized } }
    val selectedList = remember(apps, selectedPkgs.toMap()) { apps.filter { selectedPkgs[it.packageName] == true } }

    fun runBatchCompile(targets: List<AppOptItem>) {
        if (targets.isEmpty() || isRunning) return
        if (!ShellUtils.hasPermission(context)) {
            Toast.makeText(context, "Connect Shizuku first", Toast.LENGTH_SHORT).show()
            return
        }
        val jobs =
            targets.map { item ->
                OptimizerJobItem(
                    packageName = item.packageName,
                    label = item.label,
                    mode = modeOverrides[item.packageName] ?: item.selectedMode,
                )
            }
        AppOptimizerService.startBatch(context, jobs)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Hero Summary Card (M3 Expressive primary emphasis)
        item(key = "optimizer_hero") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "ART app optimizer",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = if (hasShizuku) "On-demand · 0% background cost" else "Requires Shizuku",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { if (!isRunning) reload() },
                            enabled = !isRunning && !isLoading,
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status")
                        }
                    }

                    // Tabular numeral counts
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StatTile(
                            count = optimizedCount,
                            label = "Optimized",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            count = unoptimizedCount,
                            label = "Needs compile",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    AnimatedVisibility(visible = isRunning) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearWavyProgressIndicator(
                                progress = { progressFraction },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = progressLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { AppOptimizerService.cancel(context) }) {
                                    Text("Cancel")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val batchTargets =
                            if (selectedList.isNotEmpty()) {
                                selectedList
                            } else {
                                apps.filter { !it.isOptimized }
                            }
                        val ctaText =
                            if (selectedList.isNotEmpty()) {
                                "Optimize (${selectedList.size})"
                            } else {
                                "Optimize all ($unoptimizedCount)"
                            }

                        Button(
                            onClick = { runBatchCompile(batchTargets) },
                            enabled = !isRunning && !isLoading && batchTargets.isNotEmpty() && hasShizuku,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(ctaText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) { AppOptimizerController.trimCaches(context) }
                                    Toast.makeText(
                                        context,
                                        if (ok) "System caches trimmed" else "Connect Shizuku first",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            enabled = !isRunning && hasShizuku,
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Trim cache")
                        }
                    }
                }
            }
        }

        // Connected filter bar + quick selection controls
        item(key = "optimizer_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    val entries = OptimizerFilter.entries
                    entries.forEachIndexed { index, entry ->
                        ToggleButton(
                            checked = filter == entry,
                            onCheckedChange = { filter = entry },
                            shapes =
                                when (index) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(entry.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${filteredApps.size} apps",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                filteredApps.filter { !it.isOptimized }.forEach {
                                    selectedPkgs[it.packageName] = true
                                }
                            },
                            enabled = !isRunning,
                        ) {
                            Text("Select unoptimized")
                        }
                        if (selectedList.isNotEmpty()) {
                            TextButton(
                                onClick = { selectedPkgs.clear() },
                                enabled = !isRunning,
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }

                if (searchQuery.isBlank()) {
                    OutlinedTextField(
                        value = localSearch,
                        onValueChange = { localSearch = it },
                        placeholder = { Text("Filter apps…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (localSearch.isNotEmpty()) {
                                IconButton(onClick = { localSearch = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (isLoading) {
            item(key = "optimizer_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LoadingIndicator()
                        Text(
                            text = "Reading ART dexopt status…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = filteredApps,
                key = { _, item -> item.packageName },
            ) { index, item ->
                val shape = optimizerSegmentedShape(index, filteredApps.size)
                val isSelected = selectedPkgs[item.packageName] == true
                val chosenMode = modeOverrides[item.packageName] ?: item.selectedMode

                AppOptimizerRow(
                    item = item,
                    shape = shape,
                    isSelected = isSelected,
                    chosenMode = chosenMode,
                    enabled = !isRunning && hasShizuku,
                    onToggleSelect = { checked ->
                        if (checked) selectedPkgs[item.packageName] = true else selectedPkgs.remove(item.packageName)
                    },
                    onModeChange = { mode ->
                        modeOverrides[item.packageName] = mode
                    },
                    onOptimizeSingle = {
                        runBatchCompile(listOf(item))
                    },
                )
            }
        }

        item(key = "optimizer_bottom_spacer") {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatTile(
    count: Int,
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppOptimizerRow(
    item: AppOptItem,
    shape: Shape,
    isSelected: Boolean,
    chosenMode: CompileMode,
    enabled: Boolean,
    onToggleSelect: (Boolean) -> Unit,
    onModeChange: (CompileMode) -> Unit,
    onOptimizeSingle: () -> Unit,
) {
    val context = LocalContext.current
    val appIcon by produceState<Drawable?>(initialValue = null, key1 = item.packageName) {
        value =
            withContext(Dispatchers.IO) {
                runCatching { context.packageManager.getApplicationIcon(item.packageName) }.getOrNull()
            }
    }

    val badgeContainer =
        when (item.currentStatus) {
            "speed" -> MaterialTheme.colorScheme.primaryContainer
            "speed-profile" -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        }
    val badgeContent =
        when (item.currentStatus) {
            "speed" -> MaterialTheme.colorScheme.onPrimaryContainer
            "speed-profile" -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    Surface(
        shape = shape,
        color =
            if (isSelected) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 1.dp)
                .clip(shape)
                .clickable(enabled = enabled) { onToggleSelect(!isSelected) },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = if (enabled) onToggleSelect else null,
                )

                val iconBitmap = remember(appIcon) { appIcon?.toBitmap(72, 72)?.asImageBitmap() }
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = null,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.size(36.dp),
                    ) {}
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (item.isOptimized) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Optimized",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = badgeContainer,
                        contentColor = badgeContent,
                    ) {
                        Text(
                            text = item.currentStatus,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }

                FilledTonalIconButton(
                    onClick = onOptimizeSingle,
                    enabled = enabled,
                    modifier = Modifier.semantics { role = Role.Button },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "Optimize ${item.label}",
                    )
                }
            }

            // Per-app compile mode selector: speed-profile vs speed
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 46.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompileMode.entries.forEachIndexed { idx, mode ->
                    ToggleButton(
                        checked = chosenMode == mode,
                        onCheckedChange = { onModeChange(mode) },
                        enabled = enabled,
                        shapes =
                            if (idx == 0) {
                                ButtonGroupDefaults.connectedLeadingButtonShapes()
                            } else {
                                ButtonGroupDefaults.connectedTrailingButtonShapes()
                            },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = mode.shortLabel,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun optimizerSegmentedShape(index: Int, count: Int): Shape =
    when {
        count <= 1 -> RoundedCornerShape(16.dp)
        index == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
        index == count - 1 -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
        else -> RoundedCornerShape(4.dp)
    }
