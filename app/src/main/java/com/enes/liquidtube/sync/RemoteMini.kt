package com.enes.liquidtube.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.liquidtube.ui.components.Artwork
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.delay

/** The other device this phone is controlling right now, if any. */
@Composable
fun controlledDevice(): RemoteDevice? {
    val sync = rememberServerSync()
    val remote by sync.remote.collectAsStateWithLifecycle()
    return remote
}

/** What the mini player shows while another device is playing: that device's song and controls. */
@Composable
fun RemoteMiniContent(device: RemoteDevice, compact: Boolean) {
    val sync = rememberServerSync()
    val state = device.state ?: return
    val c = AppTheme.colors
    var position by remember { mutableLongStateOf(sync.positionOf(device)) }
    LaunchedEffect(device) {
        while (true) {
            position = sync.positionOf(device)
            delay(500)
        }
    }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Artwork(com.enes.liquidtube.playback.knownCover(state.song), Modifier.size(if (compact) 40.dp else 44.dp), corner = if (compact) 20.dp else 10.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(state.song.title, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val others by sync.devices.collectAsStateWithLifecycle()
                val more = others.count { it.id != device.id && it.state?.playing == true }
                Text(tr("Controlling ", "Kontrol: ") + device.name + if (more > 0) "  +$more" else "", style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MiniAction(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (state.playing) tr("Pause", "Duraklat") else tr("Play", "Çal"), 32) {
                sync.command(device.id, if (state.playing) "pause" else "play")
            }
            if (!compact) {
                MiniAction(Icons.Rounded.FastForward, tr("Next", "Sonraki"), 28) { sync.command(device.id, "next") }
                MiniAction(Icons.Rounded.Close, tr("Back to this phone", "Bu telefona dön"), 20) { sync.release() }
            }
        }
        // How far along the other device is.
        if (!compact && state.durationMs > 0) {
            Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp).fillMaxWidth().height(2.dp).clip(CircleShape).background(c.separator)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((position.toFloat() / state.durationMs).coerceIn(0f, 1f)).background(c.accent))
            }
        }
    }
}

@Composable
private fun MiniAction(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, size: Int, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).bounceClick(pressedScale = 0.8f, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = AppTheme.colors.label, modifier = Modifier.size(size.dp))
    }
}

