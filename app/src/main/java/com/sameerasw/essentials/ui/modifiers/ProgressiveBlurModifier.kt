package com.sameerasw.essentials.ui.modifiers

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class BlurDirection {
    TOP,
    BOTTOM,
}

/**
 * Blur disabled globally in Essentials Lite for zero-jank frame pacing.
 */
fun Modifier.progressiveBlur(
    blurRadius: Float,
    height: Float,
    direction: BlurDirection = BlurDirection.TOP,
    showGradientOverlay: Boolean = true,
    edgeTreatment: BlurredEdgeTreatment = BlurredEdgeTreatment.Rectangle,
): Modifier = this

/**
 * Blur disabled globally in Essentials Lite for zero-jank frame pacing.
 */
fun Modifier.progressiveBlur(
    maxRadius: Dp = 24.dp,
    direction: BlurDirection = BlurDirection.TOP,
    showGradientOverlay: Boolean = false,
    edgeTreatment: BlurredEdgeTreatment = BlurredEdgeTreatment.Rectangle,
): Modifier = this
