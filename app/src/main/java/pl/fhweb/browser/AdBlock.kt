package pl.fhweb.browser

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

private const val UBLOCK_ID = "uBlock0@raymondhill.net"
private const val UBLOCK_XPI = "resource://android/assets/ublock_origin.xpi"
private const val FALLBACK_ID = "fallback@fhweb.pl"
private const val FALLBACK_DIR = "resource://android/assets/fallback/"

/** uBlock Origin (podpisany XPI z assets); gdy się nie zainstaluje – własna lista filtrów. */
class AdBlock(runtime: GeckoRuntime, private val settings: Settings, private val onExtension: () -> Unit) {
    private val controller = runtime.webExtensionController
    private var extension: WebExtension? = null

    var status by mutableStateOf("Uruchamianie…")
        private set

    /** Gotowy do filtrowania – pierwsza strona po starcie czeka na ten sygnał. */
    val ready = CompletableDeferred<Unit>()

    init {
        if (!settings.adBlock) ready.complete(Unit)
        controller.setAddonManagerDelegate(object : WebExtensionController.AddonManagerDelegate {
            override fun onReady(extension: WebExtension) {
                if (extension.id == UBLOCK_ID || extension.id == FALLBACK_ID) ready.complete(Unit)
            }
        })
        controller.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>,
                dataCollectionPermissions: Array<out String>,
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                val ours = extension.id == UBLOCK_ID
                return GeckoResult.fromValue(WebExtension.PermissionPromptResponse(ours, ours, false))
            }
        }
        controller.list().accept({ installed ->
            val ublock = installed?.firstOrNull { it.id == UBLOCK_ID }
            if (ublock != null) {
                use(ublock)
                controller.update(ublock).accept({ it?.let(::use) }, { Log.w("FHweb", "uBlock update", it) })
            } else {
                controller.install(UBLOCK_XPI).accept({ it?.let(::use) }, { fallback(it) })
            }
        }, { fallback(it) })
    }

    /** uBlock podaje na plakietce liczbę zablokowanych elementów strony. */
    fun attach(session: GeckoSession, tab: Tab) {
        val ext = extension?.takeIf { it.id == UBLOCK_ID } ?: return
        session.webExtensionController.setActionDelegate(ext, object : WebExtension.ActionDelegate {
            override fun onBrowserAction(extension: WebExtension, session: GeckoSession?, action: WebExtension.Action) {
                val count = action.badgeText?.toIntOrNull() ?: 0
                if (!tab.incognito && count > tab.blocked) settings.blocked += count - tab.blocked
                tab.blocked = count
            }
        })
    }

    private fun fallback(error: Throwable?) {
        Log.w("FHweb", "uBlock Origin niedostępny, włączam listę zapasową", error)
        controller.ensureBuiltIn(FALLBACK_DIR, FALLBACK_ID).accept({ it?.let(::use) }, {
            Log.e("FHweb", "Lista zapasowa", it)
            status = "Niedostępne"
            ready.complete(Unit)
        })
    }

    private fun use(ext: WebExtension) {
        controller.setAllowedInPrivateBrowsing(ext, true).accept({
            extension = it ?: ext
            onExtension()
            apply()
        }, {
            extension = ext
            onExtension()
            apply()
        })
    }

    fun apply() {
        val ext = extension ?: return
        val name = if (ext.id == UBLOCK_ID) "uBlock Origin ${ext.metaData.version}" else "Lista zapasowa FHweb"
        val source = WebExtensionController.EnableSource.USER
        val change = if (settings.adBlock) controller.enable(ext, source) else controller.disable(ext, source)
        change.accept({
            it?.let { updated -> extension = updated }
            status = if (settings.adBlock) name else "Wyłączone"
        }, {
            Log.e("FHweb", "Blokowanie reklam", it)
            status = "Błąd przełączania"
        })
    }
}
