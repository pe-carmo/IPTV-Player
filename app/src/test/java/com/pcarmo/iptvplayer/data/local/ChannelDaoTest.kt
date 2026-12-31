package com.pcarmo.iptvplayer.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChannelDaoTest {
    private lateinit var database: IPTVDatabase
    private lateinit var playlistDao: PlaylistDao
    private lateinit var channelDao: ChannelDao

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    IPTVDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        playlistDao = database.playlistDao()
        channelDao = database.channelDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun queriesCategoriesGroupsFavoritesAndRecentlyWatched() =
        runTest {
            playlistDao.upsert(
                PlaylistEntity(
                    id = "pl1",
                    displayName = "Main",
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = "http://example.com/pl1.m3u",
                ),
            )

            channelDao.insertAll(
                listOf(
                    ChannelEntity(
                        playlistId = "pl1",
                        streamId = "1",
                        name = "ESPN",
                        url = "http://example.com/1.ts",
                        logo = "",
                        groupName = "Sports",
                        language = "en",
                        country = "US",
                        isFavorite = true,
                        lastWatchedAt = 1_000L,
                    ),
                    ChannelEntity(
                        playlistId = "pl1",
                        streamId = "2",
                        name = "CNN",
                        url = "http://example.com/2.ts",
                        logo = "",
                        groupName = "News",
                        language = "en",
                        country = "US",
                        isFavorite = false,
                        lastWatchedAt = 3_000L,
                    ),
                    ChannelEntity(
                        playlistId = "pl1",
                        streamId = "3",
                        name = "Fox Sports",
                        url = "http://example.com/3.ts",
                        logo = "",
                        groupName = "Sports",
                        language = "en",
                        country = "US",
                    ),
                    ChannelEntity(
                        playlistId = "pl1",
                        streamId = "4",
                        name = "Ungrouped",
                        url = "http://example.com/4.ts",
                        logo = "",
                        groupName = "",
                        language = "",
                        country = "",
                    ),
                ),
            )

            assertEquals(listOf("Sports", "News"), channelDao.observeCategories("pl1").first())

            val sports = channelDao.observeChannelsByGroup("pl1", "Sports").first()
            assertEquals(listOf("ESPN", "Fox Sports"), sports.map { it.name })

            val favorites = channelDao.observeFavorites("pl1").first()
            assertEquals(listOf("ESPN"), favorites.map { it.name })

            val recent = channelDao.observeRecentlyWatched("pl1", limit = 10).first()
            assertEquals(listOf("CNN", "ESPN"), recent.map { it.name })

            val foxId = sports.last().id
            channelDao.setFavorite(foxId, true)
            channelDao.updateLastWatched(foxId, 5_000L)

            assertEquals(listOf("ESPN", "Fox Sports"), channelDao.observeFavorites("pl1").first().map { it.name })
            val latestWatched = channelDao.observeRecentlyWatched("pl1", limit = 1).first().single()
            assertEquals("Fox Sports", latestWatched.name)
        }

    @Test
    fun deletingPlaylistCascadesToChannelsWithoutAffectingOtherPlaylists() =
        runTest {
            playlistDao.upsert(
                PlaylistEntity(
                    id = "pl1",
                    displayName = "Playlist 1",
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = "http://example.com/1.m3u",
                ),
            )
            playlistDao.upsert(
                PlaylistEntity(
                    id = "pl2",
                    displayName = "Playlist 2",
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = "http://example.com/2.m3u",
                ),
            )

            channelDao.insertAll(
                listOf(
                    ChannelEntity(
                        playlistId = "pl1",
                        streamId = "1",
                        name = "Ch 1",
                        url = "http://example.com/1.ts",
                        logo = "",
                        groupName = "G1",
                        language = "",
                        country = "",
                    ),
                    ChannelEntity(
                        playlistId = "pl2",
                        streamId = "2",
                        name = "Ch 2",
                        url = "http://example.com/2.ts",
                        logo = "",
                        groupName = "G2",
                        language = "",
                        country = "",
                    ),
                ),
            )

            playlistDao.deleteById("pl1")

            assertTrue(channelDao.getChannelsByPlaylist("pl1").isEmpty())
            assertEquals(1, channelDao.getChannelsByPlaylist("pl2").size)
        }

    @Test
    fun upsertingExistingPlaylistDoesNotCascadeDeleteChannels() =
        runTest {
            val playlist =
                PlaylistEntity(
                    id = "pl1",
                    displayName = "Original Name",
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = "http://example.com/1.m3u",
                )
            playlistDao.upsert(playlist)
            channelDao.insertAll(
                listOf(
                    ChannelEntity(
                        playlistId = "pl1",
                        streamId = "1",
                        name = "Ch 1",
                        url = "http://example.com/1.ts",
                        logo = "",
                        groupName = "G1",
                        language = "",
                        country = "",
                    ),
                ),
            )

            playlistDao.upsert(playlist.copy(displayName = "Renamed"))

            assertEquals("Renamed", playlistDao.getById("pl1")?.displayName)
            assertEquals(1, channelDao.getChannelCount("pl1"))
        }
}
