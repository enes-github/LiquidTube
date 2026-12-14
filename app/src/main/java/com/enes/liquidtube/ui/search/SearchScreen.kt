package com.enes.liquidtube.ui.search

import com.enes.liquidtube.ui.components.SwipeToQueue
import com.enes.liquidtube.ui.components.uniqueKeys
import androidx.compose.ui.unit.sp
import com.enes.liquidtube.ui.theme.tr
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.lazy.rememberLazyListState
import com.enes.liquidtube.ui.components.FilterChips
import com.enes.liquidtube.ui.components.CollectionRow
import com.enes.innertube.models.SearchFilter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.components.EmptyState
import com.enes.liquidtube.ui.components.Gutter
import com.enes.liquidtube.ui.components.LargeTitle
import com.enes.liquidtube.ui.components.LoadingBox
import com.enes.liquidtube.ui.components.LocalBottomInset
import com.enes.liquidtube.ui.components.SectionHeader
import com.enes.liquidtube.ui.components.SongRow
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.components.pressMenu
import com.enes.liquidtube.ui.components.Artwork
import com.enes.liquidtube.ui.components.CollectionShelf
import com.enes.liquidtube.ui.components.LocalNavActions
import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.CollectionType
import com.enes.innertube.models.SearchResults
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.components.ScreenScaffold
import com.enes.liquidtube.ui.components.appear
import androidx.compose.material3.HorizontalDivider
import com.enes.liquidtube.data.SearchEntry
import com.enes.liquidtube.ui.components.NavActions
import kotlinx.coroutines.launch

internal data class Category(
    val en: String,
    val query: String,
    val colors: List<Color>,
    val icon: ImageVector,
    /** Seed for the currently-popular artist portrait shown on the tile. */
    val artistSeed: String,
) {
    /** Shown on the tile, in the app's language. */
    val name: String get() = tr(en, CATEGORY_TR[en] ?: en)
}

private val CATEGORY_TR = mapOf("Pop" to "Pop", "Hip-Hop" to "Hip-Hop", "Chill" to "Sakin", "Rock" to "Rock", "Dance" to "Dans", "Workout" to "Spor", "Focus" to "Odaklanma", "Indie" to "Indie", "Jazz" to "Caz", "Turkish" to "Türkçe", "Classical" to "Klasik", "R&B" to "R&B", "Party" to "Parti", "Romance" to "Romantik", "Sleep" to "Uyku", "Feel Good" to "Keyifli")

internal val categories = listOf(
    Category("Pop", "pop hits", listOf(Color(0xFFFF2D92), Color(0xFFFF6B6B)), Icons.Rounded.MusicNote, "pop"),
    Category("Hip-Hop", "hip hop hits", listOf(Color(0xFF6A3093), Color(0xFFA044FF)), Icons.Rounded.Bolt, "rap"),
    Category("Chill", "chill vibes", listOf(Color(0xFF2193B0), Color(0xFF6DD5ED)), Icons.Rounded.AcUnit, "lofi"),
    Category("Rock", "rock hits", listOf(Color(0xFF373B44), Color(0xFF4286F4)), Icons.Rounded.Album, "rock"),
    Category("Dance", "dance hits", listOf(Color(0xFFF953C6), Color(0xFFB91D73)), Icons.Rounded.Celebration, "dance music"),
    Category("R&B", "rnb hits", listOf(Color(0xFF8E2DE2), Color(0xFF4A00E0)), Icons.Rounded.Headphones, "r&b"),
    Category("Workout", "workout hits", listOf(Color(0xFFED213A), Color(0xFF93291E)), Icons.Rounded.FitnessCenter, "trap"),
    Category("Focus", "focus music", listOf(Color(0xFF11998E), Color(0xFF38EF7D)), Icons.Rounded.CenterFocusStrong, "ambient"),
    Category("Indie", "indie hits", listOf(Color(0xFFF7971E), Color(0xFFFFD200)), Icons.Rounded.Brush, "indie"),
    Category("Jazz", "jazz essentials", listOf(Color(0xFF1D2B64), Color(0xFFF8CDDA)), Icons.Rounded.Piano, "jazz"),
    Category("Turkish", "türkçe pop hits", listOf(Color(0xFFE52D27), Color(0xFFB31217)), Icons.Rounded.Public, "türkçe pop"),
    Category("Classical", "classical essentials", listOf(Color(0xFF603813), Color(0xFFB29F94)), Icons.Rounded.LibraryMusic, "classical"),
)

internal fun categoryNamed(en: String) = categories.firstOrNull { it.en == en }

