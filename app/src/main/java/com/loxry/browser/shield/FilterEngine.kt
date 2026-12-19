package com.loxry.browser.shield

/**
 * Kotlin port of the Loxry Shield filter engine (assets/extensions/core/filters.js), used by the Chromium
 * engine where WebExtensions are unavailable. Same rule support and the same "skip what we can't honour"
 * policy. Immutable after building, so it can be read from WebView's network threads.
 */
class FilterEngine {
    companion object {
        const val SCRIPT = 1; const val IMAGE = 2; const val STYLESHEET = 4; const val OBJECT = 8
        const val XHR = 16; const val SUBDOCUMENT = 32; const val PING = 64; const val MEDIA = 128
        const val FONT = 256; const val WEBSOCKET = 512; const val OTHER = 1024; const val ALL = 2047

        private val TYPE_BITS = mapOf(
            "script" to SCRIPT, "image" to IMAGE, "stylesheet" to STYLESHEET, "object" to OBJECT,
            "xmlhttprequest" to XHR, "subdocument" to SUBDOCUMENT, "ping" to PING, "media" to MEDIA,
            "font" to FONT, "websocket" to WEBSOCKET, "other" to OTHER,
        )
        private val ALIASES = mapOf("xhr" to "xmlhttprequest", "css" to "stylesheet", "frame" to "subdocument", "object-subrequest" to "object", "beacon" to "ping")
        private val UNSUPPORTED = setOf(
            "csp", "redirect", "redirect-rule", "rewrite", "removeparam", "queryprune", "replace", "header", "permissions",
            "sitekey", "webrtc", "genericblock", "denyallow", "to", "from", "cname", "badfilter", "inline-script",
            "inline-font", "empty", "mp4", "urltransform", "method", "popunder", "popup", "uritransform", "urlskip",
            "strict1p", "strict3p", "1p-strict", "3p-strict", "ipaddress", "reason",
        )
        private val PROCEDURAL = listOf(
            ":-abp-", ":has-text(", ":contains(", ":matches-css", ":style(", ":remove(", ":upward(", ":xpath(",
            ":min-text-length(", ":watch-attr(", ":others(", ":matches-path(", ":matches-attr(", ":matches-prop(",
            ":remove-attr(", ":remove-class(", ":nth-ancestor(", ":if(", ":if-not(",
        )
        private val TOKEN = Regex("[a-z0-9%]{3,}")
        private val HOST_RULE = Regex("^\\|\\|([a-z0-9.-]+)(\\^|\\^\\|)$")
        private val PAGE_RULE = Regex("^\\|\\|([a-z0-9.-]+)\\^?$")

        fun baseDomain(host: String): String {
            val parts = host.split('.')
            if (parts.size <= 2) return host
            val sld = parts[parts.size - 2]
            val twoLevel = parts.last().length == 2 && sld in setOf("co", "com", "net", "org", "gov", "edu", "ac", "or", "ne", "go")
            return parts.takeLast(if (twoLevel) 3 else 2).joinToString(".")
        }

        fun hostOf(url: String?): String {
            if (url.isNullOrEmpty()) return ""
            val i = url.indexOf("://")
            if (i < 0) return ""
            var rest = url.substring(i + 3)
            val end = rest.indexOfAny(charArrayOf('/', '?', '#'))
            if (end >= 0) rest = rest.substring(0, end)
            rest = rest.substringAfterLast('@')
            return (if (rest.startsWith("[")) rest.substringBefore(']') + "]" else rest.substringBefore(':')).lowercase()
        }

        fun suffixes(host: String): Sequence<String> = generateSequence(host) { h ->
            val i = h.indexOf('.'); if (i < 0) null else h.substring(i + 1)
        }.takeWhile { it.isNotEmpty() }

        fun patternToRegex(pattern: String): String {
            val sb = StringBuilder()
            var p = pattern
            if (p.startsWith("||")) { sb.append("^[a-z][a-z0-9+.-]*:/+(?:[^/?#]*\\.)?"); p = p.substring(2) }
            else if (p.startsWith("|")) { sb.append('^'); p = p.substring(1) }
            var end = ""
            if (p.endsWith("|")) { end = "$"; p = p.dropLast(1) }
            for (ch in p) {
                when (ch) {
                    '*' -> sb.append(".*")
                    '^' -> sb.append("(?:[^a-z0-9_.%-]|$)")
                    else -> if (ch in ".+?\${}()|[]\\/") sb.append('\\').append(ch) else sb.append(ch)
                }
            }
            return sb.append(end).toString()
        }
    }

    class Context(val typeBit: Int, val thirdParty: Boolean, val docHost: String)

