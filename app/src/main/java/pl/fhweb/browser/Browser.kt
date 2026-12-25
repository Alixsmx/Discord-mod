package pl.fhweb.browser

import android.Manifest
import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import androidx.core.content.getSystemService
import androidx.core.graphics.scale
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebResponse
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

enum class Screen { Browser, Tabs, Bookmarks, History, Settings }

enum class Mark { Info, ShieldOn, ShieldOff, Bookmark, Download, Tab, Done }

/** Zwykła klasa (bez equals), żeby ten sam tekst pokazał się ponownie. */
class Notice(val text: String, val mark: Mark)

/** To, czego przeglądarka potrzebuje od Activity. */
interface Host {
    fun requestPermissions(permissions: Array<String>, done: (Boolean) -> Unit)
    fun pickFiles(mimeTypes: Array<String>, multiple: Boolean, done: (List<android.net.Uri>) -> Unit)
    fun open(intent: Intent): Boolean
    val activity: android.app.Activity
}

/** Jedyny stan przeglądarki; żyje tak długo jak proces, więc przetrwa odtworzenie Activity. */
class Browser(val app: Application) {
    val scope: CoroutineScope = MainScope()
    val settings = Settings(app)
    val pages = Room.databaseBuilder(app, Db::class.java, "fhweb.db").build().pages()

    val runtime: GeckoRuntime = GeckoRuntime.create(
        app,
        GeckoRuntimeSettings.Builder()
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .aboutConfigEnabled(false)
            // uBlock działa w osobnym procesie, więc nie zacina interfejsu.
            .extensionsProcessEnabled(true)
            .contentBlocking(
                ContentBlocking.Settings.Builder()
                    .antiTracking(ContentBlocking.AntiTracking.DEFAULT)
                    .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
                    .build()
            )
            .build()
    )
    val adBlock = AdBlock(runtime, settings) { attachExtensions() }

    val icons = SiteIcons(runtime, app.filesDir, scope)

    val tabs = mutableStateListOf<Tab>()
    var current by mutableStateOf(restoreTabs())
        private set

    var screen by mutableStateOf(Screen.Browser)
    var editing by mutableStateOf(false)
    var barHidden by mutableStateOf(false)
    /** Krótki komunikat „wyspy” u góry ekranu. */
    var notice by mutableStateOf<Notice?>(null)

    /** Rośnie przy każdym przełączeniu blokady; uruchamia falę na ekranie. */
    var shieldWave by mutableIntStateOf(0)
        private set
    var visible = false
    val asks = mutableStateListOf<Ask>()

    var host: Host? = null
    var view: GeckoView? = null

    private var incognitoContext = UUID.randomUUID().toString()

    init {
        icons.start { attachExtensions() }
        select(current)
    }

    // ---- Karty ----

    fun newTab(incognito: Boolean, url: String = "") {
        // Nie mnożymy pustych kart – istniejąca przejmuje nowy adres.
        val tab = tabs.firstOrNull { it.isHome && it.incognito == incognito } ?: Tab(incognito).also(tabs::add)
        tab.url = url
        select(tab)
        screen = Screen.Browser
    }

    fun select(tab: Tab) {
        if (tab !== current) {
            current.session?.let {
                it.setActive(false)
                runtime.webExtensionController.setTabActive(it, false)
            }
            current = tab
        }
        editing = false
        barHidden = false
        ensureSession(tab)
        tab.session?.let {
            it.setActive(true)
            runtime.webExtensionController.setTabActive(it, true)
        }
        persistTabs()
    }

    fun close(tab: Tab) {
        val index = tabs.indexOf(tab)
        if (index < 0) return
        tabs.removeAt(index)
        if (tab === current) {
            val same = tabs.filter { it.incognito == tab.incognito }
            val next = same.firstOrNull { tabs.indexOf(it) >= index } ?: same.lastOrNull()
                ?: tabs.lastOrNull() ?: Tab(false).also(tabs::add)
            select(next)
        }
        release(tab)
        asks.filter { it.tab === tab }.forEach { answer(it, null) }
        if (tab.incognito && tabs.none { it.incognito }) wipeIncognito()
        persistTabs()
    }

