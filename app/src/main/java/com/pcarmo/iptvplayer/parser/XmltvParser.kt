package com.pcarmo.iptvplayer.parser

import com.pcarmo.iptvplayer.model.ChannelEpg
import com.pcarmo.iptvplayer.model.EpgProgram
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.zip.GZIPInputStream

object XmltvParser {
    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
    private const val LOOKAHEAD_MS = 12L * 60L * 60L * 1000L

    fun parse(
        inputStream: InputStream,
        nowMs: Long = System.currentTimeMillis(),
    ): Map<String, ChannelEpg> {
        val buffered = BufferedInputStream(inputStream)
        val stream = wrapIfGzip(buffered)
        return stream.use { source ->
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = false
            val parser = factory.newPullParser()
            parser.setInput(source, StandardCharsets.UTF_8.name())

            val windowEndMs = nowMs + LOOKAHEAD_MS
            val programsByChannel = HashMap<String, MutableList<EpgProgram>>()

            var currentChannelId: String? = null
            var currentStartMs = 0L
            var currentEndMs = 0L
            var currentTitle = ""
            var currentDesc = ""
            var inRelevantProgramme = false

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "programme" -> {
                                val chId = parser.getAttributeValue(null, "channel")?.trim().orEmpty()
                                val start = parseXmltvTimestamp(parser.getAttributeValue(null, "start"))
                                val stop = parseXmltvTimestamp(parser.getAttributeValue(null, "stop"))
                                if (chId.isNotEmpty() && start != null && stop != null && stop > nowMs && start <= windowEndMs) {
                                    currentChannelId = chId.lowercase()
                                    currentStartMs = start
                                    currentEndMs = stop
                                    currentTitle = ""
                                    currentDesc = ""
                                    inRelevantProgramme = true
                                } else {
                                    inRelevantProgramme = false
                                }
                            }
                            "title" -> {
                                if (inRelevantProgramme && currentTitle.isEmpty()) {
                                    currentTitle = readSafeText(parser).trim()
                                }
                            }
                            "desc" -> {
                                if (inRelevantProgramme && currentDesc.isEmpty()) {
                                    currentDesc = readSafeText(parser).trim()
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "programme" && inRelevantProgramme) {
                            val chKey = currentChannelId
                            if (!chKey.isNullOrEmpty() && currentTitle.isNotEmpty()) {
                                programsByChannel
                                    .getOrPut(chKey) { mutableListOf() }
                                    .add(
                                        EpgProgram(
                                            title = currentTitle,
                                            description = currentDesc,
                                            startMs = currentStartMs,
                                            endMs = currentEndMs,
                                        ),
                                    )
                            }
                            inRelevantProgramme = false
                            currentChannelId = null
                        }
                    }
                }
                eventType = parser.next()
            }

            programsByChannel.mapValues { (_, programs) ->
                resolveChannelEpg(programs, nowMs)
            }
        }
    }

    fun resolveChannelEpg(
        programs: List<EpgProgram>,
        nowMs: Long,
    ): ChannelEpg {
        if (programs.isEmpty()) return ChannelEpg()
        val sorted = programs.sortedBy { it.startMs }
        val nowPlaying = sorted.firstOrNull { it.isLiveAt(nowMs) }
        val upNext =
            if (nowPlaying != null) {
                sorted.firstOrNull { it.startMs >= nowPlaying.endMs }
            } else {
                sorted.firstOrNull { it.startMs >= nowMs }
            }
        return ChannelEpg(nowPlaying = nowPlaying, upNext = upNext)
    }

    fun parseXmltvTimestamp(raw: String?): Long? {
        val trimmed = raw?.trim()?.takeIf { it.length >= 14 } ?: return null
        return runCatching {
            val datePart = trimmed.substring(0, 14)
            val ldt = LocalDateTime.parse(datePart, DATE_FORMATTER)
            val tzPart = trimmed.substring(14).trim()
            val offset = parseZoneOffset(tzPart)
            ldt.toInstant(offset).toEpochMilli()
        }.getOrNull()
    }

    fun decodeBase64OrRaw(value: String?): String {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return runCatching {
            val decodedBytes = Base64.getDecoder().decode(raw)
            val decoded = String(decodedBytes, StandardCharsets.UTF_8).trim()
            if (decoded.isNotEmpty() && decoded.none { it == '\uFFFD' }) {
                decoded
            } else {
                raw
            }
        }.getOrDefault(raw)
    }

    private fun parseZoneOffset(tz: String): ZoneOffset {
        if (tz.isEmpty() || tz.equals("UTC", ignoreCase = true) || tz == "Z") {
            return ZoneOffset.UTC
        }
        val sign =
            when (tz[0]) {
                '+' -> 1
                '-' -> -1
                else -> return ZoneOffset.UTC
            }
        val digits = tz.substring(1).filter { it.isDigit() }
        if (digits.length < 4) return ZoneOffset.UTC
        val hours = digits.substring(0, 2).toIntOrNull() ?: 0
        val minutes = digits.substring(2, 4).toIntOrNull() ?: 0
        return ZoneOffset.ofHoursMinutes(sign * hours, sign * minutes)
    }

    private fun wrapIfGzip(buffered: BufferedInputStream): InputStream {
        buffered.mark(2)
        val b1 = buffered.read()
        val b2 = buffered.read()
        buffered.reset()
        return if (b1 == 0x1F && b2 == 0x8B) {
            GZIPInputStream(buffered)
        } else {
            buffered
        }
    }

    private fun readSafeText(parser: XmlPullParser): String =
        runCatching {
            if (parser.next() == XmlPullParser.TEXT) {
                parser.text.orEmpty()
            } else {
                ""
            }
        }.getOrDefault("")
}
