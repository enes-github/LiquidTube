package com.enes.liquidtube.ui.collection

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.innertube.models.PodcastPage
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.EpisodeState
import com.enes.liquidtube.data.Show
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.components.Artwork
import com.enes.liquidtube.ui.components.Gutter
import com.enes.liquidtube.ui.components.ScreenScaffold
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.launch

/** Under an episode's title: when it came out, how long it is, and how far you got. */
internal fun episodeLine(episode: SongItem, state: EpisodeState?): String = listOfNotNull(
    episode.album,
    when {
        state == null -> episode.durationText
        state.done -> tr("Played", "Dinlendi")
        state.durationMs > 0 -> tr("%s min left", "%1\$s dk kaldı").format(maxOf(1L, (state.durationMs - state.positionMs + 30_000) / 60_000))
        else -> episode.durationText
    },
).joinToString(" · ")

@Composable
private fun Pill(label: String, strong: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Text(
        label, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (strong) Color.White else c.accent, maxLines = 1,
        modifier = Modifier.bounceClick(onClick = onClick).clip(CircleShape).background(if (strong) c.accent else c.accent.copy(alpha = 0.16f))
            .padding(horizontal = 20.dp, vertical = 11.dp),
    )
}

/** A podcast: its episodes, newest first. */
@Composable
fun PodcastScreen(browseId: String, onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val c = AppTheme.colors
    val scope = rememberCoroutineScope()
    val followed by connection.podcasts.followed.collectAsStateWithLifecycle()
    val places by connection.podcasts.episodes.collectAsStateWithLifecycle()
    var page by remember(browseId) { mutableStateOf<PodcastPage?>(null) }
    var failed by remember(browseId) { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var loadingMore by remember { mutableStateOf(false) }
    var open by remember(browseId) { mutableStateOf(false) }
    LaunchedEffect(browseId, attempt) {
        failed = false
        connection.podcast(browseId).onSuccess { page = it }.onFailure { failed = true }
    }

    var count by remember(browseId) { mutableStateOf<String?>(null) }
    LaunchedEffect(page?.channelId) { page?.channelId?.let { count = connection.followers(it) } }

    val shown = page
    ScreenScaffold(shown?.title ?: tr("Podcast", "Podcast"), onBack = onBack, backdropUrl = shown?.thumbnailUrl, backdropGlow = true) {
        if (shown == null) {
            item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    if (failed) Pill(tr("Try Again", "Tekrar Dene"), false) { attempt++ }
                    else CircularProgressIndicator(color = c.secondaryLabel, strokeWidth = 2.dp)
                }
            }
            return@ScreenScaffold
        }
        val isFollowed = followed.any { it.browseId == browseId }
        item(key = "head") {
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Artwork(shown.thumbnailUrl, Modifier.size(180.dp), corner = 18.dp)
                val who = listOfNotNull(shown.author, count?.let { tr("%s subscribers", "%1\$s abone").format(com.enes.liquidtube.data.CompactCount.localize(it)) }).joinToString(" · ")
                if (who.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(who, style = AppTheme.type.subhead, color = c.secondaryLabel, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (shown.episodes.isNotEmpty()) Pill(tr("Latest Episode", "Son Bölüm"), true) { connection.play(shown.episodes.take(1), 0) }
                    Pill(if (isFollowed) tr("Following", "Takip Ediliyor") else tr("Follow", "Takip Et"), false) {
                        connection.podcasts.toggleFollow(Show(browseId, shown.title, shown.author, shown.thumbnailUrl))
                    }
                }
            }
        }
        shown.description?.takeIf { it.isNotBlank() }?.let { about ->
            item(key = "about") {
                Text(
                    about, style = AppTheme.type.footnote, color = c.secondaryLabel,
                    maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clickable { open = !open }.animateContentSize().padding(horizontal = Gutter, vertical = 8.dp),
                )
            }
        }
        items(shown.episodes.size, key = { shown.episodes[it].id }) { i ->
            val episode = shown.episodes[i]
            SongRow(
                episode,
                // Carry on towards the older ones after it.
                onClick = { connection.play(shown.episodes.drop(i), 0) },
                line = episodeLine(episode, places[episode.id]),
            )
        }
        if (shown.continuation != null) {
            item(key = "older") {
                Row(Modifier.padding(horizontal = Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(tr("Older Episodes", "Eski Bölümler"), false) {
                        if (!loadingMore) scope.launch {
                            loadingMore = true
                            connection.podcast(browseId, shown.continuation, shown).onSuccess { next ->
                                page = next.copy(episodes = (shown.episodes + next.episodes).distinctBy { it.id })
                            }
                            loadingMore = false
                        }
                    }
                    if (loadingMore) {
                        Spacer(Modifier.width(12.dp))
                        CircularProgressIndicator(color = c.secondaryLabel, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
