package com.enes.liquidtube.ui.help

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr

// The demos are drawn like the app itself: the glass mini player, song rows, the queue,
// lyrics, the menu and the tab bar, with the welcome tour's fingertip.

/** A 0..1 clock that loops. */
@Composable
private fun loop(duration: Int = 3000): Float {
    val p by rememberInfiniteTransition(label = "demo").animateFloat(
        0f, 1f, infiniteRepeatable(tween(duration, easing = LinearEasing), RepeatMode.Restart), label = "p",
    )
    return p
}

private fun ramp(p: Float, from: Float, to: Float) = FastOutSlowInEasing.transform(((p - from) / (to - from)).coerceIn(0f, 1f))

@Composable
private fun Finger(x: Float, y: Float, visible: Boolean, pressed: Float = 0f) {
    Box(
        Modifier.offset(x.dp, y.dp).size(40.dp).alpha(if (visible) 1f else 0f)
            .graphicsLayer { val s = 1f - 0.18f * pressed; scaleX = s; scaleY = s }
            .clip(CircleShape).background(AppTheme.colors.label.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(19.dp).clip(CircleShape).background(AppTheme.colors.label.copy(alpha = 0.55f))) }
}

@Composable
private fun Cover(size: Int, a: Color, b: Color, corner: Int = 8) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(corner.dp)).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size((size * 0.5f).dp))
    }
}

private val covers = listOf(
    Color(0xFFFF6A80) to Color(0xFFB3123A), Color(0xFF5FD4F4) to Color(0xFF3B5BDB),
    Color(0xFFFFCC00) to Color(0xFFFF7A00), Color(0xFFBF5AF2) to Color(0xFF5E2CA5),
)
private val titles = listOf("Midnight Drive", "Paper Lanterns", "Golden Hour", "Violet Sky")
private val artists = listOf("Nova", "The Harbors", "Sunday Club", "Aria Lane")

@Composable
private fun SongRow(i: Int, modifier: Modifier = Modifier, trailing: ImageVector = Icons.Rounded.MoreHoriz, solid: Boolean = false) {
    val c = AppTheme.colors
    Row(
        modifier.fillMaxWidth().height(48.dp).background(if (solid) c.elevated else c.background).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(36, covers[i].first, covers[i].second, 6)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(titles[i], style = AppTheme.type.subhead.copy(fontWeight = FontWeight.Medium), color = c.label, maxLines = 1)
            Text(artists[i], style = AppTheme.type.caption, color = c.secondaryLabel, maxLines = 1)
        }
        Icon(trailing, null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
    }
}

/** The floating glass capsule, as it looks above the tab bar. */
@Composable
private fun Glass(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = AppTheme.colors
    Box(
        modifier.shadow(14.dp, CircleShape).clip(CircleShape)
            .background(if (c.isDark) Color(0xFF2C2C30) else Color(0xFFF4F4F6))
            .border(1.dp, Color.White.copy(alpha = if (c.isDark) 0.13f else 0.6f), CircleShape),
        content = content,
    )
}

@Composable
private fun MiniPlayerDemo() {
    val c = AppTheme.colors
    val p = loop(3200)
    val slide = ramp(p, 0.22f, 0.5f)
    val next = p >= 0.5f
    val i = if (next) 1 else 0
    val shift = if (next) 90f * (1 - ramp(p, 0.5f, 0.66f)) else -150f * slide
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Glass(Modifier.width(280.dp).height(58.dp)) {
            Row(
                Modifier.fillMaxSize().padding(start = 8.dp, end = 14.dp).graphicsLayer { translationX = shift.dp.toPx(); alpha = 1f - kotlin.math.abs(shift) / 160f },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(42, covers[i].first, covers[i].second, 10)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(titles[i], style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = c.label, maxLines = 1)
                    Text(artists[i], style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1)
                }
                Icon(Icons.Rounded.PlayArrow, null, tint = c.label, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Rounded.FastForward, null, tint = c.label, modifier = Modifier.size(26.dp))
            }
        }
    }
    Finger(180f - 130f * slide, 55f, p in 0.1f..0.55f, if (p in 0.18f..0.5f) 1f else 0f)
}