    fun endIncognito() = tabs.filter { it.incognito }.forEach(::close)

    /** Prywatne dane żyją w pamięci sesji; dodatkowo czyścimy ich kontekst i zaczynamy nowy. */
    private fun wipeIncognito() {
        runtime.storageController.clearDataForSessionContext(incognitoContext)
        incognitoContext = UUID.randomUUID().toString()
    }

    private fun release(tab: Tab) {
        val session = tab.session ?: return
        if (view?.session === session) view?.releaseSession()
        tab.session = null
        tab.loading = false
        tab.fullscreen = false
        session.close()
    }

    private fun createSession(tab: Tab): GeckoSession {
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(tab.incognito)
            .useTrackingProtection(true)
        if (tab.incognito) settings.contextId(incognitoContext)
        return GeckoSession(settings.build()).also {
            it.attach(this, tab)
            attachExtensions(it, tab)
        }
    }

    private fun attachExtensions(session: GeckoSession, tab: Tab) {
        icons.attach(session, tab) { settings.saveHistory }
        adBlock.attach(session, tab)
    }

    private fun attachExtensions() = tabs.forEach { tab -> tab.session?.let { attachExtensions(it, tab) } }

    private fun ensureSession(tab: Tab) {
        if (tab.isHome || tab.session != null) return
        val memory = ActivityManager.MemoryInfo()
        app.getSystemService<ActivityManager>()?.getMemoryInfo(memory)
        if (memory.lowMemory) releaseBackgroundTabs()
        val session = createSession(tab)
        session.open(runtime)
        tab.session = session
        scope.launch {
            if (!adBlock.ready.isCompleted) {
                tab.loading = true
                withTimeoutOrNull(8000) { adBlock.ready.await() }
            }
            if (tab.session === session) tab.savedState?.let(session::restoreState) ?: session.loadUri(tab.url)
        }
    }

    /** Strona otwiera nowe okno: Gecko samo otworzy zwróconą sesję, dopiero potem ją pokazujemy. */
    fun childTab(parent: Tab, url: String): GeckoSession {
        val tab = Tab(parent.incognito, url)
        val session = createSession(tab)
        tabs.add(tabs.indexOf(parent) + 1, tab)
        scope.launch {
            val opened = withTimeoutOrNull(5000) { while (!session.isOpen) delay(16) }
            if (tab !in tabs) return@launch
            if (opened == null) return@launch close(tab)
            tab.session = session
            if (current === parent) {
                capture()
                select(tab)
            }
        }
        return session
    }

    // ---- Nawigacja ----

    fun load(input: String) {
        if (input.isBlank()) return
        editing = false
        val url = toUrl(input, settings.engine)
        val tab = current
        val session = tab.session
        tab.url = url
        if (session != null) {
            session.loadUri(url)
        } else {
            tab.title = ""
            tab.savedState = null
            select(tab)
        }
    }

    /** Zwraca false, gdy nie ma dokąd wracać (Activity schodzi w tło). */
    fun back(): Boolean {
        val tab = current
        when {
            asks.isNotEmpty() -> answer(asks.first(), null)
            editing -> editing = false
            screen != Screen.Browser -> screen = Screen.Browser
            tab.fullscreen -> tab.session?.exitFullScreen()
            tab.canGoBack -> tab.session?.goBack()
            !tab.isHome -> goHome(tab)
            else -> return false
        }
        return true
    }

    fun goHome(tab: Tab) {
        release(tab)
        tab.url = ""
        tab.title = ""
        tab.thumbnail = null
        tab.savedState = null
        tab.canGoBack = false
        tab.canGoForward = false
        barHidden = false
        persistTabs()
    }

    fun reloadOrStop() {
        val tab = current
        if (tab.loading) tab.session?.stop() else tab.session?.reload()
    }