    class Rule(
        val pattern: String?,
        val list: String,
        val types: Int,
        val party: Int,
        val include: Set<String>?,
        val exclude: Set<String>?,
        val matchCase: Boolean,
    ) {
        @Volatile private var regex: Regex? = null

        fun optionsMatch(c: Context): Boolean {
            if (types and c.typeBit == 0) return false
            if (party == 1 && !c.thirdParty) return false
            if (party == 2 && c.thirdParty) return false
            if (include != null && suffixes(c.docHost).none { it in include }) return false
            if (exclude != null && suffixes(c.docHost).any { it in exclude }) return false
            return true
        }

        fun urlMatches(url: String, lower: String): Boolean {
            val p = pattern ?: return true
            val r = regex ?: runCatching { Regex(patternToRegex(if (matchCase) p else p.lowercase())) }.getOrElse { Regex("$^") }.also { regex = it }
            return r.containsMatchIn(if (matchCase) url else lower)
        }
    }

    private val hostBlock = HashMap<String, MutableList<Rule>>()
    private val hostAllow = HashMap<String, MutableList<Rule>>()
    private val tokenBlock = HashMap<String, MutableList<Rule>>()
    private val tokenAllow = HashMap<String, MutableList<Rule>>()
    private val genericBlock = ArrayList<Rule>()
    private val genericAllow = ArrayList<Rule>()
    private val pageAllow = HashSet<String>()
    private val genericHideAllow = HashSet<String>()
    private val cosmeticGeneric = ArrayList<String>()
    private val cosmeticByHost = HashMap<String, MutableList<String>>()
    private val cosmeticExceptByHost = HashMap<String, MutableList<String>>()
    private val cosmeticGenericExcept = HashSet<String>()
    var networkCount = 0; private set
    var cosmeticCount = 0; private set
    @Volatile private var genericCss: String? = null

    fun addList(text: String, listId: String): Int {
        var n = 0
        text.lineSequence().forEach { if (addRule(it.trim(), listId)) n++ }
        genericCss = null
        return n
    }

    fun addRule(line: String, listId: String): Boolean {
        if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return false
        val ci = Regex("#@?#").find(line)?.range?.first ?: -1
        val extended = Regex("#[?$%]#|#@[?$%]#").containsMatchIn(line)
        if (ci >= 0 && !extended) return addCosmetic(line, ci)
        if (extended || line.contains("#+js(")) return false
        return addNetwork(line, listId)
    }

    private fun <T> MutableMap<String, MutableList<T>>.push(k: String, v: T) { getOrPut(k) { ArrayList() }.add(v) }

    private fun addCosmetic(line: String, idx: Int): Boolean {
        val exception = line.getOrNull(idx + 1) == '@'
        val domains = line.substring(0, idx)
        val selector = line.substring(idx + if (exception) 3 else 2).trim()
        if (selector.isEmpty() || selector.startsWith("+js(") || PROCEDURAL.any { selector.contains(it) }) return false
        if (domains.isEmpty()) {
            if (exception) cosmeticGenericExcept.add(selector) else cosmeticGeneric.add(selector)
            cosmeticCount++; return true
        }
        val inc = ArrayList<String>(); val exc = ArrayList<String>()
        domains.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.forEach { if (it.startsWith("~")) exc.add(it.substring(1)) else inc.add(it) }
        when {
            exception -> inc.forEach { cosmeticExceptByHost.push(it, selector) }
            inc.isNotEmpty() -> { inc.forEach { cosmeticByHost.push(it, selector) }; exc.forEach { cosmeticExceptByHost.push(it, selector) } }
            else -> { cosmeticGeneric.add(selector); exc.forEach { cosmeticExceptByHost.push(it, selector) } }
        }
        cosmeticCount++
        return true
    }

