package com.pcarmo.iptvplayer.cast

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import com.pcarmo.iptvplayer.model.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CastState(
    val isAvailable: Boolean = false,
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val deviceName: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
    val castingChannelUrl: String? = null,
    val castingChannelName: String? = null,
)

object CastManager {
    private val _state = MutableStateFlow(CastState())
    val state: StateFlow<CastState> = _state.asStateFlow()

    private val proxyServer = CastMediaProxyServer()
    private var appContext: Context? = null
    private var castContext: CastContext? = null
    private var activeSession: CastSession? = null
    private var initialized = false

    private val remoteMediaCallback =
        object : RemoteMediaClient.Callback() {
            override fun onStatusUpdated() {
                updatePlaybackState()
            }
        }

    private val sessionListener =
        object : SessionManagerListener<CastSession> {
            override fun onSessionStarting(session: CastSession) {
                _state.value =
                    _state.value.copy(
                        isConnecting = true,
                        isConnected = false,
                        deviceName = session.castDevice?.friendlyName,
                    )
            }

            override fun onSessionStarted(
                session: CastSession,
                sessionId: String,
            ) {
                attachSession(session)
            }

            override fun onSessionStartFailed(
                session: CastSession,
                error: Int,
            ) {
                detachSession()
            }

            override fun onSessionEnding(session: CastSession) {
                // Keep UI responsive until ended
            }

            override fun onSessionEnded(
                session: CastSession,
                error: Int,
            ) {
                detachSession()
            }

            override fun onSessionResuming(
                session: CastSession,
                sessionId: String,
            ) {
                _state.value =
                    _state.value.copy(
                        isConnecting = true,
                        deviceName = session.castDevice?.friendlyName,
                    )
            }

            override fun onSessionResumed(
                session: CastSession,
                wasSuspended: Boolean,
            ) {
                attachSession(session)
            }

            override fun onSessionResumeFailed(
                session: CastSession,
                error: Int,
            ) {
                detachSession()
            }

            override fun onSessionSuspended(
                session: CastSession,
                reason: Int,
            ) {
                _state.value =
                    _state.value.copy(
                        isConnecting = true,
                        isConnected = false,
                    )
            }
        }

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext

        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTv =
            uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        if (isTv) {
            _state.value = CastState(isAvailable = false)
            return
        }

        val ctx =
            runCatching {
                @Suppress("DEPRECATION")
                CastContext.getSharedInstance(context.applicationContext)
            }.getOrNull()

        if (ctx == null) {
            _state.value = CastState(isAvailable = false)
            return
        }

        castContext = ctx
        ctx.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
        _state.value = _state.value.copy(isAvailable = true)