@Composable
private fun CloseDemo() {
    val c = AppTheme.colors
    val p = loop()
    val pull = ramp(p, 0.25f, 0.65f)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.padding(top = 14.dp).width(190.dp).height(160.dp).graphicsLayer { translationY = (110f * pull).dp.toPx() }
                .clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(covers[0].second, Color(0xFF1A0A10)))),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.padding(top = 8.dp).width(34.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))
            Spacer(Modifier.height(12.dp))
            Cover(74, covers[0].first, covers[0].second, 12)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FastRewind, null, tint = Color.White, modifier = Modifier.size(24.dp))
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(32.dp))
                Icon(Icons.Rounded.FastForward, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }
    Finger(140f, 14f + 110f * pull, p in 0.12f..0.7f, if (p in 0.2f..0.65f) 1f else 0f)
}

/** Swiping a song: right adds it to the queue (green), in the queue it removes (red). */
@Composable
private fun SwipeRowDemo(remove: Boolean) {
    val p = loop()
    val go = ramp(p, 0.22f, 0.52f)
    val back = ramp(p, 0.68f, 0.82f)
    val x = (if (remove) -1f else 1f) * 96f * (go - back)
    Column(Modifier.fillMaxSize().padding(top = 13.dp)) {
        SongRow(0)
        Box(Modifier.fillMaxWidth().height(48.dp).background(if (remove) Color(0xFFFF453A) else Color(0xFF30D158))) {
            Icon(
                if (remove) Icons.Rounded.Delete else Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = Color.White,
                modifier = Modifier.align(if (remove) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 30.dp).size(24.dp),
            )
            SongRow(1, Modifier.graphicsLayer { translationX = x.dp.toPx() }, trailing = if (remove) Icons.Rounded.DragHandle else Icons.Rounded.MoreHoriz)
        }
        SongRow(2)
    }
    Finger((if (remove) 230f else 70f) + x, 65f, p in 0.1f..0.62f, if (p in 0.18f..0.55f) 1f else 0f)
}

@Composable
private fun MenuDemo(fromDots: Boolean) {
    val c = AppTheme.colors
    val p = loop(3200)
    val open = ramp(p, 0.3f, 0.45f) - ramp(p, 0.85f, 0.95f)
    val steer = if (fromDots) ramp(p, 0.45f, 0.72f) else 0f
    val items = listOf(
        tr("Play Next", "Sıradaki Olarak Çal") to Icons.Rounded.FastForward,
        tr("Add to Queue", "Sıraya Ekle") to Icons.AutoMirrored.Rounded.PlaylistAdd,
        tr("Favorite", "Favori") to Icons.Rounded.Star,
    )
    val chosen = (steer * 2.99f).toInt()
    Column(Modifier.fillMaxSize().padding(top = 13.dp)) {
        SongRow(0)
        SongRow(1)
        SongRow(2)
    }
    Column(
        Modifier.offset(x = if (fromDots) 120.dp else 56.dp, y = 22.dp).width(170.dp)
            .graphicsLayer { alpha = open.coerceIn(0f, 1f); val s = 0.7f + 0.3f * open; scaleX = s; scaleY = s }
            .shadow(18.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
            .background(if (c.isDark) Color(0xF22C2C30) else Color(0xF2F6F6F8)).padding(5.dp),
    ) {
        items.forEachIndexed { i, (label, icon) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp))
                    .background(if (fromDots && open > 0.9f && chosen == i) c.accent else Color.Transparent).padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = AppTheme.type.footnote, color = c.label, modifier = Modifier.weight(1f))
                Icon(icon, null, tint = c.label, modifier = Modifier.size(16.dp))
            }
        }
    }
    if (fromDots) Finger(272f - 70f * steer, 17f + 20f + 76f * steer, p in 0.12f..0.8f, if (p in 0.22f..0.76f) 1f else 0f)
    else Finger(120f, 65f, p in 0.12f..0.45f, if (p in 0.2f..0.4f) 1f else 0f)
}

