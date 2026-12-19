package com.loxry.browser.search

import java.net.URLEncoder

data class SearchEngine(
    val id: String,
    val name: String,
    val searchTemplate: String,
    val suggestTemplate: String?,
)

object SearchEngines {
    val builtIn = listOf(
        SearchEngine("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s", "https://duckduckgo.com/ac/?q=%s&type=list"),
        SearchEngine("brave", "Brave Search", "https://search.brave.com/search?q=%s", "https://search.brave.com/api/suggest?q=%s"),
        SearchEngine("google", "Google", "https://www.google.com/search?q=%s", "https://suggestqueries.google.com/complete/search?client=firefox&q=%s"),
        SearchEngine("bing", "Bing", "https://www.bing.com/search?q=%s", "https://api.bing.com/osjson.aspx?query=%s"),
        SearchEngine("startpage", "Startpage", "https://www.startpage.com/sp/search?query=%s", null),
    )

    fun resolve(id: String, customName: String, customUrl: String): SearchEngine {
        if (id == "custom" && customUrl.contains("%s")) {
            return SearchEngine("custom", customName.ifBlank { "Custom" }, customUrl, null)
        }
        return builtIn.firstOrNull { it.id == id } ?: builtIn.first()
    }
}

object UrlUtils {
    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
    private val hostLike = Regex("^([a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,}(:\\d+)?(/.*)?$")
    private val ipLike = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$")

    /** Turns what the user typed into a URL to load, or a search URL. */
    fun toLoadableUrl(input: String, engine: SearchEngine): String {
        val text = input.trim()
        if (text.isEmpty()) return ""
        if (text.contains(' ')) return searchUrl(text, engine)
        val lower = text.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("about:") ||
            lower.startsWith("file:") || lower.startsWith("data:") || lower.startsWith("view-source:") ||
            lower.startsWith("moz-extension:")
        ) return text
        if (lower.startsWith("localhost") || ipLike.matches(text) || hostLike.matches(text)) return "https://$text"
        if (schemeRegex.containsMatchIn(text) && !text.contains('.')) return searchUrl(text, engine)
        return searchUrl(text, engine)
    }

    fun searchUrl(query: String, engine: SearchEngine): String =
        engine.searchTemplate.replace("%s", URLEncoder.encode(query, "UTF-8"))

    fun host(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val afterScheme = url.substringAfter("://", url)
        val hostPort = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val noUser = hostPort.substringAfterLast('@')
        val host = if (noUser.startsWith("[")) noUser.substringBefore(']') + "]" else noUser.substringBefore(':')
        return host.lowercase()
    }

    fun displayHost(url: String?): String = host(url).removePrefix("www.")

    /** Approximate registrable domain (eTLD+1) without a full public-suffix list. */
    fun baseDomain(host: String): String {
        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return host
        val sld = parts[parts.size - 2]
        val twoLevelSuffix = sld in setOf("co", "com", "net", "org", "gov", "edu", "ac", "or", "ne", "go") && parts.last().length == 2
        return if (twoLevelSuffix && parts.size >= 3) parts.takeLast(3).joinToString(".") else parts.takeLast(2).joinToString(".")
    }

    fun isHttp(url: String?): Boolean = url != null && (url.startsWith("http://") || url.startsWith("https://"))

    /** File names that could be dangerous to open. */
    fun isPotentiallyDangerousFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("apk", "apks", "xapk", "exe", "msi", "bat", "cmd", "sh", "jar", "dex", "scr", "ps1", "vbs", "js", "dmg")
    }

    /** Removes path separators and control characters from a server-supplied file name. */
    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").trim().trim('.')
        return cleaned.take(120).ifBlank { "download" }
    }

    fun fileNameFromDisposition(disposition: String?): String? {
        if (disposition.isNullOrBlank()) return null
        Regex("filename\\*\\s*=\\s*(?:UTF-8|utf-8)''([^;]+)").find(disposition)?.let {
            return runCatching { java.net.URLDecoder.decode(it.groupValues[1].trim('"'), "UTF-8") }.getOrNull()
        }
        Regex("filename\\s*=\\s*\"?([^\";]+)\"?").find(disposition)?.let { return it.groupValues[1].trim() }
        return null
    }

    fun fileNameFromUrl(url: String): String {
        val path = url.substringBefore('?').substringBefore('#').trimEnd('/')
        val last = path.substringAfterLast('/')
        return runCatching { java.net.URLDecoder.decode(last, "UTF-8") }.getOrDefault(last).ifBlank { "download" }
    }
}
