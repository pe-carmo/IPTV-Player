package com.pcarmo.iptvplayer.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.util.EventLogger
import androidx.media3.ui.AspectRatioFrameLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit

@UnstableApi
enum class ResizeModeOption(
    val playerResizeMode: Int,
) {
    FIT(AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL(AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM(AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    ;

    fun next(): ResizeModeOption =
        when (this) {
            FIT -> FILL
            FILL -> ZOOM
            ZOOM -> FIT
        }
}

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean,
)

data class AvailableTracks(
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val isSubtitlesDisabled: Boolean = true,
)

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

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _resizeMode = MutableStateFlow(ResizeModeOption.FIT)
    val resizeMode: StateFlow<ResizeModeOption> = _resizeMode.asStateFlow()

    private val _availableTracks = MutableStateFlow(AvailableTracks())
    val availableTracks: StateFlow<AvailableTracks> = _availableTracks.asStateFlow()

    val exoPlayer: ExoPlayer
    private val okHttpClient: OkHttpClient

    private var requestedUrl: String? = null
    private val fallbackState = StreamFallbackState()

    private val playerListener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                _isBuffering.value = playbackState == Player.STATE_BUFFERING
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

            override fun onTracksChanged(tracks: Tracks) {
                _availableTracks.value = extractAvailableTracks(tracks)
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
                _isBuffering.value = false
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

    fun cycleResizeMode(): ResizeModeOption {
        val next = _resizeMode.value.next()
        _resizeMode.value = next
        return next
    }

    fun selectAudioTrack(option: TrackOption) {
        val groups = exoPlayer.currentTracks.groups
        val group = groups.getOrNull(option.groupIndex) ?: return
        exoPlayer.trackSelectionParameters =
            exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
                .build()
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        val builder =
            exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)

        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            builder
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    private fun extractAvailableTracks(tracks: Tracks): AvailableTracks {
        val audio = mutableListOf<TrackOption>()
        val subtitles = mutableListOf<TrackOption>()

        tracks.groups.forEachIndexed { groupIndex, group ->
            if (!group.isSupported) return@forEachIndexed
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (trackIndex in 0 until group.length) {
                        if (!group.isTrackSupported(trackIndex)) continue
                        val format = group.getTrackFormat(trackIndex)
                        audio.add(
                            TrackOption(
                                groupIndex = groupIndex,
                                trackIndex = trackIndex,
                                label = buildTrackLabel(format, fallbackPrefix = "Audio", index = audio.size + 1),
                                isSelected = group.isTrackSelected(trackIndex),
                            ),
                        )
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (trackIndex in 0 until group.length) {
                        if (!group.isTrackSupported(trackIndex)) continue
                        val format = group.getTrackFormat(trackIndex)
                        subtitles.add(
                            TrackOption(
                                groupIndex = groupIndex,
                                trackIndex = trackIndex,
                                label = buildTrackLabel(format, fallbackPrefix = "Subtitle", index = subtitles.size + 1),
                                isSelected = group.isTrackSelected(trackIndex),
                            ),
                        )
                    }
                }
            }
        }

        val subtitlesDisabled =
            exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) ||
                subtitles.none { it.isSelected }

        return AvailableTracks(
            audioTracks = audio,
            subtitleTracks = subtitles,
            isSubtitlesDisabled = subtitlesDisabled,
        )
    }

    private fun buildTrackLabel(
        format: Format,
        fallbackPrefix: String,
        index: Int,
    ): String {
        val langName =
            format.language
                ?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
                ?.let { tag ->
                    Locale
                        .forLanguageTag(tag)
                        .displayLanguage
                        .takeIf { it.isNotBlank() }
                        ?.replaceFirstChar { it.titlecase(Locale.getDefault()) }
                        ?: tag.uppercase(Locale.getDefault())
                }
        val label = format.label?.takeIf { it.isNotBlank() }
        val channels =
            when (format.channelCount) {
                2 -> "Stereo"
                6 -> "5.1"
                8 -> "7.1"
                else -> null
            }

        val parts =
            listOfNotNull(
                langName,
                label?.takeIf { !it.equals(langName, ignoreCase = true) },
                channels,
            )
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else "$fallbackPrefix $index"
    }

    fun setUrl(
        url: String,
        initialPositionMs: Long = 0L,
    ) {
        if (requestedUrl == url && exoPlayer.currentMediaItem != null) {
            if (!exoPlayer.playWhenReady && !exoPlayer.isPlaying) {
                exoPlayer.playWhenReady = true
                exoPlayer.play()
            }
            return
        }

        requestedUrl = url
        fallbackState.reset()
        playUrlInternal(url, initialPositionMs)
    }

    private fun playUrlInternal(
        url: String,
        initialPositionMs: Long = 0L,
    ) {
        _playbackError.value = null
        _isBuffering.value = true
        exoPlayer.stop()
        evictIdleConnections()
        val mediaItemBuilder = MediaItem.Builder().setUri(url)
        if (url.contains(".m3u8", ignoreCase = true)) {
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }

        exoPlayer.setMediaItem(mediaItemBuilder.build())
        if (initialPositionMs > 0L) {
            exoPlayer.seekTo(initialPositionMs)
        }
        exoPlayer.playWhenReady = true
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun retry() {
        _playbackError.value = null
        _isBuffering.value = true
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
        _isBuffering.value = false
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
