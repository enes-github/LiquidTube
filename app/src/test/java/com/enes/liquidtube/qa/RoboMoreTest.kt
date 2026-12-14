package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.LyricLine
import com.enes.innertube.models.Lyrics
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.AuthStore
import com.enes.liquidtube.data.EpisodeState
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.LyricsStore
import com.enes.liquidtube.data.PodcastStore
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.data.Show
import com.enes.liquidtube.playback.NextPreloader
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.playback.SilenceDetector
import com.enes.liquidtube.playback.SkipAssist
import com.enes.liquidtube.playback.SkipOffer
import com.enes.liquidtube.playback.StreamResolver
import com.enes.liquidtube.sync.RemoteDevice
import com.enes.liquidtube.sync.RemoteState
import com.enes.liquidtube.sync.ServerSync
import com.enes.liquidtube.sync.SharedCache
import com.enes.liquidtube.sync.SharedPlaylist
import com.enes.liquidtube.sync.SharedSummary
import com.enes.liquidtube.sync.SyncState
import com.enes.liquidtube.sync.SyncedPlaylists
import com.enes.liquidtube.sync.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RoboMoreTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun <T> unsafe(c: Class<T>): T {
        val u = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        @Suppress("UNCHECKED_CAST")
        return u.javaClass.getMethod("allocateInstance", Class::class.java).invoke(u, c) as T
    }

    private fun field(o: Any, name: String): java.lang.reflect.Field {
        var k: Class<*>? = o.javaClass
        while (k != null) { runCatching { return k!!.getDeclaredField(name).apply { isAccessible = true } }; k = k.superclass }
        error("no field $name")
    }

    @After fun tidy() { SkipOffer.kind.value = null }

    // ------------------------------------------------------------ settings: every setter persists, keys don't collide

    @Test fun everySettingPersistsAndKeysDoNotCollide() {
        val s = SettingsStore(context)
        s.setDataSaver(true); s.setBoxyNowPlaying(true); s.setAutoplay(false); s.setCountPlays(false); s.setCrossfadeSeconds(7)
        s.setAutoSkip(true); s.setThemeMode("dark"); s.setSkipSponsors(false); s.toggleNoSkip("a"); s.toggleNoSkip("b"); s.toggleNoSkip("a")
        s.setAccent(4); s.setBackground("aurora"); s.setGlassRefraction(false); s.setSmartDownloads(false); s.setSmartSize(77)
        s.setSmartOnCellular(true); s.setCacheSizeMb(512); s.setPremiumAudio(false); s.setEqPreset("bass"); s.setSoundCheck(true)
        s.setTranslateLyrics(true); s.setTranslateTo("de"); s.setLockScreenLyrics(false); s.setAutoResume(false); s.setReleaseAlerts(false)
        s.setSocialAlerts(false); s.setAutoUpdateCheck(false); s.setStationStyle("discovery"); s.setOnboardingSeen()
        val r = SettingsStore(context)
        assertTrue(r.dataSaver.value); assertTrue(r.boxyNowPlaying.value); assertFalse(r.autoplay.value); assertFalse(r.countPlays.value)
        assertEquals(7, r.crossfadeSeconds.value); assertTrue(r.autoSkip.value); assertEquals("dark", r.themeMode.value); assertFalse(r.skipSponsors.value)
        assertEquals(setOf("b"), r.noSkipSongs.value); assertEquals(4, r.accent.value); assertEquals("aurora", r.background.value)
        assertFalse(r.glassRefraction.value); assertFalse(r.smartDownloads.value); assertEquals(77, r.smartSize.value); assertTrue(r.smartOnCellular.value)
        assertEquals(512, r.cacheSizeMb.value); assertFalse(r.premiumAudio.value); assertEquals("bass", r.eqPreset.value); assertTrue(r.soundCheck.value)
        assertTrue(r.translateLyrics.value); assertEquals("de", r.translateTo.value); assertFalse(r.lockScreenLyrics.value); assertFalse(r.autoResume.value)
        assertFalse(r.releaseAlerts.value); assertFalse(r.socialAlerts.value); assertFalse(r.autoUpdateCheck.value); assertEquals("discovery", r.stationStyle.value)
        assertTrue(r.onboardingSeen.value)
        r.replayOnboarding(); assertFalse(SettingsStore(context).onboardingSeen.value)
    }

    @Test fun languageFollowsThroughToYouTubeRequests() {
        val s = SettingsStore(context)
        s.setAppLanguage("tr")
        assertEquals("tr", com.enes.innertube.InnerTube.hl)
        assertEquals("TR", com.enes.innertube.InnerTube.gl)
        assertTrue(com.enes.liquidtube.ui.theme.AppLanguage.isTurkish)
        assertEquals("Ara", com.enes.liquidtube.ui.theme.tr("Search", "Ara"))
        s.setAppLanguage("")
        assertTrue(s.languageOptions().any { it.code == "" })
    }

    /** Settings take any value: a negative cache size or crossfade is stored as it is (the UI must never offer one). */
    @Test fun settingsDoNotValidate() {
        val s = SettingsStore(context)
        s.setCacheSizeMb(-1); s.setCrossfadeSeconds(-3); s.setAccent(999)
        assertEquals(-1, SettingsStore(context).cacheSizeMb.value)
        assertEquals(999, SettingsStore(context).accent.value)
    }

    // ------------------------------------------------------------ podcasts

    private val ep = SongItem("e1", "Ep", "Show", episode = true, addedBy = "maya")

    @Test fun episodePlaceRules() {
        val p = PodcastStore(context)
        p.save(ep, 4_999, 600_000)
        assertEquals(0L, p.resumeAt("e1"))                     // under 5 s is not a place
        p.save(ep, 60_000, 600_000)
        assertEquals(60_000L, p.resumeAt("e1"))
        assertNull(p.episodes.value["e1"]!!.song.addedBy)
        p.save(ep, 571_000, 600_000)                           // 600 s / 20 = 30 s from the end
        assertEquals(0L, p.resumeAt("e1"))
        assertTrue(p.episodes.value["e1"]!!.done)
        assertTrue(p.unfinished().isEmpty())
    }

    @Test fun shortAndUnknownLengthEpisodes() {
        val p = PodcastStore(context)
        p.save(ep, 58_000, 60_000)                             // 60 s / 20 = 3 s: 57 s counts as heard
        assertTrue(p.episodes.value["e1"]!!.done)
        p.put(mapOf("e1" to EpisodeState(ep, 9_000, 0, false, Long.MAX_VALUE - 1)))
        p.save(ep, 9_999_999, 0)                               // unknown length: never done, but older than the stored one
        assertEquals(9_000L, p.resumeAt("e1"))
    }

    @Test fun olderPlacesNeverOverwriteNewerAndTheStoreIsCapped() {
        val p = PodcastStore(context)
        p.put(mapOf("x" to EpisodeState(ep, 10_000, 0, false, 100)))
        p.put(mapOf("x" to EpisodeState(ep, 99_000, 0, false, 50)))
        assertEquals(10_000L, p.resumeAt("x"))
        p.put((0 until 450).associate { "id$it" to EpisodeState(ep.copy(id = "id$it"), 6_000, 0, false, 1_000L + it) })
        assertEquals(400, p.episodes.value.size)
        assertFalse(p.episodes.value.containsKey("x"))         // the oldest went
        assertEquals(20, p.unfinished().size)
        assertEquals("id449", p.unfinished().first().id)
    }

    @Test fun followAndTaste() {
        val p = PodcastStore(context)
        p.toggleFollow(Show("A", "a")); p.toggleFollow(Show("B", "b"))
        assertEquals(listOf("B", "A"), PodcastStore(context).followed.value.map { it.browseId })
        p.toggleFollow(Show("A", "a"))
        assertEquals(listOf("B"), p.followed.value.map { it.browseId })
        repeat(3) { p.liked("comedy") }
        assertEquals(3, p.taste("comedy")); assertEquals(0, p.taste("news"))
    }

    // ------------------------------------------------------------ lyrics kept on the phone

    @Test fun lyricsStoreWriteReadSearchAndNone() {
        LyricsStore.init(context)
        val song = SongItem("ly/1", "Song", "Artist")
        LyricsStore.write(song, Lyrics(synced = listOf(LyricLine(0, "Hello darkness my old friend"), LyricLine(5_000, "I've come to talk")), source = "LRCLIB"))
        assertTrue(LyricsStore.has("ly/1"))
        val back = LyricsStore.read("ly/1")!!
        assertEquals(2, back.synced!!.size); assertEquals("LRCLIB", back.source)
        val hit = LyricsStore.search("darkness my old")
        assertEquals("ly/1", hit.single().song.id)
        assertTrue(LyricsStore.search("abc").isEmpty())          // under 4 letters
        assertTrue(LyricsStore.search("friend darkness").isNotEmpty())   // all words, any order
        LyricsStore.markNone("nothing")
        assertTrue(LyricsStore.has("nothing"))
        assertNull(LyricsStore.read("nothing"))
        assertNull(LyricsStore.read("never"))
    }

    @Test fun lyricsImportRefusesPathsOutOfTheFolder() {
        LyricsStore.init(context)
        val dir = File(context.filesDir, "lyrics")
        LyricsStore.importRaw(mapOf("../escape.json" to "{}", "sub/x.json" to "{}", "ok.json" to "{}", "notjson.txt" to "x"))
        assertFalse(File(context.filesDir, "escape.json").exists())
        assertFalse(File(dir, "sub/x.json").exists())
        assertTrue(File(dir, "ok.json").exists())
        assertFalse(File(dir, "notjson.txt").exists())
    }

    @Test fun corruptLyricsFileReadsAsNothing() {
        LyricsStore.init(context)
        File(File(context.filesDir, "lyrics"), "bad.json").writeText("{oops")
        assertNull(LyricsStore.read("bad"))
    }

    // ------------------------------------------------------------ account playlists and the shared-playlist cache

    @Test fun syncedPlaylistsSkipBrokenRecordsAndSortByCreation() {
        val s = SyncState("dev")
        fun list(title: String, created: Long) = buildJsonObject {
            put("title", title); put("createdAt", created)
            put("songs", buildJsonArray { add(SongItem("a", "t", "x").json()); add(JsonPrimitive("junk")) })
        }
        s.put("playlist", "old", list("Old", 1), 1)
        s.put("playlist", "new", list("New", 5), 1)
        s.put("playlist", "broken", buildJsonObject { put("title", "no songs") }, 1)
        s.put("playlist", "gone", list("Gone", 9), 2, deleted = true)
        s.put("playlist", "blankcover", buildJsonObject { put("title", "C"); put("createdAt", 3); put("songs", JsonArray(emptyList())); put("cover", " ") }, 1)
        SyncedPlaylists.update(s)
        assertEquals(listOf("new", "blankcover", "old"), SyncedPlaylists.accounts.map { it.id })
        assertEquals(1, SyncedPlaylists.accounts.first().songs.size)
        assertNull(SyncedPlaylists.accounts[1].cover)
    }

    @Test fun sharedCacheKeepsPlaylistsOffline() {
        assertTrue(SharedCache.summaries(context).isEmpty())
        val sum = SharedSummary("id1", "T", "maya", true, 3, null)
        SharedCache.saveSummaries(context, listOf(sum))
        assertEquals(listOf(sum), SharedCache.summaries(context))
        val pl = SharedPlaylist("T", "maya", true, true, listOf("maya"), listOf(SongItem("a", "t", "x") to "maya"))
        SharedCache.savePlaylist(context, "id1", pl)
        assertEquals(pl, SharedCache.playlist(context, "id1"))
        assertNull(SharedCache.playlist(context, "other"))
        context.getSharedPreferences("shared_cache", Context.MODE_PRIVATE).edit().putString("summaries", "garbage").commit()
        assertTrue(SharedCache.summaries(context).isEmpty())
    }

    // ------------------------------------------------------------ ServerSync: the parts that need no server

    private fun sync(): ServerSync = ServerSync(
        context, LibraryStore(context), SettingsStore(context), SearchHistory(context), AuthStore(context),
        { error("the player is not used here") }, PodcastStore(context),
    )

    @Test fun qrCodes() {
        val s = sync()
        val base = "https://yilansoft.com/liquidtube/webplayer/link#"
        assertEquals(true to "ABC", s.parseQr(base + "r=ABC"))
        assertEquals(false to "XYZ", s.parseQr(base + "o=XYZ"))
        assertNull(s.parseQr(base + "x=1"))
        assertNull(s.parseQr("https://evil.example/link#r=ABC"))
        assertNull(s.parseQr("http://yilansoft.com/liquidtube/webplayer/link#r=ABC"))
        assertNull(s.parseQr(""))
        // an empty code is accepted as a code (the server then refuses it)
        assertEquals(true to "", s.parseQr(base + "r="))
    }

    private fun device(playing: Boolean, pos: Long, dur: Long, received: Long) =
        RemoteDevice("d", "Web", "web", RemoteState(SongItem("a", "t", "x"), playing, pos, dur), received)

    @Test fun remotePositionMovesOnWhilePlayingAndStaysInRange() {
        val s = sync()
        val now = System.currentTimeMillis()
        assertEquals(10_000L, s.positionOf(device(false, 10_000, 200_000, now - 5_000)))
        val moved = s.positionOf(device(true, 10_000, 200_000, now - 5_000))
        assertTrue(moved in 15_000L..16_000L)
        assertEquals(200_000L, s.positionOf(device(true, 190_000, 200_000, now - 60_000)))
        assertEquals(0L, s.positionOf(device(true, 0, 200_000, now + 60_000)))       // clock skew: report from the future
        assertEquals(0L, s.positionOf(RemoteDevice("d", "n", "web")))
        assertEquals(-1L + 1, s.positionOf(device(false, -5, 0, now)))             // negative positions are clamped
    }

    @Test fun signedOutCommandsDoNothing() {
        val s = sync()
        s.command("d", "play")
        assertTrue(s.devices.value.isEmpty())
        assertFalse(s.status.value.signedIn)
        assertEquals("https://yilansoft.com/liquidtube/webplayer/party/AB", s.partyLink("AB"))
    }

    private fun setState(s: ServerSync, st: SyncState) { field(s, "state").set(s, st) }

    private fun place(songs: Int, index: Any?, device: String, at: Long = System.currentTimeMillis()) = buildJsonObject {
        put("songs", buildJsonArray { repeat(songs) { add(SongItem("s$it", "t", "x").json()) } })
        when (index) { is Int -> put("index", index); is String -> put("index", index); null -> {}; else -> put("index", index as kotlinx.serialization.json.JsonElement) }
        put("positionMs", 1234); put("device", device); put("name", "Laptop")
    } to at

    @Test fun continueCardsFromOtherDevices() {
        val s = sync()
        val st = SyncState("me")
        val now = System.currentTimeMillis()
        val (a, _) = place(3, 1, "web-1"); st.put("session", "music:web-1", a, now)
        val (c, _) = place(2, 1, "old-app"); st.put("session", "current", c, now)
        val (d, _) = place(2, 0, "me"); st.put("session", "music:me", d, now)             // this phone: never offered
        val (e, _) = place(2, 5, "web-2"); st.put("session", "music:web-2", e, now)       // index out of range
        val (f, _) = place(2, 0, "web-3"); st.put("session", "podcast:web-3", f, now - 40L * 86_400_000)   // too old
        setState(s, st)
        val others = s.others()
        assertEquals(setOf("web-1", "old-app"), others.map { it.device }.toSet())   // an older app only writes "current"
        val web = others.first { it.device == "web-1" }
        assertEquals(1, web.index)
        assertEquals(1234L, web.positionMs)
    }

    @Test fun currentOfADeviceThatKeepsItsOwnPlaceIsNotShownTwice() {
        val s = sync()
        val st = SyncState("me")
        val now = System.currentTimeMillis()
        st.put("session", "music:web-1", place(3, 1, "web-1").first, now)
        st.put("session", "current", place(3, 1, "web-1").first, now)
        setState(s, st)
        assertEquals(1, s.others().size)
    }

    @Test fun elsewhereSkipsWhatIsAlreadyLoaded() {
        val s = sync()
        val st = SyncState("me")
        st.put("session", "current", place(3, 2, "web-1").first, System.currentTimeMillis())
        setState(s, st)
        assertEquals("s2", s.elsewhere(null)!!.songs[2].id)
        assertNull(s.elsewhere("s2"))
        assertNotNull(s.elsewhere("other"))
    }

    @Test fun indexWrittenAsTextIsRead() {
        val s = sync()
        val st = SyncState("me")
        st.put("session", "music:web-1", place(3, "2", "web-1").first, System.currentTimeMillis())
        setState(s, st)
        assertEquals(2, s.others().single().index)
    }

    /** BUG (crash): a Continue record whose "index" is not a primitive makes others()/elsewhere() throw; they run in composition (Continue cards). */
    @Test fun bug_malformedContinueRecordCrashesTheCards() {
        val s = sync()
        val st = SyncState("me")
        st.put("session", "music:web-1", place(3, buildJsonObject { put("x", 1) }, "web-1").first, System.currentTimeMillis())
        setState(s, st)
        assertTrue(s.others().isEmpty())
    }

    @Suppress("UNCHECKED_CAST")
    private fun batch(s: ServerSync) = ServerSync::class.java.getDeclaredMethod("batch").apply { isAccessible = true }.invoke(s) as List<String>

    @Test fun uploadBatchesAreCappedByCountAndSize() {
        val s = sync()
        val st = SyncState("me")
        repeat(700) { st.put("favorite", "f$it", JsonNull, 1) }
        setState(s, st)
        assertEquals(500, batch(s).size)
        val big = SyncState("me")
        val blob = JsonPrimitive("x".repeat(2_000_000))
        repeat(3) { big.put("snapshot", "list:$it#0", blob, 1) }
        setState(s, big)
        assertEquals(1, batch(s).size)                     // the first big one alone (2 MB), the second would pass 3 MB
        val huge = SyncState("me")
        huge.put("snapshot", "list:h#0", JsonPrimitive("y".repeat(4_000_000)), 1)
        setState(s, huge)
        assertEquals(1, batch(s).size)                     // a single record over the limit still goes
    }

    @Test fun dirtyIdsWithoutARecordAreSkipped() {
        val s = sync()
        val st = SyncState("me")
        st.dirty += "favorite\nghost"
        setState(s, st)
        assertTrue(batch(s).isEmpty())
    }

    // ------------------------------------------------------------ fake player for NextPreloader and SkipAssist

    private class FakePlayer(var items: List<MediaItem>, var index: Int = 0) {
        var playWhenReady = true
        var playing = true
        var position = 0L
        var duration = C.TIME_UNSET
        val seeks = mutableListOf<Long>()
        val player: Player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, m, args ->
            when (m.name) {
                "getCurrentMediaItem" -> items.getOrNull(index)
                "getPlayWhenReady" -> playWhenReady
                "isPlaying" -> playing
                "getNextMediaItemIndex" -> if (index + 1 < items.size) index + 1 else C.INDEX_UNSET
                "getMediaItemAt" -> items[args!![0] as Int]
                "getCurrentPosition" -> position
                "getDuration" -> duration
                "seekTo" -> { if (args?.size == 1) { seeks += args[0] as Long; position = args[0] as Long }; null }
                "hashCode" -> System.identityHashCode(this)
                "equals" -> false
                "toString" -> "FakePlayer"
                else -> null
            }
        } as Player
    }

    private fun item(id: String, episode: Boolean = false) = MediaItem.Builder().setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(id).setExtras(Bundle().apply { if (episode) putBoolean(PlayerConnection.KEY_EPISODE, true) }).build()).build()

    private fun preloader(p: FakePlayer, saved: (String) -> Boolean) = NextPreloader(
        p.player, CacheDataSource.Factory(), unsafe(StreamResolver::class.java), CoroutineScope(Dispatchers.Unconfined),
        saved, { true }, {}, {},
    )

    private fun target(n: NextPreloader) = field(n, "targetId").get(n) as String?

    @Test fun preloaderTargetsTheNextSongOnlyWhilePlaying() {
        val p = FakePlayer(listOf(item("a"), item("b"), item("c")))
        val n = preloader(p) { false }
        p.playWhenReady = false
        n.onMediaItemTransition(null, 0)
        assertNull(target(n))                               // paused: nothing new starts
        p.playWhenReady = true
        n.onPlayWhenReadyChanged(true, 0)
        assertEquals("b", target(n))
        p.index = 2
        n.onMediaItemTransition(null, 0)
        assertNull(target(n))                               // last song: nothing next
        n.release()
    }

    @Test fun savedSongsAreNotFetchedAgain() {
        val p = FakePlayer(listOf(item("a"), item("b")))
        val n = preloader(p) { it == "b" }
        n.onTimelineChanged(androidx.media3.common.Timeline.EMPTY, 0)
        assertEquals("b", target(n))
        assertNull(field(n, "job").get(n))                  // no job for a saved song
        n.onRepeatModeChanged(Player.REPEAT_MODE_ALL)
        n.onShuffleModeEnabledChanged(true)
        n.release()
    }

    @Test fun localFilesAndStationsCountAsSavedInTheService() {
        // PlaybackService passes isSaved = { LocalMusic.isLocal(it) || ... }: files and stations are never preloaded.
        val p = FakePlayer(listOf(item("a"), item("radio:x~aHR0cA")))
        val n = preloader(p) { com.enes.liquidtube.data.LocalMusic.isLocal(it) }
        n.onMediaItemTransition(null, 0)
        assertNull(field(n, "job").get(n))
        n.release()
    }

    // SkipAssist.update() through the fake player

    private fun segment(start: Long, end: Long, kind: SkipOffer.Kind): Any {
        val k = Class.forName("com.enes.liquidtube.playback.SkipAssist\$Segment")
        return k.getDeclaredConstructor(Long::class.java, Long::class.java, SkipOffer.Kind::class.java).apply { isAccessible = true }.newInstance(start, end, kind)
    }

    private class Harness(val p: FakePlayer, val assist: SkipAssist, val skipped: MutableList<SkipOffer.Kind>, var auto: Boolean, var excluded: Boolean)

    private fun harness(items: List<MediaItem>, sponsors: Boolean = false): Harness {
        val p = FakePlayer(items)
        val skipped = mutableListOf<SkipOffer.Kind>()
        lateinit var h: Harness
        val exo = ExoPlayer.Builder(context).setLooper(Looper.getMainLooper()).build()
        val assist = SkipAssist(
            { p.player }, { exo }, SilenceDetector(), unsafe(com.enes.liquidtube.data.MusicRepository::class.java),
            CoroutineScope(Dispatchers.Unconfined), { h.auto }, { h.excluded }, { skipped += it }, { sponsors },
        )
        h = Harness(p, assist, skipped, auto = true, excluded = false)
        return h
    }

    private fun update(h: Harness) = SkipAssist::class.java.getDeclaredMethod("update").apply { isAccessible = true }.invoke(h.assist)
    private fun setSegments(h: Harness, vararg s: Any) = field(h.assist, "segments").set(h.assist, s.toList())

    @Test fun introIsSkippedOnceAndSeekingBackIsRespected() {
        val h = harness(listOf(item("song")))
        update(h)                                            // learns the song
        setSegments(h, segment(0, 20_000, SkipOffer.Kind.INTRO))
        h.p.position = 1_000
        update(h)
        assertEquals(listOf(20_000L), h.p.seeks)
        assertEquals(listOf(SkipOffer.Kind.INTRO), h.skipped)
        h.p.position = 2_000                                 // the listener went back to hear it
        update(h)
        assertEquals(1, h.p.seeks.size)
        assertNull(SkipOffer.kind.value)
    }

    @Test fun withoutAutoSkipThePillIsOffered() {
        val h = harness(listOf(item("song")))
        h.auto = false
        update(h)
        setSegments(h, segment(30_000, 60_000, SkipOffer.Kind.BREAK))
        h.p.position = 40_000
        update(h)
        assertEquals(SkipOffer.Kind.BREAK, SkipOffer.kind.value)
        SkipOffer.skip()
        assertEquals(listOf(60_000L), h.p.seeks)
        h.p.position = 58_600                                // inside the last 1.5 s: nothing offered
        update(h)
        assertNull(SkipOffer.kind.value)
    }

    @Test fun pausedExcludedAndChangedSongs() {
        val h = harness(listOf(item("song"), item("next")))
        update(h)
        setSegments(h, segment(0, 20_000, SkipOffer.Kind.INTRO))
        h.p.playing = false; h.p.position = 1_000
        update(h)
        assertTrue(h.p.seeks.isEmpty())                      // never skips while paused
        h.p.playing = true; h.excluded = true
        update(h)
        assertTrue(h.p.seeks.isEmpty())                      // "always play in full"
        h.excluded = false
        h.p.index = 1                                        // another song: old segments are forgotten
        update(h)
        assertTrue(h.p.seeks.isEmpty())
        h.p.index = 5                                        // nothing current
        update(h)
        assertNull(SkipOffer.kind.value)
    }

    @Test fun podcastsSkipOnlyPaidReads() {
        @Suppress("UNCHECKED_CAST")
        val cache = field(com.enes.liquidtube.data.SponsorSegments, "cache").get(com.enes.liquidtube.data.SponsorSegments) as HashMap<String, List<LongRange>>
        synchronized(cache) { cache["ep"] = listOf(10_000L..40_000L) }
        val h = harness(listOf(item("ep", episode = true)), sponsors = true)
        update(h)
        val deadline = System.currentTimeMillis() + 3_000
        while ((field(h.assist, "segments").get(h.assist) as List<*>).isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(20)
        h.p.position = 12_000
        update(h)
        assertEquals(listOf(40_000L), h.p.seeks)
        assertEquals(listOf(SkipOffer.Kind.SPONSOR), h.skipped)
        val off = harness(listOf(item("ep", episode = true)), sponsors = false)
        update(off)
        off.p.position = 12_000
        update(off)
        assertTrue(off.p.seeks.isEmpty())
        shadowOf(Looper.getMainLooper()).idle()
        h.assist.release()
    }

    // ------------------------------------------------------------ the listening cache's evictor (private class)

    private fun evictor(max: () -> Long): CacheEvictor {
        val k = Class.forName("com.enes.liquidtube.download.SizedLruEvictor")
        return k.getDeclaredConstructor(kotlin.jvm.functions.Function0::class.java).apply { isAccessible = true }.newInstance(max) as CacheEvictor
    }

    private fun cache(onRemove: (CacheSpan) -> Unit): Cache = Proxy.newProxyInstance(Cache::class.java.classLoader, arrayOf(Cache::class.java)) { _, m, args ->
        if (m.name == "removeSpan") onRemove(args!![0] as CacheSpan)
        null
    } as Cache

    @Test fun evictorDropsTheLeastRecentlyUsedFirst() {
        var max = 300L
        val e = evictor { max }
        val removed = mutableListOf<String>()
        lateinit var c: Cache
        c = cache { span -> removed += span.key; e.onSpanRemoved(c, span) }
        e.onSpanAdded(c, CacheSpan("old", 0, 100, 1, File("a")))
        e.onSpanAdded(c, CacheSpan("mid", 0, 100, 2, File("b")))
        e.onSpanAdded(c, CacheSpan("new", 0, 100, 3, File("c")))
        assertTrue(removed.isEmpty())
        e.onSpanTouched(c, CacheSpan("old", 0, 100, 1, File("a")), CacheSpan("old", 0, 100, 4, File("a")))   // played again
        e.onStartFile(c, "next", 0, 150)
        assertEquals(listOf("mid", "new"), removed)
        max = 0
        val ev = e.javaClass.getDeclaredMethod("evictNow", Cache::class.java).apply { isAccessible = true }
        ev.invoke(e, c)
        assertEquals(listOf("mid", "new", "old"), removed)
        e.onStartFile(c, "unknown", 0, C.LENGTH_UNSET.toLong())   // unknown length: nothing to make room for
        assertTrue(e.requiresCacheSpanTouches())
    }
}