@Composable
fun SearchScreen(onShowMoreHistory: () -> Unit = {}, viewModel: SearchViewModel = hiltViewModel()) {
    val gridAcross = if (com.enes.liquidtube.ui.components.isLandscape()) 4 else 2
    val connection = LocalPlayerConnection.current ?: return
    val state by viewModel.state.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val showCategories = state.query.isBlank()
    val baseNav = LocalNavActions.current
    // Every artist / album / playlist opened from results (the shelves open pages themselves)
    // is remembered, so "Recently Searched" can reopen the page directly.
    val nav = remember(baseNav, state.results, state.filtered) {
        val shown = buildList {
            state.results.topCollection?.let { add(it) }
            addAll(state.results.artists); addAll(state.results.albums); addAll(state.results.playlists)
            addAll(state.filtered.filterIsInstance<CollectionItem>())
        }
        NavActions(
            openCollection = { id ->
                shown.firstOrNull { it.browseId == id }?.let { viewModel.recordOpened(SearchEntry.Collection(it)) }
                baseNav.openCollection(id)
            },
            openAccount = baseNav.openAccount,
            openSection = baseNav.openSection,
            openAddSongs = baseNav.openAddSongs,
        )
    }

    // The "Show more" page asked to run a search.
    LaunchedEffect(Unit) {
        com.enes.liquidtube.ui.navigation.PendingNav.search.collect { req ->
            if (req != null) {
                com.enes.liquidtube.ui.navigation.PendingNav.search.value = null
                keyboard?.hide()
                viewModel.searchNow(req.query, req.remember)
            }
        }
    }

    // A currently-popular artist portrait per genre tile (fetched in parallel, cached).
    val artwork = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    LaunchedEffect(Unit) {
        categories.forEach { cat ->
            launch { connection.stationArtwork(cat.artistSeed)?.let { artwork[cat.en] = it } }
        }
    }
    // The field owns its text (synchronously): routing every keystroke through the view
    // model's flow and back can drop fast keystrokes. Outside changes (a category, a
    // recent search, the clear button) still flow in.
    var fieldText by rememberSaveable { mutableStateOf(state.query) }
    // What the field itself sent recently: those values coming back (possibly late) are
    // echoes, not outside changes, and must not overwrite newer typing.
    val sent = remember { ArrayDeque<String>() }
    LaunchedEffect(state.query) {
        if (state.query != fieldText && state.query !in sent) {
            fieldText = state.query
            sent.clear()
        }
    }

    val history by viewModel.history.collectAsStateWithLifecycle()
    val c = AppTheme.colors

    // Your own music matching the search, by name or by a line from its lyrics; works offline.
    val favorites by connection.library.favorites.collectAsStateWithLifecycle()
    val recents by connection.library.recents.collectAsStateWithLifecycle()
    val downloadMap by connection.downloads.downloads.collectAsStateWithLifecycle()
    val cachedSongs by connection.playCache.cached.collectAsStateWithLifecycle()
    val libraryHits by androidx.compose.runtime.produceState<List<LibraryHit>>(emptyList(), fieldText) {
        val q = fieldText.trim()
        if (q.length < 2) { value = emptyList(); return@produceState }
        kotlinx.coroutines.delay(250)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val pool = (favorites + downloadMap.values.filter { it.isDone }.map { it.song } + cachedSongs + recents +
                connection.library.frequent.value).distinctBy { it.id }
            // The same song saved under two ids (a re-upload, a video version) shows once.
            fun same(x: com.enes.innertube.models.SongItem) =
                com.enes.liquidtube.data.FuzzySearch.normalize(x.title.substringBefore(" (")) + "|" +
                    com.enes.liquidtube.data.FuzzySearch.normalize(x.artists.substringBefore(" &").substringBefore(","))
            val byName = com.enes.liquidtube.data.FuzzySearch.filter(pool, q) { listOf(it.title, it.artists) }
                .distinctBy(::same).take(3)
            val taken = byName.map(::same).toSet()
            val byLyrics = com.enes.liquidtube.data.LyricsStore.search(q, limit = 12)
                .filterNot { same(it.song) in taken }.distinctBy { same(it.song) }.take(4)
            // One row per song id: the list keys are the ids, and a repeated key crashes the list.
            (byName.map { LibraryHit(it, null) } + byLyrics.map { LibraryHit(it.song, it.line) })
                .distinctBy { it.song.id }
        }
    }

    val listState = rememberLazyListState()
    val filtering = state.filter != SearchFilter.All
    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 6
        }
    }
    LaunchedEffect(nearEnd, state.continuation, state.filter) {
        if (nearEnd && filtering && state.continuation != null) viewModel.loadMore()
    }
    val noResults = !state.isLoading && state.query.trim().length >= 2 &&
        (if (filtering) state.filtered.isEmpty() else state.results.isEmpty)

    androidx.compose.runtime.CompositionLocalProvider(LocalNavActions provides nav) {
    ScreenScaffold(tr("Search", "Ara"), state = listState) {
        item(key = "field") {
            SearchField(
                value = fieldText,
                onValueChange = {
                    fieldText = it
                    sent.addLast(it)
                    while (sent.size > 64) sent.removeFirst()
                    viewModel.onQueryChange(it)
                },
                onSearch = {
                    keyboard?.hide()
                    viewModel.searchNow()
                },
                modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp),
            )
        }
        if (!showCategories) {
            item(key = "filters") {
                FilterChips(
                    options = SearchFilter.entries,
                    selected = state.filter,
                    label = { it.localizedLabel() },
                    onSelect = viewModel::setFilter,
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                )
            }
        }

        if (!showCategories && state.filter == SearchFilter.All && libraryHits.isNotEmpty()) {
            item(key = "lib-header") { SectionHeader(tr("In Your Library", "Kitaplığınızda")) }
            itemsIndexed(libraryHits, key = { _, h -> "lib-${h.song.id}" }) { i, hit ->
                SwipeToQueue(hit.song) {
                    LibraryHitRow(hit, showDivider = i != libraryHits.lastIndex) {
                        keyboard?.hide()
                        connection.play(libraryHits.map { it.song }, i)
                    }
                }
            }
        }

        when {
            showCategories -> {
                if (history.isNotEmpty()) {
                    item(key = "recent-header") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter - 6.dp, top = 22.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("Recently Searched", "Son Aramalar"), style = AppTheme.type.title3, color = c.label, modifier = Modifier.weight(1f))
                            Text(
                                tr("Clear", "Temizle"),
                                style = AppTheme.type.subhead,
                                color = c.accent,
                                modifier = Modifier.clickable {
                                    com.enes.liquidtube.ui.components.Confirm.ask(tr("Clear search history?", "Arama geçmişi temizlensin mi?"), tr("Everything you searched for is removed, here and on your other devices.", "Aradığınız her şey burada ve diğer cihazlarınızda silinir."), tr("Clear", "Temizle")) { viewModel.clearHistory() }
                                }.padding(6.dp),
                            )
                        }
                    }
                    val shown = history.take(RECENT_SHOWN)
                    itemsIndexed(shown, key = { _, e -> "h-${e.key}" }) { i, entry ->
                        HistoryEntryRow(
                            entry,
                            showDivider = i != shown.lastIndex || history.size > RECENT_SHOWN,
                            onClick = {
                                keyboard?.hide()
                                openHistoryEntry(entry, viewModel, connection, baseNav)
                            },
                            onRemove = { viewModel.removeHistory(entry) },
                            modifier = Modifier.appear(i),
                        )
                    }
                    if (history.size > RECENT_SHOWN) {
                        item(key = "recent-more") {
                            Text(
                                tr("Show more", "Daha fazla göster"),
                                style = AppTheme.type.subhead.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                                color = c.accent,
                                modifier = Modifier
                                    .padding(start = Gutter - 6.dp, top = 2.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { keyboard?.hide(); onShowMoreHistory() }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                item { SectionHeader(tr("Browse Categories", "Kategorilere Göz Atın")) }
                itemsIndexed(categories.chunked(gridAcross)) { row, pair ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 6.dp).appear(row),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        pair.forEach { cat ->
                            com.enes.liquidtube.ui.components.DuotoneTile(
                                cat.name, cat.colors, cat.icon, artwork[cat.en], Modifier.weight(1f),
                            ) {
                                keyboard?.hide()
                                viewModel.record(SearchEntry.Genre(cat.en))
                                viewModel.searchNow(cat.query, remember = false)
                            }
                        }
                    }
                }
            }
            state.isLoading && (filtering || state.results.isEmpty) -> item(key = "skeleton") { com.enes.liquidtube.ui.components.SkeletonRows(8) }
            state.error != null -> item {
                EmptyState(
                    Icons.Rounded.WifiOff, tr("Couldn't search", "Arama yapılamadı"),
                    state.error ?: "", action = tr("Try Again", "Tekrar Deneyin") to { viewModel.searchNow() },
                )
            }
            noResults -> item {
                EmptyState(Icons.Rounded.SearchOff, tr("No Results", "Sonuç Bulunamadı"), tr("Try a new search or another filter.", "Yeni bir arama veya başka bir filtre deneyin."))
            }
            filtering -> filteredResults(
                state.filtered,
                loadingMore = state.loadingMore,
                onSong = { songs, i ->
                    keyboard?.hide()
                    songs.getOrNull(i)?.let { viewModel.recordOpened(SearchEntry.Song(it)) }
                    connection.play(songs, i)
                },
                onCollection = { keyboard?.hide(); nav.openCollection(it.browseId) },
            )
            else -> searchResults(state.results, query = state.query, onSong = {
                keyboard?.hide()
                viewModel.recordOpened(SearchEntry.Song(it))
                connection.playSong(it)
            }, onCollection = {
                keyboard?.hide()
                nav.openCollection(it.browseId)
            }, onSeeAll = viewModel::setFilter)
        }
    }
    }
}

