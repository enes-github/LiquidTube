package com.enes.liquidtube.qa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.FeedCache
import com.enes.liquidtube.data.SearchEntry
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.playback.PlayerConnection.Companion.toAutoMediaItem
import com.enes.liquidtube.sync.ServerApi
import com.enes.liquidtube.ui.theme.AppLanguage
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * The big screens rendered with real stores, a fake player and a fake server, in light/dark and en/tr, with hostile
 * data. The point is that nothing crashes and the screens' own logic runs; the look is for the emulator.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = QaApp::class)
class BigScreensTest(private val dark: Boolean, private val lang: String) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0} lang={1}")
        fun params() = listOf(arrayOf<Any>(true, "en"), arrayOf<Any>(false, "tr"))
    }

    @get:Rule val hangGuard = HangGuard()
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var h: PlaybackHarness
    private val app get() = ApplicationProvider.getApplicationContext<QaApp>()

    private val long = "‏מילים בעברית‎ A very long title that never fits 🎵 Şarkı Ünlü 夜に駆ける ".repeat(3)
    private val songs = listOf(
        SongItem("a", "First", "Artist A", "Album", "3:21"),
        SongItem("b", long, long, long, "1:02:03"),
        SongItem("c", "", ""),
        SongItem("local:1", "A File", "Me", thumbnailUrl = "content://x"),
        SongItem("e", "Episode", "Show", episode = true),
    )

    @Before fun setUp() {
        AppLanguage.code = lang
        ServerApi.transport = { _, _, _, _ -> JsonObject(emptyMap()) }
        h = PlaybackHarness(app).attach()
        app.harness = h
        app.sync = null
        repeat(3) { h.library.addRecent(songs[0]) }
        songs.forEach { h.library.addRecent(it); h.library.toggleFavorite(it) }
        h.library.listen(songs[0], 120_000)
    }

    @After fun tearDown() {
        ServerApi.transport = null
        AppLanguage.code = ""
        h.release()
    }

    private fun show(content: @Composable () -> Unit) {
        // Some screens animate forever (drifting pictures, the equalizer): the clock is moved by hand.
        rule.mainClock.autoAdvance = false
        rule.setContent { AppLocals(h.connection, dark) { Box(Modifier.fillMaxSize()) { content() } } }
        repeat(20) { rule.mainClock.advanceTimeBy(100); idleMain() }
        // A sheet or popup adds a second root: at least one must be there.
        org.junit.Assert.assertTrue(rule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().isNotEmpty())
    }

    private fun playing() {
        h.connection.play(songs.filter { !it.episode }, 0); idleMain()
        h.player.addMediaItems(listOf(SongItem("auto", "Auto", "X").toAutoMediaItem())); idleMain()
    }

    @Test fun nowPlaying() { playing(); show { com.enes.liquidtube.ui.player.NowPlayingScreen(h.connection, onCollapse = {}) } }
    @Test fun nowPlayingFile() { playing(); h.connection.playAt(3); idleMain(); show { com.enes.liquidtube.ui.player.NowPlayingScreen(h.connection, onCollapse = {}) } }
    @Test fun nowPlayingNothing() { show { com.enes.liquidtube.ui.player.NowPlayingScreen(h.connection, onCollapse = {}) } }
    @Test fun partyQueue() { playing(); show { com.enes.liquidtube.ui.player.PartyQueuePanel(h.connection, androidx.compose.ui.graphics.Color.Red) } }
    @Test fun playOn() { playing(); show { com.enes.liquidtube.ui.player.PlayOnSheet("a", onDismiss = {}) } }

    @Test fun library() { show { com.enes.liquidtube.ui.library.LibraryScreen({}, {}) } }
    @Test fun songList_favorites() { show { com.enes.liquidtube.ui.library.SongListScreen("favorites") {} } }
    @Test fun songList_recents() { show { com.enes.liquidtube.ui.library.SongListScreen("recents") {} } }
    @Test fun songList_downloads() { show { com.enes.liquidtube.ui.library.SongListScreen("downloads") {} } }
    @Test fun songList_offline() { show { com.enes.liquidtube.ui.library.SongListScreen("offline") {} } }
    @Test fun songList_smart_onrepeat() { show { com.enes.liquidtube.ui.library.SongListScreen("smart-onrepeat") {} } }
    @Test fun songList_smart_mostplayed() { show { com.enes.liquidtube.ui.library.SongListScreen("smart-mostplayed") {} } }
    @Test fun songList_local() { show { com.enes.liquidtube.ui.library.SongListScreen("local") {} } }
    @Test fun replay() { show { com.enes.liquidtube.ui.library.ReplayScreen {} } }
    @Test fun podcasts() { show { com.enes.liquidtube.ui.library.PodcastsScreen() } }
    @Test fun libraryGrid() { show { com.enes.liquidtube.ui.library.LibraryGridScreen({}, com.enes.liquidtube.ui.library.LibraryGridViewModel(SavedStateHandle(mapOf("kind" to "playlists")), h.repository)) } }

    @Test fun radio() { show { com.enes.liquidtube.ui.radio.RadioScreen() } }
    @Test fun stationList() { show { com.enes.liquidtube.ui.radio.StationList("near", h.connection) {} } }
    @Test fun stationPage() { show { com.enes.liquidtube.ui.radio.StationPage("pop", h.connection) {} } }

    @Test fun home() { show { com.enes.liquidtube.ui.home.HomeScreen(com.enes.liquidtube.ui.home.HomeViewModel(h.repository, h.auth, FeedCache(app))) } }
    @Test fun browse() { show { com.enes.liquidtube.ui.browse.BrowseScreen(com.enes.liquidtube.ui.browse.BrowseViewModel(h.repository, h.auth)) } }
    @Test fun search() {
        val history = SearchHistory(app)
        history.add(SearchEntry.Query("drake")); history.add(SearchEntry.Song(songs[1])); history.add(SearchEntry.Genre("Pop"))
        show { com.enes.liquidtube.ui.search.SearchScreen({}, com.enes.liquidtube.ui.search.SearchViewModel(h.repository, history)) }
    }
    @Test fun searchHistory() {
        val history = SearchHistory(app)
        repeat(30) { history.add(SearchEntry.Query("q$it")) }
        show { com.enes.liquidtube.ui.search.SearchHistoryScreen(onBack = {}, onRun = {}, viewModel = com.enes.liquidtube.ui.search.SearchHistoryViewModel(history)) }
    }

    @Test fun collection() {
        show { com.enes.liquidtube.ui.collection.CollectionScreen({}, com.enes.liquidtube.ui.collection.CollectionViewModel(SavedStateHandle(mapOf("browseId" to "MPREx")), h.repository, h.library, h.connection)) }
    }
    @Test fun section() { show { com.enes.liquidtube.ui.collection.SectionScreen({}, com.enes.liquidtube.ui.collection.SectionViewModel(SavedStateHandle(mapOf("browseId" to "UCx", "title" to "Albums")), h.repository)) } }
    @Test fun addSongs() {
        show { com.enes.liquidtube.ui.collection.AddSongsScreen({}, com.enes.liquidtube.ui.collection.AddSongsViewModel(SavedStateHandle(mapOf("playlistId" to "PL1", "title" to long)), h.repository, h.library, h.connection, h.settings)) }
    }
    @Test fun liquidPlaylist() { show { com.enes.liquidtube.ui.collection.LiquidPlaylistScreen("mine:x") {} } }
    @Test fun podcastPage() { show { com.enes.liquidtube.ui.collection.PodcastScreen("MPSPx") {} } }

    @Test fun account() { show { com.enes.liquidtube.ui.account.AccountScreen({}, {}, {}) } }
    @Test fun settingsPages() {
        show { com.enes.liquidtube.ui.account.PlaybackSettingsScreen {} }
    }
    @Test fun settingsLyrics() { show { com.enes.liquidtube.ui.account.LyricsSettingsScreen {} } }
    @Test fun settingsDownloads() { show { com.enes.liquidtube.ui.account.DownloadsSettingsScreen {} } }
    @Test fun settingsAppearance() { show { com.enes.liquidtube.ui.account.AppearanceSettingsScreen {} } }
    @Test fun settingsGeneral() { show { com.enes.liquidtube.ui.account.GeneralSettingsScreen {} } }
    @Test fun settingsAbout() { show { com.enes.liquidtube.ui.account.AboutSettingsScreen {} } }
    @Test fun settingsBackup() { show { com.enes.liquidtube.ui.account.BackupSettingsScreen {} } }
    @Test fun liquidAccount() { show { com.enes.liquidtube.ui.account.LiquidAccountScreen {} } }
    @Test fun youTubeAccount() { show { com.enes.liquidtube.ui.account.YouTubeAccountScreen({}, {}) } }
    @Test fun help() { show { com.enes.liquidtube.ui.account.HelpScreen({}, {}) } }
    @Test fun gestureGuide() { show { com.enes.liquidtube.ui.account.GestureGuideScreen {} } }
    @Test fun importScreen() { show { com.enes.liquidtube.ui.account.ImportScreen({}, {}, {}) } }
    @Test fun whatsNew() { show { com.enes.liquidtube.ui.help.WhatsNewScreen() } }

    @Test fun linkSheet() { show { com.enes.liquidtube.sync.LinkSheet(h.connection) } }
    @Test fun partyHost() { playing(); show { com.enes.liquidtube.sync.PartyHost(h.connection, {}) } }
    @Test fun groupHost() { playing(); show { com.enes.liquidtube.sync.PartyHost(h.connection, {}, group = true) } }
    @Test fun continueCard() { playing(); show { com.enes.liquidtube.sync.ContinueCard() } }
}
