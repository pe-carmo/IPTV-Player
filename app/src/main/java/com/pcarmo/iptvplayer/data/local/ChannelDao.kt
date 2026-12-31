package com.pcarmo.iptvplayer.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class ChannelUserState(
    val streamId: String,
    val url: String,
    val isFavorite: Boolean,
    val lastWatchedAt: Long?,
    val resumePositionMs: Long,
)

@Dao
interface ChannelDao {
    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY id ASC")
    fun observeChannelsByPlaylist(playlistId: String): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId ORDER BY id ASC")
    suspend fun getChannelsByPlaylist(playlistId: String): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId AND contentType = :contentType ORDER BY id ASC")
    suspend fun getChannelsByPlaylistAndType(
        playlistId: String,
        contentType: String,
    ): List<ChannelEntity>

    @Query("SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId")
    suspend fun getChannelCount(playlistId: String): Int

    @Query("SELECT COUNT(*) FROM channels WHERE playlistId = :playlistId AND contentType = :contentType")
    suspend fun getChannelCountByType(
        playlistId: String,
        contentType: String,
    ): Int

    @Query(
        """
        SELECT groupName FROM channels
        WHERE playlistId = :playlistId AND groupName != ''
        GROUP BY groupName
        ORDER BY MIN(id) ASC
        """,
    )
    fun observeCategories(playlistId: String): Flow<List<String>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistId = :playlistId AND groupName = :groupName
        ORDER BY id ASC
        """,
    )
    fun observeChannelsByGroup(
        playlistId: String,
        groupName: String,
    ): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistId = :playlistId AND isFavorite = 1
        ORDER BY name ASC
        """,
    )
    fun observeFavorites(playlistId: String): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistId = :playlistId AND contentType = :contentType AND isFavorite = 1
        ORDER BY name ASC
        """,
    )
    fun observeFavoritesByType(
        playlistId: String,
        contentType: String,
    ): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistId = :playlistId AND lastWatchedAt IS NOT NULL
        ORDER BY lastWatchedAt DESC
        LIMIT :limit
        """,
    )
    fun observeRecentlyWatched(
        playlistId: String,
        limit: Int = 50,
    ): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT * FROM channels
        WHERE playlistId = :playlistId AND contentType = :contentType AND lastWatchedAt IS NOT NULL
        ORDER BY lastWatchedAt DESC
        LIMIT :limit
        """,
    )
    fun observeRecentlyWatchedByType(
        playlistId: String,
        contentType: String,
        limit: Int = 50,
    ): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT streamId, url, isFavorite, lastWatchedAt, resumePositionMs
        FROM channels
        WHERE playlistId = :playlistId AND (isFavorite = 1 OR lastWatchedAt IS NOT NULL OR resumePositionMs > 0)
        """,
    )
    suspend fun getUserStateByPlaylist(playlistId: String): List<ChannelUserState>

    @Query(
        """
        SELECT streamId, url, isFavorite, lastWatchedAt, resumePositionMs
        FROM channels
        WHERE playlistId = :playlistId AND contentType = :contentType
          AND (isFavorite = 1 OR lastWatchedAt IS NOT NULL OR resumePositionMs > 0)
        """,
    )
    suspend fun getUserStateByPlaylistAndType(
        playlistId: String,
        contentType: String,
    ): List<ChannelUserState>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylist(playlistId: String)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId AND contentType = :contentType")
    suspend fun deleteByPlaylistAndType(
        playlistId: String,
        contentType: String,
    )

    @Query("UPDATE channels SET isFavorite = :isFavorite WHERE id = :channelId")
    suspend fun setFavorite(
        channelId: Long,
        isFavorite: Boolean,
    )

    @Query("UPDATE channels SET lastWatchedAt = :timestamp WHERE id = :channelId")
    suspend fun updateLastWatched(
        channelId: Long,
        timestamp: Long,
    )

    @Query("UPDATE channels SET resumePositionMs = :positionMs WHERE id = :channelId")
    suspend fun updateResumePosition(
        channelId: Long,
        positionMs: Long,
    )
}
