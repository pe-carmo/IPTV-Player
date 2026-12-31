package com.pcarmo.iptvplayer.parser

import com.pcarmo.iptvplayer.model.Channel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

class M3UParserTest {
    private val parser = M3UParser()

    @Test
    fun parsesStandardExtinfWithAllAttributes() {
        val m3u =
            """
            #EXTM3U
            #EXTINF:-1 tvg-id="espn.us" tvg-logo="https://img.example/espn.png" group-title="Sports" tvg-language="English" tvg-country="US",ESPN HD
            https://stream.example/espn.m3u8
            """.trimIndent()

        val channels = parser.parse(m3u)

        assertEquals(1, channels.size)
        val ch = channels.first()
        assertEquals("espn.us", ch.id)
        assertEquals("ESPN HD", ch.name)
        assertEquals("https://stream.example/espn.m3u8", ch.url)
        assertEquals("https://img.example/espn.png", ch.logo)
        assertEquals("Sports", ch.group)
        assertEquals("English", ch.language)
        assertEquals("US", ch.country)
    }

    @Test
    fun handlesMissingAttributesAndMissingName() {
        val m3u =
            """
            #EXTM3U
            #EXTINF:-1,Simple Channel
            http://example.com/simple.ts
            #EXTINF:-1,
            http://example.com/unnamed.ts
            #EXTINF:-1
            http://example.com/nocomma.ts
            """.trimIndent()

        val channels = parser.parse(m3u)

        assertEquals(3, channels.size)
        assertEquals("Simple Channel", channels[0].name)
        assertEquals("", channels[0].group)
        assertEquals("", channels[0].logo)
        assertEquals("Unknown Channel", channels[1].name)
        assertEquals("Unknown Channel", channels[2].name)
    }

    @Test
    fun handlesCommasInsideChannelNamesAndQuotedAttributes() {
        val m3u =
            """
            #EXTM3U
            #EXTINF:-1 tvg-id="cnn" group-title="News, Live",CNN, International HD
            http://example.com/cnn.ts
            """.trimIndent()

        val channels = parser.parse(m3u)

        assertEquals(1, channels.size)
        assertEquals("News, Live", channels[0].group)
        assertEquals("CNN, International HD", channels[0].name)
    }

    @Test
    fun handlesCrlfLineEndings() {
        val m3u =
            "#EXTM3U\r\n" +
                "#EXTINF:-1 group-title=\"Movies\",HBO\r\n" +
                "http://example.com/hbo.ts\r\n" +
                "#EXTINF:-1 group-title=\"Movies\",Showtime\r\n" +
                "http://example.com/showtime.ts\r\n"

        val channels = parser.parse(m3u)

        assertEquals(2, channels.size)
        assertEquals("HBO", channels[0].name)
        assertEquals("http://example.com/hbo.ts", channels[0].url)
        assertEquals("Showtime", channels[1].name)
        assertEquals("http://example.com/showtime.ts", channels[1].url)
    }

    @Test
    fun ignoresBlankAndCommentLinesBetweenExtinfAndUrl() {
        val m3u =
            """
            #EXTM3U
            #EXTINF:-1 group-title="News",BBC World

            #EXTVLCOPT:http-user-agent=CustomAgent
            #KODIPROP:inputstream.adaptive.license_type=clearkey

            http://example.com/bbc.m3u8
            """.trimIndent()

        val channels = parser.parse(m3u)

        assertEquals(1, channels.size)
        assertEquals("BBC World", channels[0].name)
        assertEquals("http://example.com/bbc.m3u8", channels[0].url)
    }

    @Test
    fun preservesDuplicateUrlsAndSkipsMalformedLines() {
        val m3u =
            """
            #EXTM3U
            http://orphan-url.example/ignored.ts
            #EXTINF:-1,Replaced Without Url
            #EXTINF:-1,Channel A
            http://example.com/dup.ts
            #EXTINF:-1,Channel B
            http://example.com/dup.ts
            #EXTINF:-1,Dangling At End
            """.trimIndent()

        val channels = parser.parse(m3u)

        assertEquals(2, channels.size)
        assertEquals("Channel A", channels[0].name)
        assertEquals("http://example.com/dup.ts", channels[0].url)
        assertEquals("Channel B", channels[1].name)
        assertEquals("http://example.com/dup.ts", channels[1].url)
    }

    @Test
    fun streamsChannelsInConfiguredBatches() =
        runTest {
            val sb = StringBuilder("#EXTM3U\n")
            for (i in 1..5) {
                sb.append("#EXTINF:-1 group-title=\"G\",Channel $i\n")
                sb.append("http://example.com/$i.ts\n")
            }

            val batches = mutableListOf<List<Channel>>()
            val input = ByteArrayInputStream(sb.toString().toByteArray(StandardCharsets.UTF_8))

            val total =
                parser.parseStreaming(input, batchSize = 2) { batch ->
                    batches.add(batch)
                }

            assertEquals(5, total)
            assertEquals(3, batches.size)
            assertEquals(2, batches[0].size)
            assertEquals(2, batches[1].size)
            assertEquals(1, batches[2].size)
            assertEquals("Channel 5", batches[2].first().name)
        }

    @Test
    fun hasAtLeastOneChannelDetectsValidAndEmptyStreams() {
        val valid = "#EXTM3U\n#EXTINF:-1,Ch1\nhttp://example.com/1.ts\n"
        val empty = "#EXTM3U\n#EXTINF:-1,NoUrl\n"

        assertTrue(parser.hasAtLeastOneChannel(ByteArrayInputStream(valid.toByteArray())))
        assertFalse(parser.hasAtLeastOneChannel(ByteArrayInputStream(empty.toByteArray())))
    }
}
