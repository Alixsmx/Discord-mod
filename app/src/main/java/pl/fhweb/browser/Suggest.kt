package pl.fhweb.browser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoWebExecutor
import org.mozilla.geckoview.WebRequest
import java.net.URLEncoder

/** Podpowiedzi wyszukiwarki w formacie OpenSearch: ["fraza", ["a", "b", …]]. Zapytanie bez ciasteczek. */
suspend fun webSuggestions(runtime: GeckoRuntime, engine: Engine, text: String): List<String> {
    val url = engine.suggest + URLEncoder.encode(text, "UTF-8")
    return withTimeoutOrNull(2500) {
        val response = runCatching { GeckoWebExecutor(runtime).fetch(WebRequest(url), GeckoWebExecutor.FETCH_FLAGS_ANONYMOUS) }
            .getOrNull()?.await() ?: return@withTimeoutOrNull null
        withContext(Dispatchers.IO) {
            runCatching {
                val items = JSONArray(response.body!!.use { it.readBytes().decodeToString() }).getJSONArray(1)
                List(minOf(items.length(), 5)) { items.getString(it) }
            }.getOrNull()
        }
    }.orEmpty()
}
