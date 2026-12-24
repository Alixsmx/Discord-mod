package app.fhhiver

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.system.Os
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.io.File
import java.io.IOException

/** Jeden ekran aplikacji. */
abstract class Page {
  var view: View? = null
  abstract val title: String
  abstract fun create(): View
  open fun shown() {}
  open fun back() = false
  open val canBack get() = false
  open fun head(): View? = null
  open fun buttons(): List<Triple<String, String, () -> Unit>> = emptyList()
  open fun footer(): View? = null
  open val plus: (() -> Unit)? = null
}
/** Ekran z przewijaną listą wierszy. */
abstract class RowPage : Page() {
  private var scroll: ScrollView? = null
  abstract fun Rows.fill()
  private fun rows() = Rows().apply { setPadding(0, act.topPad, 0, act.bottomPad); fill() }
  override fun create(): View = ScrollView(act).apply { val y = scroll?.scrollY ?: 0; scroll = this; isVerticalScrollBarEnabled = false; clipToPadding = false; addView(FrameLayout(act).apply { addView(rows(), box(-1, -2)) }, -1, -2); viewTreeObserver.addOnScrollChangedListener { act.scrolled(scrollY) }; if (y > 0) post { scrollTo(0, y) } }
  fun again() { val s = scroll ?: return; val y = s.scrollY; s.removeAllViews(); s.addView(FrameLayout(act).apply { addView(rows(), box(-1, -2)) }, -1, -2); s.post { s.scrollTo(0, y) } }
}
class Pending(val text: String, val button: String, val go: (File) -> Unit)

class Main : Activity(), SensorEventListener {
  lateinit var root: FrameLayout; lateinit var scene: Backdrop; lateinit var overlay: FrameLayout
  private lateinit var back: Backdrop; private lateinit var host: FrameLayout; private lateinit var top: LinearLayout; private lateinit var bottom: FrameLayout; private lateinit var pill: FrameLayout; private var nav: NavBar? = null
  val sheets = ArrayList<Sheet>(); var topInset = 0; var bottomInset = 0; var keyboard = 0; var front = false; private var locked = false
  val files = Browser(); private val tasks = TasksPage()
  private val tabs = listOf(HomePage(), files, tasks, ToolsPage(), SettingsPage()); var tab = 0; private val stack = ArrayList<Page>()
  val page get() = stack.lastOrNull() ?: tabs[tab]
  var pending: Pending? = null; set(v) { field = v; if (v != null) go(1) ; bars() }
  val topPad get() = topInset + dp(68); val bottomPad get() = bottomInset + dp(S.barHeight.v + 46)
  private var pickedImage: ((Uri) -> Unit)? = null; private var exitAt = 0L

  override fun onCreate(b: Bundle?) {
    super.onCreate(null); act = this; tab = if (S.barTabs.v shr S.startTab.v and 1 == 1) S.startTab.v else 1; locked = S.lock.v
    window.setDecorFitsSystemWindows(this); root = FrameLayout(this); setContentView(root)
    root.setOnApplyWindowInsetsListener { _, i ->
      @Suppress("DEPRECATION") val (t, n, k) = if (Build.VERSION.SDK_INT >= 30) i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { Triple(it.top, it.bottom, i.getInsets(WindowInsets.Type.ime()).bottom) } else i.systemWindowInsetBottom.let { Triple(i.systemWindowInsetTop, if (it > dp(120)) 0 else it, if (it > dp(120)) it else 0) }
      if (t != topInset || n != bottomInset || k != keyboard) { val moved = t != topInset || n != bottomInset; topInset = t; bottomInset = n; keyboard = k; sheets.toList().forEach { it.place() }; if (moved) rebuild() else host.setPadding(0, 0, 0, if (stack.isNotEmpty()) k else 0) }
      i
    }
    if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { onBack() }
    Tasks.watch(::progress); rebuild(); unlock(); if (Files.allowed()) load({ Trash.purge() }, {}); handle(intent)
  }
  private fun Window.setDecorFitsSystemWindows(a: Activity) { statusBarColor = 0; navigationBarColor = 0; if (Build.VERSION.SDK_INT >= 29) { isNavigationBarContrastEnforced = false }; if (Build.VERSION.SDK_INT >= 30) setDecorFitsSystemWindows(false) else @Suppress("DEPRECATION") { a.window.decorView.systemUiVisibility = 0x700 } }

