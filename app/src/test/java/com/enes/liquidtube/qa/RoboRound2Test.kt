package com.enes.liquidtube.qa

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.enes.innertube.models.CollectionItem
import com.enes.innertube.models.CollectionType
import com.enes.innertube.models.FeedShelf
import com.enes.innertube.models.HomeChip
import com.enes.innertube.models.SectionRef
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.data.AuthStore
import com.enes.liquidtube.data.Backup
import com.enes.liquidtube.data.FeedCache
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.OfflineArt
import com.enes.liquidtube.data.PodcastStore
import com.enes.liquidtube.data.ProblemReport
import com.enes.liquidtube.data.SearchEntry
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.data.SongOrder
import com.enes.liquidtube.data.Translations
import com.enes.liquidtube.data.Usage
import com.enes.liquidtube.sync.RemoteDevice
import com.enes.liquidtube.sync.RemoteState
import com.enes.liquidtube.sync.ServerSync
import com.enes.liquidtube.sync.SyncReconciler
import com.enes.liquidtube.sync.SyncedPlaylists
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RoboRound2Test {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun sync(): ServerSync = ServerSync(
        context, LibraryStore(context), SettingsStore(context), SearchHistory(context), AuthStore(context),
        { error("no player") }, PodcastStore(context),
    )

    // ------------------------------------------------------------ the account's own playlists (signed out: kept here)

    @Test fun accountPlaylistsCreateChangeDelete() = runBlocking {
        val s = sync()
        val file = SongItem("local:5", "f", "me")
        val id = s.createAccountPlaylist("Road trip", listOf(SongItem("a", "A", "x"), file, SongItem("b", "B", "x")))
        val made = SyncedPlaylists.accounts.first { it.id == id }
        assertEquals("Road trip", made.title)
        assertEquals("files never go into an account playlist", listOf("a", "b"), made.songs.map { it.id })
        s.changeAccountPlaylist(id) { it.copy(title = "Renamed", songs = it.songs.reversed(), cover = "https://x/c.jpg") }
        val changed = SyncedPlaylists.accounts.first { it.id == id }
        assertEquals("Renamed", changed.title); assertEquals(listOf("b", "a"), changed.songs.map { it.id }); assertEquals("https://x/c.jpg", changed.cover)
        assertEquals(made.createdAt, changed.createdAt)
        s.changeAccountPlaylist("missing") { error("must not be called") }
        s.deleteAccountPlaylist(id)
        assertTrue(SyncedPlaylists.accounts.none { it.id == id })
        assertTrue(s.together.value >= 3)
    }

    @Test fun accountPlaylistsKeepAtMost500Songs() = runBlocking {
        val s = sync()
        val id = s.createAccountPlaylist("Big", List(700) { SongItem("s$it", "t", "x") })
        assertEquals(500, SyncedPlaylists.accounts.first { it.id == id }.songs.size)
    }

    @Test fun liveEventsAndRemoteDevices() {
        val s = sync()
        val handle = ServerSync::class.java.getDeclaredMethod("handle", JsonObject::class.java).apply { isAccessible = true }
        val before = s.together.value
        handle.invoke(s, buildJsonObject { put("type", "together") })
        handle.invoke(s, buildJsonObject { put("type", "nothing-known") })
        handle.invoke(s, buildJsonObject { put("type", "sync") })          // signed out: nothing to do
        handle.invoke(s, buildJsonObject { })
        idle()
        assertEquals(before + 1, s.together.value)

        // a device playing elsewhere is picked up while this phone is quiet; × releases it
        val devices = ServerSync::class.java.getDeclaredField("_devices").apply { isAccessible = true }.get(s) as kotlinx.coroutines.flow.MutableStateFlow<List<RemoteDevice>>
        val follow = ServerSync::class.java.getDeclaredMethod("follow", Boolean::class.java).apply { isAccessible = true }
        devices.value = listOf(RemoteDevice("web", "Web", "web", RemoteState(SongItem("a", "t", "x"), playing = true)))
        follow.invoke(s, false)
        assertEquals("web", s.remote.value?.id)
        follow.invoke(s, true)
        assertNull("this phone plays: nothing to control", s.remote.value)
        follow.invoke(s, false)
        s.release()
        assertNull(s.remote.value)
        follow.invoke(s, false)
        assertNull("a released device isn't picked up again while it keeps playing", s.remote.value)
        devices.value = listOf(RemoteDevice("web", "Web", "web", RemoteState(SongItem("a", "t", "x"), playing = false)))
        follow.invoke(s, false)
        devices.value = listOf(RemoteDevice("web", "Web", "web", RemoteState(SongItem("a", "t", "x"), playing = true)))
        follow.invoke(s, false)
        assertEquals("once it stopped, it can be picked up again", "web", s.remote.value?.id)
    }

    @Test fun signOutAndResetForgetTheAccount() {
        val s = sync()
        context.getSharedPreferences("server_sync", Context.MODE_PRIVATE).edit().putString("account", "maya").putString("email", "m@x").commit()
        s.signOut()
        assertFalse(s.status.value.signedIn)
        assertNull(context.getSharedPreferences("server_sync", Context.MODE_PRIVATE).getString("account", null))
        s.reset()
        assertFalse(File(context.filesDir, "server_sync.json").exists())
        assertTrue(s.devices.value.isEmpty())
    }

    @Test fun malformedSavedStateStartsFresh() {
        File(context.filesDir, "server_sync.json").writeText("{broken")
        val s = sync()
        assertTrue(s.others().isEmpty())
        assertNull(s.elsewhere(null))
    }

    // ------------------------------------------------------------ backups

    @Test fun outboundSessionKeepsFlagsAndIndexInStep() {
        val json = kotlinx.serialization.json.Json
        val songs = listOf(SongItem("a", "t", "x"), SongItem("local:1", "f", "x"), SongItem("b", "t", "x"), SongItem("radio:s~aHR0cA", "r", "x"))
        val queue = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(SongItem.serializer()), songs)
        val out = Backup.outboundSession(mapOf("queue" to queue, "index" to 2, "position" to 5L, "queue_flags" to "-pa-", "shuffle" to false))
        assertEquals(1, out["index"])
        assertEquals("-a", out["queue_flags"])
        assertEquals(5L, out["position"])
        assertFalse((out["queue"] as String).contains("local:"))
        // the current song is a file: the queue is not carried at all
        val gone = Backup.outboundSession(mapOf("queue" to queue, "index" to 1, "position" to 9L, "queue_flags" to "----"))
        assertNull(gone["queue"]); assertNull(gone["index"]); assertNull(gone["position"]); assertNull(gone["queue_flags"])
        // a slot keeps its place on the same song
        val slot = buildJsonObject { put("songs", JsonArray(songs.map { kotlinx.serialization.json.Json.encodeToJsonElement(SongItem.serializer(), it) })); put("index", 3); put("positionMs", 1); put("at", 2) }.toString()
        assertNull(Backup.outboundSession(mapOf("slot_music" to slot))["slot_music"])
        val slot2 = slot.replace("\"index\":3", "\"index\":2")
        val kept = kotlinx.serialization.json.Json.parseToJsonElement(Backup.outboundSession(mapOf("slot_podcast" to slot2))["slot_podcast"] as String).jsonObject
        assertEquals(JsonPrimitive(1), kept["index"])
        assertEquals(2, (kept["songs"] as JsonArray).size)
        // junk is dropped, other values kept as they are
        val junk = Backup.outboundSession(mapOf("queue" to "not json", "slot_music" to "{", "repeat" to 2))
        assertNull(junk["queue"]); assertNull(junk["slot_music"]); assertEquals(2, junk["repeat"])
    }

    @Test fun backupRoundTripRestoresStores() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putInt("accent", 3).putBoolean("autoplay", false)
            .putLong("x_long", 5L).putFloat("x_float", 1.5f).putStringSet("no_skip_songs", setOf("a", "b")).putString("theme_mode", "dark").commit()
        val out = File(context.cacheDir, "b.json")
        runBlocking { Backup.export(context, Uri.fromFile(out)).getOrThrow() }
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val shadow = shadowOf(context.contentResolver)
        shadow.registerInputStream(Uri.parse("content://backup/1"), out.inputStream())
        runBlocking { Backup.restore(context, Uri.parse("content://backup/1")).getOrThrow() }
        val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        assertEquals(3, p.getInt("accent", 0)); assertFalse(p.getBoolean("autoplay", true)); assertEquals(5L, p.getLong("x_long", 0))
        assertEquals(1.5f, p.getFloat("x_float", 0f)); assertEquals(setOf("a", "b"), p.getStringSet("no_skip_songs", null)); assertEquals("dark", p.getString("theme_mode", null))
    }

    @Test fun restoreRefusesSomethingElse() {
        shadowOf(context.contentResolver).registerInputStream(Uri.parse("content://backup/2"), """{"app":"Other"}""".byteInputStream())
        assertTrue(runBlocking { Backup.restore(context, Uri.parse("content://backup/2")) }.isFailure)
        shadowOf(context.contentResolver).registerInputStream(Uri.parse("content://backup/3"), "not json".byteInputStream())
        assertTrue(runBlocking { Backup.restore(context, Uri.parse("content://backup/3")) }.isFailure)
    }

    // ------------------------------------------------------------ the saved Home feed

    @Test fun feedCacheRoundTripKeepsTheMixedOrder() = runBlocking {
        val cache = FeedCache(context)
        val song = SongItem("s", "t", "a"); val col = CollectionItem("MPRE1", "Al", type = CollectionType.ALBUM)
        val shelf = FeedShelf("Mixed", listOf(song), listOf(col), items = listOf(col, song), more = SectionRef("FE", "p", null))
        cache.write(listOf(shelf), listOf(HomeChip("Relax", "pr")), signedIn = true)
        val (shelves, chips) = cache.read(signedIn = true)!!
        assertEquals(listOf(col, song), shelves.single().items)
        assertEquals("FE", shelves.single().more?.browseId)
        assertEquals("Relax", chips.single().title)
        assertNull("someone else's Home is not shown", cache.read(signedIn = false))
        File(context.filesDir, "home_feed.json").writeText("garbage")
        assertNull(cache.read(true))
    }

    // ------------------------------------------------------------ small data helpers

    @Test fun offlineArtKeys() {
        assertEquals("vi_abc-_1", OfflineArt.key("https://i.ytimg.com/vi/abc-_1/hqdefault.jpg?x=1"))
        assertEquals(OfflineArt.key("https://lh3.googleusercontent.com/x=w60-h60"), OfflineArt.key("https://lh3.googleusercontent.com/x=w544-h544"))
        assertTrue(OfflineArt.key("https://a/b") != OfflineArt.key("https://a/c"))
        OfflineArt.init(context)
        assertFalse(OfflineArt.has("https://a/b")); assertNull(OfflineArt.fileFor("https://a/b"))
    }

    @Test fun problemReportsRemovePrivateData() {
        val text = "Cookie: SAPISID=abc; Authorization: SAPISIDHASH 1_x\nhttps://music.youtube.com/watch?v=1&token=secret me@mail.com sig=zz key=k1"
        val out = ProblemReport.redact(text)
        for (secret in listOf("abc", "SAPISIDHASH", "secret", "me@mail.com", "zz", "k1")) assertFalse("$secret in $out", out.contains(secret))
        assertTrue(out.contains("https://music.youtube.com/…"))
    }

    @Test fun communityTranslationsLoad() {
        val de = Translations.load(context, "de")
        assertEquals("Name", de["Name"])
        assertEquals("Neu von %s", de["New from %s"])
        assertEquals(emptyMap<String, String>(), Translations.load(context, "en"))
        assertEquals(emptyMap<String, String>(), Translations.load(context, "zz"))
        assertTrue(Translations.available(context).containsAll(listOf("de", "es")))
        assertEquals("Deutsch", Translations.nativeName("de")); assertEquals("German", Translations.englishName("de"))
    }

    /** Every string the new screens use has a German and a Spanish line. */
    @Test fun newStringsAreTranslated() {
        for (lang in listOf("de", "es")) {
            val map = Translations.load(context, lang)
            for (key in listOf("Recently Added", "Name", "Artist", "Jump to letter", "New Releases", "Release", "New from %s")) assertNotNull("$lang: $key", map[key])
        }
    }

    @Test fun usageCountersOnlyWhenOnAndNeverIds() {
        var on = true
        Usage.init(context as Application, isEnabled = { on }, isSignedIn = { false })
        val store = context.getSharedPreferences("usage", Context.MODE_PRIVATE)
        val playsBefore = store.getLong("m:plays", 0)
        Usage.add("plays", 2); Usage.feature("shuffle"); Usage.add("bad", 0); Usage.add("neg", -3)
        assertEquals(playsBefore + 2, store.getLong("m:plays", 0)); assertTrue(store.getLong("m:f.shuffle", 0) >= 1)
        assertFalse(store.contains("m:bad")); assertFalse(store.contains("m:neg"))
        Usage.setField("song", "")                    // other tests may have played songs (Usage is app-wide)
        val skipsBefore = store.getLong("m:skips", 0)
        Usage.songStarted("a"); Usage.songStarted("a"); Usage.songStarted("b")
        assertEquals(skipsBefore + 1, store.getLong("m:skips", 0))
        assertTrue(store.all.keys.none { it.contains("a") && it.startsWith("m:a") })
        on = false
        Usage.add("plays")
        assertEquals(playsBefore + 2 + 2, store.getLong("m:plays", 0))
        Usage.listened(5_000)
    }

    // ------------------------------------------------------------ sort helpers

    @Test fun songOrderSortsLikePeopleRead() {
        val songs = listOf(SongItem("1", "éclair", "b"), SongItem("2", "Apple", "Ç"), SongItem("3", "zebra", "a"), SongItem("4", "Şimdi", "c"), SongItem("5", "10 years", "d"))
        assertEquals(listOf("5", "2", "1", "4", "3"), SongOrder.Name.sort(songs).map { it.id })
        assertEquals(listOf("3", "1", "2", "4", "5"), SongOrder.Artist.sort(songs).map { it.id })
        assertEquals(songs, SongOrder.Added.sort(songs))
        assertEquals(SongOrder.Name, SongOrder.of("name")); assertEquals(SongOrder.Added, SongOrder.of("nonsense")); assertEquals(SongOrder.Added, SongOrder.of(null))
        assertEquals('E', SongOrder.letterOf("éclair")); assertEquals('S', SongOrder.letterOf("Şimdi")); assertEquals('#', SongOrder.letterOf("10 years"))
        assertEquals('#', SongOrder.letterOf("夜に駆ける")); assertEquals('#', SongOrder.letterOf(""))
        assertEquals(listOf('#' to 0, 'A' to 1, 'E' to 2, 'S' to 3, 'Z' to 4), SongOrder.letters(SongOrder.Name.sort(songs)))
        assertEquals('A', SongOrder.letterAt(-50f, 100, listOf('A', 'B'))); assertEquals('B', SongOrder.letterAt(500f, 100, listOf('A', 'B')))
        assertNull(SongOrder.letterAt(1f, 0, listOf('A'))); assertNull(SongOrder.letterAt(1f, 10, emptyList()))
        assertEquals(listOf("Recently Added", "Name", "Artist"), SongOrder.entries.map { it.label })
    }

    @Test fun sortChoiceIsRememberedPerScreen() {
        val s = SettingsStore(context)
        s.setSongOrder("local", SongOrder.Name)
        s.setSongOrder("add", SongOrder.Artist)
        val r = SettingsStore(context)
        assertEquals(SongOrder.Name, r.songOrder("local")); assertEquals(SongOrder.Artist, r.songOrder("add")); assertEquals(SongOrder.Added, r.songOrder("library"))
    }

    @Test fun genreTilesKeepTheirPlace() {
        val r = SyncReconciler(LibraryStore(context), SettingsStore(context), SearchHistory(context), PodcastStore(context))
        val g = SearchEntry.Genre("Pop"); val q1 = SearchEntry.Query("a"); val q2 = SearchEntry.Query("b"); val q3 = SearchEntry.Query("c")
        assertEquals(listOf(g, q2, q3), r.keepGenres(listOf(g, q1), listOf(q2, q3)))
        assertEquals(listOf(q2, g), r.keepGenres(listOf(q1, g), listOf(q2)))
        assertEquals(listOf(g), r.keepGenres(listOf(q1, g), emptyList()))
        assertEquals(60, r.keepGenres(listOf(g), List(80) { SearchEntry.Query("q$it") }).size)
    }
}
