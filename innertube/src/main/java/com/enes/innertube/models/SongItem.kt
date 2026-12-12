package com.enes.innertube.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * A clean, UI-facing model. The parser flattens YouTube's nested renderers into
 * this; the Compose layer only ever sees this type. Serializable so the app can
 * persist recents / favorites.
 */
@Serializable
data class SongItem(
    val id: String,              // videoId — used for playback
    val title: String,
    val artists: String,
    val album: String? = null,
    val durationText: String? = null,
    val thumbnailUrl: String? = null,
    val artistId: String? = null,
    val albumId: String? = null,
    /** Position id inside a playlist; needed to remove it from that playlist. */
    val setVideoId: String? = null,
    /** A podcast episode: [artists] is the show, [album] when it came out, [albumId] the show's page. */
    val episode: Boolean = false,
    /** A party pick: who sent it ("" = a guest without an account). Null for everything else. */
    val addedBy: String? = null,
    /**
     * YouTube Music's own label for this upload (`MUSIC_VIDEO_TYPE_ATV` = the studio audio track,
     * `…_OMV` = the official music video, `…_UGC` = someone's upload). Only known for songs that
     * were just parsed from a response: it is never stored or synced, and two copies of the same
     * song are equal whatever their type.
     */
    @Transient val videoType: String? = null,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is SongItem && id == other.id && title == other.title &&
            artists == other.artists && album == other.album && durationText == other.durationText &&
            thumbnailUrl == other.thumbnailUrl && artistId == other.artistId &&
            albumId == other.albumId && setVideoId == other.setVideoId)

    override fun hashCode(): Int {
        var h = id.hashCode()
        for (f in arrayOf(title, artists, album, durationText, thumbnailUrl, artistId, albumId, setVideoId)) {
            h = 31 * h + (f?.hashCode() ?: 0)
        }
        return h
    }

    val isMusicVideo get() = videoType == "MUSIC_VIDEO_TYPE_OMV"
}
