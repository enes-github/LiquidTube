package com.enes.liquidtube.ui.components

import androidx.compose.foundation.background
import com.enes.liquidtube.ui.theme.upperInApp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

private val AvatarColors = listOf(
    listOf(Color(0xFFFF5E62), Color(0xFFD7263D)),
    listOf(Color(0xFF4FACFE), Color(0xFF2B5BD7)),
    listOf(Color(0xFFFF6CAB), Color(0xFFB33AA8)),
    listOf(Color(0xFF43E97B), Color(0xFF1E9E63)),
    listOf(Color(0xFFB27CFF), Color(0xFF5B3CC4)),
    listOf(Color(0xFFFFB347), Color(0xFFE5532D)),
    listOf(Color(0xFF38D5E8), Color(0xFF1B8FA8)),
    listOf(Color(0xFF7F7FD5), Color(0xFF5B6CC4)),
)

/** A person's round picture: their first letter on a colour that is always the same for that name, as on the account page. */
@Composable
fun Avatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    val colors = remember(name) { AvatarColors[(name.lowercase().hashCode() and 0x7fffffff) % AvatarColors.size] }
    Box(modifier.size(size).clip(CircleShape).background(Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
        Text(name.trim().firstOrNull()?.toString()?.upperInApp() ?: "?", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.46f).sp)
    }
}

/** Overlapping avatars, with a ring in [ring] colour so each reads on top of the next; "+2" when there are more than [max]. */
@Composable
fun AvatarStack(names: List<String>, size: Dp, ring: Color, modifier: Modifier = Modifier, max: Int = 3) {
    if (names.isEmpty()) return
    val shown = names.take(max)
    val more = names.size - shown.size
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(-(size * 0.32f)), verticalAlignment = Alignment.CenterVertically) {
        shown.forEach { Avatar(it, size, Modifier.border(2.dp, ring, CircleShape)) }
        if (more > 0) {
            Box(Modifier.size(size).clip(CircleShape).border(2.dp, ring, CircleShape).background(Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
                Text("+$more", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.38f).sp)
            }
        }
    }
}

/** A playlist's cover: a 2×2 of its songs' covers, one cover for a few songs, a note for none. */
@Composable
fun PlaylistCover(covers: List<String>, modifier: Modifier = Modifier, corner: Dp = 14.dp) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier.clip(shape).background(Brush.linearGradient(listOf(Color(0xFF4FACFE), Color(0xFF2B5BD7)))),
        contentAlignment = Alignment.Center,
    ) {
        when {
            covers.size >= 4 -> Column(Modifier.fillMaxSize()) {
                covers.take(4).chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f)) { pair.forEach { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize()) } }
                }
            }
            covers.isNotEmpty() -> AsyncImage(covers.first(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else -> Icon(Icons.Rounded.QueueMusic, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(44.dp))
        }
    }
}
