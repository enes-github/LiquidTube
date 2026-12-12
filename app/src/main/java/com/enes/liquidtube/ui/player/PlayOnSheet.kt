package com.enes.liquidtube.ui.player

import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.liquidtube.playback.cast.Cast
import com.enes.liquidtube.sync.RemoteDevice
import com.enes.liquidtube.sync.RemoteSeek
import com.enes.liquidtube.sync.ServerSync
import com.enes.liquidtube.sync.rememberServerSync
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.serialization.json.JsonPrimitive

/** What the sound comes out of on this phone right now. */
private fun outputName(context: Context): String {
    val outputs = context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val external = outputs.firstOrNull {
        it.type in setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
        )
    }
    return external?.productName?.toString() ?: tr("Speaker", "Hoparlör")
}

@Composable
private fun Section(title: String, badge: String? = null) {
    val c = AppTheme.colors
    Row(Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = c.secondaryLabel)
        if (badge != null) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(c.accent.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                Text(badge, color = c.accent, style = AppTheme.type.caption2.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun Target(
    icon: ImageVector, title: String, subtitle: String?, selected: Boolean,
    busy: Boolean = false, expanded: Boolean? = null, onClick: () -> Unit,
) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (selected) c.accent else c.fill), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (selected) Color.White else c.label, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.body, color = c.label, maxLines = 1)
            if (subtitle != null) Text(subtitle, style = AppTheme.type.footnote, color = if (selected) c.accent else c.secondaryLabel, maxLines = 2)
        }
        when {
            busy -> CircularProgressIndicator(color = c.secondaryLabel, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            expanded != null -> Icon(Icons.Rounded.ExpandMore, null, tint = c.tertiaryLabel, modifier = Modifier.size(22.dp).rotate(if (expanded) 180f else 0f))
            selected -> Icon(Icons.Rounded.Check, null, tint = c.accent, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.padding(horizontal = 14.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(AppTheme.colors.fill.copy(alpha = 0.18f)).animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f)),
    ) { content() }
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        modifier.height(42.dp).bounceClick(onClick = onClick).clip(RoundedCornerShape(14.dp)).background(c.fill),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.label,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 14.dp),
        )
    }
}

@Composable
private fun Control(icon: ImageVector, label: String, size: Int, onClick: () -> Unit) {
    Icon(icon, label, tint = AppTheme.colors.label, modifier = Modifier.bounceClick(pressedScale = 0.8f, onClick = onClick).padding(8.dp).size(size.dp))
}

/** A web player signed in to your account: tap to open its controls. */
@Composable
private fun WebDevice(sync: ServerSync, device: RemoteDevice, controlled: Boolean, currentId: String?, currentTitle: String?, only: Boolean, onDismiss: () -> Unit) {
    val state = device.state
    // One card open by default, so every device is in sight.
    var open by remember(device.id) { mutableStateOf(controlled || only) }
    Card {
        Target(
            Icons.Rounded.Laptop, device.name,
            when {
                state == null -> tr("Nothing playing", "Bir şey çalmıyor")
                controlled -> tr("Controlling · ", "Kontrol ediliyor · ") + state.song.title
                else -> (if (state.playing) "▶ " else "") + state.song.title + " · " + state.song.artists
            },
            selected = controlled, expanded = open,
        ) { open = !open }
        if (open) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state != null) {
                    RemoteSeek(state, sync.positionOf(device)) { sync.command(device.id, "seek") { put("positionMs", JsonPrimitive(it)) } }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        val episode = state.song.episode
                        fun jump(ms: Long) = sync.command(device.id, "seek") { put("positionMs", JsonPrimitive((sync.positionOf(device) + ms).coerceAtLeast(0))) }
                        if (episode) Control(Icons.Rounded.Replay, tr("Back 15 seconds", "15 saniye geri") + " 15", 30) { jump(-15_000) }
                        else Control(Icons.Rounded.SkipPrevious, tr("Previous", "Önceki"), 30) { sync.command(device.id, "previous") }
                        Control(
                            if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (state.playing) tr("Pause", "Duraklat") else tr("Play", "Çal"), 40,
                        ) { sync.command(device.id, if (state.playing) "pause" else "play") }
                        if (episode) Control(Icons.Rounded.Forward30, tr("Forward 30 seconds", "30 saniye ileri"), 30) { jump(30_000) }
                        else Control(Icons.Rounded.SkipNext, tr("Next", "Sonraki"), 30) { sync.command(device.id, "next") }
                    }
                    RemoteVolume(device.id, state.volume) { sync.command(device.id, "volume") { put("volume", JsonPrimitive(it)) } }
                }
                if (state != null) {
                    Pill(tr("Play “%s” here", "“%1\$s” burada çalsın").format(state.song.title), Modifier.fillMaxWidth()) { sync.continueFrom(device); onDismiss() }
                }
                if (currentTitle != null && currentId != state?.song?.id) {
                    Pill(tr("Play “%s” on %s", "“%1\$s” %2\$s üzerinde çalsın").format(currentTitle, device.name), Modifier.fillMaxWidth()) { sync.playOn(device); onDismiss() }
                }
            }
        }
    }
}

