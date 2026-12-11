package com.sameerasw.essentials.ui.modifiers

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier

/**
 * Scroll motion blur disabled globally in Essentials Lite for zero-jank frame pacing.
 */
fun Modifier.scrollMotionBlur(
    scrollState: ScrollState,
    enabled: Boolean = true,
    isHorizontal: Boolean = false,
): Modifier = this

fun Modifier.scrollMotionBlur(
    lazyListState: LazyListState,
    enabled: Boolean = true,
    isHorizontal: Boolean = false,
): Modifier = this

fun Modifier.scrollMotionBlur(
    gridState: LazyGridState,
    enabled: Boolean = true,
): Modifier = this

fun Modifier.scrollMotionBlur(
    pagerState: PagerState,
    enabled: Boolean = true,
): Modifier = this
