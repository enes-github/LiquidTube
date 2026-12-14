package com.enes.liquidtube.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How much a side fades (0..1): only where there is more to scroll to. */
fun edgeFadeAmount(canScroll: Boolean): Float = if (canScroll) 1f else 0f

/**
 * Fades a horizontally scrolling row out at an end where more is hidden, to hint that it scrolls. Read while drawing
 * (no recomposition when scrolling); an end with nothing more stays sharp.
 */
fun Modifier.edgeFade(state: LazyListState, width: Dp = 20.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = width.toPx().coerceAtMost(size.width / 3f)
        val start = edgeFadeAmount(state.canScrollBackward)
        val end = edgeFadeAmount(state.canScrollForward)
        if (start > 0f) drawRect(
            Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 1f - start), Color.Black), startX = 0f, endX = w),
            size = size.copy(width = w), blendMode = BlendMode.DstIn,
        )
        if (end > 0f) drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Color.Black.copy(alpha = 1f - end)), startX = size.width - w, endX = size.width),
            topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f), size = size.copy(width = w), blendMode = BlendMode.DstIn,
        )
    }