@Composable
private fun ReorderDemo() {
    val p = loop()
    val go = ramp(p, 0.28f, 0.62f)
    val lift = if (p in 0.2f..0.72f) 1f else 0f
    Box(Modifier.fillMaxSize().padding(top = 13.dp)) {
        SongRow(1, Modifier.offset(y = (48 - 48 * go).dp), Icons.Rounded.DragHandle)
        SongRow(2, Modifier.offset(y = 96.dp), Icons.Rounded.DragHandle)
        SongRow(
            0,
            Modifier.offset(y = (48 * go).dp).graphicsLayer { val s = 1f + 0.03f * lift; scaleX = s; scaleY = s }
                .shadow((12 * lift).dp, RoundedCornerShape(12.dp)),
            Icons.Rounded.DragHandle, solid = lift > 0f,
        )
    }
    Finger(268f, 17f + 48f * go, p in 0.12f..0.8f, lift)
}

@Composable
private fun LyricsDemo(share: Boolean) {
    val c = AppTheme.colors
    val p = loop(3200)
    val lines = listOf(
        tr("City lights are calling", "Şehrin ışıkları çağırıyor"),
        tr("We were never going home", "Eve hiç dönmeyecektik"),
        tr("Hold on to the night", "Geceye sıkı tutun"),
    )
    val active = if (!share && p > 0.35f) 2 else 1
    val card = if (share) ramp(p, 0.4f, 0.55f) - ramp(p, 0.85f, 0.95f) else 0f
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.Center) {
        lines.forEachIndexed { i, line ->
            Text(
                line, color = c.label.copy(alpha = if (i == active) 1f else 0.34f),
                fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 7.dp),
            )
        }
    }
    if (share) {
        Column(
            Modifier.offset(x = 88.dp, y = 14.dp).width(150.dp)
                .graphicsLayer { alpha = card.coerceIn(0f, 1f); val s = 0.7f + 0.3f * card; scaleX = s; scaleY = s; rotationZ = -3f * card }
                .shadow(18.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFFF6A80), Color(0xFF8A0F2C)))).padding(14.dp),
        ) {
            Text("“" + lines[1] + "”", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(10.dp))
            Text("Midnight Drive · Nova", color = Color.White.copy(alpha = 0.75f), fontSize = 10.sp)
        }
        Finger(130f, 68f, p in 0.12f..0.5f, if (p in 0.2f..0.45f) 1f else 0f)
    } else Finger(120f, 112f, p in 0.15f..0.5f, if (p in 0.3f..0.42f) 1f else 0f)
}

@Composable
private fun TabBarDemo() {
    val c = AppTheme.colors
    val p = loop(3400)
    val go = ramp(p, 0.25f, 0.7f)
    val tabs = listOf(
        tr("Home", "Ana Sayfa") to Icons.Rounded.Home, tr("New", "Yeni") to Icons.Rounded.GridView,
        tr("Radio", "Radyo") to Icons.Rounded.Sensors, tr("Podcasts", "Podcast") to Icons.Rounded.Podcasts,
        tr("Library", "Kitaplık") to Icons.Rounded.LibraryMusic,
    )
    val over = (go * 4f + 0.5f).toInt().coerceIn(0, 4)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Glass(Modifier.width(288.dp).height(64.dp)) {
            Box(
                Modifier.padding(4.dp).offset(x = (56 * 4 * go).dp).width(56.dp).height(56.dp)
                    .graphicsLayer { val s = if (p in 0.2f..0.75f) 1.12f else 1f; scaleX = s; scaleY = s }
                    .clip(CircleShape).background(c.fill),
            )
            Row(Modifier.fillMaxSize().padding(4.dp)) {
                tabs.forEachIndexed { i, (label, icon) ->
                    Column(Modifier.width(56.dp).height(56.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(icon, null, tint = if (i == over) c.accent else c.label, modifier = Modifier.size(22.dp))
                        Text(label, style = AppTheme.type.caption2, color = if (i == over) c.accent else c.label, maxLines = 1)
                    }
                }
            }
        }
    }
    Finger(38f + 224f * go, 62f, p in 0.12f..0.8f, if (p in 0.2f..0.75f) 1f else 0f)
}

@Composable
private fun Showcase(title: String, text: String, demo: @Composable () -> Unit) {
    val c = AppTheme.colors
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.elevated)) {
        Box(Modifier.fillMaxWidth().height(170.dp).background(c.background.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
            Box(Modifier.width(320.dp).height(170.dp).clipToBounds()) { demo() }
        }
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(title, style = AppTheme.type.title3, color = c.label)
            Spacer(Modifier.height(3.dp))
            Text(text, style = AppTheme.type.subhead, color = c.secondaryLabel)
        }
    }
}

