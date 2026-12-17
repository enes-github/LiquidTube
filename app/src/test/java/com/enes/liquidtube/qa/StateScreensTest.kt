package com.enes.liquidtube.qa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.BrowsePage
import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.CollectionType
import com.enes.innertube.models.FeedShelf
import com.enes.innertube.models.HomeChip
import com.enes.innertube.models.SearchFilter
import com.enes.innertube.models.SearchResults
import com.enes.innertube.models.SectionChip
import com.enes.innertube.models.SectionRef
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.FeedCache
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.sync.ActiveParty
import com.enes.liquidtube.sync.PartyState
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.ui.collection.CollectionUiState
import com.enes.liquidtube.ui.collection.SectionUiState
import com.enes.liquidtube.ui.search.SearchUiState
import com.enes.liquidtube.ui.theme.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** Screens with real content in their state (the network is closed, so the content is handed in). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = QaApp::class)
class StateScreensTest(private val dark: Boolean, private val lang: String) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0} lang={1}")
        fun params() = listOf(arrayOf<Any>(true, "en"), arrayOf<Any>(false, "tr"))
    }

    @get:Rule val hangGuard = HangGuard()
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var h: PlaybackHarness
    private val app get() = ApplicationProvider.getApplicationContext<QaApp>()
    private val long = "A very long title that never fits on a phone 🎵 Şarkı Ünlü עברית ".repeat(2)
    private val songs = (0 until 12).map { SongItem("s$it", if (it == 3) long else "Song $it", "Artist ${it % 3}", "Album", "3:0$it", null, "UC$it", "MPRE$it", "set$it") }
    private val cols = listOf(
        CollectionItem("MPRE1", "Album One", "Artist · 2024", null, CollectionType.ALBUM),
        CollectionItem("VLPL1", long, "Playlist · 20 songs", null, CollectionType.PLAYLIST),
        CollectionItem("UC1", "An Artist", "1M subscribers", null, CollectionType.ARTIST),
    )

    @Before fun setUp() {
        AppLanguage.code = lang
        NoNetwork.install()
        ServerApi.transport = { _, _, _, _ -> JsonObject(emptyMap()) }
        h = PlaybackHarness(app).attach()
        app.harness = h; app.sync = null
    }

    @After fun tearDown() { ServerApi.transport = null; AppLanguage.code = ""; PartyState.leave(); h.release() }

    private fun pump(times: Int = 20) = repeat(times) { rule.mainClock.advanceTimeBy(100); idleMain(); Thread.sleep(2) }

    private fun show(content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { AppLocals(h.connection, dark) { Box(Modifier.fillMaxSize()) { content() } } }
        pump()
    }

    private fun tapText(t: String) { val n = rule.onAllNodesWithText(t, useUnmergedTree = true); if (n.fetchSemanticsNodes().isNotEmpty()) { n[0].performClick(); pump(5) } }

    @Suppress("UNCHECKED_CAST")
    private fun <T> stateOf(vm: Any) = vm.getField("_state") as MutableStateFlow<T>

    private fun page(type: CollectionType, editable: Boolean = false) = BrowsePage(
        browseId = when (type) { CollectionType.ARTIST -> "UCx"; CollectionType.ALBUM -> "MPREx"; else -> "VLPLx" }, type = type, title = long,
        subtitle = "Album · 2024", strapline = "Artist", straplineId = "UC1", meta = "12 songs • 40 minutes", description = long.repeat(5),
        songs = songs, shelves = listOf(FeedShelf("Albums", collections = cols), FeedShelf("Songs", songs = songs.take(4)), FeedShelf("Mixed", songs.take(2), cols)),
        playlistId = "PLx", editable = editable, privacy = "PRIVATE", channelId = "UCx", audience = "2M monthly audience", songsMore = SectionRef("MPAD"),
    )

    private fun collection(p: BrowsePage) {
        val vm = com.enes.liquidtube.ui.collection.CollectionViewModel(SavedStateHandle(mapOf("browseId" to p.browseId)), h.repository, h.library, h.connection)
        show { com.enes.liquidtube.ui.collection.CollectionScreen({}, vm) }
        pump(10)
        stateOf<CollectionUiState>(vm).value = CollectionUiState(page = p, isLoading = false)
        pump()
        tapText("Song 1"); tapText("Song 2")
    }

    @Test fun album() = collection(page(CollectionType.ALBUM))
    @Test fun ownPlaylist() = collection(page(CollectionType.PLAYLIST, editable = true))
    @Test fun artist() = collection(page(CollectionType.ARTIST))
    @Test fun emptyPlaylist() = collection(page(CollectionType.PLAYLIST).copy(songs = emptyList(), shelves = emptyList()))

    @Test fun section() {
        val vm = com.enes.liquidtube.ui.collection.SectionViewModel(SavedStateHandle(mapOf("browseId" to "UCx", "title" to "Albums")), h.repository)
        show { com.enes.liquidtube.ui.collection.SectionScreen({}, vm) }
        pump(10)
        stateOf<SectionUiState>(vm).value = SectionUiState(items = cols + songs, chips = listOf(SectionChip("Albums", SectionRef("a"), true), SectionChip("Singles", SectionRef("b"), false)), isLoading = false)
        pump()
        tapText("A–Z"); tapText("Newest"); tapText("Oldest")
    }

    @Test fun homeFromTheSavedFeed() {
        runBlocking { FeedCache(app).write(listOf(FeedShelf("Quick picks", songs), FeedShelf("Albums for you", collections = cols), FeedShelf("Mixed", songs.take(3), cols), FeedShelf("Top", songs.take(6))), listOf(HomeChip("Relax", "p"), HomeChip("Energy", "q")), signedIn = false) }
        show { com.enes.liquidtube.ui.home.HomeScreen(com.enes.liquidtube.ui.home.HomeViewModel(h.repository, h.auth, FeedCache(app))) }
        pump(30)
        tapText("Relax")
    }

    @Test fun searchWithResults() {
        val vm = com.enes.liquidtube.ui.search.SearchViewModel(h.repository, SearchHistory(app))
        show { com.enes.liquidtube.ui.search.SearchScreen({}, vm) }
        stateOf<SearchUiState>(vm).value = SearchUiState(query = "song", results = SearchResults(songs[0], cols[2], songs, listOf(cols[2]), listOf(cols[0]), listOf(cols[1])))
        pump()
        tapText("Song 1")
        stateOf<SearchUiState>(vm).value = SearchUiState(query = "song", filter = SearchFilter.Songs, filtered = songs + cols, continuation = "next")
        pump()
        stateOf<SearchUiState>(vm).value = SearchUiState(query = "song", error = "Offline")
        pump()
    }

    @Test fun libraryWhileInAParty() {
        PartyState.join(ActiveParty("P1", "Road trip"))
        songs.forEach { h.library.addRecent(it); h.library.toggleFavorite(it) }
        show { com.enes.liquidtube.ui.library.LibraryScreen({}, {}) }
    }

    @Test fun longSortedLibraryListShowsTheIndex() {
        (0 until 60).map { SongItem("x$it", "${('A' + it % 26)} song $it", "a") }.forEach { h.library.toggleFavorite(it) }
        h.settings.setSongOrder("library", com.enes.liquidtube.data.SongOrder.Name)
        show { com.enes.liquidtube.ui.library.SongListScreen("favorites") {} }
        // shows while the list moves
        rule.onAllNodesWithText("A song 0", useUnmergedTree = true).let { if (it.fetchSemanticsNodes().isNotEmpty()) it[0].performTouchInput { swipeUp() } }
        pump(3)
    }
}
