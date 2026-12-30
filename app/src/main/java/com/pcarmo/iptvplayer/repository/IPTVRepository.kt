package com.pcarmo.iptvplayer.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.pcarmo.iptvplayer.api.XtreamApiService
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.PlaylistConfig
import com.pcarmo.iptvplayer.model.XtreamChannel
import com.pcarmo.iptvplayer.model.XtreamConfig
import com.pcarmo.iptvplayer.parser.M3UParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class IPTVRepository(
    private val context: Context,
) {
    private data class CacheEntry(
        val channels: List<Channel>,
        val timestamp: Long,
    )

    private val playlistPrefs: SharedPreferences =
        context.getSharedPreferences("saved_playlists", Context.MODE_PRIVATE)
    private val playlistCache: SharedPreferences =
        context.getSharedPreferences("playlist_cache", Context.MODE_PRIVATE)
    private val activePlaylistKey = "active_playlist_id"

    private val parser = M3UParser()
    private val gson = Gson()

    private val memoryCache = ConcurrentHashMap<String, CacheEntry>()
    private val memoryCacheValidityMs = 5 * 60 * 1000L
    private val diskCacheValidityMs = 15 * 24 * 60 * 60 * 1000L

    private val client: OkHttpClient by lazy {
        OkHttpClient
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
    }

    fun savePlaylistConfig(playlist: PlaylistConfig) {
        val playlists = getAllSavedPlaylists().toMutableList()
        val existingIndex = playlists.indexOfFirst { it.id == playlist.id }
        if (existingIndex >= 0) {
            playlists[existingIndex] = playlist
        } else {
            playlists.add(playlist)
        }
        playlistPrefs.edit { putString("playlists", gson.toJson(playlists)) }
    }

    fun getAllSavedPlaylists(): List<PlaylistConfig> {
        val json = playlistPrefs.getString("playlists", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<PlaylistConfig>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun setActivePlaylist(id: String) {
        playlistPrefs.edit { putString(activePlaylistKey, id) }
    }

    fun getActivePlaylistId(): String? = playlistPrefs.getString(activePlaylistKey, null)

    fun removePlaylist(id: String) {
        val playlists = getAllSavedPlaylists().filterNot { it.id == id }
        playlistPrefs.edit { putString("playlists", gson.toJson(playlists)) }

        if (getActivePlaylistId() == id) {
            playlistPrefs.edit { remove(activePlaylistKey) }
        }
    }

    suspend fun loadChannelsFromM3U(
        url: String,
        forceRefresh: Boolean = false,
    ): List<Channel> =
        withContext(Dispatchers.IO) {
            val cacheKey = "m3u_${url.trim()}"
            if (!forceRefresh) {
                getCachedChannels(cacheKey)?.let { return@withContext it }
            }

            try {
                val request = Request.Builder().url(url.trim()).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Failed to fetch playlist: HTTP ${response.code}")
                    }
                    val playlistContent = response.body?.string().orEmpty()
                    val channels = parser.parse(playlistContent)
                    saveChannelsToCache(cacheKey, channels)
                    channels
                }
            } catch (e: Exception) {
                Log.e("IPTV", "Error loading M3U playlist from $url", e)
                if (!forceRefresh) {
                    val fallback = loadPlaylistFromDiskCache(cacheKey)
                    if (fallback.isNotEmpty()) {
                        return@withContext fallback
                    }
                }
                throw e
            }
        }

    suspend fun loadChannelsFromUrl(
        url: String,
        forceRefresh: Boolean = false,
    ): List<Channel> = loadChannelsFromM3U(url, forceRefresh)

    suspend fun loadChannelsFromXtream(
        config: XtreamConfig,
        forceRefresh: Boolean = false,
    ): List<Channel> =
        withContext(Dispatchers.IO) {
            val cacheKey = "xtream_${config.host.trim()}_${config.username.trim()}"
            if (!forceRefresh) {
                getCachedChannels(cacheKey)?.let { return@withContext it }
            }

            try {
                val base = normalizeBaseUrl(config.host)
                val retrofit =
                    Retrofit
                        .Builder()
                        .baseUrl(base)
                        .client(client)
                        .addConverterFactory(GsonConverterFactory.create())
                        .build()

                val service = retrofit.create(XtreamApiService::class.java)

                val preferredExtension =
                    runCatching {
                        val accountResp = service.getAccountInfo(config.username, config.password)
                        val formats =
                            accountResp
                                .body()
                                ?.userInfo
                                ?.allowed_output_formats
                                ?.map { it.lowercase() }
                                .orEmpty()
                        if ("ts" in formats) "ts" else "m3u8"
                    }.getOrDefault("ts")

                val categoriesResponse =
                    service.getLiveCategories(config.username, config.password)
                val categoryMap =
                    if (categoriesResponse.isSuccessful && categoriesResponse.body() != null) {
                        categoriesResponse.body()!!.associate {
                            it.category_id to it.category_name
                        }
                    } else {
                        emptyMap()
                    }

                val response = service.getLiveStreams(config.username, config.password)
                if (!response.isSuccessful || response.body() == null) {
                    val err = response.errorBody()?.string()
                    throw IOException("Failed to fetch Xtream channels: HTTP ${response.code()} ${err.orEmpty()}".trim())
                }

                val xtreamChannels: List<XtreamChannel> = response.body()!!
                val host = base.trimEnd('/')
                val channels =
                    xtreamChannels.map { ch ->
                        val categoryName = categoryMap[ch.category_id] ?: "Uncategorized"
                        Channel(
                            id = ch.stream_id.toString(),
                            name = ch.name,
                            url = "$host/live/${config.username}/${config.password}/${ch.stream_id}.$preferredExtension",
                            logo = ch.stream_icon,
                            group = categoryName,
                        )
                    }

                saveChannelsToCache(cacheKey, channels)
                channels
            } catch (e: Exception) {
                Log.e(
                    "IPTV",
                    "Error loading channels from Xtream: host=${config.host} user=${config.username}",
                    e,
                )
                if (!forceRefresh) {
                    val fallback = loadPlaylistFromDiskCache(cacheKey)
                    if (fallback.isNotEmpty()) {
                        return@withContext fallback
                    }
                }
                throw e
            }
        }

    suspend fun testXtreamConnection(
        host: String,
        username: String,
        password: String,
    ): Result<Boolean> =
        try {
            val config = XtreamConfig(0, "Test", host, username, password)
            val channels = loadChannelsFromXtream(config, forceRefresh = true)
            Result.success(channels.isNotEmpty())
        } catch (e: Exception) {
            Result.failure(e)
        }

    private fun getCachedChannels(cacheKey: String): List<Channel>? {
        val now = System.currentTimeMillis()
        val memEntry = memoryCache[cacheKey]
        if (memEntry != null && (now - memEntry.timestamp) < memoryCacheValidityMs) {
            return memEntry.channels
        }

        val diskChannels = loadPlaylistFromDiskCache(cacheKey)
        if (diskChannels.isNotEmpty()) {
            memoryCache[cacheKey] = CacheEntry(diskChannels, now)
            return diskChannels
        }
        return null
    }

    private fun saveChannelsToCache(
        cacheKey: String,
        channels: List<Channel>,
    ) {
        val now = System.currentTimeMillis()
        memoryCache[cacheKey] = CacheEntry(channels, now)
        savePlaylistToDiskCache(cacheKey, channels, now)
    }

    private fun normalizeBaseUrl(host: String): String {
        var h = host.trim()
        if (!h.startsWith("http://") && !h.startsWith("https://")) {
            h = "http://$h"
        }
        return if (h.endsWith('/')) h else "$h/"
    }

    private fun loadPlaylistFromDiskCache(key: String): List<Channel> {
        val cacheKey = "${key}_data"
        val timestampKey = "${key}_timestamp"

        val timestamp = playlistCache.getLong(timestampKey, 0L)
        if (timestamp == 0L) {
            return emptyList()
        }

        val cacheAgeMs = System.currentTimeMillis() - timestamp
        if (cacheAgeMs > diskCacheValidityMs) {
            playlistCache.edit {
                remove(cacheKey)
                remove(timestampKey)
            }
            return emptyList()
        }

        val cachedData = playlistCache.getString(cacheKey, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<Channel>>() {}.type
            gson.fromJson(cachedData, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePlaylistToDiskCache(
        key: String,
        channels: List<Channel>,
        timestamp: Long,
    ) {
        val cacheKey = "${key}_data"
        val timestampKey = "${key}_timestamp"
        playlistCache.edit {
            putString(cacheKey, gson.toJson(channels))
            putLong(timestampKey, timestamp)
        }
    }
}