@Composable
private fun ContinueDemo() {
    val c = AppTheme.colors
    val p = loop(3200)
    val go = ramp(p, 0.25f, 0.65f)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(Modifier.wrapContentWidth(unbounded = true).offset(x = (110 - 220 * go).dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(tr("MUSIC", "MÜZİK") to 0, tr("PODCAST", "PODCAST") to 2).forEach { (kind, i) ->
                Row(Modifier.width(210.dp).clip(RoundedCornerShape(16.dp)).background(c.elevated).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(9.dp)).background(Brush.linearGradient(listOf(covers[i].first, covers[i].second))))
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(kind, style = AppTheme.type.caption2, color = c.accent, maxLines = 1)
                        Text(titles[i], style = AppTheme.type.subhead, color = c.label, maxLines = 1)
                    }
                }
            }
        }
    }
    Finger(230f - 160f * go, 62f, p in 0.15f..0.72f, 0f)
}

/** Every gesture, or [which] of them (the welcome tour shows them over two pages). */
@Composable
fun GestureList(which: IntRange = 0 until 11) {
    val cards = listOf<@Composable () -> Unit>(
        { Showcase(tr("Swipe the mini player", "Mini oynatıcıyı kaydırın"), tr("Left for the next song, right for the previous one.", "Sola sonraki, sağa önceki şarkı.")) { MiniPlayerDemo() } },
        { Showcase(tr("Swipe down to close", "Kapatmak için aşağı kaydırın"), tr("Pull Now Playing down to get back to where you were.", "Şu an çalıyor ekranını aşağı çekin.")) { CloseDemo() } },
        { Showcase(tr("Swipe a song right or left", "Şarkıyı sağa ya da sola kaydırın"), tr("Right adds it to the queue, left plays it next. In a party or group session it goes to the session’s queue.", "Sağa sıraya ekler, sola sıradaki yapar. Parti veya grup oturumundayken oturumun sırasına gider.")) { SwipeRowDemo(remove = false) } },
        { Showcase(tr("Hold a song", "Şarkıya basılı tutun"), tr("Its menu opens: play next, favorite, add to a playlist and more.", "Menüsü açılır: sıradaki yap, favori, listeye ekle…")) { MenuDemo(fromDots = false) } },
        { Showcase(tr("Hold ••• and slide", "••• tuşunu basılı tutup kaydırın"), tr("Steer straight to a choice and let go.", "Seçeneğe kayıp parmağınızı kaldırın.")) { MenuDemo(fromDots = true) } },
        { Showcase(tr("Swipe a song in the queue", "Sıradaki şarkıyı kaydırın"), tr("Removes it. Undo is offered for a few seconds.", "Kaldırır. Birkaç saniye geri alabilirsiniz.")) { SwipeRowDemo(remove = true) } },
        { Showcase(tr("Drag the queue handle", "Sıra tutamacını sürükleyin"), tr("Reorder what plays next.", "Sıradakilerin yerini değiştirin.")) { ReorderDemo() } },
        { Showcase(tr("Tap a lyric line", "Söz satırına dokunun"), tr("Jumps to that moment.", "O ana atlar.")) { LyricsDemo(share = false) } },
        { Showcase(tr("Hold a lyric line", "Söz satırına basılı tutun"), tr("Makes a card to share.", "Paylaşılacak bir kart yapar.")) { LyricsDemo(share = true) } },
        { Showcase(tr("Hold the tab bar and slide", "Sekme çubuğunu basılı tutup kaydırın"), tr("The glass lens follows your finger between tabs.", "Cam mercek sekmeler arasında parmağınızı izler.")) { TabBarDemo() } },
        { Showcase(tr("Swipe Continue Listening", "Dinlemeye Devam Et’i kaydırın"), tr("Your places in music and podcasts, from every device.", "Müzik ve podcast’lerde her cihazda kaldığınız yerler.")) { ContinueDemo() } },
    )
    Column {
        which.forEach { cards.getOrNull(it)?.invoke() }
    }
}
