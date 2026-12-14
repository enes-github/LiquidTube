package com.enes.liquidtube.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.CollectionType
import com.enes.innertube.models.SearchFilter
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.collection.episodeLine
import com.enes.liquidtube.ui.components.Artwork
import com.enes.liquidtube.ui.components.FilterChips
import com.enes.liquidtube.ui.components.Gutter
import com.enes.liquidtube.ui.components.LocalNavActions
import com.enes.liquidtube.ui.components.ScreenScaffold
import com.enes.liquidtube.ui.components.SectionHeader
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr

/** How many topic rows For You shows under the personal ones. */
private const val ROWS = 7

/** The chips. The name, in the user's language, is also what is searched on YouTube Music. */
private enum class Topic {
    ForYou, News, Comedy, Science, Crime, Technology, History, Sports, Health, Business, Culture,
    Society, Education, Music, TvFilm, Politics, SelfImprovement, Interviews, Kids, Fiction, Gaming, Food, Travel;

    // Written out one by one so the translation script finds them.
    val label: String get() = when (this) {
        ForYou -> tr("For You", "Sizin İçin")
        News -> tr("News", "Haber")
        Comedy -> tr("Comedy", "Komedi")
        Science -> tr("Science", "Bilim")
        Crime -> tr("True Crime", "Suç Hikâyeleri")
        Technology -> tr("Technology", "Teknoloji")
        History -> tr("History", "Tarih")
        Sports -> tr("Sports", "Spor")
        Health -> tr("Health", "Sağlık")
        Business -> tr("Business", "İş Dünyası")
        Culture -> tr("Culture", "Kültür")
        Society -> tr("Society", "Toplum")
        Education -> tr("Education", "Eğitim")
        Music -> tr("Music", "Müzik")
        TvFilm -> tr("TV & Film", "TV ve Film")
        Politics -> tr("Politics", "Siyaset")
        SelfImprovement -> tr("Self Improvement", "Kişisel Gelişim")
        Interviews -> tr("Interviews", "Röportajlar")
        Kids -> tr("Kids & Family", "Çocuk ve Aile")
        Fiction -> tr("Fiction", "Kurgu")
        Gaming -> tr("Gaming", "Oyun")
        Food -> tr("Food", "Yemek")
        Travel -> tr("Travel", "Seyahat")
    }
    val query: String get() = "$label podcast"
}

