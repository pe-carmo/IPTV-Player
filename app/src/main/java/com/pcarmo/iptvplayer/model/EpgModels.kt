package com.pcarmo.iptvplayer.model

import androidx.compose.runtime.Immutable

@Immutable
data class EpgProgram(
    val title: String,
    val description: String = "",
    val startMs: Long,
    val endMs: Long,
) {
    fun isLiveAt(nowMs: Long): Boolean = nowMs in startMs until endMs

    fun progressAt(nowMs: Long): Float {
        val duration = endMs - startMs
        if (duration <= 0L) return 0f
        return ((nowMs - startMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }
}

@Immutable
data class ChannelEpg(
    val nowPlaying: EpgProgram? = null,
    val upNext: EpgProgram? = null,
) {
    val isEmpty: Boolean
        get() = nowPlaying == null && upNext == null
}
