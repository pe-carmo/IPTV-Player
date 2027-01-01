package com.pcarmo.iptvplayer.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class CastMediaProxyServer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient =
        OkHttpClient
            .Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

    private val urlByToken = ConcurrentHashMap<String, String>()
    private val tokenByUrl = ConcurrentHashMap<String, String>()
    private val tokenCounter = AtomicLong(1L)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptJob: Job? = null

    @Volatile
    private var lanIp: String? = null

    @Volatile
    private var port: Int = 0

    fun ensureStarted(context: Context): Boolean {
        if (serverSocket != null && serverSocket?.isClosed == false && !lanIp.isNullOrBlank()) {
            return true
        }
        stop()
        val ip = findLanIpv4Address(context) ?: return false
        val socket = runCatching { ServerSocket(0) }.getOrNull() ?: return false
        lanIp = ip
        port = socket.localPort
        serverSocket = socket

        acceptJob =
            scope.launch {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch {
                        handleClient(client)
                    }
                }
            }
        return true
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        lanIp = null
        port = 0
        urlByToken.clear()
        tokenByUrl.clear()
    }

    fun proxyUrl(
        upstreamUrl: String,
        forceExtension: String? = null,
    ): String? {
        val ip = lanIp ?: return null
        val p = port
        if (p <= 0) return null

        if (urlByToken.size > 4000) {
            urlByToken.clear()
            tokenByUrl.clear()
        }

        val token =
            tokenByUrl.getOrPut(upstreamUrl) {
                val id = tokenCounter.getAndIncrement().toString(36)
                urlByToken[id] = upstreamUrl
                id
            }

        val ext =
            forceExtension
                ?: inferExtension(upstreamUrl)
        return "http://$ip:$p/m/$token$ext"
    }

    private fun inferExtension(url: String): String {
        val clean = url.substringBefore('?').lowercase()
        return when {
            clean.endsWith(".m3u8") -> ".m3u8"
            clean.endsWith(".mpd") -> ".mpd"
            clean.endsWith(".ts") -> ".ts"
            clean.endsWith(".mp4") -> ".mp4"
            clean.endsWith(".m4s") -> ".m4s"
            clean.endsWith(".mkv") -> ".mkv"
            clean.endsWith(".aac") -> ".aac"
            else -> ""
        }
    }

    private fun handleClient(client: Socket) {
        client.use { socket ->
            socket.soTimeout = 30_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())

            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val rawPath = parts[1].substringBefore('?')

            var rangeHeader: String? = null
            while (true) {
                val header = readLine(input) ?: break
                if (header.isEmpty()) break
                val idx = header.indexOf(':')
                if (idx > 0) {
                    val key = header.substring(0, idx).trim()
                    val value = header.substring(idx + 1).trim()
                    if (key.equals("Range", ignoreCase = true)) {
                        rangeHeader = value
                    }
                }
            }

            if (method == "OPTIONS") {
                writeHeaders(
                    output = output,
                    statusLine = "HTTP/1.1 204 No Content",
                    headers =
                        listOf(
                            "Access-Control-Allow-Origin: *",
                            "Access-Control-Allow-Methods: GET, HEAD, OPTIONS",
                            "Access-Control-Allow-Headers: *",
                            "Content-Length: 0",
                            "Connection: close",
                        ),
                )
                output.flush()
                return
            }

            if (method != "GET" && method != "HEAD") {
                writeError(output, 405, "Method Not Allowed")
                return
            }

            val tokenSegment = rawPath.removePrefix("/m/").substringBefore('.')
            val upstreamUrl = urlByToken[tokenSegment]
            if (upstreamUrl.isNullOrBlank()) {
                writeError(output, 404, "Not Found")
                return
            }

            val reqBuilder =
                Request
                    .Builder()
                    .url(upstreamUrl)
                    .header("User-Agent", USER_AGENT)
            if (method == "HEAD") {
                reqBuilder.head()
            } else {
                reqBuilder.get()
            }
            if (!rangeHeader.isNullOrBlank()) {
                reqBuilder.header("Range", rangeHeader)
            }

            val response =
                runCatching { httpClient.newCall(reqBuilder.build()).execute() }.getOrNull()
            if (response == null) {
                writeError(output, 502, "Bad Gateway")
                return
            }

            response.use { resp ->
                val finalUrl = resp.request.url
                val contentType = resp.header("Content-Type").orEmpty()
                val isPlaylist =
                    contentType.contains("mpegurl", ignoreCase = true) ||
                        finalUrl.encodedPath.endsWith(".m3u8", ignoreCase = true) ||
                        rawPath.endsWith(".m3u8", ignoreCase = true)

                if (isPlaylist && resp.isSuccessful && method == "GET") {
                    val bodyText = resp.body?.string().orEmpty()
                    val rewritten =
                        if (bodyText.trimStart().startsWith("#EXTM3U")) {
                            rewriteHlsPlaylist(bodyText, finalUrl)
                        } else {
                            bodyText
                        }
                    val bytes = rewritten.toByteArray(StandardCharsets.UTF_8)
                    writeHeaders(
                        output = output,
                        statusLine = "HTTP/1.1 200 OK",
                        headers =
                            listOf(
                                "Content-Type: application/vnd.apple.mpegurl; charset=utf-8",
                                "Content-Length: ${bytes.size}",
                                "Cache-Control: no-cache, no-store",
                                "Access-Control-Allow-Origin: *",
                                "Access-Control-Allow-Methods: GET, HEAD, OPTIONS",
                                "Access-Control-Allow-Headers: *",
                                "Connection: close",
                            ),
                    )
                    output.write(bytes)
                    output.flush()
                    return
                }

                val statusMsg = resp.message.ifBlank { if (resp.code == 206) "Partial Content" else "OK" }
                val headers = mutableListOf<String>()
                headers.add(
                    "Content-Type: ${contentType.ifBlank { inferMimeType(finalUrl.toString()) }}",
                )
                resp.header("Content-Length")?.let { headers.add("Content-Length: $it") }
                resp.header("Content-Range")?.let { headers.add("Content-Range: $it") }
                resp.header("Accept-Ranges")?.let { headers.add("Accept-Ranges: $it") }
                headers.add("Access-Control-Allow-Origin: *")
                headers.add("Access-Control-Allow-Methods: GET, HEAD, OPTIONS")
                headers.add("Access-Control-Allow-Headers: *")
                headers.add("Connection: close")

                writeHeaders(
                    output = output,
                    statusLine = "HTTP/1.1 ${resp.code} $statusMsg",
                    headers = headers,
                )
                output.flush()

                if (method == "HEAD") return

                val stream = resp.body?.byteStream() ?: return
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }
    }

    private fun rewriteHlsPlaylist(
        playlist: String,
        baseUrl: HttpUrl,
    ): String {
        val sb = StringBuilder(playlist.length + 256)
        for (rawLine in playlist.lineSequence()) {
            val line = rawLine.trimEnd('\r')
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> sb.append('\n')
                trimmed.startsWith("#") -> {
                    val rewrittenTag =
                        URI_ATTR_REGEX.replace(line) { match ->
                            val uriVal = match.groupValues[1]
                            val resolved = baseUrl.resolve(uriVal)?.toString()
                            val proxied = resolved?.let { proxyUrl(it) }
                            if (proxied != null) "URI=\"$proxied\"" else match.value
                        }
                    sb.append(rewrittenTag).append('\n')
                }
                else -> {
                    val resolved = baseUrl.resolve(trimmed)?.toString()
                    val proxied = resolved?.let { proxyUrl(it) }
                    sb.append(proxied ?: line).append('\n')
                }
            }
        }
        return sb.toString()
    }

    private fun inferMimeType(url: String): String {
        val clean = url.substringBefore('?').lowercase()
        return when {
            clean.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
            clean.endsWith(".ts") -> "video/mp2t"
            clean.endsWith(".mp4") || clean.endsWith(".m4v") -> "video/mp4"
            clean.endsWith(".m4s") -> "video/iso.segment"
            clean.endsWith(".mkv") -> "video/x-matroska"
            clean.endsWith(".aac") -> "audio/aac"
            else -> "application/octet-stream"
        }
    }

    private fun writeHeaders(
        output: BufferedOutputStream,
        statusLine: String,
        headers: List<String>,
    ) {
        val sb = StringBuilder()
        sb.append(statusLine).append("\r\n")
        for (h in headers) {
            sb.append(h).append("\r\n")
        }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
    }

    private fun writeError(
        output: BufferedOutputStream,
        code: Int,
        reason: String,
    ) {
        writeHeaders(
            output = output,
            statusLine = "HTTP/1.1 $code $reason",
            headers =
                listOf(
                    "Access-Control-Allow-Origin: *",
                    "Content-Length: 0",
                    "Connection: close",
                ),
        )
        output.flush()
    }

    private fun readLine(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString(StandardCharsets.ISO_8859_1.name())
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
        }
        return baos.toString(StandardCharsets.ISO_8859_1.name())
    }

    companion object {
        private val URI_ATTR_REGEX = Regex("""URI="([^"]+)"""")
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun findLanIpv4Address(context: Context): String? {
            // 1. Prefer Wi-Fi / Ethernet network from ConnectivityManager (avoids VPN/Tailscale 100.x IPs)
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm != null) {
                @Suppress("DEPRECATION")
                for (network in cm.allNetworks) {
                    val caps = cm.getNetworkCapabilities(network) ?: continue
                    val isLan =
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    if (!isLan) continue
                    val ip =
                        cm
                            .getLinkProperties(network)
                            ?.linkAddresses
                            ?.map { it.address }
                            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
                            ?.hostAddress
                    if (!ip.isNullOrBlank()) return ip
                }
            }

            // 2. Fallback: scan NetworkInterfaces preferring wlan/eth site-local IPv4
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates =
                    interfaces
                        .filter { it.isUp && !it.isLoopback && !it.name.startsWith("tun") && !it.name.startsWith("tailscale") }
                        .sortedByDescending { it.name.startsWith("wlan") || it.name.startsWith("eth") }
                candidates
                    .flatMap { it.inetAddresses.toList() }
                    .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress
            }.getOrNull()
        }
    }
}
