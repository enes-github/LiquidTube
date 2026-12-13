package com.enes.liquidtube

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class App : Application(), SingletonImageLoader.Factory {
    @javax.inject.Inject lateinit var serverSync: com.enes.liquidtube.sync.ServerSync

    override fun onCreate() {
        super.onCreate()
        com.enes.liquidtube.data.ProblemReport.init(this)
        com.enes.innertube.InnerTube.logger = { android.util.Log.i("LiquidTube", it) }
        com.enes.liquidtube.data.ImagePrefetcher.init(this)
        com.enes.liquidtube.data.LyricsStore.init(this)
        com.enes.liquidtube.data.OfflineArt.init(this)
        com.enes.liquidtube.data.LyricsTranslator.init(this)
        com.enes.liquidtube.data.NewReleases.init(this)
        com.enes.liquidtube.data.AutoBackup.init(this)
        com.enes.liquidtube.data.AppUpdater.init(this)
        com.enes.liquidtube.sync.SocialAlerts.init(this)
        com.enes.liquidtube.data.RadioLive.init(this)
        com.enes.liquidtube.data.Shortcuts.refresh(this)
        com.enes.liquidtube.data.Usage.init(
            this,
            isEnabled = { getSharedPreferences("settings", MODE_PRIVATE).getBoolean("countPlays", true) },
            isSignedIn = { getSharedPreferences("server_sync", MODE_PRIVATE).contains("token") },
        )
        serverSync.start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(160)
            // Covers of songs you have offline come from their saved file.
            .components { add(com.enes.liquidtube.data.OfflineArt.CoilInterceptor) }
            // Big caches: covers come back instantly when you scroll back or reopen a page.
            .memoryCache { coil3.memory.MemoryCache.Builder().maxSizePercent(context, 0.3).build() }
            .diskCache {
                coil3.disk.DiskCache.Builder()
                    .directory(okio.Path.Companion.run { context.cacheDir.resolve("artwork").absolutePath.toPath() })
                    .maxSizeBytes(1024L * 1024 * 1024)
                    .build()
            }
            .build()
}