        ctx.sessionManager.currentCastSession?.let { existing ->
            if (existing.isConnected) {
                attachSession(existing)
            }
        }
    }

    private fun attachSession(session: CastSession) {
        activeSession?.remoteMediaClient?.unregisterCallback(remoteMediaCallback)
        activeSession = session
        session.remoteMediaClient?.registerCallback(remoteMediaCallback)
        appContext?.let { proxyServer.ensureStarted(it) }
        _state.value =
            _state.value.copy(
                isAvailable = true,
                isConnecting = false,
                isConnected = true,
                errorMessage = null,
                deviceName = session.castDevice?.friendlyName,
            )
        updatePlaybackState()
    }

    private fun detachSession() {
        activeSession?.remoteMediaClient?.unregisterCallback(remoteMediaCallback)
        activeSession = null
        proxyServer.stop()
        _state.value =
            CastState(
                isAvailable = castContext != null,
            )
    }

    private fun updatePlaybackState() {
        val client = activeSession?.remoteMediaClient ?: return
        val status = client.mediaStatus
        val playerState = client.playerState
        val idleReason = status?.idleReason ?: MediaStatus.IDLE_REASON_NONE
        val error =
            if (playerState == MediaStatus.PLAYER_STATE_IDLE && idleReason == MediaStatus.IDLE_REASON_ERROR) {
                "Chromecast could not play this stream"
            } else if (playerState == MediaStatus.PLAYER_STATE_PLAYING || playerState == MediaStatus.PLAYER_STATE_BUFFERING) {
                null
            } else {
                _state.value.errorMessage
            }
        _state.value =
            _state.value.copy(
                isPlaying = playerState == MediaStatus.PLAYER_STATE_PLAYING,
                isBuffering =
                    playerState == MediaStatus.PLAYER_STATE_BUFFERING ||
                        playerState == MediaStatus.PLAYER_STATE_LOADING,
                errorMessage = error,
            )
    }

    fun loadChannel(
        channel: Channel,
        startPositionMs: Long = 0L,
    ) {
        val client = activeSession?.remoteMediaClient ?: return
        if (channel.url.isBlank()) return

        val isLive = channel.contentType == Channel.CONTENT_LIVE
        val metadata =
            MediaMetadata(
                if (isLive) MediaMetadata.MEDIA_TYPE_GENERIC else MediaMetadata.MEDIA_TYPE_MOVIE,
            ).apply {
                putString(MediaMetadata.KEY_TITLE, channel.name)
                if (channel.group.isNotBlank()) {
                    putString(MediaMetadata.KEY_SUBTITLE, channel.group)
                }
                if (channel.logo.isNotBlank()) {
                    runCatching { addImage(WebImage(Uri.parse(channel.logo))) }
                }
            }

        // Chromecast's Default Media Receiver plays HLS (.m3u8) rather than raw .ts live streams.
        // Upgrade Xtream live .ts URLs to .m3u8 and route through our local CORS-enabled proxy.
        val upstreamUrl = toCastCompatibleUrl(channel.url, isLive)
        val contentType = inferContentType(upstreamUrl, isLive)
        val streamType = if (isLive) MediaInfo.STREAM_TYPE_LIVE else MediaInfo.STREAM_TYPE_BUFFERED

        val proxiedUrl =
            appContext?.let { ctx ->
                if (proxyServer.ensureStarted(ctx)) {
                    val forcedExt = if (contentType == "application/x-mpegurl") ".m3u8" else null
                    proxyServer.proxyUrl(upstreamUrl, forceExtension = forcedExt)
                } else {
                    null
                }
            } ?: upstreamUrl

        val mediaInfo =
            MediaInfo
                .Builder(proxiedUrl)
                .setStreamType(streamType)
                .setContentType(contentType)
                .setMetadata(metadata)
                .build()

        val request =
            MediaLoadRequestData
                .Builder()
                .setMediaInfo(mediaInfo)
                .setAutoplay(true)
                .apply {
                    if (!isLive && startPositionMs > 0L) {
                        setCurrentTime(startPositionMs)
                    }
                }.build()

        client.load(request)
        _state.value =
            _state.value.copy(
                castingChannelUrl = channel.url,
                castingChannelName = channel.name,
                isBuffering = true,
                errorMessage = null,
            )
    }

    internal fun toCastCompatibleUrl(
        url: String,
        isLive: Boolean,
    ): String {
        if (!isLive) return url
        val base = url.substringBefore('?')
        val query = url.substringAfter('?', "")
        if (base.endsWith(".ts", ignoreCase = true) && base.contains("/live/", ignoreCase = true)) {
            val upgraded = base.dropLast(3) + ".m3u8"
            return if (query.isNotEmpty()) "$upgraded?$query" else upgraded
        }
        return url
    }

    fun togglePlayPause() {
        val client = activeSession?.remoteMediaClient ?: return
        if (client.isPlaying) {
            client.pause()
        } else {
            client.play()
        }
    }

    fun currentPositionMs(): Long = activeSession?.remoteMediaClient?.approximateStreamPosition ?: 0L

    fun stopCasting() {
        castContext?.sessionManager?.endCurrentSession(true)
    }

    internal fun inferContentType(
        url: String,
        isLive: Boolean,
    ): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".m3u8") || path.contains("m3u8") -> "application/x-mpegurl"
            path.endsWith(".mpd") -> "application/dash+xml"
            path.endsWith(".mp4") || path.endsWith(".m4v") -> "video/mp4"
            path.endsWith(".mkv") -> "video/x-matroska"
            path.endsWith(".webm") -> "video/webm"
            path.endsWith(".ts") -> "video/mp2t"
            isLive -> "application/x-mpegurl"
            else -> "video/mp4"
        }
    }
}
