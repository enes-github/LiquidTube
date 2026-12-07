package com.enes.liquidtube.ui.help

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr

private enum class Move { Sideways, Down, Right, Hold, HoldDrag, Tap }

private data class Tip(val move: Move, val title: String, val text: String)

private fun tips() = listOf(
    Tip(Move.Sideways, tr("Swipe the mini player", "Mini oynatıcıyı kaydırın"), tr("Left for the next song, right for the previous one.", "Sola sonraki, sağa önceki şarkı.")),
    Tip(Move.Down, tr("Swipe down to close", "Kapatmak için aşağı kaydırın"), tr("Pull Now Playing down to get back to where you were.", "Şu an çalıyor ekranını aşağı çekin.")),
    Tip(Move.Right, tr("Swipe a song right", "Şarkıyı sağa kaydırın"), tr("Adds it to the queue.", "Sıraya ekler.")),
    Tip(Move.Hold, tr("Hold a song", "Şarkıya basılı tutun"), tr("Opens its menu: play next, favorite, add to a playlist and more.", "Menüsü açılır: sıradaki yap, favori, listeye ekle…")),
    Tip(Move.HoldDrag, tr("Hold ••• and slide", "••• tuşunu basılı tutup kaydırın"), tr("Steer straight to a choice and let go.", "Seçeneğe kayıp parmağınızı kaldırın.")),
    Tip(Move.Sideways, tr("Swipe a song in the queue", "Sıradaki şarkıyı kaydırın"), tr("Removes it. Undo is offered for a few seconds.", "Kaldırır. Birkaç saniye geri alabilirsiniz.")),
    Tip(Move.HoldDrag, tr("Drag the queue handle", "Sıra tutamacını sürükleyin"), tr("Reorder what plays next.", "Sıradakilerin yerini değiştirin.")),
    Tip(Move.Tap, tr("Tap a lyric line", "Söz satırına dokunun"), tr("Jumps to that moment.", "O ana atlar.")),
    Tip(Move.Hold, tr("Hold a lyric line", "Söz satırına basılı tutun"), tr("Makes a card to share.", "Paylaşılacak bir kart yapar.")),
    Tip(Move.HoldDrag, tr("Hold the tab bar and slide", "Sekme çubuğunu basılı tutup kaydırın"), tr("The glass lens follows your finger between tabs.", "Cam mercek sekmeler arasında parmağınızı izler.")),
)

/** A short looping demo: a card and a fingertip doing the movement. */
@Composable
private fun Demo(move: Move) {
    val c = AppTheme.colors
    val t by rememberInfiniteTransition(label = "gesture").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    Canvas(Modifier.size(width = 76.dp, height = 52.dp).clip(RoundedCornerShape(12.dp)).background(c.fill)) {
        val w = size.width
        val h = size.height
        val go = ((t - 0.25f) / 0.45f).coerceIn(0f, 1f)
        val eased = go * go * (3 - 2 * go)
        val shown = if (t < 0.12f) t / 0.12f else if (t > 0.85f) (1 - t) / 0.15f else 1f
        var finger = Offset(w / 2, h / 2)
        var card = Offset.Zero
        when (move) {
            Move.Sideways -> { finger = Offset(w * (0.75f - 0.5f * eased), h / 2); card = Offset(-w * 0.18f * eased, 0f) }
            Move.Right -> { finger = Offset(w * (0.25f + 0.5f * eased), h / 2); card = Offset(w * 0.2f * eased, 0f) }
            Move.Down -> { finger = Offset(w / 2, h * (0.25f + 0.5f * eased)); card = Offset(0f, h * 0.25f * eased) }
            Move.HoldDrag -> { finger = Offset(w * 0.7f, h * (0.7f - 0.4f * eased)); card = Offset(0f, -h * 0.18f * eased) }
            Move.Hold, Move.Tap -> {}
        }
        drawRoundRect(
            c.label.copy(alpha = 0.16f), topLeft = Offset(w * 0.14f, h * 0.3f) + card,
            size = Size(w * 0.72f, h * 0.4f), cornerRadius = CornerRadius(h * 0.12f),
        )
        val ring = when (move) {
            Move.Hold -> ((t - 0.2f) / 0.5f).coerceIn(0f, 1f)
            Move.Tap -> ((t - 0.3f) / 0.2f).coerceIn(0f, 1f)
            else -> 0f
        }
        if (ring > 0f) drawCircle(c.accent.copy(alpha = (1 - ring) * 0.6f), radius = h * (0.16f + 0.3f * ring), center = finger)
        drawCircle(c.accent.copy(alpha = shown.coerceIn(0f, 1f)), radius = h * 0.14f, center = finger)
    }
}

@Composable
fun GestureList() {
    val c = AppTheme.colors
    Column {
        tips().forEach { tip ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Demo(tip.move)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(tip.title, style = AppTheme.type.headline, color = c.label)
                    Spacer(Modifier.height(2.dp))
                    Text(tip.text, style = AppTheme.type.footnote, color = c.secondaryLabel)
                }
            }
        }
    }
}