/**
 * "Play On": one place for where the music goes. This phone's output (speaker, headphones,
 * Bluetooth), your web players with full remote control, and Cast speakers or TVs.
 */
@Composable
internal fun PlayOnSheet(currentId: String?, onDismiss: () -> Unit, openPhoneOutputs: (() -> Unit)? = null) {
    val context = LocalContext.current
    val casts by Cast.devices.collectAsStateWithLifecycle()
    val castingTo by Cast.castingTo.collectAsStateWithLifecycle()
    val connecting by Cast.connecting.collectAsStateWithLifecycle()
    val sync = rememberServerSync()
    val status by sync.status.collectAsStateWithLifecycle()
    val devices by sync.devices.collectAsStateWithLifecycle()
    val connected by sync.connected.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (!sync.connected.value) sync.reconnect() }
    val controlled by sync.remote.collectAsStateWithLifecycle()
    val c = AppTheme.colors
    val currentTitle = com.enes.liquidtube.playback.LocalPlayerConnection.current?.current?.collectAsStateWithLifecycle()?.value
        ?.takeUnless { com.enes.liquidtube.data.LocalMusic.isLocal(it.id) }?.title
    var shown by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        Cast.scan(context, true)
        onDispose { Cast.scan(context, false) }
    }
    LaunchedEffect(Unit) { shown = true }

    // Not a dialog: a panel that unfolds from the button or mini player that opened it.
    val density = LocalDensity.current
    val screen = LocalConfiguration.current
    var origin by remember { mutableStateOf(TransformOrigin(0.5f, 1f)) }
    val position = remember(density) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val margin = with(density) { 12.dp.roundToPx() }
                val gap = with(density) { 8.dp.roundToPx() }
                val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(margin, maxOf(margin, windowSize.width - popupContentSize.width - margin))
                val above = anchorBounds.top - gap - popupContentSize.height
                val below = anchorBounds.bottom + gap
                val y = when {
                    above >= margin -> above
                    below + popupContentSize.height <= windowSize.height - margin -> below
                    else -> maxOf(margin, windowSize.height - popupContentSize.height - margin)
                }
                origin = TransformOrigin(
                    ((anchorBounds.center.x - x).toFloat() / popupContentSize.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                    if (anchorBounds.center.y > y + popupContentSize.height / 2) 1f else 0f,
                )
                return IntOffset(x, y)
            }
        }
    }
    val grow by animateFloatAsState(if (shown) 1f else 0f, spring(dampingRatio = 0.78f, stiffness = 360f), label = "grow")

    Popup(popupPositionProvider = position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Column(
            Modifier
                .graphicsLayer {
                    transformOrigin = origin
                    scaleX = 0.25f + 0.75f * grow
                    scaleY = 0.08f + 0.92f * grow
                    alpha = (grow * 2.5f).coerceIn(0f, 1f)
                }
                .width(minOf(screen.screenWidthDp - 24, 420).dp)
                .heightIn(max = (screen.screenHeightDp * 0.66f).dp)
                .shadow(28.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp)).background(c.elevated)
                .border(0.8.dp, c.separator, RoundedCornerShape(28.dp))
                .verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
        ) {
                    Text(tr("Play On", "Şurada Çal"), style = AppTheme.type.title3, color = c.label, modifier = Modifier.padding(start = 22.dp, top = 16.dp))

                    Section(tr("THIS PHONE", "BU TELEFON"))
                    Card {
                        val here = castingTo == null && controlled == null
                        Target(Icons.Rounded.PhoneAndroid, tr("This Phone", "Bu Telefon"), outputName(context) + " · " + tr("tap to change output", "çıkışı değiştirmek için dokunun"), here) {
                            if (castingTo != null) Cast.stop(context)
                            else if (controlled != null) sync.release()
                            else if (openPhoneOutputs != null) openPhoneOutputs()
                            else openOutputSwitcher(context)
                            onDismiss()
                        }
                    }

                    Section(tr("WEB PLAYERS", "WEB OYNATICILAR"))
                    if (devices.isEmpty()) {
                        Card {
                            Target(
                                Icons.Rounded.Laptop,
                                if (status.signedIn && !connected) tr("Connecting…", "Bağlanılıyor…") else if (status.signedIn) tr("None online", "Çevrimiçi yok") else tr("Sign in to control the web player", "Web oynatıcıyı yönetmek için giriş yapın"),
                                if (status.signedIn) tr("Open yilansoft.com/liquidtube/webplayer", "yilansoft.com/liquidtube/webplayer'ı açın")
                                else tr("Settings → YılanSoft Account", "Ayarlar → YılanSoft Hesabı"),
                                selected = false,
                            ) {}
                        }
                    }
                    devices.forEach { device -> WebDevice(sync, device, controlled?.id == device.id, currentId, currentTitle, devices.size == 1, onDismiss) }
                    sync.elsewhere(currentId)?.let { from ->
                        Card {
                            Target(Icons.Rounded.History, tr("Continue Listening", "Dinlemeye Devam Et"), from.songs[from.index].title + " · " + from.name, selected = false) {
                                sync.resume(from)
                                onDismiss()
                            }
                        }
                    }

                    Section(tr("SPEAKERS & TVS", "HOPARLÖRLER VE TV'LER"), "BETA")
                    if (casts.isEmpty() && castingTo == null) {
                        Card { Target(Icons.Rounded.Cast, tr("Looking for Cast devices…", "Cast cihazları aranıyor…"), tr("On the same Wi-Fi", "Aynı Wi-Fi'da"), selected = false, busy = true) {} }
                    }
                    casts.forEach { device ->
                        val active = castingTo == device.name
                        Card {
                            Target(
                                if (active) Icons.Rounded.CastConnected else Icons.Rounded.Cast, device.name,
                                if (active) tr("Playing here", "Burada çalıyor") else device.description?.takeIf { it.isNotBlank() },
                                selected = active, busy = connecting && !active && castingTo == null,
                            ) {
                                if (!active) Cast.select(context, device)
                                onDismiss()
                            }
                        }
                    }
                    if (castingTo != null) {
                        Pill(tr("Stop Casting", "Yayını Durdur"), Modifier.padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth()) {
                            Cast.stop(context)
                            onDismiss()
                        }
                    }
        }
    }
}

/** The other player's volume: sent when the finger lifts, so a drag isn't a flood of commands. */
@Composable
private fun RemoteVolume(device: String, reported: Int, send: (Int) -> Unit) {
    // Holds the chosen value until the other device reports a new one.
    var dragged by remember(device, reported) { mutableStateOf<Float?>(null) }
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, tr("Volume", "Ses Düzeyi"), tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        androidx.compose.material3.Slider(
            value = dragged ?: reported.toFloat(), onValueChange = { dragged = it }, valueRange = 0f..100f,
            onValueChangeFinished = { dragged?.let { send(it.toInt()) } },
            colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = c.label, activeTrackColor = c.label, inactiveTrackColor = c.fill),
            modifier = Modifier.weight(1f),
        )
    }
}
