package app.fhhiver

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import kotlin.concurrent.thread

class PasswordError(s: String) : IOException(s)

/** Otwarte archiwum: lista elementów i drzewo folderów. */
class Arc(val file: File, val info: Map<String, String>, val items: List<Item>, val packed: LongArray, val crc: Array<String>, val method: Array<String>, var password: String) {
  val tar = Zip7.isTar(file.name); val type get() = if (tar) "tar." + file.extension else info["Type"] ?: "?"; val locked = items.any { it.locked }
  val editable = !tar && info["Type"] in setOf("7z", "zip", "tar", "wim") && !file.name.matches(Regex(".*\\.\\d{3}$"))
  private val tree = HashMap<String, LinkedHashMap<String, Item>>()
  init {
    fun put(i: Item) { val p = i.path; val up = p.substringBeforeLast('/', ""); val m = tree.getOrPut(up) { LinkedHashMap() }; val old = m[i.name]; if (old == null || old.index < 0) m[i.name] = i; if (up.isNotEmpty() && tree[up.substringBeforeLast('/', "")]?.containsKey(up.substringAfterLast('/')) != true) put(Item(up, true, 0, i.time)) }
    items.forEach(::put)
  }
  fun list(p: String): List<Item> = tree[p]?.values?.map { if (it.dir) { it.count = tree[it.path]?.size ?: 0 }; it } ?: emptyList()
  fun has(p: String) = p.isEmpty() || tree.containsKey(p)
  /** Numery wybranych elementów razem z zawartością folderów. */
  fun pick(l: List<Item>): List<Item> { val files = l.map { it.path }.toHashSet(); val dirs = l.filter { it.dir }.map { it.path + "/" }; return items.filter { i -> i.path in files || dirs.any { i.path.startsWith(it) } } }
  val single get() = tree[""]?.size == 1
}

/** Pakowanie: wszystko, co wybiera się w panelu. */
class Pack(val out: File, val format: String, val level: Int, val method: String, val dict: String, val word: String, val solid: Boolean, val password: String, val hideNames: Boolean, val volume: String)

/** Silnik 7-Zip (osobny program, więc jego błąd nie wyłącza aplikacji). */
object Zip7 {
  val bin by lazy { File(app.applicationInfo.nativeLibraryDir, "lib7zz.so").path }
  private val tarName = Regex("(?i).*\\.(tar\\.(gz|xz|bz2|zst|lz4|br|lz|lzma|z|liz|lz5)|tgz|tpz|txz|tbz2?|tzst|tlz4?|taz)$"); private val pid = Regex("pid=(\\d+)")
  fun isTar(n: String) = tarName.matches(n)
  val formats = listOf("7z", "zip", "tar", "tar.gz", "tar.xz", "tar.zst", "tar.bz2", "tar.lz4", "tar.br", "wim", "gz", "xz", "zst", "bz2", "lz4", "br")
  private val types = mapOf("gz" to "gzip", "zst" to "zstd", "bz2" to "bzip2", "br" to "brotli")
  fun one(f: String) = f in listOf("gz", "xz", "zst", "bz2", "lz4", "br")

