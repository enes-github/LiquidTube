package com.enes.liquidtube.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import coil3.compose.AsyncImage
import com.enes.liquidtube.ui.theme.AppTheme

/**
 * A square genre / station tile: a currently-popular artist portrait rendered as a duotone — the
 * photo is desaturated and the tile's gradient is multiplied over it, so every tile keeps its
 * colour identity while showing a real face. Falls back to the plain gradient + icon until (or
 * unless) a portrait loads.
 */
@Composable
fun DuotoneTile(
    name: String,
    colors: List<Color>,
    icon: ImageVector,
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val gray = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    Box(
        modifier
            .aspectRatio(1f)
            .pressMenu(onClick = onClick, menu = null)
            .clip(RoundedCornerShape(16.dp))
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(Brush.linearGradient(colors)),
    ) {
        if (artworkUrl != null) {
            AsyncImage(
                artworkUrl, null,
                contentScale = ContentScale.Crop,
                colorFilter = gray,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.linearGradient(colors), blendMode = BlendMode.Multiply)
                    },
            )
        } else {
            Icon(
                icon, null,
                tint = Color.White.copy(alpha = 0.22f),
                modifier = Modifier.size(96.dp).align(Alignment.TopEnd).offset(x = 14.dp, y = (-10).dp),
            )
        }
        // Deepens toward the bottom so the name stays legible, even on pale tiles (mint, yellow).
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.42f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f)),
            ),
        )
        Text(
            name,
            style = AppTheme.type.headline.copy(
                shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), blurRadius = 8f),
            ),
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
        )
    }
}