/** One filter's results as a list: song rows and collection rows, paged. */
private fun LazyListScope.filteredResults(
    items: List<Any>,
    loadingMore: Boolean,
    onSong: (List<SongItem>, Int) -> Unit,
    onCollection: (CollectionItem) -> Unit,
) {
    val songs = items.filterIsInstance<SongItem>()
    val itemKeys = items.uniqueKeys { x -> (x as? SongItem)?.let { "s-${it.id}" } ?: "c-${(x as CollectionItem).browseId}" }
    itemsIndexed(items, key = { i, _ -> itemKeys[i] }) { i, x ->
        val last = i == items.lastIndex
        when (x) {
            is SongItem -> SwipeToQueue(x) { SongRow(x, onClick = { onSong(songs, songs.indexOf(x)) }, showDivider = !last) }
            is CollectionItem -> CollectionRow(x, showDivider = !last) { onCollection(x) }
        }
    }
    if (loadingMore) item(key = "more") { LoadingBox(Modifier.padding(vertical = 0.dp)) }
}

private fun LazyListScope.searchResults(
    r: SearchResults,
    query: String,
    onSong: (SongItem) -> Unit,
    onCollection: (CollectionItem) -> Unit,
    onSeeAll: (SearchFilter) -> Unit,
) {
    if (r.topSong != null || r.topCollection != null) {
        item { SectionHeader(tr("Top Result", "En İyi Sonuç")) }
        item {
            r.topCollection?.let { TopCollection(it) { onCollection(it) } }
                ?: r.topSong?.let { top -> SwipeToQueue(top) { SongRow(top, onClick = { onSong(top) }, showDivider = false) } }
        }
    }
    if (podcastsLead(query)) item(key = "podcasts-found") { FoundPodcasts(query) }
    if (r.songs.isNotEmpty()) {
        item { SectionHeader(tr("Songs", "Şarkılar"), onClick = { onSeeAll(SearchFilter.Songs) }) }
        val songs = r.songs.take(8)
        val songKeys = songs.uniqueKeys { "song-${it.id}" }
        itemsIndexed(songs, key = { i, _ -> songKeys[i] }) { i, song ->
            SwipeToQueue(song) { SongRow(song, onClick = { onSong(song) }, showDivider = i != songs.lastIndex) }
        }
    }
    if (r.artists.isNotEmpty()) item { CollectionShelf(tr("Artists", "Sanatçılar"), r.artists, onHeaderClick = { onSeeAll(SearchFilter.Artists) }) }
    if (r.albums.isNotEmpty()) item { CollectionShelf(tr("Albums", "Albümler"), r.albums, onHeaderClick = { onSeeAll(SearchFilter.Albums) }) }
    if (r.playlists.isNotEmpty()) item { CollectionShelf(tr("Playlists", "Çalma Listeleri"), r.playlists, onHeaderClick = { onSeeAll(SearchFilter.Playlists) }) }
    if (!podcastsLead(query)) item(key = "podcasts-found") { FoundPodcasts(query) }
}