    private fun addNetwork(line: String, listId: String): Boolean {
        var exception = false
        var text = line
        if (text.startsWith("@@")) { exception = true; text = text.substring(2) }
        if (text.startsWith("/") && text.lastIndexOf('/') > 0 && Regex("/(\\$[^/]*)?$").containsMatchIn(text)) return false
        var pattern = text
        var optText = ""
        val dollar = text.lastIndexOf('$')
        if (dollar >= 0 && !text.substring(dollar).contains('/')) {
            pattern = text.substring(0, dollar); optText = text.substring(dollar + 1)
        }
        var types = ALL; var party = 0; var include: Set<String>? = null; var exclude: Set<String>? = null; var matchCase = false
        var typeInclude = 0; var typeExclude = 0; var isDocument = false; var isElemHide = false
        if (optText.isNotEmpty()) {
            for (raw in optText.split(',')) {
                var o = raw.trim().lowercase()
                if (o.isEmpty()) continue
                var negate = false
                if (o.startsWith("~")) { negate = true; o = o.substring(1) }
                val eq = o.indexOf('=')
                val name = if (eq >= 0) o.substring(0, eq) else o
                if (name in UNSUPPORTED) return false
                when (name) {
                    "third-party", "3p" -> party = if (negate) 2 else 1
                    "first-party", "1p" -> party = if (negate) 1 else 2
                    "domain" -> {
                        val i = HashSet<String>(); val e = HashSet<String>()
                        o.substring(eq + 1).split('|').filter { it.isNotEmpty() }.forEach { if (it.startsWith("~")) e.add(it.substring(1)) else i.add(it) }
                        if (i.isNotEmpty()) include = i
                        if (e.isNotEmpty()) exclude = e
                    }
                    "match-case" -> matchCase = true
                    "important", "all" -> Unit
                    "document", "doc" -> isDocument = true
                    "elemhide", "ehide", "generichide", "ghide" -> isElemHide = true
                    else -> {
                        val bit = TYPE_BITS[ALIASES[name] ?: name] ?: return false
                        if (negate) typeExclude = typeExclude or bit else typeInclude = typeInclude or bit
                    }
                }
            }
        }
        if (typeInclude != 0) types = typeInclude
        if (typeExclude != 0) types = types and typeExclude.inv()

        if (isDocument || isElemHide) {
            if (!exception) return false
            val m = PAGE_RULE.find(pattern.lowercase()) ?: return false
            if (isDocument) pageAllow.add(m.groupValues[1])
            if (isElemHide) genericHideAllow.add(m.groupValues[1])
            networkCount++; return true
        }
        if (pattern.isEmpty() || pattern == "*" || pattern == "|" || pattern == "||") return false

        HOST_RULE.find(pattern.lowercase())?.let { m ->
            if (m.groupValues[1].contains('.')) {
                val rule = Rule(null, listId, types, party, include, exclude, matchCase)
                (if (exception) hostAllow else hostBlock).push(m.groupValues[1], rule)
                networkCount++; return true
            }
        }
        val rule = Rule(pattern, listId, types, party, include, exclude, matchCase)
        val token = bestToken(if (matchCase) pattern else pattern.lowercase(), pattern)
        if (token != null) (if (exception) tokenAllow else tokenBlock).push(token, rule)
        else (if (exception) genericAllow else genericBlock).add(rule)
        networkCount++
        return true
    }

    private fun bestToken(pattern: String, original: String): String? {
        val p = pattern.removePrefix("||").removePrefix("|").removeSuffix("|").lowercase()
        var best: String? = null
        for (m in TOKEN.findAll(p)) {
            val start = m.range.first; val end = m.range.last + 1
            val before = if (start > 0) p[start - 1] else ' '
            val after = if (end < p.length) p[end] else ' '
            if (before == '*' || after == '*') continue
            if (start == 0 && !original.startsWith("||")) continue
            if (end == p.length && !original.endsWith("|")) continue
            if (best == null || m.value.length > best.length) best = m.value
        }
        return best
    }

    /** Returns the list id of the blocking rule, or null when the request may proceed. */
    fun match(url: String, typeBit: Int, docUrl: String?, topUrl: String?): String? {
        val lower = url.lowercase()
        val reqHost = hostOf(url)
        if (reqHost.isEmpty()) return null
        val docHost = hostOf(docUrl ?: topUrl).ifEmpty { reqHost }
        val topHost = hostOf(topUrl ?: docUrl).ifEmpty { docHost }
        if (suffixes(topHost).any { it in pageAllow }) return null
        val c = Context(typeBit, baseDomain(reqHost) != baseDomain(docHost), docHost)
        val blocked = find(reqHost, url, lower, c, hostBlock, tokenBlock, genericBlock) ?: return null
        val allowed = find(reqHost, url, lower, c, hostAllow, tokenAllow, genericAllow)
        return if (allowed != null) null else blocked.list
    }

    private fun find(reqHost: String, url: String, lower: String, c: Context, hosts: Map<String, List<Rule>>, tokens: Map<String, List<Rule>>, generic: List<Rule>): Rule? {
        for (h in suffixes(reqHost)) hosts[h]?.firstOrNull { it.optionsMatch(c) }?.let { return it }
        val seen = HashSet<String>()
        for (m in TOKEN.findAll(lower)) {
            if (!seen.add(m.value)) continue
            tokens[m.value]?.firstOrNull { it.optionsMatch(c) && it.urlMatches(url, lower) }?.let { return it }
        }
        return generic.firstOrNull { it.optionsMatch(c) && it.urlMatches(url, lower) }
    }

    fun cssFor(host: String, mode: String): String {
        if (mode == "off" || host.isEmpty()) return ""
        if (suffixes(host).any { it in pageAllow }) return ""
        val except = HashSet(cosmeticGenericExcept)
        suffixes(host).forEach { h -> cosmeticExceptByHost[h]?.let { except.addAll(it) } }
        val sb = StringBuilder()
        suffixes(host).forEach { h -> cosmeticByHost[h]?.forEach { if (it !in except) sb.append(it).append("{display:none!important}\n") } }
        if (mode == "all" && suffixes(host).none { it in genericHideAllow }) {
            if (except.size == cosmeticGenericExcept.size) {
                val g = genericCss ?: cosmeticGeneric.filter { it !in cosmeticGenericExcept }
                    .joinToString("") { "$it{display:none!important}\n" }.also { genericCss = it }
                sb.append(g)
            } else cosmeticGeneric.filter { it !in except }.forEach { sb.append(it).append("{display:none!important}\n") }
        }
        return sb.toString()
    }
}
