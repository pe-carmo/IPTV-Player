package com.pcarmo.iptvplayer.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlParsingTest {
    @Test
    fun extractsXtreamCredentialsFromStandardUsernameAndPassword() {
        val url = "http://provider.example:8080/get.php?username=alice&password=secret123&type=m3u_plus"

        val creds = UrlUtils.parseXtreamFromM3U(url)

        assertEquals(
            XtreamCredentials(
                host = "http://provider.example:8080/",
                username = "alice",
                password = "secret123",
            ),
            creds,
        )
    }

    @Test
    fun extractsXtreamCredentialsFromShortUserAndPassWithCustomPath() {
        val url = "https://tv.provider.example/iptv/playlist.php?user=bob&pass=p%40ss%21word"

        val creds = UrlUtils.parseXtreamFromM3U(url)

        assertEquals(
            XtreamCredentials(
                host = "https://tv.provider.example/",
                username = "bob",
                password = "p@ss!word",
            ),
            creds,
        )
    }

    @Test
    fun returnsNullWhenCredentialsOrSchemeMissing() {
        assertNull(UrlUtils.parseXtreamFromM3U("https://iptv-org.github.io/iptv/index.country.m3u"))
        assertNull(UrlUtils.parseXtreamFromM3U("http://provider.example/get.php?username=alice"))
        assertNull(UrlUtils.parseXtreamFromM3U("http://provider.example/get.php?password=secret"))
        assertNull(UrlUtils.parseXtreamFromM3U("not a valid url"))
    }

    @Test
    fun normalizesHostUrlsConsistently() {
        assertEquals("http://example.com/", UrlUtils.normalizeBaseUrl("example.com"))
        assertEquals("http://example.com:8080/", UrlUtils.normalizeBaseUrl("  example.com:8080  "))
        assertEquals("https://example.com/", UrlUtils.normalizeBaseUrl("https://example.com"))
        assertEquals("https://example.com/", UrlUtils.normalizeBaseUrl("https://example.com/"))
        assertEquals("http://example.com/sub/", UrlUtils.normalizeBaseUrl("http://example.com/sub"))
    }
}
