package com.enes.liquidtube.qa

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.enes.liquidtube.data.AuthStore
import com.enes.liquidtube.data.MusicRepository
import com.enes.liquidtube.data.PodcastStore
import com.enes.liquidtube.data.ReleaseEntryPoint
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.download.DownloadEntryPoint
import com.enes.liquidtube.download.DownloadUtil
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.playback.PlayerEntryPoint
import com.enes.liquidtube.sync.ServerSync
import com.enes.liquidtube.sync.SocialEntryPoint
import com.enes.liquidtube.sync.SyncEntryPoint
import com.enes.liquidtube.ui.components.LocalMenus
import com.enes.liquidtube.ui.components.LocalOverlay
import com.enes.liquidtube.ui.components.MenuFactory
import com.enes.liquidtube.ui.components.NavActions
import com.enes.liquidtube.ui.components.OverlayController
import com.enes.liquidtube.ui.theme.LiquidTubeTheme
import dagger.hilt.internal.GeneratedComponentManager

/**
 * A test Application that answers Hilt entry-point lookups (EntryPointAccessors.fromApplication) from a
 * [PlaybackHarness], so screens that reach for ServerSync or the player can be rendered without Hilt.
 */
class QaApp : Application(), GeneratedComponentManager<Any> {
    @Volatile var harness: PlaybackHarness? = null
    @Volatile var sync: ServerSync? = null

    private fun h() = harness ?: PlaybackHarness(this).also { harness = it }
    private fun s() = sync ?: h().serverSync().also { sync = it }

    /** Hilt's service injection, faked: PlaybackService gets the harness's objects. */
    private val serviceBuilder = object : dagger.hilt.android.internal.builders.ServiceComponentBuilder {
        private var service: android.app.Service? = null
        override fun service(service: android.app.Service): dagger.hilt.android.internal.builders.ServiceComponentBuilder { this.service = service; return this }
        override fun build(): dagger.hilt.android.components.ServiceComponent = object :
            dagger.hilt.android.components.ServiceComponent, dagger.hilt.internal.GeneratedComponent, com.enes.liquidtube.playback.PlaybackService_GeneratedInjector {
            override fun injectPlaybackService(playbackService: com.enes.liquidtube.playback.PlaybackService) {
                val x = h()
                com.enes.liquidtube.playback.PlaybackService_MembersInjector.injectResolver(playbackService, x.resolver)
                com.enes.liquidtube.playback.PlaybackService_MembersInjector.injectDownloads(playbackService, x.downloads)
                com.enes.liquidtube.playback.PlaybackService_MembersInjector.injectSettings(playbackService, x.settings)
                com.enes.liquidtube.playback.PlaybackService_MembersInjector.injectConnection(playbackService, x.connection)
                com.enes.liquidtube.playback.PlaybackService_MembersInjector.injectPlayCache(playbackService, x.playCache)
                com.enes.liquidtube.playback.PlaybackService_MembersInjector.injectQuality(playbackService, x.quality)
                com.enes.liquidtube.playback.PlaybackService_MembersInjector.injectNetwork(playbackService, x.net.monitor)
                com.enes.liquidtube.playback.PlaybackService_MembersInjector.injectRepository(playbackService, x.repository)
                com.enes.liquidtube.playback.PlaybackService_MembersInjector.injectLibraryStore(playbackService, x.library)
            }
        }
    }

    private val component = object : dagger.hilt.internal.GeneratedComponent, SyncEntryPoint, PlayerEntryPoint, DownloadEntryPoint, SocialEntryPoint, ReleaseEntryPoint,
        dagger.hilt.android.internal.managers.ServiceComponentManager.ServiceComponentBuilderEntryPoint {
        override fun serviceComponentBuilder(): dagger.hilt.android.internal.builders.ServiceComponentBuilder = serviceBuilder
        override fun serverSync(): ServerSync = s()
        override fun playerConnection(): PlayerConnection = h().connection
        override fun downloadUtil(): DownloadUtil = h().downloads
        override fun settings(): SettingsStore = h().settings
        override fun repository(): MusicRepository = h().repository
        override fun auth(): AuthStore = h().auth
        override fun podcasts(): PodcastStore = h().podcasts
    }

    override fun generatedComponent(): Any = component
}

/** The app's composition locals around [content]: theme, player, menus, overlay. */
@Composable
fun AppLocals(connection: PlayerConnection, dark: Boolean = true, content: @Composable () -> Unit) {
    val overlay = androidx.compose.runtime.remember { OverlayController() }
    val menus = androidx.compose.runtime.remember { MenuFactory(connection, NavActions(), overlay) { false } }
    LiquidTubeTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalPlayerConnection provides connection, LocalOverlay provides overlay, LocalMenus provides menus) {
            content()
        }
    }
}
