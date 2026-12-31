package com.pcarmo.iptvplayer.model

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
)
