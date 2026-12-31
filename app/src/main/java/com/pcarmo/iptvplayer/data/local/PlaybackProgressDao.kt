package com.pcarmo.iptvplayer.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

@Entity(tableName = "playback_progress")
data class PlaybackProgressEntity(
    @PrimaryKey
    val streamUrl: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

@Dao
interface PlaybackProgressDao {
    @Query("SELECT positionMs FROM playback_progress WHERE streamUrl = :streamUrl LIMIT 1")
    suspend fun getPositionMs(streamUrl: String): Long?

    @Query("SELECT * FROM playback_progress WHERE streamUrl IN (:urls)")
    suspend fun getProgressForUrls(urls: List<String>): List<PlaybackProgressEntity>

    @Upsert
    suspend fun upsert(progress: PlaybackProgressEntity)

    @Query("DELETE FROM playback_progress WHERE streamUrl = :streamUrl")
    suspend fun delete(streamUrl: String)
}
