package app.fhhiver

import android.content.SharedPreferences
import org.json.JSONObject

/** Jedno ustawienie: klucz, wartość domyślna i szybka kopia w pamięci. */
class Opt<T : Any>(val key: String, val def: T) {
  private var cached: T? = null
  init { S.all += this }
  @Suppress("UNCHECKED_CAST")
  var v: T
    get() = cached ?: (S.prefs.run {
      when (def) { is Boolean -> getBoolean(key, def); is Int -> getInt(key, def); is Long -> getLong(key, def); else -> getString(key, def as String)!! }
    } as T).also { cached = it }
    set(x) {
      cached = x
      S.prefs.edit().apply { when (x) { is Boolean -> putBoolean(key, x); is Int -> putInt(key, x); is Long -> putLong(key, x); else -> putString(key, x as String) } }.apply()
    }
  fun drop() { cached = null }
}

object S {
  lateinit var prefs: SharedPreferences
  val all = ArrayList<Opt<*>>()

  // Wygląd
  val base = Opt("base", 1)            // tło: patrz Look.bases
  val auto = Opt("auto", false)        // dzień i noc z systemem
  val dayBase = Opt("dayBase", 5)
  val ownBase = Opt("ownBase", 0xFF101828.toInt())
  val accent = Opt("accent", 0xFFFFB23E.toInt())
  val dynamic = Opt("dynamic", false)
  val glow = Opt("glow", 60)
  val glowStyle = Opt("glowStyle", 1)
  val glowMove = Opt("glowMove", false)
  val wall = Opt("wall", "")
  val wallBlur = Opt("wallBlur", 0)
  val wallDim = Opt("wallDim", 45)
  val font = Opt("font", 0)
  val textSize = Opt("textSize", 100)
  val textBold = Opt("textBold", false)
  val corner = Opt("corner", 22)
  val iconStyle = Opt("iconStyle", 0)
  val iconLine = Opt("iconLine", 20)   // grubość linii ikon × 10
  val folderColor = Opt("folderColor", 0) // 0: akcent
  val motion = Opt("motion", 100)
  val haptics = Opt("haptics", 1)
  val fullscreen = Opt("fullscreen", false)

  // Liquid Glass
  val glass = Opt("glass", true)
  val gBlur = Opt("gBlur", 8)
  val gBend = Opt("gBend", 24)
  val gDepth = Opt("gDepth", 24)
  val gPrism = Opt("gPrism", 60)
  val gColor = Opt("gColor", 150)
  val gTint = Opt("gTint", 34)
  val gAccent = Opt("gAccent", 0)
  val gRim = Opt("gRim", 60)
  val gAngle = Opt("gAngle", 45)
  val gGrain = Opt("gGrain", 4)
  val gShade = Opt("gShade", 35)
  val gShadow = Opt("gShadow", 45)
  val gTouch = Opt("gTouch", 60)
  val gElastic = Opt("gElastic", 60)
  val gTilt = Opt("gTilt", false)
  val gDrop = Opt("gDrop", true)

  // Pasek i ekrany
  val barLabels = Opt("barLabels", true)
  val barHeight = Opt("barHeight", 62)
  val barWidth = Opt("barWidth", 100)
  val barHide = Opt("barHide", false)
  val barTabs = Opt("barTabs", 0b11111)
  val startTab = Opt("startTab", 0)
  val homeParts = Opt("homeParts", 0b111111)
  val keepOn = Opt("keepOn", false)
  val exitTwice = Opt("exitTwice", true)

  // Pliki
  val view = Opt("view", 0)            // 0 lista, 1 zwarta, 2 siatka, 3 galeria
  val columns = Opt("columns", 3)
  val rowSize = Opt("rowSize", 100)
  val sort = Opt("sort", 0)            // 0 nazwa, 1 data, 2 rozmiar, 3 typ
  val sortDesc = Opt("sortDesc", false)
  val dirsFirst = Opt("dirsFirst", true)
  val ownSort = Opt("ownSort", true)   // osobne sortowanie i widok folderów
  val hidden = Opt("hidden", false)
  val showExt = Opt("showExt", true)
  val showSize = Opt("showSize", true)
  val showDate = Opt("showDate", true)
  val showTime = Opt("showTime", true)
  val showCount = Opt("showCount", true)
  val showRights = Opt("showRights", false)
  val dateRelative = Opt("dateRelative", true)
  val unit1024 = Opt("unit1024", true)
  val thumbs = Opt("thumbs", true)
  val thumbVideo = Opt("thumbVideo", true)
  val thumbApk = Opt("thumbApk", true)
  val thumbAudio = Opt("thumbAudio", true)
  val thumbPdf = Opt("thumbPdf", true)
  val fastScroll = Opt("fastScroll", true)
  val upItem = Opt("upItem", false)
  val lines2 = Opt("lines2", false)
  val holdAction = Opt("holdAction", 0) // 0 zaznacz, 1 menu
  val startDir = Opt("startDir", "")
  val lastDir = Opt("lastDir", true)
  val lastPath = Opt("lastPath", "")
  val trash = Opt("trash", true)
  val trashDays = Opt("trashDays", 30)
  val askDelete = Opt("askDelete", true)
  val favorites = Opt("favorites", "")
  val recent = Opt("recent", "")
  val keepRecent = Opt("keepRecent", true)