    fun onCrash(tab: Tab, killed: Boolean) {
        release(tab)
        val now = System.currentTimeMillis()
        val looping = !killed && now - tab.crashedAt < 15_000
        tab.crashedAt = now
        if (looping) {
            goHome(tab)
            toast("Strona przestała działać")
        } else if (tab === current) {
            select(tab)
        }
    }

    fun onScroll(tab: Tab, y: Int) {
        val delta = y - tab.scrollY
        tab.scrollY = y
        if (tab !== current) return
        if ((delta > 0) != (tab.scrolled > 0)) tab.scrolled = 0
        tab.scrolled += delta
        val threshold = 24 * app.resources.displayMetrics.density
        when {
            y <= 0 || tab.scrolled < -threshold -> barHidden = false
            tab.scrolled > threshold -> barHidden = true
        }
    }

    // ---- Miniatury i pamięć ----

    /** Zapisuje miniaturę bieżącej karty; czekamy najwyżej 300 ms, spóźniona i tak się pojawi. */
    suspend fun capture() {
        val tab = current
        val view = view ?: return
        if (tab.isHome || view.session == null || view.session !== tab.session) return
        val job = scope.launch {
            val full = runCatching { view.capturePixels() }.getOrNull()?.await() ?: return@launch
            tab.thumbnail = withContext(Dispatchers.Default) {
                val width = minOf(480, full.width)
                full.scale(width, (full.height * width / full.width).coerceAtLeast(1))
                    .copy(Bitmap.Config.RGB_565, false).asImageBitmap()
            }
        }
        withTimeoutOrNull(300) { job.join() }
    }

    fun showTabs() {
        scope.launch {
            capture()
            editing = false
            screen = Screen.Tabs
        }
    }

