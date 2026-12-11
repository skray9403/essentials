package com.sameerasw.essentials.domain.registry

import com.sameerasw.essentials.domain.model.Feature
import com.sameerasw.essentials.ui.features.consciousgate.CONSCIOUS_GATE_FEATURE_ID
import com.sameerasw.essentials.ui.features.display.ISLAND_BEHAVIOR_FEATURE_ID
import com.sameerasw.essentials.ui.features.display.ISLAND_DURATION_FEATURE_ID
import com.sameerasw.essentials.ui.features.display.ISLAND_INTERACTIONS_FEATURE_ID
import com.sameerasw.essentials.ui.features.display.ISLAND_NOTIFICATIONS_FEATURE_ID
import com.sameerasw.essentials.ui.features.display.ISLAND_PLACEMENT_FEATURE_ID
import com.sameerasw.essentials.ui.features.display.ISLAND_VISUALS_FEATURE_ID

/**
 * Enforces the clean, zero-duplication scope for Essentials Lite.
 * Prunes heavy accessibility overlays, deleted legacy modules, and options
 * already unified inside Optimize -> Lab or Quick settings manager.
 */
object LiteFeaturePolicy {
    enum class HubSection {
        TWEAKS,
        TILES,
        TOOLS,
    }

    enum class TweakFilter(val label: String) {
        ALL("All"),
        DISPLAY("Display"),
        NETWORK("Network"),
        SYSTEM("System"),
    }

    private val EXCLUDED_IDS: Set<String> =
        setOf(
            // Tier 4: Persistent overlays & high-frequency accessibility listeners
            "Island",
            ISLAND_PLACEMENT_FEATURE_ID,
            ISLAND_VISUALS_FEATURE_ID,
            ISLAND_DURATION_FEATURE_ID,
            ISLAND_BEHAVIOR_FEATURE_ID,
            ISLAND_INTERACTIONS_FEATURE_ID,
            ISLAND_NOTIFICATIONS_FEATURE_ID,
            "Status glance",
            "Duo",
            "Notification lighting",
            "Smart pixels",
            "Widget stack",
            "Text Snippets",
            // Tier 3: AccessibilityService-dependent features
            "Button remap",
            "Volume steps",
            "App volume",
            "Lock screen shortcuts",
            "Essentials On Display",
            "AOD wallpaper",
            "Screen off widget",
            "Pixel Searchbar",
            "Face unlock brightness",
            "Screenshots",
            "Pocket mode",
            "Screen locked security",
            "App lock",
            CONSCIOUS_GATE_FEATURE_ID,
            // Group headers that only existed to wrap excluded features
            "Widgets",
            "Security",
            // Hard-deleted legacy modules
            "Automations",
            "Modes",
            "Watch",
            "Calendar Sync",
            "Lock from Watch",
            "Watch Controls",
            "Watchface",
            "Complications",
            "Notification Sync",
            "Call Sync",
            "Watch eSIM Installer",
            "Sync sound mode",
            "Sync location reached status",
            "Location reached",
            "Watermark",
            "System Keyboard",
            "Batteries",
            "L",
            "Hilight",
            "Hilight notifications",
            "Hilight live progress",
            "App updates",
            "Battery notification tile",
            // Redundant options superseded by Optimize -> Lab or unused on stock Pixel
            "Screen refresh rate",
            "Wireless display certification",
            "Power and Battery",
            "Standby apps",
            "Freeze",
            "App Ops",
            "Caffeinate",
            "Activity launcher",
            "Snooze system notifications",
            // Individual tile rows duplicated by Quick settings manager
            "Sound mode tile",
            "UI Blur tile",
            "AOD tile",
            "Mono Audio tile",
            "Adaptive Brightness tile",
            "Private DNS tile",
            "USB Debugging tile",
            "Developer Options tile",
            "Charge optimization tile",
        )

    private val EXCLUDED_PERMISSIONS: Set<String> =
        setOf(
            "ACCESSIBILITY",
            "DRAW_OVERLAYS",
        )

    private val TILE_IDS: Set<String> =
        setOf(
            "Quick settings tiles",
        )

    private val TOOL_IDS: Set<String> =
        setOf(
            "Daily Wallpaper",
            "LiveWallpaper",
            "Link actions",
            "Flashlight",
            "Flashlight pulse",
            "Call vibrations",
            "Maps power saving mode",
        )

    private val GROUP_CONTAINER_IDS: Set<String> =
        setOf(
            "Sound",
            "Notifications",
            "Power and battery",
            "Input",
            "Navigation",
            "Display",
            "Networks",
            "Other customizations",
        )

    fun isAllowed(feature: Feature): Boolean {
        if (feature.isLegacy) return false
        if (feature.id in EXCLUDED_IDS) return false
        if (feature.parentFeatureId != null && feature.parentFeatureId in EXCLUDED_IDS) return false
        if (feature.permissionKeys.any { it in EXCLUDED_PERMISSIONS }) return false
        return true
    }

    fun isLeafFeature(feature: Feature): Boolean =
        isAllowed(feature) && feature.id !in GROUP_CONTAINER_IDS

    fun sectionFor(feature: Feature): HubSection =
        when {
            feature.id in TILE_IDS -> HubSection.TILES
            feature.id in TOOL_IDS -> HubSection.TOOLS
            else -> HubSection.TWEAKS
        }

    fun tweakFilterFor(feature: Feature): TweakFilter =
        when (feature.id) {
            "Always on Display",
            "Text and animations",
            "Lock screen clock",
            "Dynamic night light",
            "Statusbar icons",
            "back_gesture",
            -> TweakFilter.DISPLAY

            "Network download rate limit",
            "Mobile data always on",
            "Stay on weak Wi-Fi",
            "SIM names",
            -> TweakFilter.NETWORK

            else -> TweakFilter.SYSTEM
        }

    fun conciseTitle(featureId: String, fallback: String): String =
        when (featureId) {
            "Statusbar icons" -> "Status bar icons"
            "Text and animations" -> "Scale and animations"
            "Always on Display" -> "Always on display"
            "Lock screen clock" -> "Lock screen clock"
            "Dynamic night light" -> "Dynamic night light"
            "Network download rate limit" -> "Download rate limit"
            "Mobile data always on" -> "Mobile data always on"
            "Stay on weak Wi-Fi" -> "Stay on weak Wi-Fi"
            "SIM names" -> "SIM labels"
            "Disable safe volume warning" -> "Safe volume warning"
            "Notification snoozing" -> "Notification snoozing"
            "Shut-Up!" -> "Shut-up mode"
            "Lockdown mode" -> "Lockdown mode"
            "Quick settings tiles" -> "Quick settings manager"
            "LiveWallpaper" -> "Live wallpaper"
            "Daily Wallpaper" -> "Daily wallpaper"
            "Maps power saving mode" -> "Maps power saving"
            else -> fallback.replaceFirstChar { it.uppercase() }
        }

    fun shortTierBadge(feature: Feature): String? =
        when {
            "SHIZUKU" in feature.permissionKeys -> "Shizuku"
            "WRITE_SECURE_SETTINGS" in feature.permissionKeys -> "Secure settings"
            "NOTIFICATION_LISTENER" in feature.permissionKeys -> "Notifications"
            "DEVICE_ADMIN" in feature.permissionKeys -> "Device admin"
            else -> null
        }
}
