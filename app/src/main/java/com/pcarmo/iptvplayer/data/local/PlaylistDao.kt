package com.pcarmo.iptvplayer.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY rowid ASC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY rowid ASC")
    suspend fun getAll(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): PlaylistEntity?

    @Upsert
    suspend fun upsert(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET isActive = 0")
    suspend fun clearActive()

    @Query("UPDATE playlists SET isActive = 1 WHERE id = :id")
    suspend fun markActive(id: String)

    @Transaction
    suspend fun setActive(id: String) {
        clearActive()
        markActive(id)
    }

    @Query(
        """
        UPDATE playlists
        SET lastSyncedAt = :lastSyncedAt,
            preferredExtension = COALESCE(:preferredExtension, preferredExtension),
            expiresAt = CASE WHEN :updateExpiration THEN :expiresAt ELSE expiresAt END
        WHERE id = :id
        """,
    )
    suspend fun updateSyncMetadata(
        id: String,
        lastSyncedAt: Long,
        preferredExtension: String? = null,
        expiresAt: Long? = null,
        updateExpiration: Boolean = false,
    )

    @Query("UPDATE playlists SET expiresAt = :expiresAt WHERE id = :id")
    suspend fun updateExpiration(
        id: String,
        expiresAt: Long?,
    )

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deleteById(id: String)
}
