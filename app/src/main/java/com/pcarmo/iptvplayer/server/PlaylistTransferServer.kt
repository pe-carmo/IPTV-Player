package com.pcarmo.iptvplayer.server

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID

sealed class RemotePlaylistPayload {
    data class Xtream(
        val name: String,
        val host: String,
        val username: String,
        val password: String,
    ) : RemotePlaylistPayload()

    data class M3U(
        val name: String,
        val url: String,
        val epgUrl: String,
    ) : RemotePlaylistPayload()
}

class PlaylistTransferServer(
    private val onSubmit: suspend (RemotePlaylistPayload) -> Boolean,
) {
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val token: String =
        UUID
            .randomUUID()
            .toString()
            .replace("-", "")
            .take(12)

    fun start(
        context: Context,
        scope: CoroutineScope,
    ): String? {
        stop()
        val ip = getLocalIpv4Address(context) ?: return null
        val socket = runCatching { ServerSocket(0) }.getOrNull() ?: return null
        serverSocket = socket
        val port = socket.localPort

        acceptJob =
            scope.launch(Dispatchers.IO) {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch(Dispatchers.IO) {
                        handleClient(client)
                    }
                }
            }

        return "http://$ip:$port/$token"
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private suspend fun handleClient(client: Socket) {
        client.use { socket ->
            socket.soTimeout = 15_000
            val input = BufferedInputStream(socket.getInputStream())
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1].substringBefore("?")

            var contentLength = 0
            while (true) {
                val header = readLine(input) ?: break
                if (header.isEmpty()) break
                if (header.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            when {
                method == "GET" && (path == "/$token" || path == "/$token/") -> {
                    writeHtml(socket, 200, "OK", buildFormHtml(token))
                }
                method == "POST" && path == "/$token/submit" -> {
                    val bodyBytes = readFixedBytes(input, contentLength.coerceIn(0, 65_536))
                    val body = String(bodyBytes, StandardCharsets.UTF_8)
                    val params = parseFormBody(body)
                    val payload = buildPayload(params)
                    val ok = payload != null && runCatching { onSubmit(payload) }.getOrDefault(false)
                    if (ok) {
                        writeHtml(socket, 200, "OK", buildResultHtml(success = true, token = token))
                    } else {
                        writeHtml(socket, 400, "Bad Request", buildResultHtml(success = false, token = token))
                    }
                }
                else -> {
                    writeHtml(socket, 404, "Not Found", "<html><body><h2>Not Found</h2></body></html>")
                }
            }
        }
    }

    private fun buildPayload(params: Map<String, String>): RemotePlaylistPayload? {
        val type = params["type"]?.lowercase().orEmpty()
        return when (type) {
            "xtream" -> {
                val host = params["host"]?.trim().orEmpty()
                val user = params["username"]?.trim().orEmpty()
                val pass = params["password"]?.trim().orEmpty()
                if (host.isBlank() || user.isBlank() || pass.isBlank()) {
                    null
                } else {
                    RemotePlaylistPayload.Xtream(
                        name = params["name"]?.trim().orEmpty(),
                        host = host,
                        username = user,
                        password = pass,
                    )
                }
            }
            "m3u" -> {
                val url = params["url"]?.trim().orEmpty()
                if (url.isBlank()) {
                    null
                } else {
                    RemotePlaylistPayload.M3U(
                        name = params["name"]?.trim().orEmpty(),
                        url = url,
                        epgUrl = params["epgUrl"]?.trim().orEmpty(),
                    )
                }
            }
            else -> null
        }
    }

    private fun parseFormBody(body: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        for (pair in body.split("&")) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf("=")
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                val v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                map[k] = v
            }
        }
        return map
    }

    private fun readLine(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString(StandardCharsets.UTF_8.name())
            }
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, StandardCharsets.UTF_8)
            }
            out.write(b)
            prev = b
        }
    }

    private fun readFixedBytes(
        input: BufferedInputStream,
        length: Int,
    ): ByteArray {
        val result = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(result, offset, length - offset)
            if (read == -1) break
            offset += read
        }
        return if (offset == length) result else result.copyOf(offset)
    }

    private fun writeHtml(
        socket: Socket,
        status: Int,
        reason: String,
        html: String,
    ) {
        val bodyBytes = html.toByteArray(StandardCharsets.UTF_8)
        val headers =
            "HTTP/1.1 $status $reason\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(StandardCharsets.UTF_8))
        out.write(bodyBytes)
        out.flush()
    }

    private fun buildFormHtml(sessionToken: String): String =
        """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1" />
          <title>IPTV Player — Send Playlist</title>
          <style>
            * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
            body { margin: 0; padding: 20px; background: #0f172a; color: #f8fafc; display: flex; justify-content: center; }
            .card { width: 100%; max-width: 440px; background: #1e293b; border: 1px solid #334155; border-radius: 16px; padding: 22px; }
            h1 { margin: 0 0 6px; font-size: 20px; }
            p.sub { margin: 0 0 18px; color: #94a3b8; font-size: 13px; }
            .tabs { display: flex; gap: 8px; margin-bottom: 18px; }
            .tab { flex: 1; padding: 10px; border-radius: 10px; border: 1px solid #334155; background: #0f172a; color: #cbd5e1; font-weight: 600; cursor: pointer; }
            .tab.active { background: #0e7490; border-color: #22d3ee; color: #fff; }
            label { display: block; font-size: 12px; font-weight: 600; color: #cbd5e1; margin: 10px 0 4px; }
            input { width: 100%; padding: 11px 12px; border-radius: 10px; border: 1px solid #475569; background: #0f172a; color: #fff; font-size: 15px; }
            input:focus { outline: none; border-color: #22d3ee; }
            button.submit { margin-top: 18px; width: 100%; padding: 13px; border: none; border-radius: 12px; background: #0891b2; color: #fff; font-size: 15px; font-weight: 700; cursor: pointer; }
            .hidden { display: none; }
          </style>
        </head>
        <body>
          <div class="card">
            <h1>Send Playlist to TV</h1>
            <p class="sub">Credentials stay on your local Wi-Fi network.</p>
            <div class="tabs">
              <button type="button" id="btn-xtream" class="tab active" onclick="showTab('xtream')">Xtream Codes</button>
              <button type="button" id="btn-m3u" class="tab" onclick="showTab('m3u')">M3U URL</button>
            </div>

            <form id="form-xtream" method="POST" action="/$sessionToken/submit">
              <input type="hidden" name="type" value="xtream" />
              <label>Display Name</label>
              <input type="text" name="name" placeholder="My IPTV" />
              <label>Host URL</label>
              <input type="url" name="host" placeholder="http://example.com:8080" required />
              <label>Username</label>
              <input type="text" name="username" required />
              <label>Password</label>
              <input type="password" name="password" required />
              <button class="submit" type="submit">Send to TV</button>
            </form>

            <form id="form-m3u" class="hidden" method="POST" action="/$sessionToken/submit">
              <input type="hidden" name="type" value="m3u" />
              <label>Display Name</label>
              <input type="text" name="name" placeholder="My M3U" />
              <label>M3U URL</label>
              <input type="url" name="url" placeholder="https://..." required />
              <label>EPG XMLTV URL (optional)</label>
              <input type="url" name="epgUrl" placeholder="https://.../epg.xml.gz" />
              <button class="submit" type="submit">Send to TV</button>
            </form>
          </div>
          <script>
            function showTab(t) {
              document.getElementById('form-xtream').classList.toggle('hidden', t !== 'xtream');
              document.getElementById('form-m3u').classList.toggle('hidden', t !== 'm3u');
              document.getElementById('btn-xtream').classList.toggle('active', t === 'xtream');
              document.getElementById('btn-m3u').classList.toggle('active', t === 'm3u');
            }
          </script>
        </body>
        </html>
        """.trimIndent()

    private fun buildResultHtml(
        success: Boolean,
        token: String,
    ): String =
        if (success) {
            """
            <!DOCTYPE html>
            <html><head><meta charset="utf-8" /><meta name="viewport" content="width=device-width, initial-scale=1" />
            <style>body{margin:0;padding:32px;background:#0f172a;color:#f8fafc;font-family:sans-serif;text-align:center;}
            .box{max-width:400px;margin:40px auto;background:#1e293b;padding:24px;border-radius:16px;border:1px solid #10b981;}
            h2{color:#34d399;margin-top:0;}</style></head>
            <body><div class="box"><h2>Playlist Sent!</h2><p>Your TV is loading the playlist now. You can close this tab.</p></div></body></html>
            """.trimIndent()
        } else {
            """
            <!DOCTYPE html>
            <html><head><meta charset="utf-8" /><meta name="viewport" content="width=device-width, initial-scale=1" />
            <style>body{margin:0;padding:32px;background:#0f172a;color:#f8fafc;font-family:sans-serif;text-align:center;}
            .box{max-width:400px;margin:40px auto;background:#1e293b;padding:24px;border-radius:16px;border:1px solid #ef4444;}
            h2{color:#f87171;margin-top:0;}a{display:inline-block;margin-top:14px;padding:10px 20px;background:#0891b2;color:#fff;text-decoration:none;border-radius:10px;font-weight:700;}</style></head>
            <body><div class="box"><h2>Validation Failed</h2><p>Could not validate the playlist. Check your URL or credentials and try again.</p>
            <a href="/$token">Try Again</a></div></body></html>
            """.trimIndent()
        }

    companion object {
        fun getLocalIpv4Address(context: Context): String? {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val linkProps = cm?.getLinkProperties(cm.activeNetwork)
            val fromLink =
                linkProps
                    ?.linkAddresses
                    ?.map { it.address }
                    ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    ?.hostAddress
            if (!fromLink.isNullOrBlank()) return fromLink

            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                interfaces
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { it.inetAddresses.toList() }
                    .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress
            }.getOrNull()
        }
    }
}
