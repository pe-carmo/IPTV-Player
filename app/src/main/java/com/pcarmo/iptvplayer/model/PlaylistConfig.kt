package com.pcarmo.iptvplayer.model

data class PlaylistConfig(
    val id: String,
    val displayName: String,
    val type: String,
    val data: String,
    val username: String = "",
    val password: String = "",
    val epgUrl: String = "",
    val expiresAt: Long? = null,
)
