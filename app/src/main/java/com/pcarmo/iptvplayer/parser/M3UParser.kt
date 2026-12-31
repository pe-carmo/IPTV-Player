package com.pcarmo.iptvplayer.parser

import com.pcarmo.iptvplayer.model.Channel
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.StringReader
import java.nio.charset.StandardCharsets

class M3UParser {
    fun parse(content: String): List<Channel> {
        val channels = mutableListOf<Channel>()
        BufferedReader(StringReader(content)).use { reader ->
            parse(reader, batchSize = Int.MAX_VALUE) { batch ->
                channels.addAll(batch)
            }
        }
        return channels
    }

    fun parse(
        inputStream: InputStream,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        onBatch: (List<Channel>) -> Unit,
    ): Int =
        BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).use { reader ->
            parse(reader, batchSize, onBatch)
        }

    fun parse(
        reader: BufferedReader,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        onBatch: (List<Channel>) -> Unit,
    ): Int {
        require(batchSize > 0) { "batchSize must be positive" }

        val buffer = ArrayList<Channel>(minOf(batchSize, DEFAULT_BATCH_SIZE))
        var totalParsed = 0
        var currentChannel: Channel? = null

        var line = reader.readLine()
        while (line != null) {
            val trimmedLine = line.trim()

            if (trimmedLine.startsWith(EXTINF_PREFIX)) {
                currentChannel = parseExtinf(trimmedLine)
            } else if (currentChannel != null && trimmedLine.isNotEmpty() && !trimmedLine.startsWith("#")) {
                buffer.add(currentChannel.copy(url = trimmedLine))
                totalParsed++
                currentChannel = null

                if (buffer.size >= batchSize) {
                    onBatch(buffer.toList())
                    buffer.clear()
                }
            }

            line = reader.readLine()
        }

        if (buffer.isNotEmpty()) {
            onBatch(buffer.toList())
            buffer.clear()
        }

        return totalParsed
    }

    suspend fun parseStreaming(
        inputStream: InputStream,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        onBatch: suspend (List<Channel>) -> Unit,
    ): Int {
        require(batchSize > 0) { "batchSize must be positive" }

        return BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).use { reader ->
            val buffer = ArrayList<Channel>(minOf(batchSize, DEFAULT_BATCH_SIZE))
            var totalParsed = 0
            var currentChannel: Channel? = null

            var line = reader.readLine()
            while (line != null) {
                val trimmedLine = line.trim()

                if (trimmedLine.startsWith(EXTINF_PREFIX)) {
                    currentChannel = parseExtinf(trimmedLine)
                } else if (currentChannel != null && trimmedLine.isNotEmpty() && !trimmedLine.startsWith("#")) {
                    buffer.add(currentChannel.copy(url = trimmedLine))
                    totalParsed++
                    currentChannel = null

                    if (buffer.size >= batchSize) {
                        onBatch(buffer.toList())
                        buffer.clear()
                    }
                }

                line = reader.readLine()
            }

            if (buffer.isNotEmpty()) {
                onBatch(buffer.toList())
                buffer.clear()
            }

            totalParsed
        }
    }

    fun hasAtLeastOneChannel(inputStream: InputStream): Boolean =
        BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8)).use { reader ->
            var seenExtinf = false
            var line = reader.readLine()
            while (line != null) {
                val trimmedLine = line.trim()
                if (trimmedLine.startsWith(EXTINF_PREFIX)) {
                    seenExtinf = true
                } else if (seenExtinf && trimmedLine.isNotEmpty() && !trimmedLine.startsWith("#")) {
                    return@use true
                }
                line = reader.readLine()
            }
            false
        }

    private fun parseExtinf(line: String): Channel {
        val commaIndex = findMetadataSeparatorComma(line)
        val header = if (commaIndex != -1) line.substring(0, commaIndex) else line
        val name =
            if (commaIndex != -1 && commaIndex < line.length - 1) {
                line.substring(commaIndex + 1).trim().ifEmpty { DEFAULT_CHANNEL_NAME }
            } else {
                DEFAULT_CHANNEL_NAME
            }

        return Channel(
            id = extractAttribute(header, TVG_ID_REGEX),
            name = name,
            url = "",
            logo = extractAttribute(header, TVG_LOGO_REGEX),
            group = extractAttribute(header, GROUP_TITLE_REGEX),
            language = extractAttribute(header, TVG_LANGUAGE_REGEX),
            country = extractAttribute(header, TVG_COUNTRY_REGEX),
        )
    }

    private fun findMetadataSeparatorComma(line: String): Int {
        var inQuotes = false
        for (i in EXTINF_PREFIX.length until line.length) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun extractAttribute(
        header: String,
        regex: Regex,
    ): String =
        regex
            .find(header)
            ?.groupValues
            ?.getOrNull(1)
            .orEmpty()

    companion object {
        const val DEFAULT_BATCH_SIZE = 1_000
        private const val EXTINF_PREFIX = "#EXTINF:"
        private const val DEFAULT_CHANNEL_NAME = "Unknown Channel"

        private val TVG_LOGO_REGEX = Regex("tvg-logo=\"([^\"]*)\"")
        private val GROUP_TITLE_REGEX = Regex("group-title=\"([^\"]*)\"")
        private val TVG_LANGUAGE_REGEX = Regex("tvg-language=\"([^\"]*)\"")
        private val TVG_COUNTRY_REGEX = Regex("tvg-country=\"([^\"]*)\"")
        private val TVG_ID_REGEX = Regex("tvg-id=\"([^\"]*)\"")
    }
}
