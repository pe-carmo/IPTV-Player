package com.pcarmo.iptvplayer.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.util.EventLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

sealed class PlaybackError {
    data class HttpError(
        val code: Int,
    ) : PlaybackError()

    data class GeneralError(
        val message: String,
    ) : PlaybackError()
}

internal class StreamFallbackState {
    var triedAlternateFormat: Boolean = false
        private set
    var hlsResetRetryCount: Int = 0
        private set

    fun nextAlternateUrl(currentUrl: String?): String? {
        if (triedAlternateFormat || currentUrl == null) return null
        val alternate = buildAlternateXtreamUrl(currentUrl) ?: return null
        triedAlternateFormat = true
        return alternate
    }

    fun consumeHlsSequenceReset(): Boolean {
        if (hlsResetRetryCount >= 1) return false
        hlsResetRetryCount++
        return true
    }

    fun onPlaybackReady() {
        hlsResetRetryCount = 0
    }

    fun reset() {
        triedAlternateFormat = false
        hlsResetRetryCount = 0
    }

    companion object {
        fun buildAlternateXtreamUrl(url: String): String? {
            if (!url.contains("/live/", ignoreCase = true)) return null
            return when {
                url.endsWith(".m3u8", ignoreCase = true) -> url.dropLast(5) + ".ts"
                url.endsWith(".ts", ignoreCase = true) -> url.dropLast(3) + ".m3u8"
                else -> null
            }
        }
    }
}

@UnstableApi
class VideoPlayerViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val _playbackError = MutableStateFlow<PlaybackError?>(null)
    val playbackError: StateFlow<PlaybackError?> = _playbackError.asStateFlow()

    val exoPlayer: ExoPlayer
    private val okHttpClient: OkHttpClient

    private var requestedUrl: String? = null
    private val fallbackState = StreamFallbackState()

    private val playerListener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    _playbackError.value = null
                    fallbackState.onPlaybackReady()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    _playbackError.value = null
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    _playbackError.value = null
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    exoPlayer.play()
                    return
                }

                // Try switching between .ts and .m3u8 once for Xtream live URLs
                val currentUrl =
                    exoPlayer.currentMediaItem
                        ?.localConfiguration
                        ?.uri
                        ?.toString()
                val alternateUrl = fallbackState.nextAlternateUrl(currentUrl)
                if (alternateUrl != null) {
                    Log.w(TAG, "Playback failed (${error.errorCodeName}), falling back to alternate stream format")
                    playUrlInternal(alternateUrl)
                    return
                }

                // Recover once from HLS playlist window/sequence IndexOutOfBoundsException
                if (error.cause is IndexOutOfBoundsException && fallbackState.consumeHlsSequenceReset()) {
                    Log.w(TAG, "HLS sequence error, resetting to live edge")
                    _playbackError.value = null
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    exoPlayer.play()
                    return
                }

                val httpCause = findHttpStatusCause(error)
                _playbackError.value =
                    if (httpCause != null) {
                        PlaybackError.HttpError(httpCause.responseCode)
                    } else {
                        val rootMessage = error.cause?.localizedMessage ?: error.localizedMessage ?: "Playback failed"
                        PlaybackError.GeneralError("${error.errorCodeName}: $rootMessage")
                    }
            }
        }

    init {
        val appContext = application.applicationContext
        okHttpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()

        val dataSourceFactory =
            OkHttpDataSource
                .Factory(okHttpClient)
                .setUserAgent(USER_AGENT)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        val loadControl =
            DefaultLoadControl
                .Builder()
                .setBufferDurationsMs(
                    MIN_BUFFER_MS,
                    MAX_BUFFER_MS,
                    BUFFER_FOR_PLAYBACK_MS,
                    BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
                ).setPrioritizeTimeOverSizeThresholds(true)
                .build()

        exoPlayer =
            ExoPlayer
                .Builder(appContext)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(loadControl)
                .setAudioAttributes(AudioAttributes.DEFAULT, true)
                .build()
                .apply {
                    addListener(playerListener)
                    addAnalyticsListener(EventLogger(TAG))
                }
    }

    private fun findHttpStatusCause(throwable: Throwable?): HttpDataSource.InvalidResponseCodeException? {
        var current = throwable
        while (current != null) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                return current
            }
            current = current.cause
        }
        return null
    }

    fun setUrl(url: String) {
        if (requestedUrl == url && exoPlayer.currentMediaItem != null) {
            if (!exoPlayer.playWhenReady && !exoPlayer.isPlaying) {
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            }
            return
        }

        requestedUrl = url
        fallbackState.reset()
        playUrlInternal(url)
    }

    private fun playUrlInternal(url: String) {
        _playbackError.value = null
        exoPlayer.stop()
        evictIdleConnections()
        val mediaItemBuilder = MediaItem.Builder().setUri(url)
        if (url.contains(".m3u8", ignoreCase = true)) {
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }

        exoPlayer.setMediaItem(mediaItemBuilder.build())
        exoPlayer.playWhenReady = true
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun retry() {
        _playbackError.value = null
        fallbackState.reset()
        exoPlayer.seekToDefaultPosition()
        exoPlayer.playWhenReady = true
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun resumePlayback() {
        if (exoPlayer.currentMediaItem != null && _playbackError.value == null) {
            exoPlayer.playWhenReady = true
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                exoPlayer.seekToDefaultPosition()
                exoPlayer.prepare()
            }
            exoPlayer.play()
        }
    }

    fun stopPlayback(clear: Boolean = false) {
        _playbackError.value = null
        exoPlayer.playWhenReady = false
        exoPlayer.stop()
        if (clear) {
            requestedUrl = null
            fallbackState.reset()
            exoPlayer.clearMediaItems()
        }
        closeAllConnections()
    }

    private fun evictIdleConnections() {
        viewModelScope.launch(Dispatchers.IO) {
            okHttpClient.connectionPool.evictAll()
        }
    }

    private fun closeAllConnections() {
        okHttpClient.dispatcher.cancelAll()
        viewModelScope.launch(Dispatchers.IO) {
            okHttpClient.connectionPool.evictAll()
        }
    }

    override fun onCleared() {
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
        okHttpClient.dispatcher.cancelAll()
        Thread { okHttpClient.connectionPool.evictAll() }.start()
        super.onCleared()
    }

    companion object {
        private const val TAG = "IPTVPlayer"
        private const val MIN_BUFFER_MS = 15_000
        private const val MAX_BUFFER_MS = 45_000
        private const val BUFFER_FOR_PLAYBACK_MS = 2_000
        private const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 5_000
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
