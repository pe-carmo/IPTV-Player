package com.pcarmo.iptvplayer.repository

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.room.withTransaction
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.pcarmo.iptvplayer.data.local.ChannelEntity
import com.pcarmo.iptvplayer.data.local.ChannelUserState
import com.pcarmo.iptvplayer.data.local.IPTVDatabase
import com.pcarmo.iptvplayer.data.local.PlaybackProgressEntity
import com.pcarmo.iptvplayer.data.local.PlaylistEntity
import com.pcarmo.iptvplayer.data.remote.M3UDataSource
import com.pcarmo.iptvplayer.data.remote.XtreamDataSource
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.ChannelEpg
import com.pcarmo.iptvplayer.model.PlaylistConfig
import com.pcarmo.iptvplayer.model.SeriesEpisode
import com.pcarmo.iptvplayer.model.XtreamConfig
import com.pcarmo.iptvplayer.parser.M3UParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class IPTVRepository(
    private val context: Context?,
    private val database: IPTVDatabase,
    private val m3uDataSource: M3UDataSource,
    private val xtreamDataSource: XtreamDataSource,
    private val cacheValidityMs: Long = DEFAULT_CACHE_VALIDITY_MS,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    constructor(context: Context) : this(
        context = context.applicationContext,
        database = IPTVDatabase.getInstance(context),
        m3uDataSource = M3UDataSource(createDefaultHttpClient(context.applicationContext)),
        xtreamDataSource = XtreamDataSource(createDefaultHttpClient(context.applicationContext)),
    )

    private val playlistDao = database.playlistDao()
    private val channelDao = database.channelDao()
    private val playbackProgressDao = database.playbackProgressDao()

    private val shortEpgCache = ConcurrentHashMap<String, Pair<Long, ChannelEpg>>()
    private val xmltvCache = ConcurrentHashMap<String, Pair<Long, Map<String, ChannelEpg>>>()

    fun observeSavedPlaylists(): Flow<List<PlaylistEntity>> = playlistDao.observeAll()

    fun observeActivePlaylist(): Flow<PlaylistEntity?> = playlistDao.observeActive()

    fun observeChannels(playlistId: String): Flow<List<Channel>> =
        channelDao.observeChannelsByPlaylist(playlistId).map { entities ->
            entities.map { it.toModel() }
        }

    fun observeCategories(playlistId: String): Flow<List<String>> = channelDao.observeCategories(playlistId)

    fun observeChannelsByGroup(
        playlistId: String,
        groupName: String,
    ): Flow<List<Channel>> =
        channelDao.observeChannelsByGroup(playlistId, groupName).map { entities ->
            entities.map { it.toModel() }
        }

    fun observeFavorites(
        playlistId: String,
        contentType: String = Channel.CONTENT_LIVE,
    ): Flow<List<Channel>> =
        channelDao.observeFavoritesByType(playlistId, contentType).map { entities ->
            entities.map { it.toModel() }
        }

    fun observeRecentlyWatched(
        playlistId: String,
        contentType: String = Channel.CONTENT_LIVE,
        limit: Int = 50,
    ): Flow<List<Channel>> =
        channelDao.observeRecentlyWatchedByType(playlistId, contentType, limit).map { entities ->
            entities.map { it.toModel() }
        }

    suspend fun getAllSavedPlaylists(): List<PlaylistEntity> = playlistDao.getAll()

    suspend fun getActivePlaylist(): PlaylistEntity? = playlistDao.getActive()

    suspend fun getPlaylistById(id: String): PlaylistEntity? = playlistDao.getById(id)

    suspend fun savePlaylist(playlist: PlaylistEntity) {
        playlistDao.upsert(playlist)
    }

    suspend fun setActivePlaylist(id: String) {
        playlistDao.setActive(id)
    }

    suspend fun removePlaylist(id: String) {
        playlistDao.deleteById(id)
    }

    suspend fun setFavorite(
        channelId: Long,
        isFavorite: Boolean,
    ) {
        channelDao.setFavorite(channelId, isFavorite)
    }

    suspend fun recordChannelWatched(
        channelId: Long,
        timestamp: Long = clock(),
    ) {
        channelDao.updateLastWatched(channelId, timestamp)
    }

    suspend fun saveResumePosition(
        streamUrl: String,
        channelDbId: Long,
        positionMs: Long,
        durationMs: Long,
    ) = withContext(Dispatchers.IO) {
        if (streamUrl.isBlank()) return@withContext
        val nearEnd = durationMs > 0L && positionMs >= (durationMs * 0.95).toLong()
        val effectivePos = if (positionMs < MIN_RESUME_POSITION_MS || nearEnd) 0L else positionMs

        if (effectivePos == 0L) {
            playbackProgressDao.delete(streamUrl)
        } else {
            playbackProgressDao.upsert(
                PlaybackProgressEntity(
                    streamUrl = streamUrl,
                    positionMs = effectivePos,
                    durationMs = durationMs,
                    updatedAt = clock(),
                ),
            )
        }

        if (channelDbId > 0L) {
            channelDao.updateResumePosition(channelDbId, effectivePos)
        }
    }

    suspend fun getResumePosition(streamUrl: String): Long =
        withContext(Dispatchers.IO) {
            if (streamUrl.isBlank()) return@withContext 0L
            playbackProgressDao.getPositionMs(streamUrl) ?: 0L
        }

    suspend fun migrateLegacyPlaylistsIfNeeded() =
        withContext(Dispatchers.IO) {
            val appContext = context ?: return@withContext
            val playlistPrefs = appContext.getSharedPreferences(LEGACY_PLAYLIST_PREFS, Context.MODE_PRIVATE)
            val cachePrefs = appContext.getSharedPreferences(LEGACY_CACHE_PREFS, Context.MODE_PRIVATE)

            if (playlistPrefs.all.isEmpty() && cachePrefs.all.isEmpty()) {
                return@withContext
            }

            if (playlistDao.getAll().isEmpty()) {
                val json = playlistPrefs.getString("playlists", null)
                val activeId = playlistPrefs.getString("active_playlist_id", null)
                if (!json.isNullOrBlank()) {
                    val gson = Gson()
                    val legacyPlaylists: List<PlaylistConfig> =
                        runCatching {
                            val type = object : TypeToken<List<PlaylistConfig>>() {}.type
                            gson.fromJson<List<PlaylistConfig>>(json, type)
                        }.getOrNull().orEmpty()

                    database.withTransaction {
                        legacyPlaylists.forEach { legacy ->
                            val entity = legacy.toEntity(gson, isActive = legacy.id == activeId)
                            if (entity != null) {
                                playlistDao.upsert(entity)
                            }
                        }
                    }
                }
            }

            playlistPrefs.edit { clear() }
            cachePrefs.edit { clear() }
        }

    suspend fun syncPlaylist(
        playlistId: String,
        forceRefresh: Boolean = false,
    ): List<Channel> =
        withContext(Dispatchers.IO) {
            val playlist =
                playlistDao.getById(playlistId)
                    ?: throw IOException("Playlist not found: $playlistId")

            val now = clock()
            val cacheFresh =
                !forceRefresh &&
                    playlist.lastSyncedAt > 0L &&
                    (now - playlist.lastSyncedAt) < cacheValidityMs

            if (cacheFresh && channelDao.getChannelCountByType(playlistId, Channel.CONTENT_LIVE) > 0) {
                if (playlist.type.equals(PlaylistEntity.TYPE_XTREAM, ignoreCase = true) && playlist.expiresAt == null) {
                    val exp =
                        xtreamDataSource.fetchAccountExpiration(
                            host = playlist.urlOrHost,
                            username = playlist.username.orEmpty(),
                            password = playlist.password.orEmpty(),
                        )
                    if (exp != null) {
                        playlistDao.updateExpiration(playlist.id, exp)
                    }
                }
                return@withContext channelDao
                    .getChannelsByPlaylistAndType(playlistId, Channel.CONTENT_LIVE)
                    .map { it.toModel() }
            }

            try {
                when (playlist.type.uppercase()) {
                    PlaylistEntity.TYPE_M3U -> syncM3UPlaylist(playlist, now)
                    PlaylistEntity.TYPE_XTREAM -> syncXtreamPlaylist(playlist, now)
                    else -> throw IOException("Unsupported playlist type: ${playlist.type}")
                }
                channelDao
                    .getChannelsByPlaylistAndType(playlistId, Channel.CONTENT_LIVE)
                    .map { it.toModel() }
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing playlist $playlistId (${playlist.type})", e)
                if (!forceRefresh) {
                    val fallback =
                        channelDao
                            .getChannelsByPlaylistAndType(playlistId, Channel.CONTENT_LIVE)
                            .map { it.toModel() }
                    if (fallback.isNotEmpty()) {
                        return@withContext fallback
                    }
                }
                throw e
            }
        }

    suspend fun syncContent(
        playlistId: String,
        contentType: String,
        forceRefresh: Boolean = false,
    ): List<Channel> =
        withContext(Dispatchers.IO) {
            if (contentType == Channel.CONTENT_LIVE) {
                return@withContext syncPlaylist(playlistId, forceRefresh)
            }

            val playlist =
                playlistDao.getById(playlistId)
                    ?: throw IOException("Playlist not found: $playlistId")

            if (!playlist.type.equals(PlaylistEntity.TYPE_XTREAM, ignoreCase = true)) {
                return@withContext emptyList()
            }

            if (!forceRefresh && channelDao.getChannelCountByType(playlistId, contentType) > 0) {
                return@withContext channelDao
                    .getChannelsByPlaylistAndType(playlistId, contentType)
                    .map { it.toModel() }
            }

            try {
                val username = playlist.username.orEmpty()
                val password = playlist.password.orEmpty()
                val fetched =
                    when (contentType) {
                        Channel.CONTENT_VOD -> xtreamDataSource.fetchVodMovies(playlist.urlOrHost, username, password)
                        Channel.CONTENT_SERIES -> xtreamDataSource.fetchSeries(playlist.urlOrHost, username, password)
                        else -> emptyList()
                    }
                val preservedState = buildUserStateIndex(channelDao.getUserStateByPlaylistAndType(playlistId, contentType))

                database.withTransaction {
                    channelDao.deleteByPlaylistAndType(playlistId, contentType)
                    fetched.chunked(M3UParser.DEFAULT_BATCH_SIZE).forEach { batch ->
                        val entities =
                            batch.map { item ->
                                val state = preservedState.find(item)
                                ChannelEntity.fromModel(
                                    playlistId = playlistId,
                                    channel = item,
                                    isFavorite = state?.isFavorite ?: false,
                                    lastWatchedAt = state?.lastWatchedAt,
                                    resumePositionMs = state?.resumePositionMs ?: 0L,
                                )
                            }
                        channelDao.insertAll(entities)
                    }
                }
                channelDao.getChannelsByPlaylistAndType(playlistId, contentType).map { it.toModel() }
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing $contentType for playlist $playlistId", e)
                if (!forceRefresh) {
                    val fallback =
                        channelDao
                            .getChannelsByPlaylistAndType(playlistId, contentType)
                            .map { it.toModel() }
                    if (fallback.isNotEmpty()) {
                        return@withContext fallback
                    }
                }
                throw e
            }
        }

    suspend fun getSeriesEpisodes(
        playlistId: String,
        seriesId: String,
        seriesName: String,
        cover: String,
    ): List<SeriesEpisode> =
        withContext(Dispatchers.IO) {
            val playlist =
                playlistDao.getById(playlistId)
                    ?: throw IOException("Playlist not found: $playlistId")
            val episodes =
                xtreamDataSource.fetchSeriesEpisodes(
                    host = playlist.urlOrHost,
                    username = playlist.username.orEmpty(),
                    password = playlist.password.orEmpty(),
                    seriesId = seriesId,
                    seriesName = seriesName,
                    cover = cover,
                )
            if (episodes.isEmpty()) return@withContext emptyList()
            val progressMap =
                episodes
                    .map { it.url }
                    .chunked(500)
                    .flatMap { chunk -> playbackProgressDao.getProgressForUrls(chunk) }
                    .associate { it.streamUrl to it.positionMs }
            episodes.map { ep ->
                ep.copy(resumePositionMs = progressMap[ep.url] ?: 0L)
            }
        }

    suspend fun validateM3U(url: String): Boolean = m3uDataSource.validate(url)

    suspend fun getChannelEpg(
        playlistId: String,
        channel: Channel,
    ): ChannelEpg? =
        withContext(Dispatchers.IO) {
            if (channel.contentType != Channel.CONTENT_LIVE || channel.id.isBlank()) {
                return@withContext null
            }
            val playlist = playlistDao.getById(playlistId) ?: return@withContext null
            val now = clock()

            when (playlist.type.uppercase()) {
                PlaylistEntity.TYPE_XTREAM -> {
                    val cacheKey = "$playlistId:${channel.id}"
                    val cached = shortEpgCache[cacheKey]
                    if (cached != null && (now - cached.first) < SHORT_EPG_TTL_MS) {
                        return@withContext cached.second.takeUnless { it.isEmpty }
                    }
                    val epg =
                        runCatching {
                            xtreamDataSource.fetchShortEpg(
                                host = playlist.urlOrHost,
                                username = playlist.username.orEmpty(),
                                password = playlist.password.orEmpty(),
                                streamId = channel.id,
                                nowMs = now,
                            )
                        }.getOrNull() ?: return@withContext null
                    shortEpgCache[cacheKey] = now to epg
                    epg.takeUnless { it.isEmpty }
                }
                PlaylistEntity.TYPE_M3U -> {
                    val epgUrl = playlist.epgUrl?.takeIf { it.isNotBlank() } ?: return@withContext null
                    val guide = loadXmltvGuide(epgUrl, now)
                    guide[channel.id.lowercase()]?.takeUnless { it.isEmpty }
                }
                else -> null
            }
        }

    suspend fun loadXmltvForPlaylist(playlistId: String): Map<String, ChannelEpg> =
        withContext(Dispatchers.IO) {
            val playlist = playlistDao.getById(playlistId) ?: return@withContext emptyMap()
            val epgUrl = playlist.epgUrl?.takeIf { it.isNotBlank() } ?: return@withContext emptyMap()
            loadXmltvGuide(epgUrl, clock())
        }

    private suspend fun loadXmltvGuide(
        epgUrl: String,
        nowMs: Long,
    ): Map<String, ChannelEpg> {
        val cached = xmltvCache[epgUrl]
        if (cached != null && (nowMs - cached.first) < XMLTV_TTL_MS) {
            return cached.second
        }
        val parsed = runCatching { m3uDataSource.fetchXmltv(epgUrl, nowMs) }.getOrNull().orEmpty()
        if (parsed.isNotEmpty()) {
            xmltvCache[epgUrl] = nowMs to parsed
        }
        return parsed
    }

    suspend fun testXtreamConnection(
        host: String,
        username: String,
        password: String,
    ): Result<Boolean> =
        try {
            Result.success(xtreamDataSource.testConnection(host, username, password))
        } catch (e: Exception) {
            Result.failure(e)
        }

    private suspend fun syncM3UPlaylist(
        playlist: PlaylistEntity,
        syncTimestamp: Long,
    ) {
        val preservedState =
            buildUserStateIndex(channelDao.getUserStateByPlaylistAndType(playlist.id, Channel.CONTENT_LIVE))

        m3uDataSource.fetchAndStream(
            url = playlist.urlOrHost,
            batchSize = M3UParser.DEFAULT_BATCH_SIZE,
        ) { parseStream ->
            database.withTransaction {
                channelDao.deleteByPlaylistAndType(playlist.id, Channel.CONTENT_LIVE)
                parseStream { batch ->
                    val entities =
                        batch.map { channel ->
                            val state = preservedState.find(channel)
                            ChannelEntity.fromModel(
                                playlistId = playlist.id,
                                channel = channel,
                                isFavorite = state?.isFavorite ?: false,
                                lastWatchedAt = state?.lastWatchedAt,
                                resumePositionMs = state?.resumePositionMs ?: 0L,
                            )
                        }
                    channelDao.insertAll(entities)
                }
                playlistDao.updateSyncMetadata(
                    id = playlist.id,
                    lastSyncedAt = syncTimestamp,
                )
            }
        }
    }

    private suspend fun syncXtreamPlaylist(
        playlist: PlaylistEntity,
        syncTimestamp: Long,
    ) {
        val username = playlist.username.orEmpty()
        val password = playlist.password.orEmpty()
        val result = xtreamDataSource.fetchChannels(playlist.urlOrHost, username, password)
        val preservedState =
            buildUserStateIndex(channelDao.getUserStateByPlaylistAndType(playlist.id, Channel.CONTENT_LIVE))

        database.withTransaction {
            channelDao.deleteByPlaylistAndType(playlist.id, Channel.CONTENT_LIVE)
            result.channels.chunked(M3UParser.DEFAULT_BATCH_SIZE).forEach { batch ->
                val entities =
                    batch.map { channel ->
                        val state = preservedState.find(channel)
                        ChannelEntity.fromModel(
                            playlistId = playlist.id,
                            channel = channel,
                            isFavorite = state?.isFavorite ?: false,
                            lastWatchedAt = state?.lastWatchedAt,
                            resumePositionMs = state?.resumePositionMs ?: 0L,
                        )
                    }
                channelDao.insertAll(entities)
            }
            playlistDao.updateSyncMetadata(
                id = playlist.id,
                lastSyncedAt = syncTimestamp,
                preferredExtension = result.preferredExtension,
                expiresAt = result.expiresAt,
                updateExpiration = result.expiresAt != null,
            )
        }
    }

    private class UserStateIndex(
        private val byStreamId: Map<String, ChannelUserState>,
        private val byUrl: Map<String, ChannelUserState>,
    ) {
        fun find(channel: Channel): ChannelUserState? {
            if (channel.id.isNotBlank()) {
                byStreamId[channel.id]?.let { return it }
            }
            return byUrl[channel.url]
        }
    }

    private fun buildUserStateIndex(states: List<ChannelUserState>): UserStateIndex {
        val byStreamId = HashMap<String, ChannelUserState>(states.size)
        val byUrl = HashMap<String, ChannelUserState>(states.size)
        for (state in states) {
            if (state.streamId.isNotBlank()) {
                byStreamId[state.streamId] = state
            }
            if (state.url.isNotBlank()) {
                byUrl[state.url] = state
            }
        }
        return UserStateIndex(byStreamId = byStreamId, byUrl = byUrl)
    }

    private fun PlaylistConfig.toEntity(
        gson: Gson,
        isActive: Boolean,
    ): PlaylistEntity? =
        when (type.uppercase()) {
            PlaylistEntity.TYPE_M3U ->
                PlaylistEntity(
                    id = id,
                    displayName = displayName,
                    type = PlaylistEntity.TYPE_M3U,
                    urlOrHost = data.trim(),
                    isActive = isActive,
                )
            PlaylistEntity.TYPE_XTREAM -> {
                val xtream = runCatching { gson.fromJson(data, XtreamConfig::class.java) }.getOrNull()
                if (xtream != null) {
                    PlaylistEntity(
                        id = id,
                        displayName = displayName,
                        type = PlaylistEntity.TYPE_XTREAM,
                        urlOrHost = xtream.host.trim(),
                        username = xtream.username.trim(),
                        password = xtream.password.trim(),
                        isActive = isActive,
                    )
                } else {
                    null
                }
            }
            else -> null
        }

    companion object {
        private const val TAG = "IPTV"
        private const val LEGACY_PLAYLIST_PREFS = "saved_playlists"
        private const val LEGACY_CACHE_PREFS = "playlist_cache"
        private const val MIN_RESUME_POSITION_MS = 5_000L
        private const val SHORT_EPG_TTL_MS = 5L * 60L * 1_000L
        private const val XMLTV_TTL_MS = 30L * 60L * 1_000L
        const val DEFAULT_CACHE_VALIDITY_MS = 15L * 24 * 60 * 60 * 1000L

        @Volatile
        private var sharedHttpClient: OkHttpClient? = null

        private fun createDefaultHttpClient(context: Context): OkHttpClient =
            sharedHttpClient ?: synchronized(this) {
                sharedHttpClient ?: OkHttpClient
                    .Builder()
                    .connectionPool(ConnectionPool(3, 30, TimeUnit.SECONDS))
                    .cache(Cache(File(context.cacheDir, "http"), 20L * 1024 * 1024))
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .callTimeout(40, TimeUnit.SECONDS)
                    .protocols(listOf(Protocol.HTTP_1_1))
                    .build()
                    .also { sharedHttpClient = it }
            }
    }
}
