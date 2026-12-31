package com.pcarmo.iptvplayer.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pcarmo.iptvplayer.data.local.IPTVDatabase
import com.pcarmo.iptvplayer.data.local.PlaylistEntity
import com.pcarmo.iptvplayer.data.remote.M3UDataSource
import com.pcarmo.iptvplayer.data.remote.XtreamDataSource
import com.pcarmo.iptvplayer.data.remote.XtreamFetchResult
import com.pcarmo.iptvplayer.model.Channel
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IPTVRepositoryTest {
    private lateinit var database: IPTVDatabase
    private lateinit var fakeM3U: FakeM3UDataSource
    private lateinit var fakeXtream: FakeXtreamDataSource
    private var currentTimeMs = 100_000L

    private lateinit var repository: IPTVRepository

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    IPTVDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        fakeM3U = FakeM3UDataSource()
        fakeXtream = FakeXtreamDataSource()
        currentTimeMs = 100_000L
        repository =
            IPTVRepository(
                context = null,
                database = database,
                m3uDataSource = fakeM3U,
                xtreamDataSource = fakeXtream,
                cacheValidityMs = 60_000L,
                clock = { currentTimeMs },
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun usesCacheWithinTtlRefetchesAfterExpirationAndOnForceRefresh() =
        runTest {
            val playlist =
                PlaylistEntity(
                    id = "m3u-1",
                    displayName = "My M3U",
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = "http://example.com/list.m3u",
                )
            repository.savePlaylist(playlist)
            fakeM3U.channelsByUrl[playlist.urlOrHost] =
                listOf(Channel(id = "1", name = "ESPN", url = "http://example.com/1.ts", group = "Sports"))

            // First sync: cache miss -> fetches from M3UDataSource
            val first = repository.syncPlaylist(playlist.id, forceRefresh = false)
            assertEquals(1, first.size)
            assertEquals(1, fakeM3U.fetchCount)

            // Second sync within TTL: cache hit -> does not refetch
            currentTimeMs += 30_000L
            val cached = repository.syncPlaylist(playlist.id, forceRefresh = false)
            assertEquals(1, cached.size)
            assertEquals(1, fakeM3U.fetchCount)

            // Force refresh within TTL -> refetches
            fakeM3U.channelsByUrl[playlist.urlOrHost] =
                listOf(
                    Channel(id = "1", name = "ESPN", url = "http://example.com/1.ts", group = "Sports"),
                    Channel(id = "2", name = "HBO", url = "http://example.com/2.ts", group = "Movies"),
                )
            val forced = repository.syncPlaylist(playlist.id, forceRefresh = true)
            assertEquals(2, forced.size)
            assertEquals(2, fakeM3U.fetchCount)

            // Advance past TTL -> refetches automatically
            currentTimeMs += 120_000L
            repository.syncPlaylist(playlist.id, forceRefresh = false)
            assertEquals(3, fakeM3U.fetchCount)
        }

    @Test
    fun preservesFavoritesAndLastWatchedAcrossPlaylistRefresh() =
        runTest {
            val playlist =
                PlaylistEntity(
                    id = "xtream-1",
                    displayName = "Xtream",
                    type = PlaylistEntity.TYPE_XTREAM,
                    urlOrHost = "http://xtream.example/",
                    username = "u",
                    password = "p",
                )
            repository.savePlaylist(playlist)

            fakeXtream.nextResult =
                XtreamFetchResult(
                    channels =
                        listOf(
                            Channel(id = "101", name = "Channel By Id", url = "http://xtream.example/live/u/p/101.ts", group = "Live"),
                            Channel(id = "", name = "Channel By Url", url = "http://xtream.example/live/u/p/202.ts", group = "Live"),
                            Channel(id = "303", name = "Unmarked", url = "http://xtream.example/live/u/p/303.ts", group = "Live"),
                        ),
                    preferredExtension = "ts",
                )

            val initial = repository.syncPlaylist(playlist.id, forceRefresh = true)
            val byId = initial.first { it.name == "Channel By Id" }
            val byUrl = initial.first { it.name == "Channel By Url" }

            repository.setFavorite(byId.dbId, true)
            repository.recordChannelWatched(byId.dbId, timestamp = 55_000L)
            repository.setFavorite(byUrl.dbId, true)
            repository.recordChannelWatched(byUrl.dbId, timestamp = 66_000L)

            // Simulate refresh where stream 101 changed URL (.ts -> .m3u8) and stream 202 has no streamId
            fakeXtream.nextResult =
                XtreamFetchResult(
                    channels =
                        listOf(
                            Channel(
                                id = "101",
                                name = "Channel By Id Renamed",
                                url = "http://xtream.example/live/u/p/101.m3u8",
                                group = "Live",
                            ),
                            Channel(id = "", name = "Channel By Url", url = "http://xtream.example/live/u/p/202.ts", group = "Live"),
                            Channel(id = "303", name = "Unmarked", url = "http://xtream.example/live/u/p/303.ts", group = "Live"),
                        ),
                    preferredExtension = "m3u8",
                )

            val refreshed = repository.syncPlaylist(playlist.id, forceRefresh = true)
            val refreshedById = refreshed.first { it.id == "101" }
            val refreshedByUrl = refreshed.first { it.url == "http://xtream.example/live/u/p/202.ts" }
            val refreshedUnmarked = refreshed.first { it.id == "303" }

            assertTrue(refreshedById.isFavorite)
            assertEquals(55_000L, refreshedById.lastWatchedAt)
            assertTrue(refreshedByUrl.isFavorite)
            assertEquals(66_000L, refreshedByUrl.lastWatchedAt)
            assertFalse(refreshedUnmarked.isFavorite)
            assertNull(refreshedUnmarked.lastWatchedAt)
            assertEquals("m3u8", repository.getPlaylistById(playlist.id)?.preferredExtension)
        }

    @Test
    fun fallsBackToCachedChannelsWhenOfflineAndNotForceRefreshing() =
        runTest {
            val playlist =
                PlaylistEntity(
                    id = "m3u-offline",
                    displayName = "Offline Test",
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = "http://example.com/offline.m3u",
                )
            repository.savePlaylist(playlist)
            fakeM3U.channelsByUrl[playlist.urlOrHost] =
                listOf(Channel(id = "1", name = "Cached Ch", url = "http://example.com/1.ts"))

            repository.syncPlaylist(playlist.id, forceRefresh = true)

            // Expire TTL and simulate network error
            currentTimeMs += 120_000L
            fakeM3U.shouldThrow = IOException("No network")

            val fallback = repository.syncPlaylist(playlist.id, forceRefresh = false)
            assertEquals(listOf("Cached Ch"), fallback.map { it.name })
        }

    @Test
    fun isolatesMultiplePlaylists() =
        runTest {
            val pl1 =
                PlaylistEntity(
                    id = "pl1",
                    displayName = "One",
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = "http://example.com/one.m3u",
                )
            val pl2 =
                PlaylistEntity(
                    id = "pl2",
                    displayName = "Two",
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = "http://example.com/two.m3u",
                )
            repository.savePlaylist(pl1)
            repository.savePlaylist(pl2)

            fakeM3U.channelsByUrl[pl1.urlOrHost] =
                listOf(Channel(id = "1", name = "One Ch", url = "http://example.com/one.ts"))
            fakeM3U.channelsByUrl[pl2.urlOrHost] =
                listOf(Channel(id = "2", name = "Two Ch", url = "http://example.com/two.ts"))

            val oneChannels = repository.syncPlaylist("pl1", forceRefresh = true)
            val twoChannels = repository.syncPlaylist("pl2", forceRefresh = true)

            assertEquals(listOf("One Ch"), oneChannels.map { it.name })
            assertEquals(listOf("Two Ch"), twoChannels.map { it.name })

            repository.removePlaylist("pl1")
            assertEquals(1, repository.getAllSavedPlaylists().size)
            assertEquals(listOf("Two Ch"), repository.syncPlaylist("pl2", forceRefresh = false).map { it.name })
        }

    private class FakeM3UDataSource : M3UDataSource(OkHttpClient()) {
        val channelsByUrl = mutableMapOf<String, List<Channel>>()
        var fetchCount = 0
        var shouldThrow: Exception? = null

        override suspend fun fetchAndStream(
            url: String,
            batchSize: Int,
            onStreamOpen: suspend (streamParser: suspend (onBatch: suspend (List<Channel>) -> Unit) -> Int) -> Unit,
        ) {
            fetchCount++
            shouldThrow?.let { throw it }
            val channels = channelsByUrl[url].orEmpty()
            onStreamOpen { onBatch ->
                channels.chunked(batchSize).forEach { batch -> onBatch(batch) }
                channels.size
            }
        }
    }

    private class FakeXtreamDataSource : XtreamDataSource(OkHttpClient()) {
        var nextResult = XtreamFetchResult(emptyList(), "ts")

        override suspend fun fetchChannels(
            host: String,
            username: String,
            password: String,
        ): XtreamFetchResult = nextResult
    }
}
