package pl.fhweb.browser

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import org.mozilla.geckoview.GeckoSession
import java.util.UUID

/** Karta. Pusty adres = ekran startowy; [session] istnieje tylko, gdy karta jest załadowana. */
@Stable
class Tab(val incognito: Boolean, url: String = "", title: String = "") {
    val id: String = UUID.randomUUID().toString()
    var url by mutableStateOf(url)
    var title by mutableStateOf(title)
    var progress by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    /** Liczba reklam zablokowanych na bieżącej stronie. */
    var blocked by mutableIntStateOf(0)
    var secure by mutableStateOf(false)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)
    var thumbnail by mutableStateOf<ImageBitmap?>(null)
    var session by mutableStateOf<GeckoSession?>(null)

    var savedState: GeckoSession.SessionState? = null
    var scrollY = 0
    var scrolled = 0
    var crashedAt = 0L

    val isHome get() = url.isEmpty()
    val label get() = title.ifBlank { if (isHome) (if (incognito) "Incognito" else "Nowa karta") else prettyUrl(url) }
}