  // Archiwa
  val tapArchive = Opt("tapArchive", 0)   // 0 otwórz, 1 zapytaj, 2 rozpakuj od razu
  val smart = Opt("smart", true)
  val outDir = Opt("outDir", "")          // pusty: obok archiwum
  val dropArchive = Opt("dropArchive", false)
  val openAfter = Opt("openAfter", true)
  val clash = Opt("clash", 0)             // 0 pytaj, 1 zastąp, 2 pomiń, 3 zachowaj oba
  val format = Opt("format", 0)
  val level = Opt("level", 5)
  val method = Opt("method", 0)
  val dict = Opt("dict", 0)
  val word = Opt("word", 0)
  val solid = Opt("solid", true)
  val threads = Opt("threads", 0)
  val memory = Opt("memory", 60)          // % pamięci telefonu dla kompresji
  val nameCrypt = Opt("nameCrypt", true)
  val zipCrypt = Opt("zipCrypt", 0)       // 0 AES-256, 1 AES-128, 2 ZipCrypto
  val testAfter = Opt("testAfter", false)
  val dropSource = Opt("dropSource", false)
  val charset = Opt("charset", "auto")
  val savePass = Opt("savePass", true)
  val volume = Opt("volume", "")
  val nameTemplate = Opt("nameTemplate", "{nazwa}")

  // Zadania
  val parallel = Opt("parallel", 2)
  val awake = Opt("awake", true)
  val notifyDone = Opt("notifyDone", true)
  val buzzDone = Opt("buzzDone", true)
  val askCancel = Opt("askCancel", false)
  val pill = Opt("pill", true)

  // Prywatność i system
  val lock = Opt("lock", false)
  val secure = Opt("secure", false)
  val language = Opt("language", 0)
  val editSize = Opt("editSize", 14)
  val editWrap = Opt("editWrap", true)
  val editNumbers = Opt("editNumbers", true)
  val editColors = Opt("editColors", true)
  val total = Opt("total", 0L)            // ile bajtów przetworzyła aplikacja

  /** Tego nie przenosimy w kopii ustawień: ścieżki i historia dotyczą tego telefonu. */
  private val local = setOf("wall", "lastPath", "recent", "total", "startDir", "outDir", "favorites")

  fun export() = JSONObject().apply { put("fhhiver", 1); all.filter { it.key !in local && it.v != it.def }.forEach { put(it.key, it.v) } }.toString(1)
  /** Wczytuje tylko znane klucze i tylko z właściwym typem; zwraca liczbę zmienionych ustawień. */
  fun import(text: String): Int {
    val j = JSONObject(text); require(j.optInt("fhhiver") == 1) { t("To nie jest kopia ustawień FHhiver", "This is not a FHhiver settings backup") }
    var n = 0; reset(keepLocal = true)
    for (o in all) if (o.key !in local && j.has(o.key)) if (set(o, j.get(o.key))) n++
    return n
  }
  @Suppress("UNCHECKED_CAST")
  fun set(o: Opt<*>, x: Any): Boolean {
    when (val d = o.def) {
      is Boolean -> (o as Opt<Boolean>).v = x as? Boolean ?: return false
      is Int -> (o as Opt<Int>).v = (x as? Number)?.toInt() ?: return false
      is Long -> (o as Opt<Long>).v = (x as? Number)?.toLong() ?: return false
      else -> (o as Opt<String>).v = x as? String ?: return false.also { d.hashCode() }
    }
    return true
  }
  fun reset(keepLocal: Boolean = false) { prefs.edit().apply { all.filter { !keepLocal || it.key !in local }.forEach { remove(it.key); it.drop() } }.apply() }
}
