package com.pcarmo.iptvplayer.data.remote

import com.pcarmo.iptvplayer.api.XtreamApiService
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.ChannelEpg
import com.pcarmo.iptvplayer.model.EpgProgram
import com.pcarmo.iptvplayer.model.SeriesEpisode
import com.pcarmo.iptvplayer.model.XtreamChannel
import com.pcarmo.iptvplayer.parser.XmltvParser
import com.pcarmo.iptvplayer.util.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

data class XtreamFetchResult(
    val channels: List<Channel>,
    val preferredExtension: String,
    val expiresAt: Long? = null,
)

open class XtreamDataSource(
    private val client: OkHttpClient,
) {
    private val gsonConverterFactory = GsonConverterFactory.create()
    private val serviceCache = ConcurrentHashMap<String, XtreamApiService>()

    open suspend fun fetchChannels(
        host: String,
        username: String,
        password: String,
    ): XtreamFetchResult =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(host)
            val service = createService(base)

            var preferredExtension = "ts"
            var expiresAt: Long? = null
            runCatching {
                val accountResp = service.getAccountInfo(username, password)
                val userInfo = accountResp.body()?.userInfo
                val formats =
                    userInfo
                        ?.allowed_output_formats
                        ?.map { it.lowercase() }
                        .orEmpty()
                if (formats.isNotEmpty()) {
                    preferredExtension = if ("ts" in formats) "ts" else "m3u8"
                }
                if (userInfo != null) {
                    expiresAt = parseExpirationMillis(userInfo.exp_date)
                }
            }

            val categoriesResponse = service.getLiveCategories(username, password)
            val categoryMap =
                if (categoriesResponse.isSuccessful && categoriesResponse.body() != null) {
                    categoriesResponse.body()!!.associate {
                        it.category_id to it.category_name
                    }
                } else {
                    emptyMap()
                }

            val response = service.getLiveStreams(username, password)
            if (!response.isSuccessful || response.body() == null) {
                val err = response.errorBody()?.string()
                throw IOException("Failed to fetch Xtream channels: HTTP ${response.code()} ${err.orEmpty()}".trim())
            }

            val xtreamChannels: List<XtreamChannel> = response.body()!!
            val trimmedHost = base.trimEnd('/')
            val channels =
                xtreamChannels.map { ch ->
                    val categoryName = categoryMap[ch.category_id] ?: "Uncategorized"
                    Channel(
                        id = ch.stream_id.toString(),
                        name = ch.name,
                        url = "$trimmedHost/live/$username/$password/${ch.stream_id}.$preferredExtension",
                        logo = ch.stream_icon,
                        group = categoryName,
                    )
                }

            XtreamFetchResult(
                channels = channels,
                preferredExtension = preferredExtension,
                expiresAt = expiresAt,
            )
        }

    open suspend fun fetchAccountExpiration(
        host: String,
        username: String,
        password: String,
    ): Long? =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = normalizeBaseUrl(host)
                val service = createService(base)
                val userInfo = service.getAccountInfo(username, password).body()?.userInfo ?: return@runCatching null
                parseExpirationMillis(userInfo.exp_date)
            }.getOrNull()
        }

    private fun parseExpirationMillis(raw: String?): Long {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true) || trimmed == "0") {
            return 0L
        }
        val parsed = trimmed.toLongOrNull() ?: return 0L
        if (parsed <= 0L) return 0L
        return if (parsed < 10_000_000_000L) parsed * 1_000L else parsed
    }

    open suspend fun fetchVodMovies(
        host: String,
        username: String,
        password: String,
    ): List<Channel> =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(host)
            val service = createService(base)

            val categoriesResponse = service.getVodCategories(username, password)
            val categoryMap =
                if (categoriesResponse.isSuccessful && categoriesResponse.body() != null) {
                    categoriesResponse.body()!!.associate { it.category_id to it.category_name }
                } else {
                    emptyMap()
                }

            val response = service.getVodStreams(username, password)
            if (!response.isSuccessful || response.body() == null) {
                val err = response.errorBody()?.string()
                throw IOException("Failed to fetch VOD movies: HTTP ${response.code()} ${err.orEmpty()}".trim())
            }

            val trimmedHost = base.trimEnd('/')
            response.body()!!.map { vod ->
                val ext = vod.container_extension?.takeIf { it.isNotBlank() } ?: "mp4"
                val categoryName = categoryMap[vod.category_id.orEmpty()] ?: "Movies"
                Channel(
                    id = vod.stream_id.toString(),
                    name = vod.name,
                    url = "$trimmedHost/movie/$username/$password/${vod.stream_id}.$ext",
                    logo = vod.stream_icon.orEmpty(),
                    group = categoryName,
                    contentType = Channel.CONTENT_VOD,
                )
            }
        }

    open suspend fun fetchSeries(
        host: String,
        username: String,
        password: String,
    ): List<Channel> =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(host)
            val service = createService(base)

            val categoriesResponse = service.getSeriesCategories(username, password)
            val categoryMap =
                if (categoriesResponse.isSuccessful && categoriesResponse.body() != null) {
                    categoriesResponse.body()!!.associate { it.category_id to it.category_name }
                } else {
                    emptyMap()
                }

            val response = service.getSeries(username, password)
            if (!response.isSuccessful || response.body() == null) {
                val err = response.errorBody()?.string()
                throw IOException("Failed to fetch series: HTTP ${response.code()} ${err.orEmpty()}".trim())
            }

            response.body()!!.map { series ->
                val categoryName = categoryMap[series.category_id.orEmpty()] ?: "Series"
                Channel(
                    id = series.series_id.toString(),
                    name = series.name,
                    url = "",
                    logo = series.cover.orEmpty(),
                    group = categoryName,
                    contentType = Channel.CONTENT_SERIES,
                )
            }
        }

    open suspend fun fetchSeriesEpisodes(
        host: String,
        username: String,
        password: String,
        seriesId: String,
        seriesName: String,
        cover: String,
    ): List<SeriesEpisode> =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(host)
            val service = createService(base)

            val response = service.getSeriesInfo(username, password, seriesId = seriesId)
            if (!response.isSuccessful || response.body() == null) {
                val err = response.errorBody()?.string()
                throw IOException("Failed to fetch episodes: HTTP ${response.code()} ${err.orEmpty()}".trim())
            }

            val trimmedHost = base.trimEnd('/')
            val episodesMap = response.body()!!.episodes.orEmpty()
            episodesMap
                .flatMap { (seasonKey, episodes) ->
                    val seasonNum = seasonKey.toIntOrNull() ?: 1
                    episodes.map { ep ->
                        val ext = ep.container_extension?.takeIf { it.isNotBlank() } ?: "mp4"
                        val resolvedSeason = if (ep.season > 0) ep.season else seasonNum
                        SeriesEpisode(
                            id = ep.id,
                            seriesId = seriesId,
                            seriesName = seriesName,
                            season = resolvedSeason,
                            episodeNum = ep.episode_num,
                            title = ep.title.ifBlank { "Episode ${ep.episode_num}" },
                            url = "$trimmedHost/series/$username/$password/${ep.id}.$ext",
                            logo = cover,
                        )
                    }
                }.sortedWith(compareBy<SeriesEpisode> { it.season }.thenBy { it.episodeNum })
        }

    open suspend fun fetchShortEpg(
        host: String,
        username: String,
        password: String,
        streamId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): ChannelEpg =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(host)
            val service = createService(base)
            val response = service.getShortEpg(username, password, streamId = streamId)
            if (!response.isSuccessful) return@withContext ChannelEpg()

            val listings = response.body()?.epg_listings.orEmpty()
            val programs =
                listings.mapNotNull { item ->
                    val startSec = item.start_timestamp?.toLongOrNull() ?: return@mapNotNull null
                    val stopSec = item.stop_timestamp?.toLongOrNull() ?: return@mapNotNull null
                    val title = XmltvParser.decodeBase64OrRaw(item.title)
                    if (title.isBlank()) return@mapNotNull null
                    EpgProgram(
                        title = title,
                        description = XmltvParser.decodeBase64OrRaw(item.description),
                        startMs = startSec * 1_000L,
                        endMs = stopSec * 1_000L,
                    )
                }
            XmltvParser.resolveChannelEpg(programs, nowMs)
        }

    open suspend fun testConnection(
        host: String,
        username: String,
        password: String,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(host)
            val service = createService(base)
            val accountResp = runCatching { service.getAccountInfo(username, password) }.getOrNull()
            if (accountResp != null && accountResp.isSuccessful && accountResp.body()?.userInfo?.auth == 1) {
                return@withContext true
            }

            val streamsResp = service.getLiveStreams(username, password)
            streamsResp.isSuccessful && !streamsResp.body().isNullOrEmpty()
        }

    private fun createService(baseUrl: String): XtreamApiService =
        serviceCache.getOrPut(baseUrl) {
            Retrofit
                .Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(gsonConverterFactory)
                .build()
                .create(XtreamApiService::class.java)
        }

    companion object {
        fun normalizeBaseUrl(host: String): String = UrlUtils.normalizeBaseUrl(host)
    }
}