  class Run(vararg a: String, val dir: File? = null, val env: Map<String, String> = emptyMap()) { val args = a.toList() }
  private fun start(r: Run, merge: Boolean): Process = ProcessBuilder(listOf(bin) + r.args).directory(r.dir ?: app.cacheDir).redirectErrorStream(merge).apply { environment().putAll(r.env); charset()?.let { environment()["FH_CP"] = it.path } }.start()
  /** Uruchamia silnik; [feed] to program, którego wynik płynie potokiem na wejście [r] (tar.gz i podobne). */
  fun run(task: Task?, r: Run, feed: Run? = null, entry: (String) -> Unit = {}): List<String> {
    val log = java.util.Collections.synchronizedList(ArrayList<String>()); val list = ArrayList<Process>()
    fun line(s: String) { when { s.startsWith('\u0001') -> task?.apply { val p = s.substring(1).split('\t'); val n = p[0].split('/'); if (n.size == 2) { done = n[0].toLongOrNull() ?: done; total = n[1].toLongOrNull() ?: total }; p.getOrNull(2)?.takeIf { it.isNotEmpty() }?.let { name = it } }; s.startsWith('\u0002') -> entry(s); s.isNotBlank() && log.size < 400 -> log += s } }
    try {
      val b = start(r, true); list += b; var err: Thread? = null; var pump: Thread? = null; var a: Process? = null
      if (feed == null) runCatching { b.outputStream.close() } else {
        a = start(feed, false).also { list += it; it.outputStream.close() }; val x = a
        err = thread { runCatching { x.errorStream.bufferedReader().forEachLine(::line) } }
        pump = thread { runCatching { b.outputStream.use { o -> val buf = ByteArray(1 shl 16); while (true) { val n = x.inputStream.read(buf); if (n < 0) break; o.write(buf, 0, n) } } }; runCatching { x.inputStream.close() } }
      }
      task?.attach(list.mapNotNull { pid.find(it.toString())?.groupValues?.get(1)?.toInt() }) { list.forEach { it.destroyForcibly() } }
      b.inputStream.bufferedReader().forEachLine(::line); val code = b.waitFor(); pump?.join(); err?.join(); val first = a?.waitFor() ?: 0; task?.detach(); task?.check()
      if (code > 1 || first > 1) throw explain(log); return log
    } finally { list.forEach { it.destroyForcibly() } }
  }
  private fun explain(l: List<String>): IOException {
    val s = l.joinToString("\n"); fun has(x: String) = s.contains(x, true)
    if (has("Wrong password") || has("encrypted archive")) return PasswordError(t("Złe hasło", "Wrong password"))
    return IOException(when { has("No space left") || has("not enough space") -> t("Za mało miejsca w pamięci", "Not enough storage space"); has("CRC Failed") -> t("Błąd CRC: plik w archiwum jest uszkodzony", "CRC error: a file in the archive is damaged"); has("Unexpected end") -> t("Archiwum jest niepełne (ucięte)", "The archive is truncated")
      has("Missing volume") || has("volume was not found") -> t("Brakuje części archiwum", "A volume is missing"); has("Unsupported Method") -> t("Nieobsługiwana metoda kompresji", "Unsupported compression method"); has("Can't allocate") || has("memory") && has("ERROR") -> t("Za mało pamięci RAM. Zmniejsz słownik lub poziom.", "Out of memory. Lower the dictionary or level.")
      has("Data Error") || has("Headers Error") -> t("Uszkodzone dane w archiwum", "Damaged data in the archive"); has("Is not archive") || has("Cannot open the file") -> t("To nie jest obsługiwane archiwum", "This is not a supported archive"); has("denied") || has("not permitted") -> t("Brak dostępu do plików", "File access denied")
      else -> l.lastOrNull { it.contains("ERROR") } ?: l.lastOrNull() ?: t("Nieznany błąd silnika", "Unknown engine error") })
  }
  private fun unpackTar(f: File, pass: String) = Run("x", "-so", "-bsp2", "-p$pass", "--", f.path)

