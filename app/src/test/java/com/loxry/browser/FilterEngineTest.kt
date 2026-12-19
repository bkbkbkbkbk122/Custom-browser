package com.loxry.browser

import com.loxry.browser.shield.FilterEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Same cases as app/src/test/js/filters.test.js, so both engines' blockers behave identically. */
class FilterEngineTest {
    private val e = FilterEngine().apply {
        addList(
            """
            ! comment
            [Adblock Plus 2.0]
            ||doubleclick.net^
            ||googlesyndication.com^${'$'}third-party
            ||adnxs.com^${'$'}script,image
            @@||adnxs.com^${'$'}domain=allowed.com
            /banner/ads/*
            -ad-banner.
            &ad_type=
            @@||goodsite.com^${'$'}document
            @@||goodsite2.com^${'$'}elemhide
            ||tracker.io^${'$'}~third-party
            ##.ad-slot
            example.com##.sidebar-ad
            ~example.com##.promo-box
            example.com#@#.ad-slot
            ||bad.com^${'$'}redirect=noop.js
            example.net##+js(abort)
            news.com#?#div:has-text(Sponsored)
            |https://exact.com/path|
            """.trimIndent(),
            "easylist",
        )
    }

    private fun blocked(url: String, type: Int, doc: String) = e.match(url, type, doc, doc) != null

    @Test fun network() {
        val S = FilterEngine.SCRIPT; val I = FilterEngine.IMAGE
        assertTrue(blocked("https://ad.doubleclick.net/x.js", S, "https://news.com/"))
        assertFalse(blocked("https://doubleclick.net.evil.com/x", S, "https://news.com/"))
        assertTrue(blocked("https://pagead2.googlesyndication.com/a.js", S, "https://news.com/"))
        assertFalse(blocked("https://googlesyndication.com/a.js", S, "https://googlesyndication.com/"))
        assertTrue(blocked("https://ib.adnxs.com/x.js", S, "https://news.com/"))
        assertFalse(blocked("https://ib.adnxs.com/x.css", FilterEngine.STYLESHEET, "https://news.com/"))
        assertFalse(blocked("https://ib.adnxs.com/x.js", S, "https://www.allowed.com/"))
        assertTrue(blocked("https://cdn.site.com/banner/ads/123.png", I, "https://news.com/"))
        assertTrue(blocked("https://cdn.site.com/top-ad-banner.png", I, "https://news.com/"))
        assertTrue(blocked("https://cdn.site.com/x?id=1&ad_type=2", FilterEngine.XHR, "https://news.com/"))
        assertFalse(blocked("https://ad.doubleclick.net/x.js", S, "https://goodsite.com/"))
        assertTrue(blocked("https://tracker.io/p", I, "https://tracker.io/"))
        assertFalse(blocked("https://tracker.io/p", I, "https://other.com/"))
        assertFalse(blocked("https://bad.com/x.js", S, "https://news.com/"))
        assertTrue(blocked("https://exact.com/path", S, "https://news.com/"))
        assertFalse(blocked("https://exact.com/path2", S, "https://news.com/"))
        assertEquals("easylist", e.match("https://ad.doubleclick.net/x", S, "https://a.com/", "https://a.com/"))
    }

    @Test fun cosmetic() {
        val css = e.cssFor("example.com", "all")
        assertTrue(css.contains(".sidebar-ad"))
        assertFalse(css.contains(".ad-slot"))
        assertFalse(css.contains(".promo-box"))
        assertTrue(e.cssFor("other.com", "all").contains(".promo-box"))
        assertEquals("", e.cssFor("goodsite2.com", "all"))
        assertEquals("", e.cssFor("other.com", "specific"))
        assertEquals("", e.cssFor("example.com", "off"))
    }

    @Test fun helpers() {
        assertEquals("example.co.uk", FilterEngine.baseDomain("a.b.example.co.uk"))
        assertEquals("a.example.com", FilterEngine.hostOf("https://user@A.example.com:8080/x?y"))
        assertNull(e.match("data:text/html,hi", FilterEngine.OTHER, null, null))
        assertNotNull(FilterEngine.patternToRegex("||a.com^"))
    }

    @Test fun performance() {
        val big = FilterEngine()
        val sb = StringBuilder()
        for (i in 0 until 20000) sb.append("||ads$i.example${i % 97}.com^\n/path$i/banner-$i.\n")
        big.addList(sb.toString(), "easylist")
        val t0 = System.nanoTime()
        repeat(5000) { big.match("https://cdn$it.site.com/static/app-$it.js?v=$it", FilterEngine.SCRIPT, "https://news.com/", "https://news.com/") }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("5k lookups over 40k rules: $ms ms")
        assertTrue("lookups too slow: $ms ms", ms < 3000)
    }
}
