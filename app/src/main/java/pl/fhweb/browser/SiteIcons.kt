package pl.fhweb.browser

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequest
import java.io.File

/** Ikony stron: adres podaje małe rozszerzenie z assets/icons, obraz trafia do pamięci i na dysk. */
class SiteIcons(private val runtime: GeckoRuntime, filesDir: File, private val scope: CoroutineScope) {
    private val dir = File(filesDir, "icons").apply { mkdirs() }
    private val cache = mutableStateMapOf<String, ImageBitmap>()
    private val requested = HashSet<String>()
    private var extension: WebExtension? = null

    fun start(onReady: () -> Unit) =
        runtime.webExtensionController.ensureBuiltIn("resource://android/assets/icons/", "icons@fhweb.pl").accept({
            extension = it
            onReady()
        }, { Log.w("FHweb", "Ikony stron", it) })

    fun attach(session: GeckoSession, tab: Tab, allowed: () -> Boolean) {
        val ext = extension ?: return
        session.webExtensionController.setMessageDelegate(ext, object : WebExtension.MessageDelegate {
            override fun onMessage(app: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any>? {
                val host = prettyUrl(sender.url)
                if (sender.isTopLevel && message is JSONObject && !tab.incognito && allowed()) {
                    fetch(host, listOf(message.optString("icon"), message.optString("favicon")).distinct())
                }
                return null
            }
        }, "fhweb")
    }

    private fun fetch(host: String, urls: List<String>) {
        if (cache.containsKey(host) || file(host).exists() || !requested.add(host)) return
        scope.launch {
            for (url in urls) {
                val response = runCatching { GeckoWebExecutor(runtime).fetch(WebRequest(url)) }.getOrNull()?.await() ?: continue
                val icon = withContext(Dispatchers.IO) { runCatching { decode(response.body?.use { it.readBytes() }, file(host)) }.getOrNull() }
                if (icon != null) {
                    cache[host] = icon
                    return@launch
                }
            }
        }
    }

    private fun decode(bytes: ByteArray?, target: File): ImageBitmap? {
        val source = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: return null
        val icon = if (source.width > 128) source.scale(128, (128 * source.height / source.width).coerceAtLeast(1)) else source
        target.outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return icon.asImageBitmap()
    }

    /** Ikona z pamięci; wczytywanie z dysku zleca [load]. */
    operator fun get(url: String): ImageBitmap? = cache[prettyUrl(url)]

    suspend fun load(url: String) {
        val host = prettyUrl(url)
        if (cache.containsKey(host)) return
        withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file(host).path) }?.let { cache[host] = it.asImageBitmap() }
    }

    fun clear() {
        cache.clear()
        requested.clear()
        scope.launch(Dispatchers.IO) { dir.listFiles()?.forEach(File::delete) }
    }

    private fun file(host: String) = File(dir, safeName(host) + ".png")
}
