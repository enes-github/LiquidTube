package com.enes.liquidtube.ui.help

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.ui.theme.AppTheme

/**
 * Pictures of a screen drifting past, one after another and round again. Only to look at: touching
 * them does nothing, so a thumb scrolling the page is never caught by them.
 */
@Composable
fun DriftingPictures(@DrawableRes images: List<Int>, modifier: Modifier = Modifier, height: Dp = 380.dp) {
    val state = rememberLazyListState()
    val speed = with(LocalDensity.current) { 34.dp.toPx() }
    // Drifts only while it can be seen (the app in front, its page on screen): a still screen asks for no frames.
    val allowed = com.enes.liquidtube.ui.components.animationsAllowed()
    LaunchedEffect(allowed) {
        if (!allowed) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            state.scrollBy((now - last) / 1_000_000_000f * speed)
            last = now
        }
    }
    Box(modifier.fillMaxWidth().pointerInput(Unit) {}) {
        LazyRow(
            state = state, userScrollEnabled = false,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().height(height),
        ) {
            items(Int.MAX_VALUE) { i ->
                val shape = RoundedCornerShape(22.dp)
                Image(
                    painterResource(images[i % images.size]), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.height(height).aspectRatio(540f / 925f).clip(shape).border(1.dp, AppTheme.colors.separator, shape),
                )
            }
        }
    }
}
