package com.enes.liquidtube.sync

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.ui.theme.AppTheme
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * What the social pages last saw, kept on the phone, so they open with it at once and update in place instead of
 * popping in (and never show a default, like the share switch off, that the server then flips).
 */
object FriendsCache {
    private fun prefs(c: Context) = c.getSharedPreferences("friends_cache", Context.MODE_PRIVATE)
    private val reader = Json { ignoreUnknownKeys = true; isLenient = true }
    private fun obj(text: String?): JsonObject? = text?.let { runCatching { reader.parseToJsonElement(it) as? JsonObject }.getOrNull() }

    /** The last /friends answer, read the same way as a fresh one; null before the first. */
    fun friends(c: Context): Friends? = obj(prefs(c).getString("friends", null))?.let(::parseFriends)
    fun saveFriends(c: Context, raw: JsonObject) { prefs(c).edit().putString("friends", raw.toString()).putBoolean("share", parseFriends(raw).share).apply() }

    /** "Show friends what I play" as last known (null: never known on this phone). */
    fun share(c: Context): Boolean? = prefs(c).takeIf { it.contains("share") }?.getBoolean("share", true)
    fun saveShare(c: Context, on: Boolean) { prefs(c).edit().putBoolean("share", on).apply() }

    /** Your own party as last known: [PartyGuess.Unknown] before the first answer, else hosting one or not. */
    fun party(c: Context): PartyGuess {
        val p = prefs(c)
        if (!p.contains("party")) return PartyGuess.Unknown
        return obj(p.getString("party", ""))?.let { PartyGuess.Hosting(it) } ?: PartyGuess.None
    }
    fun saveParty(c: Context, party: JsonObject?) { prefs(c).edit().putString("party", party?.toString() ?: "").apply() }

    /** The party playlist as last read, by party code. */
    fun playlist(c: Context, code: String): JsonObject? = obj(prefs(c).getString("pl:$code", null))
    fun savePlaylist(c: Context, code: String, info: JsonObject) { prefs(c).edit().putString("pl:$code", info.toString()).apply() }

    fun clear(c: Context) { prefs(c).edit().clear().apply() }
}

/** What the page believes about your own party before the server answers. */
sealed interface PartyGuess {
    data object Unknown : PartyGuess
    data object None : PartyGuess
    data class Hosting(val party: JsonObject) : PartyGuess
}

/**
 * The party to show before the first answer: what this phone knows it hosts right now (in memory) wins over the saved
 * copy; a saved copy for another code is old. With neither, [PartyGuess.Unknown] (a placeholder card, not "Start").
 */
fun firstPartyGuess(hostingCode: String?, hostingGroup: Boolean, saved: PartyGuess): PartyGuess = when {
    hostingCode != null -> (saved as? PartyGuess.Hosting)?.takeIf { it.party["code"]?.prim?.content == hostingCode }
        ?: PartyGuess.Hosting(buildJsonObject { put("code", hostingCode); if (hostingGroup) put("mode", "group") })
    else -> saved
}

/** The share switch's first value: the server's when known, then the saved one; null means "show it as loading". */
fun firstShare(fresh: Friends?, saved: Boolean?): Boolean? = fresh?.share ?: saved

/** The host card's kind, so a change between them is animated rather than popped: 0 loading, 1 start, 2 manage. */
fun hostCardKind(guess: PartyGuess): Int = when (guess) { PartyGuess.Unknown -> 0; PartyGuess.None -> 1; is PartyGuess.Hosting -> 2 }

/** Stagger of content arriving after placeholders: the shared token (40 ms a row, 250 ms at most). */
fun staggerDelayMs(index: Int): Long = com.enes.liquidtube.ui.theme.Motion.staggerMs(index)

/** A soft light sweeping across a placeholder, in the glass style: drawn in the draw phase only. */
@Composable
internal fun Modifier.shimmer(): Modifier {
    val dark = AppTheme.colors.isDark
    val base = if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.06f)
    // Not seen (app behind, page covered): the placeholder stays, its light stands still.
    if (!com.enes.liquidtube.ui.components.animationsAllowed()) return this.drawWithContent { drawRect(base); drawContent() }
    val t = rememberInfiniteTransition(label = "shimmer")
    val x = t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "shimmerX")
    val light = if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.55f)
    return this.drawWithContent {
        drawRect(base)
        val w = size.width
        val at = x.value * w
        drawRect(Brush.linearGradient(listOf(Color.Transparent, light, Color.Transparent), Offset(at - w * 0.4f, 0f), Offset(at + w * 0.4f, size.height)))
        drawContent()
    }
}

@Composable
private fun Bone(w: Dp, h: Dp, round: Boolean = false) =
    Box(Modifier.size(w, h).clip(if (round) CircleShape else RoundedCornerShape(6.dp)).shimmer())

/** Shaped like a friend's card (face, name, the song row), shown until the friends arrive. */
@Composable
internal fun FriendCardPlaceholder(modifier: Modifier = Modifier) {
    Column(modifier.testTag("friend-placeholder").padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bone(50.dp, 50.dp, round = true)
            Spacer(Modifier.width(14.dp))
            Column { Bone(120.dp, 14.dp); Spacer(Modifier.height(8.dp)); Bone(80.dp, 10.dp) }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bone(58.dp, 58.dp)
            Spacer(Modifier.width(12.dp))
            Column { Bone(150.dp, 12.dp); Spacer(Modifier.height(8.dp)); Bone(100.dp, 10.dp) }
        }
    }
}

/** Shaped like a host card (icon, two lines, button). */
@Composable
internal fun HostCardPlaceholder(modifier: Modifier = Modifier) {
    Row(modifier.testTag("host-placeholder").padding(horizontal = 20.dp, vertical = 5.dp).fillMaxWidth().frosted().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Bone(42.dp, 42.dp, round = true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Bone(140.dp, 14.dp); Spacer(Modifier.height(8.dp)); Bone(190.dp, 10.dp) }
        Bone(64.dp, 32.dp, round = true)
    }
}

/** A person row placeholder (invite lists). */
@Composable
internal fun PersonPlaceholder() {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Bone(36.dp, 36.dp, round = true); Spacer(Modifier.width(12.dp)); Bone(110.dp, 12.dp); Spacer(Modifier.weight(1f)); Bone(60.dp, 28.dp, round = true)
    }
}

/** The switch while its value is not known yet: its shape, not a guess at on or off. */
@Composable
internal fun SwitchPlaceholder() = Box(Modifier.testTag("share-loading").size(52.dp, 32.dp).clip(CircleShape).shimmer())

/** The QR code's square while it is made, the same size so nothing moves when it arrives. */
@Composable
internal fun QrPlaceholder(size: Dp) = Box(Modifier.testTag("qr-placeholder").size(size).clip(RoundedCornerShape(10.dp)).shimmer())

/**
 * Content arriving after a placeholder: fades in and rises a little, [index] rows later than the first. With [animate]
 * false (it was already on screen, e.g. from the saved copy) it simply shows.
 */
@Composable
internal fun Modifier.riseIn(index: Int, animate: Boolean): Modifier {
    if (!animate) return this
    val rise = with(LocalDensity.current) { com.enes.liquidtube.ui.theme.Motion.STAGGER_RISE_DP.dp.toPx() }
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(staggerDelayMs(index)); p.animateTo(1f, com.enes.liquidtube.ui.theme.Motion.page()) }
    return this.graphicsLayer { alpha = p.value; translationY = (1f - p.value) * rise }
}