private val podcastTopics = listOf(
    "news", "comedy", "science", "true crime", "crime", "technology", "history", "sports", "health", "business", "culture", "society",
    "education", "music", "tv & film", "politics", "self improvement", "interviews", "kids", "fiction", "gaming", "food", "travel",
    "haber", "komedi", "bilim", "suç", "teknoloji", "tarih", "spor", "sağlık", "kültür", "toplum", "eğitim", "müzik", "siyaset", "röportaj", "kurgu", "oyun", "yemek", "seyahat",
    "nachrichten", "wissenschaft", "geschichte", "gesundheit", "wirtschaft", "gesellschaft", "bildung", "politik", "noticias", "ciencia", "historia", "salud", "negocios",
)

/** A search for a topic ("true crime") or the word "podcast" is likelier after shows than songs. */
internal fun podcastsLead(query: String): Boolean {
    val q = query.trim().lowercase()
    if (q.length < 4) return false
    if (Regex("""\b(podcasts?|pod|pódcasts?|podcast’ler|podcastler)\b""").containsMatchIn(q)) return true
    return podcastTopics.any { q == it || (q.length >= 5 && (it.startsWith(q) || q.startsWith(it))) }
}

@Composable
private fun FoundPodcasts(query: String) {
    val connection = com.enes.liquidtube.playback.LocalPlayerConnection.current ?: return
    var shows by remember(query) { mutableStateOf(emptyList<com.enes.innertube.models.CollectionItem>()) }
    LaunchedEffect(query) {
        shows = connection.searchPodcasts(query, SearchFilter.Podcasts).getOrNull()?.items.orEmpty()
            .filterIsInstance<com.enes.innertube.models.CollectionItem>().take(10)
    }
    if (shows.isNotEmpty()) CollectionShelf(tr("Podcasts", "Podcast’ler"), shows)
}