  fun open(f: File, pass: String = "", task: Task? = null): Arc {
    if (!f.canRead()) throw IOException(t("Nie można odczytać pliku", "Cannot read the file"))
    val items = ArrayList<Item>(); val packed = ArrayList<Long>(); val crc = ArrayList<String>(); val method = ArrayList<String>(); var fail: IOException? = null; var log = emptyList<String>()
    val e = { s: String -> val p = s.split('\t', limit = 8); if (p.size == 8) { items += Item(p[7].trimEnd('/'), 'D' in p[0], p[2].toLongOrNull() ?: 0, (p[4].toLongOrNull() ?: 0) * 1000, index = p[1].toInt(), locked = 'E' in p[0]); packed += p[3].toLongOrNull() ?: 0; crc += p[5]; method += p[6].replace(Regex("  +"), " ") } }
    try { log = if (isTar(f.name)) run(task, Run("l", "-slt", "-si", "-ttar", "-bsp0"), unpackTar(f, pass), e) else run(task, Run("l", "-slt", "-p$pass", "--", f.path), entry = e) } catch (x: IOException) { fail = x }
    if (fail != null && (fail is PasswordError || items.isEmpty())) throw fail
    val info = HashMap<String, String>(); log.forEach { l -> l.indexOf(" = ").let { if (it > 0) info[l.substring(0, it)] = l.substring(it + 3) } }
    return Arc(f, info, items, packed.toLongArray(), crc.toTypedArray(), method.toTypedArray(), pass)
  }
  private fun select(l: List<Item>?) = if (l == null) emptyMap() else Cache.file("sel").let { f -> val b = ByteBuffer.allocate(l.size * 4).order(ByteOrder.LITTLE_ENDIAN); l.map { it.index }.filter { it >= 0 }.sorted().forEach { b.putInt(it) }; f.writeBytes(b.array().copyOf(b.position())); mapOf("FH_SEL" to f.path) }
  /** Rozpakowuje całość ([l] = null) lub wybrane elementy; [base] to otwarty folder, który obcinamy ze ścieżek. */
  fun extract(task: Task?, a: Arc, l: List<Item>?, base: String, to: File, clash: Int) {
    if (l != null && l.isEmpty()) return; to.mkdirs(); val env = select(l) + if (base.isEmpty()) emptyMap() else mapOf("FH_BASE" to base); val mode = when (clash) { 2 -> "-aos"; 3 -> "-aou"; else -> "-aoa" }; val mt = threads()
    if (a.tar) run(task, Run("x", "-y", "-si", "-ttar", mode, "-bso0", "-bsp0", "-o${to.path}", env = env), unpackTar(a.file, a.password)) else run(task, Run("x", "-y", mode, "-bso0", "-bsp1", mt, "-p${a.password}", "-o${to.path}", "--", a.file.path, env = env))
  }
  fun test(task: Task?, a: Arc, l: List<Item>? = null) { if (a.tar) run(task, Run("t", "-si", "-ttar", "-bso0", "-bsp0"), unpackTar(a.file, a.password)) else run(task, Run("t", "-bso0", "-bsp1", "-p${a.password}", "--", a.file.path, env = select(l))) }
  /** Sprawdza hasło na najmniejszym zaszyfrowanym pliku. */
  fun passwordOk(a: Arc): Boolean { val i = a.items.filter { it.locked && !it.dir }.minByOrNull { it.size } ?: return true; return try { test(null, a, listOf(i)); true } catch (e: PasswordError) { false } catch (e: IOException) { true } }
  private fun listFile(l: List<String>) = "@" + Cache.file("lst").apply { writeText(l.joinToString("\n")) }.path
  private fun threads() = if (S.threads.v == 0) "-mmt=on" else "-mmt=${S.threads.v}"

