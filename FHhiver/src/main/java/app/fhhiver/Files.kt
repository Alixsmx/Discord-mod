package app.fhhiver

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import android.util.LruCache
import android.util.Size
import android.webkit.MimeTypeMap
import android.widget.ImageView
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Plik, folder albo element archiwum ([index] ≥ 0). */
class Item(val path: String, val dir: Boolean, val size: Long, val time: Long, val mode: Int = 0, val index: Int = -1, val locked: Boolean = false) {
  val name = path.trimEnd('/').substringAfterLast('/'); val ext = if (dir) "" else name.substringAfterLast('.', "").lowercase(); val kind = if (dir) Kind.DIR else Kind.of(name, ext); val file get() = File(path)
  var count = -1
}

enum class Kind(val pl: String, val en: String, val icon: String, val color: Int, vararg val ext: String) {
  DIR("Folder", "Folder", Ic.FOLDER, 0),
  ARCHIVE("Archiwa", "Archives", Ic.ARCHIVE, 0xFFFFB23E.toInt(), "zip", "7z", "rar", "tar", "gz", "xz", "bz2", "zst", "lz4", "br", "tgz", "txz", "tbz", "tbz2", "tzst", "lzma", "lz", "z", "cab", "arj", "lzh", "lha", "iso", "wim", "cpio", "rpm", "deb", "dmg", "xar", "jar", "zipx", "chm", "squashfs", "sfs", "vhd", "vhdx", "vmdk", "vdi", "qcow2", "img", "mtz", "cbz", "cbr", "cb7", "r00", "z01", "msi", "udf", "ova", "liz", "lz5"),
  IMAGE("Obrazy", "Images", Ic.IMAGE, 0xFF6FD3A8.toInt(), "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "dng"), VIDEO("Wideo", "Videos", Ic.VIDEO, 0xFFFF7A5C.toInt(), "mp4", "mkv", "webm", "avi", "mov", "3gp", "ts", "m4v", "flv", "wmv"),
  AUDIO("Muzyka", "Music", Ic.MUSIC, 0xFFFF7AC6.toInt(), "mp3", "m4a", "flac", "ogg", "opus", "wav", "aac", "amr", "wma", "mid"), DOC("Dokumenty", "Documents", Ic.TEXT, 0xFF86B8FF.toInt(), "pdf", "doc", "docx", "odt", "rtf", "xls", "xlsx", "ods", "ppt", "pptx", "odp", "epub", "mobi", "fb2"),
  APK("Aplikacje", "Apps", Ic.APK, 0xFF8EDB5E.toInt(), "apk", "apks", "xapk", "apkm"), TEXT("Tekst", "Text", Ic.CODE, 0xFFC58BFF.toInt(), "txt", "md", "json", "xml", "html", "htm", "css", "js", "ts", "kt", "java", "py", "c", "cpp", "h", "cs", "go", "rs", "sh", "bat", "ini", "cfg", "conf", "yml", "yaml", "toml", "log", "csv", "tsv", "srt", "vtt", "ass", "sql", "gradle", "properties", "env", "php", "rb", "lua", "svg"),
  OTHER("Inne", "Other", Ic.FILE, 0xFF9AA4B2.toInt());
  val title get() = t(pl, en)
  companion object {
    private val map = HashMap<String, Kind>().apply { Kind.entries.forEach { k -> k.ext.forEach { putIfAbsent(it, k) } } }; private val part = Regex("(?i).*\\.(\\d{3}|part\\d+\\.rar|r\\d\\d|z\\d\\d)$")
    fun of(name: String, ext: String) = map[ext] ?: if (part.matches(name)) ARCHIVE else OTHER
  }
}

object Files {
  val main: File get() = Environment.getExternalStorageDirectory()
  val downloads get() = File(main, "Download")
  class Disk(val name: String, val dir: File) { val total = dir.totalSpace; val free = dir.usableSpace }
  fun disks(): List<Disk> = app.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { v ->
    val d = if (v.isPrimary) main else if (android.os.Build.VERSION.SDK_INT >= 30) v.directory else v.uuid?.let { File("/storage/$it") }
    d?.takeIf { it.totalSpace > 0 }?.let { Disk(if (v.isPrimary) t("Pamięć telefonu", "Phone storage") else v.getDescription(app), it) } }
  fun allowed() = if (android.os.Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else app.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == 0

  /** Jedno wywołanie systemowe na plik zamiast trzech. */
  fun item(path: String): Item? = try { val s = Os.stat(path); Item(path, OsConstants.S_ISDIR(s.st_mode), s.st_size, s.st_mtime * 1000, s.st_mode) } catch (e: Exception) { null }
  fun list(dir: File, count: Boolean = false): List<Item> {
    val names = dir.list() ?: throw IOException(if (dir.exists()) t("Brak dostępu do folderu", "No access to this folder") else t("Folder nie istnieje", "The folder does not exist"))
    val base = dir.path.trimEnd('/') + "/"; return names.mapNotNull { n -> item(base + n)?.also { if (count && it.dir) it.count = File(it.path).list()?.size ?: -1 } }
  }
  private val coll: Collator by lazy { Collator.getInstance(locale).apply { strength = Collator.SECONDARY } }
  /** Porządek naturalny: „plik 2” przed „plik 10”. */
  fun compareNames(a: String, b: String): Int {
    var i = 0; var j = 0
    while (i < a.length && j < b.length) {
      if (a[i].isDigit() && b[j].isDigit()) {
        var x = i; while (x < a.length && a[x].isDigit()) x++; var y = j; while (y < b.length && b[y].isDigit()) y++
        val p = a.substring(i, x).trimStart('0'); val q = b.substring(j, y).trimStart('0'); val r = if (p.length != q.length) p.length - q.length else p.compareTo(q); if (r != 0) return r; i = x; j = y
      } else { if (a[i] != b[j]) { val r = if (a[i].code < 128 && b[j].code < 128) a[i].lowercaseChar().compareTo(b[j].lowercaseChar()) else coll.compare(a[i].toString(), b[j].toString()); if (r != 0) return r }; i++; j++ }
    }
    return (a.length - i).compareTo(b.length - j)
  }
  fun sort(l: List<Item>, by: Int, desc: Boolean): List<Item> {
    var c: Comparator<Item> = when (by) { 1 -> compareBy { it.time }; 2 -> compareBy { it.size }; 3 -> compareBy { it.ext }; else -> Comparator { a, b -> compareNames(a.name, b.name) } }
    if (by in 1..3) c = c.thenComparator { a, b -> compareNames(a.name, b.name) }; if (desc) c = c.reversed(); if (S.dirsFirst.v) c = compareByDescending<Item> { it.dir }.then(c); return l.sortedWith(c)
  }

  fun size(b: Long): String { val k = if (S.unit1024.v) 1024.0 else 1000.0; if (b < k) return "$b B"; var x = b / k; var i = 0; while (x >= k && i < 3) { x /= k; i++ }; return String.format(locale, if (x < 10) "%.2f %s" else if (x < 100) "%.1f %s" else "%.0f %s", x, arrayOf("KB", "MB", "GB", "TB")[i]) }
  fun date(ms: Long): String {
    if (ms <= 0) return ""; val now = System.currentTimeMillis(); val d = SimpleDateFormat("yyyyMMdd", locale); val hour = SimpleDateFormat("HH:mm", locale).format(Date(ms))
    if (S.dateRelative.v) when (d.format(Date(ms))) { d.format(Date(now)) -> return t("dziś", "today") + " $hour"; d.format(Date(now - 86_400_000)) -> return t("wczoraj", "yesterday") + " $hour" }
    return SimpleDateFormat(if (S.showTime.v) "d MMM yyyy, HH:mm" else "d MMM yyyy", locale).format(Date(ms))
  }
  fun rights(mode: Int) = "rwxrwxrwx".mapIndexed { i, c -> if (mode shr (8 - i) and 1 == 1) c else '-' }.joinToString("")
  fun time(s: Long) = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
  fun total(f: File): LongArray { val r = LongArray(3); f.walkBottomUp().forEach { if (it.isDirectory) r[2]++ else { r[0] += it.length(); r[1]++ } }; return r }

  fun free(dir: File, name: String): File { var f = File(dir, name); val dot = tail(name); val base = name.removeSuffix(dot); var i = 2; while (f.exists()) f = File(dir, "$base (${i++})$dot"); return f }
  private val double = Regex("(?i)\\.(tar\\.[a-z0-9]{1,4}|part\\d+\\.rar|(7z|zip)\\.\\d{3})$")
  /** Rozszerzenie razem z podwójnymi, np. „.tar.gz”. */
  fun tail(name: String): String = double.find(name)?.value ?: name.lastIndexOf('.').let { if (it > 0) name.substring(it) else "" }
  fun bad(name: String) = name.isBlank() || name == "." || name == ".." || name.any { it in "/\\:*?\"<>|" || it < ' ' }

  /** Kopiuje lub przenosi. [clash]: 1 zastąp, 2 pomiń, 3 zachowaj oba. */
  fun transfer(task: Task, src: List<File>, dir: File, move: Boolean, clash: Int) {
    src.forEach { if (it.isDirectory && (dir.path + "/").startsWith(it.path + "/")) throw IOException(t("Nie można skopiować folderu do niego samego", "A folder cannot be copied into itself")) }
    val rename = move && src.all { Os.stat(it.path).st_dev == Os.stat(dir.path).st_dev }
    if (!rename) { task.total = src.sumOf { total(it)[0] }; if (task.total > dir.usableSpace) throw IOException(t("Za mało miejsca: potrzeba ", "Not enough space: needs ") + size(task.total)) }
    fun one(s: File, to: File) {
      task.check(); task.name = s.name; var d = to
      if (s.path == d.path) { if (move) return; d = free(d.parentFile!!, d.name) }
      if (d.exists() && !(s.isDirectory && d.isDirectory)) when (clash) { 2 -> { task.done += if (rename) 0 else total(s)[0]; return }; 3 -> d = free(d.parentFile!!, d.name); else -> if (d.isDirectory) throw IOException(t("Folder o tej nazwie już istnieje: ", "A folder with this name exists: ") + d.name) }
      if (rename && !d.isDirectory && s.renameTo(d)) return
      if (s.isDirectory) { d.mkdirs(); s.listFiles()?.forEach { one(it, File(d, it.name)) }; d.setLastModified(s.lastModified()); if (move) s.delete() } else { copy(task, s, d); if (move && !s.delete()) throw IOException(t("Nie można usunąć: ", "Cannot delete: ") + s.name) }
    }
    src.forEach { one(it, File(dir, it.name)) }
  }
  /** Zapis do pliku tymczasowego i podmiana na końcu: przerwane kopiowanie nie niszczy starego pliku. */
  fun copy(task: Task, s: File, d: File) {
    val tmp = File(d.parentFile, ".${d.name}.fhtmp")
    try {
      FileInputStream(s).channel.use { i -> FileOutputStream(tmp).channel.use { o -> var p = 0L; val n = i.size(); while (p < n) { task.check(); val k = i.transferTo(p, 4L shl 20, o); if (k <= 0) break; p += k; task.done += k }; if (p != n) throw IOException(t("Przerwane kopiowanie: ", "Copy interrupted: ") + s.name) } }
      tmp.setLastModified(s.lastModified()); if (!tmp.renameTo(d)) throw IOException(t("Nie można zapisać: ", "Cannot write: ") + d.name)
    } finally { tmp.delete() }
  }
  fun delete(task: Task, l: List<File>) { task.total = 0; l.forEach { r -> r.walkBottomUp().onEnter { !java.nio.file.Files.isSymbolicLink(it.toPath()) }.forEach { task.check(); task.name = it.name; if (!it.delete() && it.exists()) throw IOException(t("Nie można usunąć: ", "Cannot delete: ") + it.name) } } }
  fun scan(paths: List<String>) = android.media.MediaScannerConnection.scanFile(app, paths.toTypedArray(), null, null)

  /** Pliki danego rodzaju z indeksu systemu; działa od razu, bez przeglądania pamięci. */
  fun find(kind: Kind?, limit: Int = 5000, minSize: Long = 0, recent: Boolean = false): List<Item> {
    val out = ArrayList<Item>(); val col = arrayOf(MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.SIZE, MediaStore.Files.FileColumns.DATE_MODIFIED); var where = "${MediaStore.Files.FileColumns.SIZE} > ?"
    if (kind != null) where += " AND (" + kind.ext.joinToString(" OR ") { "_data LIKE '%.$it'" } + (if (kind == Kind.ARCHIVE) " OR _data LIKE '%.7z.001' OR _data LIKE '%.zip.001'" else "") + ")"
    app.contentResolver.query(MediaStore.Files.getContentUri("external"), col, where, arrayOf("$minSize"), if (minSize > 0) "_size DESC" else "date_modified DESC")?.use { c ->
      while (c.moveToNext() && out.size < limit) { val p = c.getString(0) ?: continue; if (p.contains("/.") || recent && p.contains("/Android/")) continue; val it = Item(p, false, c.getLong(1), c.getLong(2) * 1000); if (it.file.isFile) out += it } }
    return out
  }

  fun uri(f: File): Uri = FileProvider.getUriForFile(app, "app.fhhiver.pliki", f)
  fun mime(name: String) = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
  fun share(l: List<File>) { val u = ArrayList(l.filter { it.isFile }.map(::uri)); if (u.isEmpty()) return toast(t("Folderów nie da się wysłać. Najpierw je spakuj.", "Folders cannot be shared. Compress them first."))
    val i = if (u.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, u[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, u)
    i.type = if (l.size == 1) mime(l[0].name) else "*/*"; i.clipData = android.content.ClipData.newRawUri("", u[0]).apply { u.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }; act.start(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) }
  fun external(f: File) = act.start(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri(f), mime(f.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))

  // Ulubione i ostatnie: ścieżki w kolejnych liniach
  fun lines(o: Opt<String>) = o.v.split('\n').filter { it.isNotEmpty() }
  fun star(p: String) { val l = lines(S.favorites); S.favorites.v = (if (p in l) l - p else l + p).joinToString("\n") }
  fun visited(p: String) { if (S.keepRecent.v && !p.startsWith(app.cacheDir.path)) S.recent.v = (listOf(p) + (lines(S.recent) - p)).take(30).joinToString("\n") }
}

/** Kosz: ukryty folder na tym samym nośniku, więc przeniesienie jest natychmiastowe. */
object Trash {
  class Entry(val file: File, val from: String, val time: Long, val size: Long)
  private fun root(f: File) = File(Files.disks().map { it.dir }.filter { (f.path + "/").startsWith(it.path + "/") }.maxByOrNull { it.path.length } ?: Files.main, ".FHhiver/Kosz")
  private fun index(d: File) = runCatching { JSONObject(File(d, "spis.json").readText()) }.getOrDefault(JSONObject())
  @Synchronized fun put(l: List<File>) = l.groupBy(::root).forEach { (d, fs) ->
    if (!d.isDirectory && !d.mkdirs()) throw IOException(t("Nie można utworzyć kosza", "Cannot create the trash")); runCatching { File(d.parentFile, ".nomedia").createNewFile() }; val j = index(d)
    try { fs.forEach { f -> val id = System.nanoTime().toString(36); val size = Files.total(f)[0]; if (!f.renameTo(File(d, id))) throw IOException(t("Nie można przenieść do kosza: ", "Cannot move to trash: ") + f.name); j.put(id, JSONArray(listOf(f.path, System.currentTimeMillis(), size))) } } finally { File(d, "spis.json").writeText(j.toString()) } }
  @Synchronized fun list() = Files.disks().map { File(it.dir, ".FHhiver/Kosz") }.filter { it.isDirectory }.flatMap { d -> val j = index(d); j.keys().asSequence().mapNotNull { k -> val a = j.getJSONArray(k); File(d, k).takeIf { it.exists() }?.let { Entry(it, a.getString(0), a.getLong(1), a.getLong(2)) } }.toList() }.sortedByDescending { it.time }
  fun restore(e: Entry) { val to = File(e.from); to.parentFile!!.mkdirs(); val f = if (to.exists()) Files.free(to.parentFile!!, to.name) else to; if (!e.file.renameTo(f)) throw IOException(t("Nie można przywrócić: ", "Cannot restore: ") + to.name); forget(e); Files.scan(listOf(f.path)) }
  fun drop(e: Entry) { e.file.deleteRecursively(); forget(e) }
  @Synchronized private fun forget(e: Entry) { val d = e.file.parentFile!!; val j = index(d); j.remove(e.file.name); File(d, "spis.json").writeText(j.toString()) }
  fun purge() { if (S.trashDays.v > 0) list().filter { System.currentTimeMillis() - it.time > S.trashDays.v * 86_400_000L }.forEach(::drop) }
}

/** Miniatury: pamięć, potem dysk, na końcu dekodowanie; najpierw to, co widać teraz. */
object Thumbs {
  private val mem = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount }
  private val queue = object : LinkedBlockingDeque<Runnable>() { override fun offer(e: Runnable) = super.offerFirst(e) }
  private val pool = ThreadPoolExecutor(3, 3, 5, TimeUnit.SECONDS, queue).apply { allowCoreThreadTimeOut(true) }
  private val failed = HashSet<String>()
  fun can(i: Item) = S.thumbs.v && i.index < 0 && when (i.kind) { Kind.IMAGE -> true; Kind.VIDEO -> S.thumbVideo.v; Kind.APK -> S.thumbApk.v && i.ext == "apk"; Kind.AUDIO -> S.thumbAudio.v; Kind.DOC -> S.thumbPdf.v && i.ext == "pdf"; else -> false }
  private fun key(i: Item) = "${i.path}|${i.time}|${i.size}"
  fun get(i: Item): Bitmap? = mem[key(i)]
  fun load(i: Item, wanted: () -> Boolean, done: (Bitmap) -> Unit) {
    val k = key(i); if (k in failed) return
    pool.execute {
      if (!wanted()) return@execute
      val f = File(Cache.thumbs, Integer.toHexString(k.hashCode()) + k.length); val b = runCatching { BitmapFactory.decodeFile(f.path) ?: make(i)?.also { x -> FileOutputStream(f).use { x.compress(if (i.kind == Kind.APK) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 82, it) } } }.getOrNull()
      if (b != null) { mem.put(k, b); ui.post { done(b) } } else ui.post { failed += k }
    }
  }
  private fun make(i: Item): Bitmap? { val s = Size(320, 320); return when (i.kind) {
    Kind.IMAGE -> ThumbnailUtils.createImageThumbnail(i.file, s, null); Kind.VIDEO -> ThumbnailUtils.createVideoThumbnail(i.file, s, null); Kind.AUDIO -> ThumbnailUtils.createAudioThumbnail(i.file, s, null); Kind.APK -> apk(i.file)
    else -> android.os.ParcelFileDescriptor.open(i.file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> android.graphics.pdf.PdfRenderer(fd).use { r -> r.openPage(0).use { p -> Bitmap.createBitmap(240, 240 * p.height / p.width, Bitmap.Config.ARGB_8888).apply { eraseColor(-1); p.render(this, null, null, 1) } } } } } }
  private fun apk(f: File) = app.packageManager.getPackageArchiveInfo(f.path, 0)?.applicationInfo?.run { sourceDir = f.path; publicSourceDir = f.path; val d = loadIcon(app.packageManager); Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, 144, 144); d.draw(android.graphics.Canvas(it)) } }
  fun into(v: ImageView, i: Item) { v.tag = i; load(i, { v.tag === i }) { if (v.tag === i) v.setImageBitmap(it) } }
}
