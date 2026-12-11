package com.sameerasw.essentials.ui.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/**
 * Subtle, grounded Material 3 transitions with restrained predictive back motion
 * (no vertical rubber-band pull, minimal shrink, crisp fade).
 */
object AppNavTransitions {
    private enum class UnderlayMode { None, Pop, Predictive }

    @Volatile
    private var underlayMode = UnderlayMode.None

    fun push(): ContentTransform {
        underlayMode = UnderlayMode.None
        return (
            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 10 } +
                fadeIn(tween(180))
        ) togetherWith (
            scaleOut(tween(220, easing = FastOutSlowInEasing), targetScale = 0.97f) +
                fadeOut(tween(140))
        )
    }

    fun paneFade(): ContentTransform {
        underlayMode = UnderlayMode.None
        return ContentTransform(
            targetContentEnter = fadeIn(tween(160)),
            initialContentExit = fadeOut(tween(160)),
            sizeTransform = null,
        )
    }

    fun pop(): ContentTransform {
        underlayMode = UnderlayMode.Pop
        return ContentTransform(
            targetContentEnter =
                scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = UNDERLAY_SCALE) +
                    fadeIn(tween(180)),
            initialContentExit =
                slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 6 } +
                    fadeOut(tween(160)),
            targetContentZIndex = -1f,
            sizeTransform = null,
        )
    }

    const val BACK_THRESHOLD = 0.05f
    const val GESTURE_PHASE = 0.8f
    val thresholdProgress = BACK_THRESHOLD * GESTURE_PHASE

    const val UNDERLAY_SCALE = 0.96f
    const val UNDERLAY_SHIFT = 0.04f
    const val UNDERLAY_CORNER = 14f
    const val VERTICAL_MAX = 0f
    const val UNDERLAY_VERTICAL_RATIO = 0f

    fun verticalElastic(dragFraction: Float): Float = 0f

    val elasticSlide = Easing { t -> (t * 0.25f).coerceIn(0f, 1f) }

    val gestureScale = Easing { t -> (t * 0.35f).coerceIn(0f, 1f) }

    fun commitFade(u: Float): Float {
        val c = ((u - 0.35f) / 0.65f).coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    @Volatile
    private var releasedAt = -1f

    private fun afterRelease(t: Float, during: (Float) -> Float): Float {
        val p = releasedAt
        if (p < 0f || t <= p || p >= 1f) return during(t)
        val from = during(p)
        val u = ((t - p) / (1f - p)).coerceIn(0f, 1f)
        return from + (1f - from) * FastOutSlowInEasing.transform(u)
    }

    fun releaseAware(base: Easing): Easing =
        Easing { t ->
            if (underlayMode != UnderlayMode.Predictive) {
                base.transform(t)
            } else {
                afterRelease(t) { base.transform(it * GESTURE_PHASE) }
            }
        }

    private val gentleGesture = Easing { t ->
        afterRelease(t) {
            val x = (it * GESTURE_PHASE).coerceIn(0f, 1f)
            0.08f * x
        }
    }

    private val gentleScale = Easing { t ->
        afterRelease(t) {
            val x = (it * GESTURE_PHASE).coerceIn(0f, 1f)
            0.45f * x
        }
    }

    private val predictiveFade = Easing { t ->
        val p = releasedAt
        if (p < 0f || t <= p || p >= 1f) {
            0f
        } else {
            val u = ((t - p) / (1f - p)).coerceIn(0f, 1f)
            u * u * (3f - 2f * u)
        }
    }

    @Composable
    fun TrackPredictiveBackRelease() {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher ?: return
        LaunchedEffect(dispatcher) {
            var lastProgress = 0f
            var inGesture = false
            dispatcher.transitionState.collect { state ->
                if (state is NavigationEventTransitionState.InProgress) {
                    if (!inGesture) releasedAt = -1f
                    inGesture = true
                    lastProgress = state.latestEvent.progress
                } else if (inGesture) {
                    inGesture = false
                    releasedAt = lastProgress
                }
            }
        }
    }

    fun predictivePop(
        @NavigationEvent.SwipeEdge swipeEdge: Int,
    ): ContentTransform {
        underlayMode = UnderlayMode.Predictive
        val direction = if (swipeEdge == NavigationEvent.EDGE_RIGHT) -1 else 1
        return ContentTransform(
            targetContentEnter =
                scaleIn(tween(240, easing = gentleScale), initialScale = UNDERLAY_SCALE) +
                    slideInHorizontally(tween(240, easing = gentleScale)) { -direction * (it * UNDERLAY_SHIFT).toInt() },
            initialContentExit =
                slideOutHorizontally(tween(240, easing = gentleGesture)) { direction * (it / 3) } +
                    scaleOut(tween(240, easing = gentleScale), targetScale = 0.94f) +
                    fadeOut(tween(240, easing = predictiveFade)),
            targetContentZIndex = -1f,
            sizeTransform = null,
        )
    }

    fun <T : Any> predictiveBackDecorator(): NavEntryDecorator<T> =
        NavEntryDecorator { entry ->
            val scope = LocalNavAnimatedContentScope.current
            val corner by scope.transition.animateFloat(
                transitionSpec = {
                    when (underlayMode) {
                        UnderlayMode.Predictive -> tween(240, easing = gentleScale)
                        else -> tween(200, easing = FastOutSlowInEasing)
                    }
                },
                label = "underlayCorner",
            ) { state ->
                if (state == EnterExitState.PreEnter && underlayMode != UnderlayMode.None) UNDERLAY_CORNER else 0f
            }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (corner > 0.5f) {
                                shape = RoundedCornerShape(corner.dp)
                                clip = true
                            }
                        },
            ) {
                entry.Content()
            }
        }
}
