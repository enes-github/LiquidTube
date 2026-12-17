package com.enes.liquidtube.qa

import android.content.Context
import android.os.Looper
import com.enes.liquidtube.data.AuthStore
import com.enes.liquidtube.data.LibraryStore
import com.enes.liquidtube.data.MusicRepository
import com.enes.liquidtube.data.NetworkMonitor
import com.enes.liquidtube.data.PodcastStore
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.download.DownloadUtil
import com.enes.liquidtube.download.PlaybackCache
import com.enes.liquidtube.download.SmartDownloads
import com.enes.liquidtube.playback.AudioTwins
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.playback.StreamResolver
import com.enes.liquidtube.premium.JsHost
import com.enes.liquidtube.premium.PlayerScript
import com.enes.liquidtube.premium.PoTokenMinter
import com.enes.liquidtube.premium.PremiumStreams
import com.enes.liquidtube.premium.QualityStore
import com.enes.liquidtube.premium.QualityUpgrader
import com.enes.liquidtube.sync.ServerSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.Shadows.shadowOf
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/** No test reaches the internet: every connection is sent to a closed local port and fails at once. */
object NoNetwork {
    @Volatile private var installed = false
    fun install() {
        if (installed) return
        installed = true
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> =
                if (uri?.host == "127.0.0.1" || uri?.host == "localhost") listOf(Proxy.NO_PROXY)
                else listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 1)))
            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: java.io.IOException?) {}
        })
    }
}

fun <T> unsafeNew(c: Class<T>): T {
    val u = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
    @Suppress("UNCHECKED_CAST")
    return u.javaClass.getMethod("allocateInstance", Class::class.java).invoke(u, c) as T
}

fun Any.setField(name: String, value: Any?) {
    var k: Class<*>? = javaClass
    while (k != null) {
        val f = runCatching { k!!.getDeclaredField(name) }.getOrNull()
        if (f != null) { f.isAccessible = true; f.set(this, value); return }
        k = k.superclass
    }
    error("no field $name")
}

fun Any.getField(name: String): Any? {
    var k: Class<*>? = javaClass
    while (k != null) {
        val f = runCatching { k!!.getDeclaredField(name) }.getOrNull()
        if (f != null) { f.isAccessible = true; return f.get(this) }
        k = k.superclass
    }
    error("no field $name")
}

/** A connection monitor that never checks anything: online until a test says otherwise. */
class FakeNetwork(online: Boolean = true) {
    val flow = MutableStateFlow(online)
    val monitor: NetworkMonitor = unsafeNew(NetworkMonitor::class.java).apply {
        setField("_online", flow)
        setField("online", flow)
        setField("scope", CoroutineScope(Job()).also { it.cancel() })
        setField("networks", HashSet<android.net.Network>())
    }
}

fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

/** The whole playback stack with real stores, a fake network and a fake player. */
class PlaybackHarness(val context: Context, online: Boolean = true) {
    init { NoNetwork.install() }
    val net = FakeNetwork(online)
    val repository = MusicRepository()
    val settings = SettingsStore(context)
    val library = LibraryStore(context)
    val podcasts = PodcastStore(context)
    val auth = AuthStore(context)
    val quality = QualityStore(context)
    val js = JsHost(context)
    val premium = PremiumStreams(PlayerScript(context, js), PoTokenMinter(js), settings)
    val resolver = StreamResolver(repository, settings, premium, quality, AudioTwins(context))
    val downloads = DownloadUtil(context, resolver)
    val playCache = PlaybackCache(context, downloads, settings)
    val smart = SmartDownloads(context, downloads, library, settings, net.monitor, auth, repository, playCache)
    val upgrader = QualityUpgrader(premium, resolver, quality, downloads, playCache, net.monitor, settings, library)
    val connection = PlayerConnection(context, repository, podcasts, library, auth, downloads, settings, net.monitor, smart, playCache, quality, upgrader)
    val player = FakeQueuePlayer()

    fun attach(): PlaybackHarness { connection.attach(player); idleMain(); return this }

    private val syncs = mutableListOf<ServerSync>()
    fun serverSync(): ServerSync = ServerSync(context, library, settings, SearchHistory(context), auth, { connection }, podcasts).also { syncs += it }

    /**
     * Stops every loop the stack started (the player's position loop, ServerSync's follow/report loops): left running
     * they keep the main looper busy and a later Compose test in the same JVM never becomes idle.
     */
    fun release() {
        for (o in listOf<Any>(connection) + syncs) runCatching { (o.getField("scope") as CoroutineScope).cancel() }
        runCatching { (smart.getField("scope") as CoroutineScope).cancel() }
        runCatching { (upgrader.getField("scope") as CoroutineScope).cancel() }
        runCatching { (downloads.getField("scope") as CoroutineScope).cancel() }
        runCatching { playCache.cache.release() }
        runCatching { downloads.cache.release() }
        runCatching { downloads.manager.release() }
    }
}

/**
 * `runBlocking` for Robolectric's main thread. `runBlocking` there parks the thread that runs the main looper, so any
 * coroutine of the app waiting to come back to `Dispatchers.Main` never does; if it holds a lock the test then asks
 * for (ServerSync's sync mutex), the test hangs forever. This starts [block] on the main thread and keeps the looper
 * running until it is done, failing after [timeoutMs].
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
fun <T> mainBlocking(timeoutMs: Long = 60_000, block: suspend CoroutineScope.() -> T): T {
    check(Looper.myLooper() == Looper.getMainLooper()) { "mainBlocking runs on the main thread" }
    val job = CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate).async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { block() }
    val until = System.currentTimeMillis() + timeoutMs
    while (!job.isCompleted) {
        if (System.currentTimeMillis() > until) {
            job.cancel()
            throw AssertionError("mainBlocking: not done after ${timeoutMs}ms")
        }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(10))
        Thread.sleep(2)
    }
    return job.getCompleted()
}

/**
 * Creates the playback service so that its own posted `PlayerConnection.initialize()` really connects: Robolectric's
 * bindService answers with a binder that forwards to the service's session binder, looked up when first used (the
 * session exists only once onCreate has run, and Robolectric runs the posted bind inside `create()`).
 */
fun createPlaybackService(app: android.app.Application): org.robolectric.android.controller.ServiceController<com.enes.liquidtube.playback.PlaybackService> {
    val sc = org.robolectric.Robolectric.buildService(com.enes.liquidtube.playback.PlaybackService::class.java)
    val service = sc.get()
    val forward = object : android.os.Binder() {
        private val target by lazy { service.onBind(android.content.Intent(androidx.media3.session.MediaSessionService.SERVICE_INTERFACE))!! }
        override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean =
            target.transact(code, data, reply, flags)
    }
    shadowOf(app).setComponentNameAndServiceForBindService(android.content.ComponentName(app, com.enes.liquidtube.playback.PlaybackService::class.java), forward)
    return sc.create()
}
