package com.pcarmo.iptvplayer.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzySearchTest {
    @Test
    fun exactAndSubstringMatchesRankHighest() {
        val channels = listOf("Sports News", "ESPN 1 HD", "US | ESPN", "ESPN")
        val results = FuzzySearch.search("espn", channels, { it })

        assertEquals("ESPN", results.first())
        assertTrue(results.containsAll(listOf("ESPN", "ESPN 1 HD", "US | ESPN")))
        assertEquals(3, results.size)
    }

    @Test
    fun multiTokenOutOfOrderMatches() {
        assertNotNull(FuzzySearch.score("espn us", "US | ESPN 1 HD"))
        assertNotNull(FuzzySearch.score("bbc 1", "UK: BBC One 1080p"))
    }

    @Test
    fun subsequenceMatchesAbbreviations() {
        assertNotNull(FuzzySearch.score("sptv", "Sport TV 1"))
        assertNotNull(FuzzySearch.score("bbc1", "BBC 1 HD"))
    }

    @Test
    fun typoToleranceMatchesSmallEdits() {
        assertNotNull(FuzzySearch.score("disny", "Disney Channel"))
        assertNotNull(FuzzySearch.score("ntflix", "Netflix Movies"))
        assertNull(FuzzySearch.score("zzzzz", "Disney Channel"))
    }

    @Test
    fun diacriticsAreNormalized() {
        assertNotNull(FuzzySearch.score("sao paulo", "São Paulo TV"))
        assertNotNull(FuzzySearch.score("espana", "España Deportes"))
    }
}
