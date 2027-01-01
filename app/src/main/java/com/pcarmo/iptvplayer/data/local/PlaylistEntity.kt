package com.pcarmo.iptvplayer.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pcarmo.iptvplayer.model.PlaylistConfig

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey
    val id: String,
    val displayName: String,
    val type: String,
    val urlOrHost: String,
    val username: String? = null,
    val password: String? = null,
    val preferredExtension: String? = null,
    val isActive: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val epgUrl: String? = null,
    val expiresAt: Long? = null,
) {
    fun toPlaylistConfig(): PlaylistConfig =
        PlaylistConfig(
            id = id,
            displayName = displayName,
            type = type,
            data = urlOrHost,
            username = username.orEmpty(),
            password = password.orEmpty(),
            epgUrl = epgUrl.orEmpty(),
            expiresAt = expiresAt,
        )

    companion object {
        const val TYPE_M3U = "M3U"
        const val TYPE_XTREAM = "XTREAM"
    }
}
