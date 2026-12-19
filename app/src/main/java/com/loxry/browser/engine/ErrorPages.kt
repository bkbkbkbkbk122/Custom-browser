package com.loxry.browser.engine

import android.util.Base64
import org.mozilla.geckoview.WebRequestError

/**
 * Builds Loxry's error pages. Certificate errors deliberately offer no "proceed anyway" option:
 * TLS failures are never bypassed by the browser.
 */
object ErrorPages {

    fun create(uri: String?, error: WebRequestError): String {
        val (title, body) = describe(error)
        val retry = error.category != WebRequestError.ERROR_CATEGORY_SECURITY &&
            error.category != WebRequestError.ERROR_CATEGORY_SAFEBROWSING
        val html = html(title, body, uri ?: "", "Error ${error.code} · category ${error.category}", retry)
        return "data:text/html;base64," + Base64.encodeToString(html.toByteArray(), Base64.NO_WRAP)
    }

    /** Shared page markup for both engines. */
    fun html(title: String, body: String, uri: String, code: String, retry: Boolean): String = """
<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${escape(title)}</title>
<style>
:root{color-scheme:light dark;--bg:#000;--fg:#ECEBF5;--mute:#9A98AD;--card:#111118;--acc:#8B5CF6}
@media (prefers-color-scheme: light){:root{--bg:#F7F6FB;--fg:#141320;--mute:#5E5C70;--card:#fff;--acc:#6D3EF0}}
html,body{margin:0;background:var(--bg);color:var(--fg);font:16px/1.5 system-ui,-apple-system,sans-serif}
main{max-width:560px;margin:0 auto;padding:18vh 24px 40px}
.badge{width:56px;height:56px;border-radius:18px;background:linear-gradient(135deg,#8B5CF6,#22D3EE);display:flex;align-items:center;justify-content:center;font-size:28px;color:#fff;margin-bottom:24px}
h1{font-size:24px;margin:0 0 12px;letter-spacing:-.01em}
p{color:var(--mute);margin:0 0 16px}
code{display:block;background:var(--card);padding:12px 14px;border-radius:12px;word-break:break-all;color:var(--mute);font-size:13px;margin:16px 0}
button{background:var(--acc);color:#fff;border:0;border-radius:999px;padding:12px 22px;font-size:15px;font-weight:600}
</style></head><body><main>
<div class="badge">${if (retry) "&#8635;" else "&#9888;"}</div>
<h1>${escape(title)}</h1><p>${escape(body)}</p>
<code>${escape(uri)}<br>${escape(code)}</code>
${if (retry) "<button data-u=\"${escape(uri)}\" onclick=\"location.replace(this.dataset.u)\">Try again</button>" else ""}
</main></body></html>
    """.trimIndent()

    private fun describe(e: WebRequestError): Pair<String, String> = when (e.code) {
        WebRequestError.ERROR_SECURITY_BAD_CERT, WebRequestError.ERROR_SECURITY_SSL ->
            "Connection not secure" to "Loxry blocked this page because its security certificate could not be verified. Someone could be trying to intercept your connection. Loxry does not allow bypassing certificate errors."
        WebRequestError.ERROR_UNKNOWN_HOST -> "Site can't be found" to "The server address could not be resolved. Check the address for typos or your network connection."
        WebRequestError.ERROR_CONNECTION_REFUSED -> "Connection refused" to "The site refused the connection. It may be down or blocking access."
        WebRequestError.ERROR_NET_TIMEOUT -> "Connection timed out" to "The server took too long to respond."
        WebRequestError.ERROR_OFFLINE -> "You're offline" to "Connect to the internet and try again."
        WebRequestError.ERROR_HTTPS_ONLY -> "Secure version not available" to "HTTPS-Only Mode is on and this site doesn't support a secure connection. You can change HTTPS-Only Mode in Settings › Privacy & security."
        WebRequestError.ERROR_SAFEBROWSING_MALWARE_URI, WebRequestError.ERROR_SAFEBROWSING_HARMFUL_URI,
        WebRequestError.ERROR_SAFEBROWSING_UNWANTED_URI -> "Dangerous site blocked" to "This site has been reported as containing harmful software."
        WebRequestError.ERROR_SAFEBROWSING_PHISHING_URI -> "Deceptive site blocked" to "This site has been reported as a phishing site that may try to steal your information."
        WebRequestError.ERROR_MALFORMED_URI -> "Invalid address" to "The address isn't valid."
        WebRequestError.ERROR_UNKNOWN_PROTOCOL -> "Can't open this link" to "No app on this device can open this kind of address."
        WebRequestError.ERROR_REDIRECT_LOOP -> "Too many redirects" to "This page keeps redirecting. Clearing the site's cookies may help."
        else -> when (e.category) {
            WebRequestError.ERROR_CATEGORY_SECURITY -> "Connection not secure" to "Loxry could not establish a secure connection to this site."
            WebRequestError.ERROR_CATEGORY_NETWORK -> "Network error" to "Something went wrong while loading this page."
            else -> "Page couldn't load" to "Something went wrong while loading this page."
        }
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
