package pl.fhweb.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.text.TextUtils
import android.util.Base64
import androidx.core.content.getSystemService
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.SlowScriptResponse
import org.mozilla.geckoview.WebRequest
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/** Podpina zdarzenia sesji Gecko do stanu karty. */
fun GeckoSession.attach(b: Browser, tab: Tab) {
    progressDelegate = object : GeckoSession.ProgressDelegate {
        override fun onPageStart(session: GeckoSession, url: String) {
            tab.loading = true
            tab.progress = 5
            tab.blocked = 0
            tab.scrollY = 0
            tab.scrolled = 0
            if (tab === b.current) b.barHidden = false
        }

        override fun onProgressChange(session: GeckoSession, progress: Int) {
            tab.progress = progress
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            tab.loading = false
            if (success) b.recordVisit(tab)
        }

        override fun onSecurityChange(session: GeckoSession, info: GeckoSession.ProgressDelegate.SecurityInformation) {
            tab.secure = info.isSecure
        }

        override fun onSessionStateChange(session: GeckoSession, state: GeckoSession.SessionState) {
            tab.savedState = state
        }
    }

    navigationDelegate = object : GeckoSession.NavigationDelegate {
        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: List<ContentPermission>,
            hasUserGesture: Boolean,
        ) {
            if (url.isNullOrEmpty() || url == "about:blank" || tab.session !== session) return
            if (tab.url != url) tab.title = ""
            tab.url = url
            b.persistTabs()
        }

        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            tab.canGoBack = canGoBack
        }

        override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
            tab.canGoForward = canGoForward
        }

        override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest,
        ): GeckoResult<AllowOrDeny>? {
            val scheme = request.uri.substringBefore(':').lowercase()
            if (scheme in WEB_SCHEMES) return null
            if (request.hasUserGesture) openExternal(b, session, request.uri)
            return GeckoResult.deny()
        }

        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> =
            GeckoResult.fromValue(b.childTab(tab, uri))

        override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String> {
            tab.loading = false
            return GeckoResult.fromValue(errorPage(uri.orEmpty(), error))
        }
    }

    contentDelegate = object : GeckoSession.ContentDelegate {
        override fun onTitleChange(session: GeckoSession, title: String?) {
            tab.title = title.orEmpty()
            if (!tab.incognito) {
                b.persistTabs()
                if (tab.title.isNotBlank() && tab.title != ERROR_TITLE) b.setHistoryTitle(tab.url, tab.title)
            }
        }

        override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            tab.fullscreen = fullScreen
        }

        // Gecko prosi o pasek, np. gdy treść nie sięga końca ekranu.
        override fun onShowDynamicToolbar(session: GeckoSession) {
            if (tab === b.current) b.barHidden = false
        }

        override fun onCloseRequest(session: GeckoSession) = b.close(tab)

        override fun onCrash(session: GeckoSession) = b.onCrash(tab, killed = false)

        override fun onKill(session: GeckoSession) = b.onCrash(tab, killed = true)

        override fun onExternalResponse(session: GeckoSession, response: WebResponse) = b.askDownload(tab, response)

        override fun onSlowScript(session: GeckoSession, scriptFileName: String): GeckoResult<SlowScriptResponse> {
            val result = GeckoResult<SlowScriptResponse>()
            b.ask(Ask("Strona nie odpowiada", ok = "Zatrzymaj skrypt", cancel = "Czekaj", tab = tab) {
                result.complete(if (it != null) SlowScriptResponse.STOP else SlowScriptResponse.CONTINUE)
            })
            return result
        }

        override fun onContextMenu(
            session: GeckoSession,
            screenX: Int,
            screenY: Int,
            element: GeckoSession.ContentDelegate.ContextElement,
        ) = contextMenu(b, tab, element.linkUri, element.srcUri.takeIf {
            element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE
        })
    }

    scrollDelegate = object : GeckoSession.ScrollDelegate {
        override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) = b.onScroll(tab, scrollY)
    }

    permissionDelegate = Permissions(b, tab)
    promptDelegate = Prompts(b, tab)
}

/** Po tytule rozpoznajemy stronę błędu, żeby nie trafiała do historii. */
const val ERROR_TITLE = "Nie można otworzyć strony"

private val WEB_SCHEMES = setOf("http", "https", "about", "blob", "data", "javascript", "view-source", "moz-extension", "resource")