  /** Buduje cały interfejs od nowa: po zmianie motywu, języka albo obrotu. */
  fun rebuild() {
    Look.update(resources.configuration); setLanguage(); sheets.toList().forEach { it.close() }; root.removeAllViews(); window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Look.bg))
    @Suppress("DEPRECATION") val l = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; @Suppress("DEPRECATION") window.decorView.run { systemUiVisibility = (if (Look.light) systemUiVisibility or l else systemUiVisibility and l.inv()) or 0x700 }
    if (Build.VERSION.SDK_INT >= 30) window.insetsController?.run { systemBarsBehavior = 2; if (S.fullscreen.v) hide(WindowInsets.Type.statusBars()) else show(WindowInsets.Type.statusBars()) }
    if (S.secure.v) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE); if (S.keepOn.v) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    scene = Backdrop(this); back = Backdrop(this); host = FrameLayout(this); overlay = FrameLayout(this)
    back.addView(Wall(this), -1, -1); back.addView(host, -1, -1); back.addView(Edge(this), box(-1, topInset + dp(66)))
    scene.addView(back, -1, -1); top = line().apply { setPadding(dp(12), topInset + dp(8), dp(12), 0); clipChildren = false; clipToPadding = false }; scene.addView(top, box(-1, -2)); scene.clipChildren = false
    pill = FrameLayout(this).apply { clipChildren = false }; scene.addView(pill, box(-1, -2, Gravity.BOTTOM)); bottom = FrameLayout(this).apply { clipChildren = false }; scene.addView(bottom, box(-1, dp(S.barHeight.v), Gravity.BOTTOM).apply { bottomMargin = bottomInset + dp(10) })
    root.addView(scene, -1, -1); root.addView(overlay, -1, -1); (tabs + stack).forEach { it.view = null }; attach(0); bars(); if (locked) cover()
    sensors(S.gTilt.v)
  }
  var demo: Backdrop? = null
  fun glassChanged() { demo?.panes?.forEach { it.renew() }; scene.panes.forEach { it.renew() }; back.panes.forEach { it.renew() } }

  private fun attach(dir: Int) {
    val p = page; val old = host.getChildAt(host.childCount - 1); val v = p.view ?: p.create().also { p.view = it }; if (old === v) { p.shown(); return }
    (v.parent as? ViewGroup)?.removeView(v); host.addView(v, -1, -1); p.shown(); v.translationX = 0f; v.alpha = 1f
    if (dir == 0 || S.motion.v == 0) { while (host.childCount > 1) host.removeViewAt(0); return }
    val w = root.width * 0.28f * dir; val s = Spring(1f, 300f, 34f, 0.004f) { v.translationX = w * it; v.alpha = (1 - it * 1.4f).coerceIn(0f, 1f); old?.translationX = -w * 0.6f * (1 - it); old?.alpha = it.coerceIn(0f, 1f); if (it == 0f) for (k in host.childCount - 1 downTo 0) if (host.getChildAt(k) !== page.view) host.removeViewAt(k) }
    v.translationX = w; v.alpha = 0f; s.go(0f)
  }
  fun go(t: Int) { val d = if (stack.isNotEmpty()) -1 else t.compareTo(tab); if (d == 0) { if (t == 1) files.home(); return }; stack.clear(); tab = t; hideKeyboard(); attach(d); bars() }
  fun push(p: Page) { hideKeyboard(); stack += p; attach(1); bars() }
  fun pop() { if (stack.isEmpty()) return; hideKeyboard(); stack.removeAt(stack.lastIndex); host.setPadding(0, 0, 0, 0); attach(-1); bars() }
  fun show(f: File) { if (tab != 1 || stack.isNotEmpty()) { stack.clear(); tab = 1; attach(1) }; if (f.isDirectory) files.open(f) else files.open(f.parentFile!!, f.path); bars() }
  @Deprecated("Deprecated in Java") override fun onBackPressed() = onBack()
  private fun onBack() {
    if (locked) return finish(); sheets.lastOrNull()?.let { return it.close() }; if (page.back()) return; if (stack.isNotEmpty()) return pop(); if (pending != null) { pending = null; return }
    val s = if (S.barTabs.v shr S.startTab.v and 1 == 1) S.startTab.v else 1; if (tab != s) return go(s); val now = System.currentTimeMillis(); if (S.exitTwice.v && now - exitAt > 2500) { exitAt = now; return toast(t("Wróć jeszcze raz, aby wyjść", "Go back again to exit")) }; finish()
  }

  /** Górne i dolne szkło bieżącego ekranu. */
  fun bars() {
    val p = page; top.removeAllViews(); val h = dp(48); fun round(i: String, n: String, f: () -> Unit) = Glass(this, back, dpf(24)).apply { addView(image(i, 21), -1, -1) }.button(n, click = f)
    if (stack.isNotEmpty() || p.canBack) top.addView(round(Ic.BACK, t("Wstecz", "Back")) { onBack() }, lp(h, h, r = 8))
    top.addView(Glass(this, back, dpf(24)).apply { addView(p.head() ?: label(p.title, 18, weight = 2).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), 0, dp(18), 0) }, -1, -1) }, lp(0, h, weight = 1f)); p.buttons().forEach { (i, n, f) -> top.addView(round(i, n, f), lp(h, h, 8)) }
    bottom.removeAllViews(); bottom.translationY = 0f; overlay.findViewWithTag<View>("kropla")?.let { overlay.removeView(it) }; nav = null; val wide = (minOf(root.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels, dp(560)) - dp(24)) * S.barWidth.v / 100; val foot = pending?.takeIf { p === files }?.let(::pendingBar) ?: p.footer()
    if (foot != null) bottom.addView(Glass(this, back, dpf(32)).apply { addView(foot, -1, -1) }, box(wide, -1, Gravity.CENTER)) else if (stack.isEmpty()) {
      val all = listOf(Triple(0, t("Start", "Home"), Ic.HOME), Triple(1, t("Pliki", "Files"), Ic.FOLDER), Triple(2, t("Zadania", "Tasks"), Ic.TASKS), Triple(3, t("Narzędzia", "Tools"), Ic.TOOLS), Triple(4, t("Ustawienia", "Settings"), Ic.SETTINGS)).filter { it.first == 1 || it.first == 4 || S.barTabs.v shr it.first and 1 == 1 }
      val n = NavBar(this, all, ::go); val g = Glass(this, back, dpf(32)).apply { addView(n, -1, -1) }; val l = line().apply { clipChildren = false; gravity = Gravity.CENTER }; val plus = p.plus; l.addView(g, lp(if (plus != null) wide - dp(S.barHeight.v + 8) else wide, -1)); plus?.let { f -> l.addView(Glass(this, back, dpf(32)).apply { addView(image(Ic.PLUS, 26, Look.accent), -1, -1) }.button(t("Dodaj", "Add"), click = f), lp(dp(S.barHeight.v), -1, 8)) }
      bottom.addView(l, -1, -1); val d = Glass(this, scene, dpf(60), true).apply { tag = "kropla"; visibility = View.INVISIBLE }; overlay.addView(d, 0, box(dp(80), dp(60))); n.drop = d; n.bar = Anchor(this, g).also { overlay.addView(it, 0, 0) }; nav = n; n.select(tab)
    }
    progress()
  }
  /** Położenie paska względem warstwy, w której porusza się kropla. */
  private class Anchor(m: Main, private val g: View) : View(m) { private val a = IntArray(2); private val b = IntArray(2); private fun loc() { g.getLocationInWindow(a); (parent as View).getLocationInWindow(b) }; override fun getX(): Float { loc(); return (a[0] - b[0]).toFloat() }; override fun getY(): Float { loc(); return (a[1] - b[1]).toFloat() + g.height / 2f } }
  private fun pendingBar(p: Pending) = line().apply { setPadding(dp(20), 0, dp(7), 0); addView(label(p.text, 14, weight = 1, lines = 2), lp(0, -2, weight = 1f)); addView(image(Ic.CLOSE, 20, Look.muted).apply { contentDescription = t("Anuluj", "Cancel") }.tap { pending = null }, lp(dp(44), dp(44)))
    addView(label(p.button, 14, Look.ink, 1).apply { gravity = Gravity.CENTER; setPadding(dp(18), 0, dp(18), 0); background = round(Look.accent, dpf(26)) }.tap { val d = files.folder ?: return@tap toast(t("Wejdź do folderu docelowego", "Open the target folder")); pending = null; p.go(d) }, lp(-2, dp(44), 4)) }
  private var lastY = 0
  fun scrolled(y: Int) { if (!S.barHide.v || nav == null) return; val d = y - lastY; lastY = y; if (kotlin.math.abs(d) > dp(3)) bottom.animate().translationY(if (d > 0 && y > dp(80)) dpf(S.barHeight.v + 60) else 0f).setInterpolator(EASE).setDuration(240).start() }

  /** Pływająca pigułka z postępem nad paskiem. */
  private fun progress() {
    val x = if (S.pill.v && page !== tasks) Tasks.live.firstOrNull { it.state == Task.State.RUN } ?: Tasks.live.firstOrNull() else null
    if (x == null) { pill.removeAllViews(); return }
    if (pill.childCount == 0) { (pill.layoutParams as FrameLayout.LayoutParams).bottomMargin = bottomInset + dp(S.barHeight.v + 20); pill.addView(Glass(this, back, dpf(26)).apply { addView(line().apply { setPadding(dp(16), 0, dp(6), 0); addView(Ring(this@Main), lp(dp(30), dp(30), r = 12)); addView(col(label("", 14, weight = 1), label("", 12, Look.muted)), lp(0, -2, weight = 1f)); addView(image(Ic.CLOSE, 18, Look.muted).apply { contentDescription = t("Anuluj", "Cancel") }.tap { Tasks.live.firstOrNull()?.let { t -> TasksPage.cancel(t) } }, lp(dp(44), dp(44))) }, -1, -1) }.button(t("Zadania", "Tasks")) { go(2) }, box(minOf(root.width - dp(24), dp(536)), dp(54), Gravity.CENTER_HORIZONTAL)) }
    val l = (pill.getChildAt(0) as ViewGroup).getChildAt(0) as ViewGroup; (l.getChildAt(0) as Ring).set(x.part, x.total == 0L); val c = l.getChildAt(1) as ViewGroup; (c.getChildAt(0) as TextView).text = x.title; (c.getChildAt(1) as TextView).text = TasksPage.status(x)
  }

  // Uprawnienia, blokada i intencje
  fun start(i: Intent) { try { startActivity(i) } catch (e: Exception) { toast(t("Brak aplikacji, która to otworzy", "No app can open this")) } }
  fun permission() { if (Build.VERSION.SDK_INT >= 30) { val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")); try { startActivity(i) } catch (e: Exception) { start(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } } else requestPermissions(arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE, android.Manifest.permission.READ_EXTERNAL_STORAGE), 1) }
  private var had = false
  override fun onResume() { super.onResume(); front = true; val ok = Files.allowed(); if (ok != had) { had = ok; if (ok && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2) }; page.shown(); sensors(S.gTilt.v) }
  override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) { super.onRequestPermissionsResult(c, p, r); page.shown() }
  override fun onPause() { super.onPause(); front = false; sensors(false) }
  override fun onStop() { super.onStop(); if (S.lock.v && pickedImage == null && !isChangingConfigurations) { locked = true; cover() } }
  override fun onStart() { super.onStart(); if (locked && ::root.isInitialized) unlock() }
  override fun onDestroy() { Tasks.unwatch(::progress); super.onDestroy() }
  private fun cover() { if (overlay.findViewWithTag<View>("blokada") == null) overlay.addView(col(image(Ic.LOCK, 40, Look.accent), label(t("Dotknij, aby odblokować", "Tap to unlock"), 16).apply { gravity = Gravity.CENTER; setPadding(0, dp(16), 0, 0) }).apply { tag = "blokada"; gravity = Gravity.CENTER; setBackgroundColor(Look.bg); setOnClickListener { unlock() } }, -1, -1) }
  private var asking = false
  private fun unlock() { if (!locked || asking) return; asking = true; cover(); auth { ok -> asking = false; if (ok) { locked = false; overlay.findViewWithTag<View>("blokada")?.let { overlay.removeView(it) } } } }
  fun auth(done: (Boolean) -> Unit) {
    val b = android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("FHhiver"); if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(0x80FF) else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
    b.build().authenticate(CancellationSignal(), mainExecutor, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) = done(true); override fun onAuthenticationError(c: Int, s: CharSequence?) { if (c == 14) toast(t("Ustaw najpierw blokadę ekranu w telefonie", "Set a screen lock first")); done(c == 14) } })
  }
  override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }
  private fun handle(i: Intent) {
    @Suppress("DEPRECATION") when (i.action) {
      "zadania" -> go(2); "pobrane" -> show(Files.downloads); "szukaj" -> { go(1); files.search() }
      Intent.ACTION_VIEW -> i.data?.let { u -> receive(listOf(u)) { files.tap(Files.item(it[0].path) ?: return@receive, true) } }
      Intent.ACTION_SEND -> i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { u -> receive(listOf(u)) { Pak.create(it, Files.downloads) } }
      Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { u -> receive(u) { Pak.create(it, Files.downloads) } }
    }
    i.action = null
  }
  /** Plik z innej aplikacji: prawdziwa ścieżka, a gdy jej nie ma, kopia w pamięci podręcznej. */
  private fun receive(u: List<Uri>, done: (List<File>) -> Unit) { load({ u.map(::resolve) }) { go(1); done(it) } }
  private fun resolve(u: Uri): File {
    if (u.scheme == "file") { val f = File(u.path!!).canonicalFile; if (f.path.startsWith(applicationInfo.dataDir)) throw IOException(t("Brak dostępu", "Access denied")); return f }
    runCatching { contentResolver.openFileDescriptor(u, "r")!!.use { p: ParcelFileDescriptor -> val f = File(Os.readlink("/proc/self/fd/${p.fd}").replace(Regex("^/mnt/(user/\\d+|pass_through/\\d+|media_rw)/"), "/storage/")); if (f.path.startsWith("/storage/") && f.canRead() && f.length() == p.statSize) return f } }
    val name = contentResolver.query(u, arrayOf("_display_name"), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: u.lastPathSegment ?: "plik"
    val f = File(Cache.dir(), name.substringAfterLast('/').map { if (it in "\\:*?\"<>|" || it < ' ') '_' else it }.joinToString("").let { if (it == ".." || it == "." || it.isEmpty()) "plik" else it }); (contentResolver.openInputStream(u) ?: throw IOException(t("Nie można odczytać pliku", "Cannot read the file"))).use { a -> f.outputStream().use { a.copyTo(it, 1 shl 16) } }; return f
  }
  fun pickImage(f: (Uri) -> Unit) { pickedImage = f; try { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 7) } catch (e: Exception) { pickedImage = null } }
  @Deprecated("Deprecated in Java") override fun onActivityResult(r: Int, c: Int, d: Intent?) { @Suppress("DEPRECATION") super.onActivityResult(r, c, d); if (r == 7) { val f = pickedImage; pickedImage = null; d?.data?.let { f?.invoke(it) } } }
  fun hideKeyboard() { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(window.decorView.windowToken, 0) }
  fun keyboard(v: View) { v.requestFocus(); getSystemService(InputMethodManager::class.java).showSoftInput(v, 0) }
  override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); root.post { rebuild() } }

  private fun sensors(on: Boolean) { val s = getSystemService(SensorManager::class.java) ?: return; s.unregisterListener(this); if (on && front && liveGlass) s.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { s.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) } }
  override fun onAccuracyChanged(s: Sensor?, a: Int) {}
  override fun onSensorChanged(e: SensorEvent) { val a = e.values[0] * 9f; if (kotlin.math.abs(a - Glass.tilt) > 2f) { Glass.tilt = a; (scene.panes + back.panes).forEach { it.invalidate() } } }
}

