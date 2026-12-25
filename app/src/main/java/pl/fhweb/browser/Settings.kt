package pl.fhweb.browser

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.net.URLEncoder

enum class Engine(val label: String, val url: String) {
    DuckDuckGo("DuckDuckGo", "https://duckduckgo.com/?q="),
    Google("Google", "https://www.google.com/search?q="),
    Bing("Bing", "https://www.bing.com/search?q="),
    Brave("Brave Search", "https://search.brave.com/search?q="),
    Startpage("Startpage", "https://www.startpage.com/sp/search?query="),
    Ecosia("Ecosia", "https://www.ecosia.org/search?q="),
    Qwant("Qwant", "https://www.qwant.com/?q="),
}

/** Ustawienia w SharedPreferences, obserwowalne z Compose. */
class Settings(context: Context) {
    val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private inner class Flag(val key: String, default: Boolean) {
        private var state by mutableStateOf(prefs.getBoolean(key, default))
        operator fun getValue(owner: Any?, property: Any?) = state
        operator fun setValue(owner: Any?, property: Any?, value: Boolean) {
            state = value
            prefs.edit { putBoolean(key, value) }
        }
    }

    var adBlock by Flag("adBlock", true)
    var saveHistory by Flag("saveHistory", true)
    var haptics by Flag("haptics", true)
    var reduceMotion by Flag("reduceMotion", false)

    private var engineState by mutableStateOf(
        Engine.entries.firstOrNull { it.name == prefs.getString("engine", null) } ?: Engine.DuckDuckGo
    )
    var engine: Engine
        get() = engineState
        set(value) {
            engineState = value
            prefs.edit { putString("engine", value.name) }
        }
}

private val SCHEME = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
private val LOCAL = Regex("^(localhost|\\d{1,3}(\\.\\d{1,3}){3}|\\[[0-9a-fA-F:]+])(:\\d{1,5})?([/?#]\\S*)?$")
private val HOST = Regex("^([\\p{L}\\p{N}_-]+\\.)+(\\p{L}{2,}|xn--[a-zA-Z0-9-]+)\\.?(:\\d{1,5})?([/?#]\\S*)?$")

/** Adres -> pełny URL, wszystko inne -> wyszukiwanie. */
fun toUrl(input: String, engine: Engine): String {
    val text = input.trim()
    return when {
        SCHEME.matches(text) -> text
        LOCAL.matches(text) -> "http://$text"
        HOST.matches(text) -> "https://$text"
        else -> engine.url + URLEncoder.encode(text, "UTF-8")
    }
}

/** Krótka postać adresu do paska. */
fun prettyUrl(url: String): String =
    url.substringAfter("://").removePrefix("www.").substringBefore('/').substringBefore('?')