/** Otwiera tel:, mailto:, intent: itp. w innych aplikacjach. */
private fun openExternal(b: Browser, session: GeckoSession, uri: String) {
    val intent = runCatching { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return
    // Strona nie może wskazać konkretnego, nieeksportowanego komponentu.
    intent.addCategory(Intent.CATEGORY_BROWSABLE)
    intent.component = null
    intent.selector = null
    intent.flags = 0
    if (b.host?.open(intent) == true) return
    val fallback = intent.getStringExtra("browser_fallback_url")
    if (fallback != null && fallback.startsWith("http")) session.loadUri(fallback)
    else b.toast("Brak aplikacji do otwarcia tego linku")
}

private fun contextMenu(b: Browser, tab: Tab, link: String?, image: String?) {
    if (link == null && image == null) return
    b.haptic?.invoke()
    val options = buildList {
        if (link != null) {
            add(Ask.Option("tab", "Otwórz w nowej karcie"))
            add(Ask.Option("incognito", "Otwórz w karcie incognito"))
            add(Ask.Option("copy", "Kopiuj adres linku"))
            add(Ask.Option("share", "Udostępnij link"))
        }
        if (image != null) add(Ask.Option("image", "Pobierz obraz"))
    }
    b.ask(Ask(prettyUrl(link ?: image!!).take(60), ok = null, options = options, tab = tab) { answer ->
        when (answer?.picked?.firstOrNull()) {
            "tab" -> b.openBeside(tab, link!!, tab.incognito)
            "incognito" -> b.openBeside(tab, link!!, true)
            "copy" -> b.app.getSystemService<ClipboardManager>()
                ?.setPrimaryClip(ClipData.newPlainText("link", link))
            "share" -> b.share(link!!)
            "image" -> {
                val flags = if (tab.incognito) GeckoWebExecutor.FETCH_FLAGS_PRIVATE else GeckoWebExecutor.FETCH_FLAGS_NONE
                runCatching { GeckoWebExecutor(b.runtime).fetch(WebRequest(image!!), flags) }
                    .getOrElse { GeckoResult.fromException(it) }
                    .accept({ it?.let(b::download) }, { b.toast("Nie udało się pobrać obrazu") })
            }
        }
    })
}

private fun errorPage(uri: String, error: WebRequestError): String {
    val reason = when (error.category) {
        WebRequestError.ERROR_CATEGORY_NETWORK -> "Sprawdź połączenie z internetem i spróbuj ponownie."
        WebRequestError.ERROR_CATEGORY_SECURITY -> "Połączenie z tą stroną nie jest bezpieczne, więc zostało przerwane."
        WebRequestError.ERROR_CATEGORY_URI -> "Adres jest nieprawidłowy lub strona nie istnieje."
        WebRequestError.ERROR_CATEGORY_SAFEBROWSING -> "Ta strona została zgłoszona jako niebezpieczna."
        else -> "Strona nie mogła zostać wczytana."
    }
    val html = """<!doctype html><html lang="pl"><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1"><title>$ERROR_TITLE</title>
        <style>body{background:#000;color:#ededed;font:16px sans-serif;display:grid;place-content:center;min-height:90vh;
        margin:0;padding:24px;text-align:center}p{color:#8a8a8a;overflow-wrap:anywhere}</style>
        <h2>Nie można otworzyć strony</h2><p>$reason</p><p>${TextUtils.htmlEncode(prettyUrl(uri))}</p></html>"""
    return "data:text/html;charset=utf-8;base64," + Base64.encodeToString(html.toByteArray(), Base64.NO_WRAP)
}

/** Uprawnienia stron: pytamy o lokalizację, kamerę i mikrofon, resztę rozstrzygamy domyślnie. */
private class Permissions(private val b: Browser, private val tab: Tab) : GeckoSession.PermissionDelegate {
    override fun onAndroidPermissionsRequest(
        session: GeckoSession,
        permissions: Array<out String>?,
        callback: GeckoSession.PermissionDelegate.Callback,
    ) {
        val host = b.host
        if (host == null || permissions.isNullOrEmpty()) return callback.reject()
        host.requestPermissions(permissions.map { it }.toTypedArray()) { if (it) callback.grant() else callback.reject() }
    }

    override fun onContentPermissionRequest(session: GeckoSession, perm: ContentPermission): GeckoResult<Int> {
        when (perm.permission) {
            GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> Unit
            GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
            GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS,
            -> return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW)
            else -> return GeckoResult.fromValue(ContentPermission.VALUE_DENY)
        }
        val result = GeckoResult<Int>()
        b.ask(Ask("Udostępnić lokalizację?", prettyUrl(perm.uri), ok = "Zezwól", cancel = "Odmów", tab = tab) {
            result.complete(if (it != null) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY)
        })
        return result
    }

    override fun onMediaPermissionRequest(
        session: GeckoSession,
        uri: String,
        video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
        audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
        callback: GeckoSession.PermissionDelegate.MediaCallback,
    ) {
        val what = listOfNotNull("kamery".takeIf { !video.isNullOrEmpty() }, "mikrofonu".takeIf { !audio.isNullOrEmpty() })
        if (what.isEmpty()) return callback.reject()
        b.ask(Ask("Zezwolić na użycie ${what.joinToString(" i ")}?", prettyUrl(uri), ok = "Zezwól", cancel = "Odmów", tab = tab) {
            if (it != null) callback.grant(video?.firstOrNull(), audio?.firstOrNull()) else callback.reject()
        })
    }
}
