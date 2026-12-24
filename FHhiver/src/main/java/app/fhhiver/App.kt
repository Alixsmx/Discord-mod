package app.fhhiver

import android.app.Application
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.Process
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

lateinit var app: App
val ui = Handler(Looper.getMainLooper())

private fun threads(name: String, priority: Int) = ThreadFactory { r -> Thread({ Process.setThreadPriority(priority); r.run() }, name) }
private val pool = Executors.newFixedThreadPool(4, threads("praca", Process.THREAD_PRIORITY_DEFAULT))

/** Praca w tle. Błąd trafia do [fail] w wątku interfejsu, zamiast wyłączać aplikację. */
fun <T> load(work: () -> T, fail: (Throwable) -> Unit = { toast(it.message ?: it.toString()) }, done: (T) -> Unit = {}) {
  pool.execute { try { val r = work(); ui.post { done(r) } } catch (e: Throwable) { ui.post { fail(e) } } }
}

/** Tekst w języku aplikacji: polski albo angielski. */
fun t(pl: String, en: String) = if (polish) pl else en
var polish = true; private set
fun setLanguage() { polish = when (S.language.v) { 1 -> true; 2 -> false; else -> Locale.getDefault().language == "pl" } }
val locale: Locale get() = if (polish) Locale("pl") else Locale.ENGLISH

/** 1 plik, 2 pliki, 5 plików. */
fun plural(n: Int, one: String, few: String, many: String) = "$n " + when { n == 1 -> one; n % 10 in 2..4 && n % 100 !in 12..14 -> few; else -> many }
fun items(n: Int) = if (polish) plural(n, "element", "elementy", "elementów") else if (n == 1) "1 item" else "$n items"
fun filesOf(n: Int) = if (polish) plural(n, "plik", "pliki", "plików") else if (n == 1) "1 file" else "$n files"

class App : Application() {
  override fun onCreate() {
    super.onCreate(); app = this
    S.prefs = getSharedPreferences("ustawienia", MODE_PRIVATE); setLanguage(); Look.update(resources.configuration)
    // Ostatni błąd zostaje w pliku, żeby dało się go wysłać z ekranu „O aplikacji”.
    val old = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { th, e -> runCatching { File(filesDir, "blad.txt").writeText(e.stackTraceToString().take(20000)) }; old?.uncaughtException(th, e) }
    load({ Cache.trim() })
  }
  override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); setLanguage(); Look.update(c) }
}

/** Pliki tymczasowe: podgląd z archiwów, listy dla silnika, miniatury. */
object Cache {
  val root get() = app.cacheDir
  val open by lazy { File(root, "otwarte").apply { mkdirs() } }
  val thumbs by lazy { File(root, "miniatury").apply { mkdirs() } }
  private val tmp by lazy { File(root, "robocze").apply { mkdirs() } }
  private var n = 0
  @Synchronized fun file(ext: String = "tmp") = File(tmp, "${System.currentTimeMillis().toString(36)}${n++}.$ext")
  fun dir() = File(open, "${System.currentTimeMillis().toString(36)}${synchronized(this) { n++ }}").apply { mkdirs() }
  fun size() = root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
  fun clear() { listOf(open, thumbs, tmp).forEach { d -> d.listFiles()?.forEach { it.deleteRecursively() } } }
  /** Przy starcie: wyrzuca resztki po poprzednim uruchomieniu, a miniatury przycina do 80 MB. */
  fun trim() {
    listOf(open, tmp).forEach { d -> d.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3_600_000 }?.forEach { it.deleteRecursively() } }
    var sum = 0L; thumbs.listFiles()?.sortedByDescending { it.lastModified() }?.forEach { sum += it.length(); if (sum > 80_000_000) it.delete() }
  }
}
