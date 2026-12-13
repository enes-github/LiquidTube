package com.enes.liquidtube.playback

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener

/**
 * Songs go through the caches (downloads, then the listening cache, then YouTube). A live radio station must not:
 * it never ends, so the listening cache would fill with it. Anything that is not a song's placeholder address
 * is read straight from the network.
 */
@UnstableApi
class LiveAwareDataSource(private val songs: DataSource.Factory, private val direct: DataSource.Factory) : DataSource {
    private val listeners = mutableListOf<TransferListener>()
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) { listeners += transferListener }

    override fun open(dataSpec: DataSpec): Long {
        val source = (if (dataSpec.uri.host == StreamResolver.PLACEHOLDER_HOST) songs else direct).createDataSource()
        listeners.forEach(source::addTransferListener)
        active = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = active?.read(buffer, offset, length) ?: -1
    override fun getUri(): Uri? = active?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()
    override fun close() { try { active?.close() } finally { active = null } }

    class Factory(private val songs: DataSource.Factory) : DataSource.Factory {
        private val direct = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("LiquidTube/1.0")
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
        override fun createDataSource(): DataSource = LiveAwareDataSource(songs, direct)
    }
}
