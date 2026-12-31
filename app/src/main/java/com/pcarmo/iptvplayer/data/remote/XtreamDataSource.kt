package com.pcarmo.iptvplayer.data.remote

import com.pcarmo.iptvplayer.api.XtreamApiService
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.XtreamChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException

data class XtreamFetchResult(
    val channels: List<Channel>,
    val preferredExtension: String,
)

open class XtreamDataSource(
    private val client: OkHttpClient,
) {
    open suspend fun fetchChannels(
        host: String,
        username: String,
        password: String,
    ): XtreamFetchResult =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(host)
            val service = createService(base)

            val preferredExtension =
                runCatching {
                    val accountResp = service.getAccountInfo(username, password)
                    val formats =
                        accountResp
                            .body()
                            ?.userInfo
                            ?.allowed_output_formats
                            ?.map { it.lowercase() }
                            .orEmpty()
                    if ("ts" in formats) "ts" else "m3u8"
                }.getOrDefault("ts")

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
            )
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
        Retrofit
            .Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(XtreamApiService::class.java)

    companion object {
        fun normalizeBaseUrl(host: String): String {
            var h = host.trim()
            if (!h.startsWith("http://") && !h.startsWith("https://")) {
                h = "http://$h"
            }
            return if (h.endsWith('/')) h else "$h/"
        }
    }
}