  fun pack(task: Task, p: Pack, src: List<File>) {
    p.out.parentFile!!.mkdirs(); val files = listFile(src.map { it.path }); val tarred = p.format.startsWith("tar."); val f = p.format.removePrefix("tar."); val a = arrayListOf("a", "-t" + (types[f] ?: f), "-y", "-bso0", threads(), "-mmemuse=p${S.memory.v}")
    if (f != "tar" && f != "wim") a += "-mx=${p.level}"
    if (f == "7z" || f == "zip") {
      if (p.method.isNotEmpty() && p.level > 0) a += if (f == "7z") "-m0=${p.method}" else "-mm=${p.method}"
      if (p.dict.isNotEmpty() && p.level > 0 && p.method in listOf("LZMA2", "LZMA", "FLZMA2", "PPMd")) a += (if (p.method == "PPMd") "-mmem=" else "-md=") + p.dict; if (p.word.isNotEmpty() && p.level > 0 && p.method in listOf("LZMA2", "LZMA", "Deflate", "Deflate64")) a += "-mfb=${p.word}"
      if (f == "7z") a += if (p.solid) "-ms=on" else "-ms=off"
      if (p.password.isNotEmpty()) { a += "-p${p.password}"; if (f == "7z" && p.hideNames) a += "-mhe=on"; if (f == "zip") a += "-mem=" + listOf("AES256", "AES128", "ZipCrypto")[S.zipCrypt.v] }
    }
    if (p.volume.isNotEmpty()) a += "-v${p.volume}"
    val before = p.out.parentFile!!.list()?.toHashSet() ?: hashSetOf()
    try {
      if (tarred) { task.total = src.sumOf { Files.total(it)[0] }; run(task, Run(*(a + listOf("-bsp0", "-si" + p.out.name.substringBeforeLast('.').removeSuffix(".tar") + ".tar", "--", p.out.path)).toTypedArray()), Run("a", "-ttar", "-so", "-an", "-bsp2", "-scsUTF-8", files)) }
      else run(task, Run(*(a + listOf("-bsp1", "-scsUTF-8", p.out.path, files)).toTypedArray()))
    } catch (e: Throwable) { p.out.parentFile!!.listFiles()?.filter { it.name !in before && it.name.startsWith(p.out.name) }?.forEach { it.delete() }; throw e }
  }
  /** Dodaje pliki do folderu [base] w archiwum (przez katalog z dowiązaniami). */
  fun add(task: Task, a: Arc, base: String, src: List<File>) {
    val stage = Cache.dir()
    try { val d = File(stage, base).apply { mkdirs() }; src.forEach { android.system.Os.symlink(it.path, File(d, it.name).path) }; val top = if (base.isEmpty()) src.map { it.name } else listOf(base.substringBefore('/')); run(task, edit(a, "a", listFile(top), stage)) } finally { stage.walkBottomUp().onEnter { !java.nio.file.Files.isSymbolicLink(it.toPath()) }.forEach { it.delete() } }
  }
  private fun edit(a: Arc, cmd: String, names: String, dir: File? = null, env: Map<String, String> = emptyMap()): Run {
    val x = arrayListOf(cmd, "-t" + a.info["Type"], "-y", "-bso0", "-bsp1", threads(), "-scsUTF-8"); if (cmd == "a" && a.info["Type"] in listOf("7z", "zip")) x += "-mx=${S.level.v}"; if (a.password.isNotEmpty()) { x += "-p${a.password}"; if (cmd == "a" && a.info["Type"] == "zip") x += "-mem=AES256" }
    return Run(*(x + listOf(a.file.path) + if (names.isEmpty()) emptyList() else listOf(names)).toTypedArray(), dir = dir, env = env)
  }
  fun remove(task: Task, a: Arc, l: List<Item>) { run(task, edit(a, "d", "", env = select(a.pick(l)))) }
  fun rename(task: Task, a: Arc, i: Item, name: String) { val to = i.path.substringBeforeLast('/', "").let { if (it.isEmpty()) name else "$it/$name" }; run(task, edit(a, "rn", listFile(listOf(i.path, to)))) }
  fun hash(task: Task, f: File): List<Pair<String, String>> { val r = ArrayList<Pair<String, String>>(); run(task, Run("h", "-bsp1", "-scrc*", "--", f.path)).forEach { l -> Regex("^(\\S+)\\s+for data:\\s+([0-9a-fA-F-]+)").find(l)?.let { r += it.groupValues[1] to it.groupValues[2].lowercase() } }; return r }
  fun bench(task: Task, n: Int): Triple<Long, Long, Long>? { val l = run(task, Run("b", "1", "-mmt=$n", "-md=23")); val avr = l.lastOrNull { it.startsWith("Avr:") }?.split(Regex("[\\s|]+"))?.drop(1)?.mapNotNull { it.toLongOrNull() } ?: return null; val tot = l.lastOrNull { it.startsWith("Tot:") }?.split(Regex("\\s+"))?.mapNotNull { it.toLongOrNull() }?.lastOrNull() ?: 0; return if (avr.size >= 8) Triple(avr[3], avr[7], tot) else Triple(0, 0, tot) }