    private fun releaseBackgroundTabs() =
        tabs.filter { it !== current && !it.incognito }.forEach(::release)

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        val low = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (!low && level < ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) return
        releaseBackgroundTabs()
        if (level != ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            tabs.forEach { if (it !== current) it.thumbnail = null }
        }
    }

    // ---- Zapis ----

    fun persistTabs() {
        val normal = tabs.filter { !it.incognito && !it.isHome }
        val json = JSONArray()
        normal.forEach { json.put(JSONObject().put("url", it.url).put("title", it.title)) }
        settings.prefs.edit {
            putString("tabs", json.toString())
            putInt("current", normal.indexOf(current))
        }
    }

    private fun restoreTabs(): Tab {
        runCatching {
            val json = JSONArray(settings.prefs.getString("tabs", "[]"))
            for (i in 0 until json.length()) {
                val item = json.getJSONObject(i)
                tabs.add(Tab(false, item.getString("url"), item.optString("title")))
            }
        }
        return tabs.getOrNull(settings.prefs.getInt("current", -1)) ?: Tab(false).also(tabs::add)
    }

    fun recordVisit(tab: Tab) {
        if (tab.incognito || !settings.saveHistory || tab.title == ERROR_TITLE || !tab.url.startsWith("http")) return
        val visit = Visit(tab.url, tab.title.ifBlank { prettyUrl(tab.url) }, System.currentTimeMillis())
        scope.launch { pages.addVisit(visit) }
    }

    fun toggleBookmark(tab: Tab, bookmarked: Boolean) {
        if (tab.isHome) return
        toast(if (bookmarked) "Usunięto zakładkę" else "Dodano do zakładek", Mark.Bookmark)
        scope.launch {
            if (bookmarked) pages.deleteBookmark(tab.url)
            else pages.addBookmark(Bookmark(tab.url, tab.label, System.currentTimeMillis()))
        }
    }

    fun clearData() {
        runtime.storageController.clearData(StorageController.ClearFlags.ALL)
            .accept({ toast("Dane wyczyszczone", Mark.Done) }, { toast("Nie udało się wyczyścić danych stron") })
        scope.launch { pages.clearHistory() }
        icons.clear()
        tabs.forEach { it.thumbnail = null }
    }

    fun toggleAdBlock() {
        settings.adBlock = !settings.adBlock
        adBlock.apply()
        haptic?.invoke()
        shieldWave++
        if (settings.adBlock) toast("Blokowanie reklam włączone", Mark.ShieldOn)
        else toast("Blokowanie reklam wyłączone", Mark.ShieldOff)
        current.session?.reload()
    }

    /** Menu po przytrzymaniu skrótu na ekranie startowym. */
    fun askShortcut(url: String, title: String, pinned: Boolean) {
        haptic?.invoke()
        val options = listOf(
            Ask.Option("open", "Otwórz w nowej karcie"),
            Ask.Option("incognito", "Otwórz incognito"),
            Ask.Option("pin", if (pinned) "Odepnij" else "Przypnij"),
        ) + if (pinned) emptyList() else listOf(Ask.Option("remove", "Usuń z historii"))
        ask(Ask(title.ifBlank { prettyUrl(url) }, ok = null, options = options) { answer ->
            when (answer?.picked?.firstOrNull()) {
                "open" -> newTab(false, url)
                "incognito" -> newTab(true, url)
                "pin" -> scope.launch {
                    if (pinned) pages.deleteBookmark(url)
                    else pages.addBookmark(Bookmark(url, title, System.currentTimeMillis()))
                }
                "remove" -> scope.launch { pages.deleteVisit(url) }
            }
        })
    }

    fun setHistoryTitle(url: String, title: String) {
        scope.launch { pages.setTitle(url, title) }
    }

    // ---- Pobieranie ----

    fun askDownload(tab: Tab, response: WebResponse) {
        val size = response.size().takeIf { it >= 0 }?.let { "\n" + Formatter.formatShortFileSize(app, it) }.orEmpty()
        ask(Ask("Pobrać plik?", response.fileName() + size, ok = "Pobierz", tab = tab) {
            if (it != null) download(response) else response.body?.close()
        })
    }

    fun download(response: WebResponse) {
        val permission = when {
            Build.VERSION.SDK_INT >= 33 -> Manifest.permission.POST_NOTIFICATIONS
            Build.VERSION.SDK_INT < 29 -> Manifest.permission.WRITE_EXTERNAL_STORAGE
            else -> null
        }
        val host = host
        if (permission == null || host == null) return DownloadService.start(app, response)
        host.requestPermissions(arrayOf(permission)) { granted ->
            // Brak zgody na powiadomienia nie blokuje pobierania, brak dostępu do pamięci – tak.
            if (granted || Build.VERSION.SDK_INT >= 33) DownloadService.start(app, response)
            else {
                response.body?.close()
                toast("Brak dostępu do pamięci")
            }
        }
    }

    /** Link z menu: karta w tle, a w innym trybie – od razu pokazana. */
    fun openBeside(parent: Tab, url: String, incognito: Boolean) {
        if (incognito != parent.incognito) return newTab(incognito, url)
        val tab = Tab(incognito, url)
        tabs.add(tabs.indexOf(parent) + 1, tab)
        ensureSession(tab)
        persistTabs()
        toast("Otwarto w nowej karcie", Mark.Tab)
    }

    // ---- Drobiazgi ----

    /** Ustawiane przez UI: wibracja respektująca ustawienie. */
    var haptic: (() -> Unit)? = null

    fun share(url: String, title: String = "") {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, url).putExtra(Intent.EXTRA_SUBJECT, title)
        host?.open(Intent.createChooser(send, "Udostępnij stronę"))
    }

    fun ask(ask: Ask) {
        asks.add(ask)
    }

    fun answer(ask: Ask, answer: Ask.Answer?) {
        if (asks.remove(ask)) ask.done(answer)
    }

    fun toast(text: String, mark: Mark = Mark.Info) {
        if (visible) notice = Notice(text, mark) else Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
    }
}

suspend fun <T> GeckoResult<T>.await(): T? = suspendCancellableCoroutine { cont ->
    accept({ cont.resume(it) }, { cont.resume(null) })
}
