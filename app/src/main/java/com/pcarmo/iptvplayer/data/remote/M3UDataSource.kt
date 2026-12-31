package com.pcarmo.iptvplayer.data.remote

import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.parser.M3UParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

open class M3UDataSource(
    private val client: OkHttpClient,
    private val parser: M3UParser = M3UParser(),
) {
    open suspend fun fetchAndStream(
        url: String,
        batchSize: Int = M3UParser.DEFAULT_BATCH_SIZE,
        onStreamOpen: suspend (streamParser: suspend (onBatch: suspend (List<Channel>) -> Unit) -> Int) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url.trim()).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to fetch playlist: HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty response body from $url")
            body.byteStream().use { inputStream ->
                onStreamOpen { onBatch ->
                    parser.parseStreaming(inputStream, batchSize, onBatch)
                }
            }
        }
    }

    open suspend fun validate(url: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url.trim()).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext false
                    val body = response.body ?: return@withContext false
                    body.byteStream().use { inputStream ->
                        parser.hasAtLeastOneChannel(inputStream)
                    }
                }
            } catch (_: Exception) {
                false
            }
        }
}
