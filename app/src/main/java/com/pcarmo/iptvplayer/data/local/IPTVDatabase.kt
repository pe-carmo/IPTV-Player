package com.pcarmo.iptvplayer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PlaylistEntity::class, ChannelEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class IPTVDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao

    abstract fun channelDao(): ChannelDao

    companion object {
        private const val DATABASE_NAME = "iptv_player.db"

        @Volatile
        private var instance: IPTVDatabase? = null

        fun getInstance(context: Context): IPTVDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(
                        context.applicationContext,
                        IPTVDatabase::class.java,
                        DATABASE_NAME,
                    ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
