package com.pcarmo.iptvplayer.util

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class XtreamCredentials(
    val host: String,
    val username: String,
    val password: String,
)

object UrlUtils {
    fun parseXtreamFromM3U(url: String): XtreamCredentials? =
        runCatching {
            val uri = URI(url.trim())
            val scheme = uri.scheme?.takeIf { it.isNotBlank() } ?: return null
            val authority = uri.rawAuthority?.takeIf { it.isNotBlank() } ?: return null
            val query = uri.rawQuery ?: return null

            val params = parseQueryParameters(query)
            val username =
                (params["username"] ?: params["user"])
                    ?.takeIf { it.isNotBlank() }
                    ?: return null
            val password =
                (params["password"] ?: params["pass"])
                    ?.takeIf { it.isNotBlank() }
                    ?: return null

            XtreamCredentials(
                host = "$scheme://$authority/",
                username = username,
                password = password,
            )
        }.getOrNull()

    fun normalizeBaseUrl(host: String): String {
        var normalized = host.trim()
        if (!normalized.startsWith("http://", ignoreCase = true) &&
            !normalized.startsWith("https://", ignoreCase = true)
        ) {
            normalized = "http://$normalized"
        }
        return if (normalized.endsWith('/')) normalized else "$normalized/"
    }

    private fun parseQueryParameters(rawQuery: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eqIndex = pair.indexOf('=')
            val key =
                if (eqIndex >= 0) {
                    decode(pair.substring(0, eqIndex))
                } else {
                    decode(pair)
                }
            val value =
                if (eqIndex >= 0 && eqIndex < pair.length - 1) {
                    decode(pair.substring(eqIndex + 1))
                } else {
                    ""
                }
            if (key.isNotEmpty() && !result.containsKey(key)) {
                result[key] = value
            }
        }
        return result
    }

    private fun decode(value: String): String = URLDecoder.decode(value, StandardCharsets.UTF_8.name())
}
