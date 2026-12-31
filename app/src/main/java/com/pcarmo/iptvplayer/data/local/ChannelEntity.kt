package com.pcarmo.iptvplayer.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pcarmo.iptvplayer.model.Channel

@Entity(
    tableName = "channels",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["playlistId", "groupName"]),
        Index(value = ["playlistId", "name"]),
        Index(value = ["playlistId", "isFavorite"]),
        Index(value = ["playlistId", "lastWatchedAt"]),
        Index(value = ["playlistId", "contentType", "groupName"]),
    ],
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val playlistId: String,
    val streamId: String,
    val name: String,
    val url: String,
    val logo: String,
    val groupName: String,
    val language: String,
    val country: String,
    val isFavorite: Boolean = false,
    val lastWatchedAt: Long? = null,
    val contentType: String = Channel.CONTENT_LIVE,
    val resumePositionMs: Long = 0L,
) {
    fun toModel(): Channel =
        Channel(
            id = streamId,
            name = name,
            url = url,
            logo = logo,
            group = groupName,
            language = language,
            country = country,
            dbId = id,
            isFavorite = isFavorite,
            lastWatchedAt = lastWatchedAt,
            contentType = contentType,
            resumePositionMs = resumePositionMs,
        )

    companion object {
        fun fromModel(
            playlistId: String,
            channel: Channel,
            isFavorite: Boolean = channel.isFavorite,
            lastWatchedAt: Long? = channel.lastWatchedAt,
            resumePositionMs: Long = channel.resumePositionMs,
        ): ChannelEntity =
            ChannelEntity(
                playlistId = playlistId,
                streamId = channel.id,
                name = channel.name,
                url = channel.url,
                logo = channel.logo,
                groupName = channel.group,
                language = channel.language,
                country = channel.country,
                isFavorite = isFavorite,
                lastWatchedAt = lastWatchedAt,
                contentType = channel.contentType,
                resumePositionMs = resumePositionMs,
            )
    }
}