@Composable
private fun TopCollection(item: CollectionItem, onClick: () -> Unit) {
    val c = AppTheme.colors
    val menus = com.enes.liquidtube.ui.components.LocalMenus.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter)
            .then(Modifier.pressMenu(onClick = onClick, menu = { menus?.collection(item) }, pressedScale = 0.98f))
            .clip(RoundedCornerShape(12.dp))
            .background(c.elevated)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            item.thumbnailUrl,
            Modifier.size(84.dp),
            corner = if (item.type == CollectionType.ARTIST) 42.dp else 8.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = AppTheme.type.title3, color = c.label, maxLines = 2)
            Text(
                listOfNotNull(
                    item.type.name.lowercase().replaceFirstChar { it.uppercase() },
                    item.subtitle,
                ).joinToString(" · "),
                style = AppTheme.type.footnote,
                color = c.secondaryLabel,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = AppTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
            .background(if (c.isDark) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.1f) else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.055f))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = c.secondaryLabel, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    tr("Artists, Songs, Lyrics, and More", "Sanatçı, Şarkı, Söz ve Dahası"),
                    style = AppTheme.type.body,
                    color = c.secondaryLabel,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = AppTheme.type.body.copy(color = c.label),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Cancel, "Clear",
                tint = c.secondaryLabel,
                modifier = Modifier
                    .size(20.dp)
                    .clickable { onValueChange("") },
            )
        }
    }
}

private fun SearchFilter.localizedLabel(): String = when (this) {
    SearchFilter.All -> tr("Top Results", "Tüm Sonuçlar")
    SearchFilter.Songs -> tr("Songs", "Şarkılar")
    SearchFilter.Albums -> tr("Albums", "Albümler")
    SearchFilter.Artists -> tr("Artists", "Sanatçılar")
    SearchFilter.Playlists -> tr("Playlists", "Çalma Listeleri")
    SearchFilter.Community -> tr("Community Playlists", "Topluluk Listeleri")
    SearchFilter.Videos -> tr("Videos", "Videolar")
    SearchFilter.Podcasts -> tr("Podcasts", "Podcast’ler")
    SearchFilter.Episodes -> tr("Episodes", "Bölümler")
}

/** A song from your own library matching the search; [line] = the lyric that matched. */
private data class LibraryHit(val song: com.enes.innertube.models.SongItem, val line: String?)

@Composable
private fun LibraryHitRow(hit: LibraryHit, showDivider: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val menus = com.enes.liquidtube.ui.components.LocalMenus.current
    Row(
        Modifier
            .fillMaxWidth()
            .pressMenu(onClick = onClick, menu = { menus?.song(hit.song) }, highlight = true)
            .padding(start = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.enes.liquidtube.ui.components.Artwork(hit.song.thumbnailUrl, Modifier.size(46.dp), corner = 6.dp, small = true)
        Spacer(Modifier.width(13.dp))
        Box(Modifier.weight(1f).height(if (hit.line != null) 70.dp else 60.dp), contentAlignment = Alignment.CenterStart) {
            Column(Modifier.padding(end = Gutter)) {
                Text(hit.song.title, style = AppTheme.type.callout, color = c.label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(hit.song.artists, style = AppTheme.type.subhead.copy(fontSize = 14.sp), color = c.secondaryLabel, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                hit.line?.let {
                    Text(
                        "\u201C$it\u201D",
                        style = AppTheme.type.footnote.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                        color = c.accent,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
            if (showDivider) HorizontalDivider(Modifier.align(Alignment.BottomStart), thickness = 0.5.dp, color = c.separator)
        }
    }
}
