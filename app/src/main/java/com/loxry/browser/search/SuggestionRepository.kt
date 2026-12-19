package com.loxry.browser.search

import com.loxry.browser.data.db.LoxryDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

sealed interface Suggestion {
    val title: String
    data class History(override val title: String, val url: String) : Suggestion
    data class BookmarkItem(override val title: String, val url: String) : Suggestion
    data class Search(override val title: String) : Suggestion
}

class SuggestionRepository(private val db: LoxryDatabase) {

    suspend fun local(query: String): List<Suggestion> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val bookmarks = db.bookmarks().search(query, 4).map { Suggestion.BookmarkItem(it.title.ifBlank { it.url }, it.url) }
        val history = db.history().search(query, 6)
            .filter { h -> bookmarks.none { it.url == h.url } }
            .map { Suggestion.History(it.title.ifBlank { it.url }, it.url) }
        bookmarks + history
    }

    /**
     * Remote suggestions from the selected search engine. Only called when the user has enabled
     * "Search suggestions" — typed text is sent to that engine, nothing else.
     */
    suspend fun remote(query: String, engine: SearchEngine): List<Suggestion> = withContext(Dispatchers.IO) {
        val template = engine.suggestTemplate ?: return@withContext emptyList()
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val url = URL(template.replace("%s", URLEncoder.encode(query, "UTF-8")))
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                setRequestProperty("Accept", "application/json")
            }
            try {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseOpenSearch(body).take(6).map { Suggestion.Search(it) }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        /** Parses the OpenSearch suggestion format: ["query", ["s1", "s2", ...], ...]. */
        fun parseOpenSearch(body: String): List<String> {
            val arr = JSONArray(body)
            if (arr.length() < 2) return emptyList()
            val list = arr.optJSONArray(1) ?: return emptyList()
            return (0 until list.length()).mapNotNull { list.optString(it).takeIf { s -> s.isNotBlank() } }
        }
    }
}
