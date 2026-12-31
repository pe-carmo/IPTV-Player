package com.pcarmo.iptvplayer.viewmodel

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlayerViewModelTest {
    @Test
    fun buildsAlternateXtreamUrlsForLiveStreams() {
        assertEquals(
            "http://host:8080/live/user/pass/12345.m3u8",
            StreamFallbackState.buildAlternateXtreamUrl("http://host:8080/live/user/pass/12345.ts"),
        )
        assertEquals(
            "http://host:8080/live/user/pass/12345.ts",
            StreamFallbackState.buildAlternateXtreamUrl("http://host:8080/live/user/pass/12345.m3u8"),
        )
        assertEquals(
            "https://host/LIVE/user/pass/99.ts",
            StreamFallbackState.buildAlternateXtreamUrl("https://host/LIVE/user/pass/99.M3U8"),
        )
    }

    @Test
    fun returnsNullAlternateForNonLiveOrUnsupportedExtensions() {
        assertNull(StreamFallbackState.buildAlternateXtreamUrl("http://host/movie/user/pass/123.mp4"))
        assertNull(StreamFallbackState.buildAlternateXtreamUrl("http://host/streams/channel.m3u8"))
        assertNull(StreamFallbackState.buildAlternateXtreamUrl("http://host/live/user/pass/123.mkv"))
    }

    @Test
    fun fallbackTransitionsOnlyOnceUntilReset() {
        val state = StreamFallbackState()
        val initialTs = "http://host/live/u/p/10.ts"

        val firstFallback = state.nextAlternateUrl(initialTs)
        assertEquals("http://host/live/u/p/10.m3u8", firstFallback)
        assertTrue(state.triedAlternateFormat)

        // Second error on the fallback URL must not loop back to .ts
        assertNull(state.nextAlternateUrl(firstFallback))

        // Resetting (e.g. new URL or retry) allows fallback again
        state.reset()
        assertFalse(state.triedAlternateFormat)
        assertEquals("http://host/live/u/p/10.m3u8", state.nextAlternateUrl(initialTs))
    }

    @Test
    fun hlsSequenceResetAllowsSingleRetryAndResetsOnReady() {
        val state = StreamFallbackState()

        assertTrue(state.consumeHlsSequenceReset())
        assertFalse(state.consumeHlsSequenceReset())

        state.onPlaybackReady()
        assertTrue(state.consumeHlsSequenceReset())
    }

    @OptIn(UnstableApi::class)
    @Test
    fun resizeModeCyclesThroughFitFillZoom() {
        assertEquals(ResizeModeOption.FILL, ResizeModeOption.FIT.next())
        assertEquals(ResizeModeOption.ZOOM, ResizeModeOption.FILL.next())
        assertEquals(ResizeModeOption.FIT, ResizeModeOption.ZOOM.next())
    }
}
