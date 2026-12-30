package com.pcarmo.iptvplayer.util

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

object FuzzySearch {
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val WORD_SPLIT_REGEX = Regex("[\\s|\\-_:./()\\[\\]]+")

    /**
     * Returns a positive relevance score if [target] fuzzy-matches [query], or null if it does not match.
     * Higher scores indicate better matches.
     */
    fun score(
        query: String,
        target: String,
    ): Int? {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) return 1

        val normTarget = normalize(target)
        if (normTarget.isEmpty()) return null

        if (normTarget == normQuery) return 1000
        if (normTarget.startsWith(normQuery)) return 900 - (normTarget.length - normQuery.length).coerceAtMost(100)

        val directIndex = normTarget.indexOf(normQuery)
        if (directIndex >= 0) {
            val isWordStart = directIndex == 0 || !normTarget[directIndex - 1].isLetterOrDigit()
            return (if (isWordStart) 800 else 700) - directIndex.coerceAtMost(100)
        }

        val queryTokens = normQuery.split(WORD_SPLIT_REGEX).filter { it.isNotEmpty() }
        if (queryTokens.isEmpty()) return null

        val targetWords = normTarget.split(WORD_SPLIT_REGEX).filter { it.isNotEmpty() }
        var totalScore = 0

        for (token in queryTokens) {
            val tokenScore = scoreToken(token, normTarget, targetWords) ?: return null
            totalScore += tokenScore
        }

        return totalScore / queryTokens.size
    }

    fun <T> search(
        query: String,
        items: List<T>,
        selector: (T) -> String,
        limit: Int = Int.MAX_VALUE,
    ): List<T> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return if (limit < items.size) items.take(limit) else items

        val scored = ArrayList<Pair<T, Int>>()
        for (item in items) {
            val s = score(trimmed, selector(item))
            if (s != null) {
                scored.add(item to s)
            }
        }
        scored.sortByDescending { it.second }
        return if (scored.size > limit) {
            scored.subList(0, limit).map { it.first }
        } else {
            scored.map { it.first }
        }
    }

    private fun scoreToken(
        token: String,
        normTarget: String,
        targetWords: List<String>,
    ): Int? {
        val idx = normTarget.indexOf(token)
        if (idx >= 0) {
            val isWordStart = idx == 0 || !normTarget[idx - 1].isLetterOrDigit()
            return (if (isWordStart) 650 else 550) - idx.coerceAtMost(80)
        }

        val subseqScore = subsequenceScore(token, normTarget)
        if (subseqScore != null) {
            return subseqScore
        }

        val maxEdits =
            when {
                token.length >= 7 -> 2
                token.length >= 4 -> 1
                else -> 0
            }
        if (maxEdits == 0) return null

        var bestEditScore: Int? = null
        for (word in targetWords) {
            if (abs(word.length - token.length) > maxEdits) continue
            val dist = boundedLevenshtein(token, word, maxEdits)
            if (dist <= maxEdits) {
                val candidate = 400 - (dist * 100) - abs(word.length - token.length) * 10
                if (bestEditScore == null || candidate > bestEditScore) {
                    bestEditScore = candidate
                }
            }
        }
        return bestEditScore
    }

    private fun subsequenceScore(
        needle: String,
        haystack: String,
    ): Int? {
        if (needle.length > haystack.length) return null
        var nIdx = 0
        var consecutive = 0
        var maxConsecutive = 0
        var wordStarts = 0
        var firstMatch = -1
        var lastMatch = -1

        for (hIdx in haystack.indices) {
            if (haystack[hIdx] == needle[nIdx]) {
                if (firstMatch == -1) firstMatch = hIdx
                if (lastMatch == hIdx - 1) {
                    consecutive++
                } else {
                    consecutive = 1
                }
                if (consecutive > maxConsecutive) maxConsecutive = consecutive
                if (hIdx == 0 || !haystack[hIdx - 1].isLetterOrDigit()) {
                    wordStarts++
                }
                lastMatch = hIdx
                nIdx++
                if (nIdx == needle.length) break
            }
        }

        if (nIdx < needle.length) return null

        val span = (lastMatch - firstMatch + 1).coerceAtLeast(1)
        val densityRatio = needle.length.toFloat() / span.toFloat()
        // Avoid overly loose matches like "abc" matching across a 40-char string with no consecutive/word-start hits
        if (needle.length >= 3 && densityRatio < 0.35f && wordStarts < 2 && maxConsecutive < 2) {
            return null
        }

        return (350 + maxConsecutive * 25 + wordStarts * 30 - (span - needle.length).coerceAtMost(120)).coerceAtLeast(100)
    }

    private fun boundedLevenshtein(
        a: String,
        b: String,
        maxDistance: Int,
    ): Int {
        val lenA = a.length
        val lenB = b.length
        if (abs(lenA - lenB) > maxDistance) return maxDistance + 1

        var prev = IntArray(lenB + 1) { it }
        var curr = IntArray(lenB + 1)

        for (i in 1..lenA) {
            curr[0] = i
            var rowMin = curr[0]
            val charA = a[i - 1]
            for (j in 1..lenB) {
                val cost = if (charA == b[j - 1]) 0 else 1
                val value =
                    min(
                        min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost,
                    )
                curr[j] = value
                if (value < rowMin) rowMin = value
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[lenB]
    }

    private fun normalize(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        val decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "").lowercase()
    }
}