/** Miękkie przejście pod górnym paskiem, żeby napisy nie zlewały się z listą. */
class Edge(c: android.content.Context) : View(c) {
  private val p = android.graphics.Paint()
  override fun onSizeChanged(w: Int, h: Int, a: Int, b: Int) { p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(alpha(Look.bg, 0.85f), alpha(Look.bg, 0.55f), alpha(Look.bg, 0f)), null, android.graphics.Shader.TileMode.CLAMP) }
  override fun onDraw(c: android.graphics.Canvas) = c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
}
/** Pierścień postępu. */
class Ring(c: android.content.Context) : View(c) {
  private var v = 0f; private var spin = false; private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND }
  fun set(x: Float, unknown: Boolean = false) { v = x; spin = unknown; invalidate() }
  override fun onDraw(c: android.graphics.Canvas) {
    p.strokeWidth = width / 9f; val m = p.strokeWidth / 2; p.color = alpha(Look.text, 0.16f); c.drawArc(m, m, width - m, height - m, 0f, 360f, false, p); p.color = Look.accent
    c.drawArc(m, m, width - m, height - m, if (spin) android.os.SystemClock.uptimeMillis() % 1000 * 0.36f else -90f, if (spin) 80f else 360 * v, false, p); if (spin) postInvalidateDelayed(16)
  }
}
