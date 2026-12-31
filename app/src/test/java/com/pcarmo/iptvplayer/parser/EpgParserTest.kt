package com.pcarmo.iptvplayer.parser

import com.pcarmo.iptvplayer.model.EpgProgram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EpgParserTest {
    @Test
    fun parsesXmltvNowPlayingAndUpNextWithTimezones() {
        val xml =
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <programme start="20261231100000 +0000" stop="20261231110000 +0000" channel="espn.us">
                <title>Morning Show</title>
              </programme>
              <programme start="20261231120000 +0000" stop="20261231140000 +0000" channel="espn.us">
                <title>Live Football</title>
                <desc>Cup Match</desc>
              </programme>
              <programme start="20261231140000 +0000" stop="20261231150000 +0000" channel="espn.us">
                <title>Post-Match Analysis</title>
              </programme>
              <programme start="20261231130000 +0100" stop="20261231150000 +0100" channel="RTP1.pt">
                <title>Telejornal</title>
              </programme>
            </tv>
            """.trimIndent()

        // 2026-12-31 13:00:00 UTC -> halfway through Live Football (12:00-14:00 UTC) and Telejornal (12:00-14:00 UTC)
        val nowMs = XmltvParser.parseXmltvTimestamp("20261231130000 +0000")!!
        val guide = XmltvParser.parse(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)), nowMs)

        val espn = guide["espn.us"]
        assertNotNull(espn)
        assertEquals("Live Football", espn!!.nowPlaying?.title)
        assertEquals("Cup Match", espn.nowPlaying?.description)
        assertEquals(0.5f, espn.nowPlaying!!.progressAt(nowMs), 0.01f)
        assertEquals("Post-Match Analysis", espn.upNext?.title)

        val rtp = guide["rtp1.pt"]
        assertNotNull(rtp)
        assertEquals("Telejornal", rtp!!.nowPlaying?.title)
        assertNull(rtp.upNext)
    }

    @Test
    fun parsesGzippedXmltvStream() {
        val xml =
            """
            <tv>
              <programme start="20261231120000 +0000" stop="20261231130000 +0000" channel="bbc.uk">
                <title>BBC News</title>
              </programme>
            </tv>
            """.trimIndent()

        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(xml.toByteArray(StandardCharsets.UTF_8)) }

        val nowMs = XmltvParser.parseXmltvTimestamp("20261231123000 +0000")!!
        val guide = XmltvParser.parse(ByteArrayInputStream(baos.toByteArray()), nowMs)

        assertEquals("BBC News", guide["bbc.uk"]?.nowPlaying?.title)
    }

    @Test
    fun decodesBase64AndFallsBackToRawText() {
        val encoded = Base64.getEncoder().encodeToString("Champions League".toByteArray(StandardCharsets.UTF_8))
        assertEquals("Champions League", XmltvParser.decodeBase64OrRaw(encoded))
        assertEquals("Plain Title!", XmltvParser.decodeBase64OrRaw("Plain Title!"))
        assertEquals("", XmltvParser.decodeBase64OrRaw("   "))
    }

    @Test
    fun programProgressClampsBetweenZeroAndOne() {
        val program = EpgProgram(title = "Show", startMs = 1_000L, endMs = 2_000L)
        assertEquals(0f, program.progressAt(500L), 0.001f)
        assertEquals(0.25f, program.progressAt(1_250L), 0.001f)
        assertEquals(1f, program.progressAt(3_000L), 0.001f)
    }
}
