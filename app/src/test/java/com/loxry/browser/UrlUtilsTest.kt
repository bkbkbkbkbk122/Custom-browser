package com.loxry.browser

import com.loxry.browser.search.SearchEngines
import com.loxry.browser.search.SuggestionRepository
import com.loxry.browser.search.UrlUtils
import com.loxry.browser.ui.BrowserViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {
    private val ddg = SearchEngines.resolve("duckduckgo", "", "")

    @Test fun keepsFullUrls() {
        assertEquals("https://example.com/a?b=1", UrlUtils.toLoadableUrl("https://example.com/a?b=1", ddg))
        assertEquals("http://neverssl.com", UrlUtils.toLoadableUrl("http://neverssl.com", ddg))
        assertEquals("about:blank", UrlUtils.toLoadableUrl("about:blank", ddg))
    }

    @Test fun addsHttpsToHostnames() {
        assertEquals("https://example.com", UrlUtils.toLoadableUrl("example.com", ddg))
        assertEquals("https://sub.example.co.uk/path", UrlUtils.toLoadableUrl("sub.example.co.uk/path", ddg))
        assertEquals("https://192.168.1.1:8080", UrlUtils.toLoadableUrl("192.168.1.1:8080", ddg))
        assertEquals("https://localhost:3000", UrlUtils.toLoadableUrl("localhost:3000", ddg))
    }

    @Test fun searchesEverythingElse() {
        assertEquals("https://duckduckgo.com/?q=best+android+browser", UrlUtils.toLoadableUrl("best android browser", ddg))
        assertEquals("https://duckduckgo.com/?q=kotlin", UrlUtils.toLoadableUrl("kotlin", ddg))
        assertEquals("https://duckduckgo.com/?q=a%26b%3Dc", UrlUtils.toLoadableUrl("a&b=c", ddg))
    }

    @Test fun customEngineNeedsPlaceholder() {
        assertEquals("duckduckgo", SearchEngines.resolve("custom", "X", "https://x.com/search").id)
        assertEquals("custom", SearchEngines.resolve("custom", "X", "https://x.com/?s=%s").id)
        assertEquals("https://www.google.com/search?q=hi", UrlUtils.searchUrl("hi", SearchEngines.resolve("google", "", "")))
    }

    @Test fun hosts() {
        assertEquals("www.example.com", UrlUtils.host("https://www.example.com:443/path?x#y"))
        assertEquals("example.com", UrlUtils.displayHost("https://www.example.com/"))
        assertEquals("example.com", UrlUtils.host("https://user:pw@example.com/"))
        assertEquals("", UrlUtils.host(null))
        assertEquals("example.co.uk", UrlUtils.baseDomain("a.b.example.co.uk"))
        assertEquals("example.com", UrlUtils.baseDomain("a.b.example.com"))
    }

    @Test fun downloadSafety() {
        assertTrue(UrlUtils.isPotentiallyDangerousFile("app.APK"))
        assertTrue(UrlUtils.isPotentiallyDangerousFile("setup.exe"))
        assertFalse(UrlUtils.isPotentiallyDangerousFile("photo.jpg"))
        assertEquals("_.._etc_passwd", UrlUtils.sanitizeFileName("/../etc/passwd"))
        assertEquals("download", UrlUtils.sanitizeFileName("..."))
        assertEquals("report 2026.pdf", UrlUtils.fileNameFromDisposition("attachment; filename=\"report 2026.pdf\""))
        assertEquals("naïve.txt", UrlUtils.fileNameFromDisposition("attachment; filename*=UTF-8''na%C3%AFve.txt"))
        assertEquals("file name.zip", UrlUtils.fileNameFromUrl("https://x.com/a/file%20name.zip?token=1"))
    }

    @Test fun parsesOpenSearchSuggestions() {
        assertEquals(listOf("kotlin", "kotlin flow"), SuggestionRepository.parseOpenSearch("""["kot",["kotlin","kotlin flow"]]"""))
        assertEquals(emptyList<String>(), SuggestionRepository.parseOpenSearch("""["kot"]"""))
    }

    @Test fun comparesVersions() {
        assertTrue(BrowserViewModel.compareVersions("1.0.1", "1.0.0") > 0)
        assertTrue(BrowserViewModel.compareVersions("1.2", "1.10") < 0)
        assertEquals(0, BrowserViewModel.compareVersions("1.0", "1.0.0"))
    }
}
