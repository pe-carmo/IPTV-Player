package com.pcarmo.iptvplayer.model

import androidx.compose.runtime.Immutable

@Immutable
data class Channel(
    val id: String = "",
    val name: String,
    val url: String,
    val logo: String = "",
    val group: String = "",
    val language: String = "",
    val country: String = "",
    val dbId: Long = 0L,
    val isFavorite: Boolean = false,
    val lastWatchedAt: Long? = null,
    val contentType: String = CONTENT_LIVE,
    val resumePositionMs: Long = 0L,
) {
    companion object {
        const val CONTENT_LIVE = "LIVE"
        const val CONTENT_VOD = "VOD"
        const val CONTENT_SERIES = "SERIES"
    }
}

@Immutable
data class SeriesEpisode(
    val id: String,
    val seriesId: String,
    val seriesName: String,
    val season: Int,
    val episodeNum: Int,
    val title: String,
    val url: String,
    val logo: String = "",
    val resumePositionMs: Long = 0L,
) {
    fun toPlayableChannel(): Channel =
        Channel(
            id = id,
            name = "S${season.toString().padStart(2, '0')}E${episodeNum.toString().padStart(2, '0')} • $title",
            url = url,
            logo = logo,
            group = seriesName,
            contentType = Channel.CONTENT_SERIES,
            resumePositionMs = resumePositionMs,
        )
}