/** A show: its picture, name, and how many subscribe. */
@Composable
private fun ShowCard(show: CollectionItem, onClick: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    var count by remember(show.channelId) { mutableStateOf<String?>(null) }
    LaunchedEffect(show.channelId) { show.channelId?.let { count = connection.followers(it) } }
    val c = AppTheme.colors
    Column(Modifier.width(150.dp).bounceClick(onClick = onClick)) {
        Artwork(show.thumbnailUrl, Modifier.fillMaxWidth().aspectRatio(1f), corner = 12.dp)
        Spacer(Modifier.height(7.dp))
        Text(show.title, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.Medium), color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            count?.let { tr("%s subscribers", "%1\$s abone").format(com.enes.liquidtube.data.CompactCount.localize(it)) } ?: show.subtitle.orEmpty(),
            style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShowShelf(title: String, shows: List<CollectionItem>, onOpen: (CollectionItem) -> Unit) {
    val nav = LocalNavActions.current
    if (shows.isEmpty()) return
    Column {
        SectionHeader(title)
        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(shows.size, key = { shows[it].browseId }) { i ->
                ShowCard(shows[i]) { onOpen(shows[i]); nav.openCollection(shows[i].browseId) }
            }
        }
    }
}

/**
 * The Podcasts tab, filled from the start: what you were in the middle of, what you follow, what
 * YouTube suggests after your episodes, and popular shows, with topic chips like Home's.
 */
@Composable
internal fun PodcastsScreen() {
    val connection = LocalPlayerConnection.current ?: return
    val c = AppTheme.colors
    val followed by connection.podcasts.followed.collectAsStateWithLifecycle()
    val places by connection.podcasts.episodes.collectAsStateWithLifecycle()
    val going = connection.podcasts.unfinished(places).take(4)
    var topic by rememberSaveable { mutableStateOf(Topic.ForYou) }
    // Your most opened topics first; fixed while the page is up, so chips don't move under a finger.
    val order = remember { listOf(Topic.ForYou) + Topic.entries.drop(1).sortedByDescending { connection.podcasts.taste(it.name) } }

    var popular by remember { mutableStateOf(emptyList<CollectionItem>()) }
    var rows by remember { mutableStateOf(emptyMap<Topic, List<CollectionItem>>()) }
    var episodes by remember { mutableStateOf(emptyMap<Topic, List<SongItem>>()) }
    var because by remember { mutableStateOf(emptyList<Pair<SongItem, List<SongItem>>>()) }

    // One suggestion row for each of the last two different shows listened to.
    val seeds = going.distinctBy { it.artists }.take(2)
    LaunchedEffect(seeds.map { it.id }) {
        val heard = going.mapTo(HashSet()) { it.id }
        because = seeds.map { seed -> seed to connection.relatedEpisodes(seed.id).filterNot { it.id in heard }.take(5) }
            .filter { it.second.isNotEmpty() }
    }
    LaunchedEffect(topic) {
        suspend fun shows(of: Topic) {
            if (of in rows) return
            val found = connection.searchPodcasts(of.query, SearchFilter.Podcasts, rank = topic != Topic.ForYou).getOrNull()?.items.orEmpty().filterIsInstance<CollectionItem>().take(12)
            if (found.isNotEmpty()) rows = rows + (of to found)
        }
        if (topic == Topic.ForYou) {
            if (popular.isEmpty()) popular = connection.popularShows(listOf(Topic.News, Topic.Comedy, Topic.Crime, Topic.Health, Topic.Science, Topic.History, Topic.Society, Topic.Education, Topic.Technology).map { it.query })
            order.drop(1).take(ROWS).forEach { shows(it) }
        } else {
            shows(topic)
            if (topic !in episodes) {
                val found = connection.searchPodcasts(topic.query, SearchFilter.Episodes).getOrNull()?.items.orEmpty().filterIsInstance<SongItem>().take(15)
                if (found.isNotEmpty()) episodes = episodes + (topic to found)
            }
        }
    }

    @Composable
    // While a shelf loads: a shelf-shaped skeleton (title and cards), then the real one fades in in its place.
    fun loadingShelf(items: List<CollectionItem>, content: @Composable () -> Unit) =
        androidx.compose.animation.Crossfade(items.isEmpty(), animationSpec = androidx.compose.animation.core.tween(400, easing = com.enes.liquidtube.sync.SocialEasing), label = "shelf") { empty ->
            if (empty) com.enes.liquidtube.ui.components.SkeletonShelves(1) else content()
        }

    ScreenScaffold(tr("Podcasts", "Podcast")) {
        item(key = "chips") {
            FilterChips(options = order, selected = topic, label = { it.label }, onSelect = {
                topic = it
                if (it != Topic.ForYou) connection.podcasts.liked(it.name)
            })
        }
        if (topic == Topic.ForYou) {
            if (going.isNotEmpty()) {
                item(key = "going-title") { SectionHeader(tr("Continue Listening", "Dinlemeye Devam Et")) }
                items(going.size, key = { "going-" + going[it].id }) { i ->
                    val episode = going[i]
                    SongRow(episode, onClick = { connection.play(listOf(episode), 0) }, line = episode.artists + " · " + episodeLine(episode, places[episode.id]))
                }
            }
            if (followed.isNotEmpty()) item(key = "following") {
                ShowShelf(tr("Following", "Takip Ediliyor"), followed.map { CollectionItem(it.browseId, it.title, it.subtitle, it.thumbnailUrl, CollectionType.PODCAST) }) {}
            }
            because.forEach { (seed, list) ->
                item(key = "because-" + seed.id) { SectionHeader(tr("Because you played %s", "%1\$s dinlediğiniz için").format(seed.artists)) }
                items(list.size, key = { "b-" + seed.id + list[it].id }) { i ->
                    val episode = list[i]
                    SongRow(episode, onClick = { connection.play(listOf(episode), 0) }, line = listOfNotNull(episode.artists, episode.durationText).joinToString(" · "))
                }
            }
            item(key = "popular") {
                loadingShelf(popular) { ShowShelf(tr("Popular Shows", "Popüler Programlar"), popular) {} }
            }
            order.drop(1).take(ROWS).forEach { row ->
                item(key = "row-" + row.name) { loadingShelf(rows[row].orEmpty()) { ShowShelf(row.label, rows[row].orEmpty()) { connection.podcasts.liked(row.name) } } }
            }
        } else {
            item(key = "shows-" + topic.name) {
                val found = rows[topic].orEmpty()
                loadingShelf(found) { ShowShelf(tr("Popular Shows", "Popüler Programlar"), found) { connection.podcasts.liked(topic.name) } }
            }
            val list = episodes[topic].orEmpty()
            if (list.isNotEmpty()) {
                item(key = "episodes-title") { SectionHeader(tr("Episodes", "Bölümler")) }
                items(list.size, key = { "e-" + list[it].id }) { i ->
                    val episode = list[i]
                    SongRow(episode, onClick = { connection.play(listOf(episode), 0) }, line = listOfNotNull(episode.artists, episode.album).joinToString(" · "))
                }
            }
        }
    }
}
