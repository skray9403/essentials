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
 * Enforces the Tier 1 + Tier 2 zero-stutter scope for Essentials Lite.
 * Excludes all AccessibilityService and persistent overlay features.
 */
object LiteFeaturePolicy {
    enum class HubSection {
        TWEAKS,
        TILES,
        TOOLS,
    }

    enum class TweakFilter(val label: String) {
        ALL("All"),
        SYSTEM("System"),
        DISPLAY("Display"),
        NETWORK("Network"),
        POWER("Power"),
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
            // Hard-deleted modules (user requested)
            "Automations",
            "Modes",
            "Watch",
            "Calendar Sync",
            "Lock from Watch",
            "Watch Controls",
            "Watchface",
            "Complications",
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
        )

    private val EXCLUDED_PERMISSIONS: Set<String> =
        setOf(
            "ACCESSIBILITY",
            "DRAW_OVERLAYS",
        )

    private val TILE_IDS: Set<String> =
        setOf(
            "Quick settings tiles",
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

    private val TOOL_IDS: Set<String> =
        setOf(
            "Watermark",
            "Daily Wallpaper",
            "LiveWallpaper",
            "Caffeinate",
            "Location reached",
            "Freeze",
            "App Ops",
            "App updates",
            "Activity launcher",
            "Link actions",
            "Flashlight",
            "System Keyboard",
            "Watch",
            "Calendar Sync",
            "Lock from Watch",
            "Watch Controls",
            "Watchface",
            "Complications",
            "Watch eSIM Installer",
            "Sync sound mode",
            "Sync location reached status",
            "Batteries",
            "L",
            "Flashlight pulse",
            "Call vibrations",
            "Hilight",
            "Hilight notifications",
            "Hilight live progress",
            "Snooze system notifications",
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
            feature.id in TOOL_IDS || feature.parentFeatureId == "Watch" -> HubSection.TOOLS
            else -> HubSection.TWEAKS
        }

    fun tweakFilterFor(feature: Feature): TweakFilter =
        when (feature.id) {
            "Always on Display",
            "Text and animations",
            "Screen refresh rate",
            "Lock screen clock",
            "Dynamic night light",
            "Statusbar icons",
            "back_gesture",
            -> TweakFilter.DISPLAY

            "Network download rate limit",
            "Mobile data always on",
            "Wireless display certification",
            "Stay on weak Wi-Fi",
            "SIM names",
            -> TweakFilter.NETWORK

            "Power and Battery",
            "Standby apps",
            "Freeze",
            "Shut-Up!",
            "Lockdown mode",
            -> TweakFilter.POWER

            else -> TweakFilter.SYSTEM
        }

    /**
     * Crisp sentence-case labels following UX Writing & Stop Describing UI rules.
     */
    fun conciseTitle(featureId: String, fallback: String): String =
        when (featureId) {
            "Statusbar icons" -> "Status bar icons"
            "Text and animations" -> "Scale and animations"
            "Always on Display" -> "Always on display"
            "Screen refresh rate" -> "Screen refresh rate"
            "Lock screen clock" -> "Lock screen clock"
            "Dynamic night light" -> "Dynamic night light"
            "Power and Battery" -> "Power saving"
            "Standby apps" -> "Standby apps"
            "Network download rate limit" -> "Download rate limit"
            "Mobile data always on" -> "Mobile data always on"
            "Wireless display certification" -> "Wireless display options"
            "Stay on weak Wi-Fi" -> "Stay on weak Wi-Fi"
            "SIM names" -> "SIM labels"
            "Disable safe volume warning" -> "Safe volume warning"
            "Notification snoozing" -> "Notification snoozing"
            "Shut-Up!" -> "Shut-up mode"
            "Lockdown mode" -> "Lockdown mode"
            "Quick settings tiles" -> "Quick settings manager"
            "UI Blur tile" -> "UI blur"
            "AOD tile" -> "Always on display"
            "Mono Audio tile" -> "Mono audio"
            "Adaptive Brightness tile" -> "Adaptive brightness"
            "Private DNS tile" -> "Private DNS"
            "USB Debugging tile" -> "USB debugging"
            "Developer Options tile" -> "Developer options"
            "Charge optimization tile" -> "Charge optimization"
            "Sound mode tile" -> "Sound mode"
            "Location reached" -> "Arrival alert"
            "L" -> "Live updates"
            "LiveWallpaper" -> "Live wallpaper"
            "Daily Wallpaper" -> "Daily wallpaper"
            "Maps power saving mode" -> "Maps power saving"
            "System Keyboard" -> "Keyboard"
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
