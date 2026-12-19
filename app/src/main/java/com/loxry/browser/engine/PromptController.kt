package com.loxry.browser.engine

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse

/** A web page prompt waiting for the user. Each one completes its GeckoResult exactly once. */
sealed class PromptRequest(val tab: Tab?, private val result: GeckoResult<PromptResponse>?) {
    var done = false
        protected set

    fun respond(response: PromptResponse) {
        if (done) return
        done = true
        result?.complete(response)
    }

    abstract fun dismiss()

    class Alert(tab: Tab?, val prompt: PromptDelegate.AlertPrompt, r: GeckoResult<PromptResponse>) : PromptRequest(tab, r) {
        override fun dismiss() = respond(prompt.dismiss())
    }
    class Button(tab: Tab?, val prompt: PromptDelegate.ButtonPrompt, r: GeckoResult<PromptResponse>) : PromptRequest(tab, r) {
        override fun dismiss() = respond(prompt.dismiss())
    }
    class Text(tab: Tab?, val prompt: PromptDelegate.TextPrompt, r: GeckoResult<PromptResponse>) : PromptRequest(tab, r) {
        override fun dismiss() = respond(prompt.dismiss())
    }
    class Auth(tab: Tab?, val prompt: PromptDelegate.AuthPrompt, r: GeckoResult<PromptResponse>) : PromptRequest(tab, r) {
        override fun dismiss() = respond(prompt.dismiss())
    }
    class Choice(tab: Tab?, val prompt: PromptDelegate.ChoicePrompt, r: GeckoResult<PromptResponse>) : PromptRequest(tab, r) {
        override fun dismiss() = respond(prompt.dismiss())
    }
    class Color(tab: Tab?, val prompt: PromptDelegate.ColorPrompt, r: GeckoResult<PromptResponse>) : PromptRequest(tab, r) {
        override fun dismiss() = respond(prompt.dismiss())
    }
    class DateTime(tab: Tab?, val prompt: PromptDelegate.DateTimePrompt, r: GeckoResult<PromptResponse>) : PromptRequest(tab, r) {
        override fun dismiss() = respond(prompt.dismiss())
    }
    class Confirm(tab: Tab?, val title: String, val message: String, val accept: () -> PromptResponse, val deny: () -> PromptResponse, r: GeckoResult<PromptResponse>) : PromptRequest(tab, r) {
        override fun dismiss() = respond(deny())
    }
    /** JavaScript dialogs from the Chromium engine (alert/confirm/prompt/beforeunload). */
    class Js(
        tab: Tab?,
        val kind: Kind,
        val message: String,
        val defaultValue: String?,
        private val jsResult: android.webkit.JsResult,
    ) : PromptRequest(tab, null) {
        enum class Kind { ALERT, CONFIRM, PROMPT, BEFORE_UNLOAD }

        fun confirm(value: String? = null) {
            if (done) return
            done = true
            if (jsResult is android.webkit.JsPromptResult && kind == Kind.PROMPT) jsResult.confirm(value ?: "") else jsResult.confirm()
        }

        override fun dismiss() {
            if (done) return
            done = true
            jsResult.cancel()
        }
    }

    class File(tab: Tab?, val prompt: PromptDelegate.FilePrompt, r: GeckoResult<PromptResponse>) : PromptRequest(tab, r) {
        override fun dismiss() = respond(prompt.dismiss())
        fun confirm(context: Context, uris: List<Uri>) {
            if (uris.isEmpty()) dismiss()
            else if (uris.size == 1) respond(prompt.confirm(context, uris.first()))
            else respond(prompt.confirm(context, uris.toTypedArray()))
        }
    }
}

class PromptController(private val appContext: Context) {
    /** Visible queue; the UI shows the first entry. */
    val queue = mutableStateListOf<PromptRequest>()

    /** Set by the Activity: opens the system document picker and reports the chosen files (empty = cancelled). */
    var filePicker: ((mimeTypes: Array<String>, multiple: Boolean, onResult: (List<Uri>) -> Unit) -> Unit)? = null

    fun enqueue(p: PromptRequest) {
        queue.add(p)
    }

    fun remove(p: PromptRequest) {
        queue.remove(p)
    }

    fun dismissAllFor(tab: Tab) {
        queue.filter { it.tab == tab }.forEach { it.dismiss(); queue.remove(it) }
    }

    private fun make(build: (GeckoResult<PromptResponse>) -> PromptRequest): GeckoResult<PromptResponse> {
        val r = GeckoResult<PromptResponse>()
        queue.add(build(r))
        return r
    }

    fun delegateFor(
        tab: Tab,
        popupsBlocked: () -> Boolean,
        onPopupBlocked: (String?) -> Unit,
    ): PromptDelegate = object : PromptDelegate {
        override fun onAlertPrompt(session: GeckoSession, prompt: PromptDelegate.AlertPrompt) =
            make { PromptRequest.Alert(tab, prompt, it) }

        override fun onButtonPrompt(session: GeckoSession, prompt: PromptDelegate.ButtonPrompt) =
            make { PromptRequest.Button(tab, prompt, it) }

        override fun onTextPrompt(session: GeckoSession, prompt: PromptDelegate.TextPrompt) =
            make { PromptRequest.Text(tab, prompt, it) }

        override fun onAuthPrompt(session: GeckoSession, prompt: PromptDelegate.AuthPrompt) =
            make { PromptRequest.Auth(tab, prompt, it) }

        override fun onChoicePrompt(session: GeckoSession, prompt: PromptDelegate.ChoicePrompt) =
            make { PromptRequest.Choice(tab, prompt, it) }

        override fun onColorPrompt(session: GeckoSession, prompt: PromptDelegate.ColorPrompt) =
            make { PromptRequest.Color(tab, prompt, it) }

        override fun onDateTimePrompt(session: GeckoSession, prompt: PromptDelegate.DateTimePrompt) =
            make { PromptRequest.DateTime(tab, prompt, it) }

        override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: PromptDelegate.BeforeUnloadPrompt) =
            make {
                PromptRequest.Confirm(
                    tab, "Leave this page?", "Changes you made may not be saved.",
                    { prompt.confirm(AllowOrDeny.ALLOW) }, { prompt.confirm(AllowOrDeny.DENY) }, it,
                )
            }

        override fun onRepostConfirmPrompt(session: GeckoSession, prompt: PromptDelegate.RepostConfirmPrompt) =
            make {
                PromptRequest.Confirm(
                    tab, "Resend form data?", "This page needs to resend information you entered (for example a payment). Repeating it may duplicate the action.",
                    { prompt.confirm(AllowOrDeny.ALLOW) }, { prompt.confirm(AllowOrDeny.DENY) }, it,
                )
            }

        override fun onFilePrompt(session: GeckoSession, prompt: PromptDelegate.FilePrompt): GeckoResult<PromptResponse> {
            val r = GeckoResult<PromptResponse>()
            val request = PromptRequest.File(tab, prompt, r)
            val picker = filePicker
            val mimes = prompt.mimeTypes?.filter { it.isNotBlank() }?.toTypedArray()?.takeIf { it.isNotEmpty() } ?: arrayOf("*/*")
            if (picker == null) request.dismiss()
            else picker(mimes, prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE) { uris -> request.confirm(appContext, uris) }
            return r
        }

        override fun onPopupPrompt(session: GeckoSession, prompt: PromptDelegate.PopupPrompt): GeckoResult<PromptResponse> {
            return if (popupsBlocked()) {
                onPopupBlocked(prompt.targetUri)
                GeckoResult.fromValue(prompt.confirm(AllowOrDeny.DENY))
            } else {
                GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
            }
        }
    }
}