  // Kodowanie nazw w starych archiwach
  val charsets = listOf("auto", "CP852", "windows-1250", "CP437", "windows-1251", "Shift_JIS", "GBK", "EUC-KR", "Big5", "ISO-8859-1")
  private const val CP852 = "\u00c7\u00fc\u00e9\u00e2\u00e4\u016f\u0107\u00e7\u0142\u00eb\u0150\u0151\u00ee\u0179\u00c4\u0106\u00c9\u0139\u013a\u00f4\u00f6\u013d\u013e\u015a\u015b\u00d6\u00dc\u0164\u0165\u0141\u00d7\u010d\u00e1\u00ed\u00f3\u00fa\u0104\u0105\u017d\u017e\u0118\u0119\u00ac\u017a\u010c\u015f\u00ab\u00bb\u2591\u2592\u2593\u2502\u2524\u00c1\u00c2\u011a\u015e\u2563\u2551\u2557\u255d\u017b\u017c\u2510\u2514\u2534\u252c\u251c\u2500\u253c\u0102\u0103\u255a\u2554\u2569\u2566\u2560\u2550\u256c\u00a4\u0111\u0110\u010e\u00cb\u010f\u0147\u00cd\u00ce\u011b\u2518\u250c\u2588\u2584\u0162\u016e\u2580\u00d3\u00df\u00d4\u0143\u0144\u0148\u0160\u0161\u0154\u00da\u0155\u0170\u00fd\u00dd\u0163\u00b4\u00ad\u02dd\u02db\u02c7\u02d8\u00a7\u00f7\u00b8\u00b0\u00a8\u02d9\u0171\u0158\u0159\u25a0\u00a0"
  private const val CP437 = "\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8\u00ef\u00ee\u00ec\u00c4\u00c5\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00a2\u00a3\u00a5\u20a7\u0192\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u2310\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb\u2591\u2592\u2593\u2502\u2524\u2561\u2562\u2556\u2555\u2563\u2551\u2557\u255d\u255c\u255b\u2510\u2514\u2534\u252c\u251c\u2500\u253c\u255e\u255f\u255a\u2554\u2569\u2566\u2560\u2550\u256c\u2567\u2568\u2564\u2565\u2559\u2558\u2552\u2553\u256b\u256a\u2518\u250c\u2588\u2584\u258c\u2590\u2580\u03b1\u00df\u0393\u03c0\u03a3\u03c3\u00b5\u03c4\u03a6\u0398\u03a9\u03b4\u221e\u03c6\u03b5\u2229\u2261\u00b1\u2265\u2264\u2320\u2321\u00f7\u2248\u00b0\u2219\u00b7\u221a\u207f\u00b2\u25a0\u00a0"
  @Synchronized private fun charset(): File? {
    val n = if (S.charset.v == "auto") (if (polish || java.util.Locale.getDefault().language in listOf("pl", "cs", "sk", "hu", "hr", "sl", "ro")) "CP852" else "CP437") else S.charset.v; val f = File(app.filesDir, "kod-$n.tab"); if (f.length() == 65792L) return f
    val b = ByteBuffer.allocate(65792).order(ByteOrder.LITTLE_ENDIAN); val fixed = if (n == "CP852") CP852 else if (n == "CP437") CP437 else null
    if (fixed != null) fixed.forEach { b.putShort(it.code.toShort()) } else {
      val d = runCatching { Charset.forName(n).newDecoder() }.getOrNull() ?: return null; fun ch(x: ByteArray) = runCatching { d.decode(ByteBuffer.wrap(x)) }.getOrNull()?.takeIf { it.length == 1 }?.get(0)?.code ?: 0
      for (i in 128..255) b.putShort(ch(byteArrayOf(i.toByte())).toShort()); for (i in 128..255) for (j in 0..255) b.putShort((if (j < 0x30) 0 else ch(byteArrayOf(i.toByte(), j.toByte()))).toShort())
    }
    f.writeBytes(b.array()); return f
  }
}

/** Zapisane hasła, zaszyfrowane kluczem z Android Keystore. */
object Vault {
  private val f get() = File(app.filesDir, "hasla.bin")
  private fun key(): javax.crypto.SecretKey { val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }; return ks.getKey("hasla", null) as? javax.crypto.SecretKey ?: javax.crypto.KeyGenerator.getInstance("AES", "AndroidKeyStore").run { init(android.security.keystore.KeyGenParameterSpec.Builder("hasla", 3).setBlockModes("GCM").setEncryptionPaddings("NoPadding").build()); generateKey() } }
  private fun cipher() = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
  /** Etykieta → hasło. */
  @Synchronized fun all(): LinkedHashMap<String, String> = runCatching { val b = f.readBytes(); val c = cipher(); c.init(2, key(), javax.crypto.spec.GCMParameterSpec(128, b, 0, 12)); val j = JSONObject(String(c.doFinal(b, 12, b.size - 12))); LinkedHashMap<String, String>().apply { j.keys().forEach { put(it, j.getString(it)) } } }.getOrDefault(LinkedHashMap())
  @Synchronized fun save(m: Map<String, String>) { val c = cipher(); c.init(1, key()); f.writeBytes(c.iv + c.doFinal(JSONObject(m).toString().toByteArray())) }
  fun add(name: String, pass: String) { if (pass.isNotEmpty()) all().let { if (pass !in it.values) { it[name] = pass; save(it) } } }
}
