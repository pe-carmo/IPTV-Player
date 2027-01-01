package com.pcarmo.iptvplayer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PlaylistEntity::class, ChannelEntity::class, PlaybackProgressEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class IPTVDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao

    abstract fun channelDao(): ChannelDao

    abstract fun playbackProgressDao(): PlaybackProgressDao

    companion object {
        private const val DATABASE_NAME = "iptv_player.db"

        val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE channels ADD COLUMN contentType TEXT NOT NULL DEFAULT 'LIVE'",
                    )
                    db.execSQL(
                        "ALTER TABLE channels ADD COLUMN resumePositionMs INTEGER NOT NULL DEFAULT 0",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS index_channels_playlistId_contentType_groupName " +
                            "ON channels (playlistId, contentType, groupName)",
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS playback_progress (
                            streamUrl TEXT NOT NULL PRIMARY KEY,
                            positionMs INTEGER NOT NULL,
                            durationMs INTEGER NOT NULL,
                            updatedAt INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                }
            }

        val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE playlists ADD COLUMN epgUrl TEXT")
                }
            }

        val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE playlists ADD COLUMN expiresAt INTEGER")
                }
            }

        @Volatile
        private var instance: IPTVDatabase? = null

        fun getInstance(context: Context): IPTVDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(
                        context.applicationContext,
                        IPTVDatabase::class.java,
                        DATABASE_NAME,
                    ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
