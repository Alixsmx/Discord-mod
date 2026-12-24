package app.fhhiver

import android.widget.EditText
import android.widget.TextView
import java.io.File

/** Działania na archiwach: otwieranie, hasła, rozpakowywanie i pakowanie. */
object Pak {
  private val known = LinkedHashSet<String>()
  private fun passwords() = known.toList().asReversed() + Vault.all().values
  private fun askPassword(name: String, wrong: Boolean, go: (String) -> Unit) = Sheet(t("Archiwum z hasłem", "Password required")) {
    note(name); if (wrong) note(t("Złe hasło. Spróbuj ponownie.", "Wrong password. Try again."), Look.danger); val e = field(t("Hasło", "Password"), secret = true); val keep = Toggle(S.savePass.v); row(Ic.KEY, t("Zapamiętaj hasło", "Remember password"), end = keep) { S.savePass.v = !S.savePass.v; keep.set(S.savePass.v) }
    button(t("Dalej", "Continue")) { val p = e.text.toString(); if (p.isNotEmpty()) { close(); go(p) } }; e.post { act.keyboard(e) }
  }
  private fun remember(name: String, p: String) { known += p; if (S.savePass.v) load({ Vault.add(name, p) }, {}) }

  /** Otwiera archiwum; najpierw próbuje bez hasła, potem zapisanych, a na końcu pyta. */
  fun open(f: File, pass: String? = null, done: (Arc) -> Unit) {
    val ring = if (pass == null) Sheet(null) { note(t("Otwieranie: ", "Opening: ") + f.name); put(android.widget.FrameLayout(act).apply { addView(Ring(act).apply { set(0f, true) }, box(dp(40), dp(40), 1)); setPadding(0, dp(6), 0, dp(14)) }) } else null
    var off = false; ring?.onClose = { off = true }
    load({ if (pass != null) Zip7.open(f, pass) else try { Zip7.open(f) } catch (e: PasswordError) { passwords().firstNotNullOfOrNull { p -> try { Zip7.open(f, p) } catch (x: PasswordError) { null } } ?: throw e } },
      { e -> if (!off) { ring?.close(); if (e is PasswordError) askPassword(f.name, pass != null) { open(f, it, done) } else ask(t("Nie można otworzyć", "Cannot open"), e.message ?: "", "OK") {} } }) { a -> if (!off) { ring?.close(); if (a.password.isNotEmpty() && pass != null) remember(f.name, a.password); Files.visited(f.path); done(a) } }
  }
  /** Pilnuje, żeby przed rozpakowaniem hasło było poprawne. */
  private fun ready(a: Arc, wrong: Boolean = false, go: () -> Unit) {
    if (!a.locked) return go(); load({ if (Zip7.passwordOk(a)) true else { val old = a.password; passwords().any { a.password = it; Zip7.passwordOk(a) }.also { if (!it) a.password = old } } }) { ok -> if (ok) go() else askPassword(a.file.name, wrong) { p -> a.password = p; load({ Zip7.passwordOk(a) }) { good -> if (good) { remember(a.file.name, p); go() } else ready(a, true, go) } } }
  }
  private fun base(f: File) = f.name.removeSuffix(Files.tail(f.name)).ifEmpty { f.name }
  private fun home(f: File) = S.outDir.v.takeIf { it.isNotEmpty() }?.let(::File) ?: f.parentFile!!.let { if (it.path.startsWith(app.cacheDir.path)) Files.downloads else it }

  fun extractFile(f: File, now: Boolean = false) = open(f) { if (now) extract(it, null, "", smart(it)) else extractSheet(it, null, "") }
  private fun smart(a: Arc) = home(a.file).let { if (S.smart.v && !a.single) Files.free(it, base(a.file)) else it }
  fun extractMany(l: List<File>) { if (l.size == 1) return extractFile(l[0]); fun next(i: Int) { if (i < l.size) open(l[i]) { extract(it, null, "", smart(it)); next(i + 1) } }; next(0) }
  fun extractSheet(a: Arc, l: List<Item>?, at: String) = Sheet(t("Rozpakuj", "Extract")) {
    val h = home(a.file); note(a.file.name + "\n" + (if (l == null) filesOf(a.items.count { !it.dir }) + ", " + Files.size(a.items.sumOf { it.size }) else a.pick(l).let { filesOf(it.count { x -> !x.dir }) + ", " + Files.size(it.sumOf { x -> x.size }) }))
    row(Ic.UNPACK, t("Tutaj", "Here"), h.path) { close(); extract(a, l, at, h) }; row(Ic.NEW_FOLDER, t("Do nowego folderu", "To a new folder"), base(a.file)) { close(); extract(a, l, at, Files.free(h, base(a.file))) }
    row(Ic.FOLDER, t("Wybierz folder…", "Choose a folder…")) { close(); act.pending = Pending(t("Rozpakuj: ", "Extract: ") + a.file.name, t("Tutaj", "Here")) { extract(a, l, at, it) } }; gap(); toggle(Ic.TRASH, t("Usuń archiwum po rozpakowaniu", "Delete the archive afterwards"), S.dropArchive); toggle(Ic.OPEN, t("Pokaż folder po rozpakowaniu", "Show the folder afterwards"), S.openAfter)
  }
  private fun extract(a: Arc, l: List<Item>?, at: String, to: File) = ready(a) {
    val sel = l?.let(a::pick); val all = sel ?: a.items; val cut = if (at.isEmpty()) 0 else at.length + 1
    load({ if (!to.exists()) 0 else all.count { !it.dir && File(to, it.path.drop(cut)).exists() } }) { n -> clash(n) { how ->
      val need = all.sumOf { it.size }; if (need > (generateSequence(to) { it.parentFile }.first { it.exists() }).usableSpace) return@clash toast(t("Za mało miejsca: potrzeba ", "Not enough space: needs ") + Files.size(need))
      val open = S.openAfter.v; val drop = S.dropArchive.v && l == null; Tasks.add(Task(t("Rozpakowywanie: ", "Extracting: ") + a.file.name, Ic.UNPACK, to, { if (open && act.front && act.page === act.files && (act.files.folder != null || l == null)) act.show(to) else act.files.refresh() }) { t -> Zip7.extract(t, a, sel, at, to, how); if (drop) volumes(a.file).let { if (S.trash.v) Trash.put(it) else Files.delete(t, it) }; Files.scan(all.filter { !it.dir }.take(2000).map { File(to, it.path.drop(cut)).path }) }) } }
  }
  /** Wszystkie części archiwum dzielonego. */
  private fun volumes(f: File): List<File> { val m = Regex("(?i)(.*)(\\.part\\d+\\.rar|\\.\\d{3})$").matchEntire(f.name) ?: return listOf(f); val rx = Regex(Regex.escape(m.groupValues[1]) + if (m.groupValues[2].startsWith(".part", true)) "\\.part\\d+\\.rar" else "\\.\\d{3}", RegexOption.IGNORE_CASE); return f.parentFile!!.listFiles()!!.filter { rx.matches(it.name) } }
  /** Jedno pytanie o wszystkie pliki o tych samych nazwach. */
  fun clash(n: Int, go: (Int) -> Unit) { if (n == 0) return go(1); if (S.clash.v > 0) return go(S.clash.v); Sheet(t("Te pliki już istnieją: ", "Files already exist: ") + n) { row(Ic.COPY, t("Zachowaj oba", "Keep both"), t("Nowe dostaną numer w nazwie", "New files get a number")) { close(); go(3) }; row(Ic.REFRESH, t("Zastąp", "Replace"), tint = Look.danger) { close(); go(1) }; row(Ic.NEXT, t("Pomiń", "Skip")) { close(); go(2) } } }
  fun paste(f: List<File>, d: File, move: Boolean) = load({ f.count { s -> val x = File(d, s.name); x.exists() && x.path != s.path } }) { n -> clash(n) { how -> Tasks.add(Task((if (move) t("Przenoszenie: ", "Moving: ") else t("Kopiowanie: ", "Copying: ")) + if (f.size == 1) f[0].name else items(f.size), if (move) Ic.CUT else Ic.COPY, d, { act.files.refresh() }) { t -> Files.transfer(t, f, d, move, how); Files.scan(f.flatMap { listOf(it.path, File(d, it.name).path) }) }) } }

  /** Otwiera plik ze środka archiwum. */
  fun view(a: Arc, i: Item) = ready(a) { val d = Cache.dir(); Tasks.add(Task(t("Otwieranie: ", "Opening: ") + i.name, Ic.EYE) { t -> Zip7.extract(t, a, listOf(i), i.path.substringBeforeLast('/', ""), d, 1); ui.post { val x = Files.item(File(d, i.name).path) ?: return@post toast(t("Nie udało się otworzyć pliku", "Could not open the file")); if (x.kind == Kind.ARCHIVE) act.files.archive(x.file) else View2.open(x, listOf(x), a, i) } }) }
  fun test(a: Arc) = ready(a) { Tasks.add(Task(t("Testowanie: ", "Testing: ") + a.file.name, Ic.TEST) { t -> Zip7.test(t, a); ui.post { ask(t("Archiwum jest poprawne", "The archive is fine"), a.file.name + "\n" + filesOf(a.items.count { !it.dir }), "OK") {} } }) }
  fun info(a: Arc) = Sheet(a.file.name) { val n = a.items.sumOf { it.size }; val p = a.file.length(); listOf(t("Format", "Format") to a.type, t("Metoda", "Method") to (a.info["Method"] ?: a.method.firstOrNull { it.isNotEmpty() } ?: "—"), t("Pliki", "Files") to "${a.items.count { !it.dir }}", t("Rozmiar", "Size") to Files.size(n), t("Po spakowaniu", "Packed") to Files.size(p), t("Oszczędność", "Saved") to (if (n > 0) "${((1 - p.toDouble() / n) * 100).toInt().coerceAtLeast(0)}%" else "—"), t("Hasło", "Password") to if (a.locked || a.password.isNotEmpty()) t("tak", "yes") else t("nie", "no"), t("Archiwum ciągłe", "Solid") to if (a.info["Solid"] == "+") t("tak", "yes") else t("nie", "no")).forEach { row(null, it.first, value = it.second) }; a.info["Comment"]?.takeIf { it.isNotBlank() }?.let { section(t("Komentarz", "Comment")); note(it) } }
  fun addTo(src: List<File>) = load({ Files.find(Kind.ARCHIVE, 200).filter { it.ext in setOf("zip", "7z", "tar", "wim") } }) { l -> Sheet(t("Dodaj do archiwum", "Add to archive")) { if (l.isEmpty()) note(t("Nie ma archiwów, które można edytować.", "No editable archives found.")); l.take(40).forEach { i -> row(Ic.ARCHIVE, i.name, i.file.parent) { close(); open(i.file) { a -> if (!a.editable) toast(t("Tego archiwum nie da się edytować", "This archive cannot be edited")) else ready(a) { act.files.edit(a, t("Dodawanie do ", "Adding to ") + i.name, Ic.PLUS) { Zip7.add(it, a, "", src) } } } } } } }

  private val methods = mapOf("7z" to listOf("LZMA2", "LZMA", "ZSTD", "FLZMA2", "PPMd", "BZip2", "Brotli", "LZ4", "Deflate"), "zip" to listOf("Deflate", "Deflate64", "LZMA", "BZip2", "ZSTD", "PPMd"))
  private val dicts = listOf("", "1m", "4m", "16m", "32m", "64m", "128m", "256m"); private val words = listOf("", "16", "32", "64", "128", "256")
  private val volumes = listOf("" to "—", "10m" to "10 MB · Discord", "50m" to "50 MB · Nitro Basic", "100m" to "100 MB", "500m" to "500 MB · Nitro", "1g" to "1 GB", "4095m" to "4 GB · FAT32")
  /** Panel tworzenia archiwum. Wybory zapamiętują się do następnego razu. */
  fun create(src: List<File>, dir: File, name: String = if (src.size == 1) (if (src[0].isDirectory) src[0].name else base(src[0])) else src[0].parentFile?.name?.takeIf { it != "0" } ?: "archiwum") {
    var pass = ""; var title = S.nameTemplate.v.replace("{nazwa}", name).replace("{data}", java.text.SimpleDateFormat("yyyy-MM-dd", locale).format(java.util.Date())).replace("{godzina}", java.text.SimpleDateFormat("HH-mm", locale).format(java.util.Date())); var separate = false
    Sheet(t("Nowe archiwum", "New archive")) {
      val f = Zip7.formats.getOrElse(S.format.v) { "7z" }; val crypt = f == "7z" || f == "zip"; val ms = methods[f]; val m = ms?.getOrElse(S.method.v) { ms[0] } ?: ""
      field(t("Nazwa", "Name"), title) { title = it }; gap(); chips(Zip7.formats, S.format.v) { S.format.v = it; S.method.v = 0; again() }
      if (Zip7.one(f)) note(t("Ten format pakuje każdy plik osobno.", "This format packs each file separately."))
      if (f != "tar" && f != "wim") slider(t("Kompresja", "Compression"), S.level, 0, 9, show = { arrayOf(t("bez kompresji", "store"), t("najszybsza", "fastest"), t("szybka", "fast"), t("szybka", "fast"), t("normalna", "normal"), t("normalna", "normal"), t("dobra", "good"), t("wysoka", "high"), t("wysoka", "high"), t("ultra", "ultra"))[it] + " · $it" })
      if (crypt) { gap(); field(t("Hasło (opcjonalnie)", "Password (optional)"), pass, true) { pass = it }; row(Ic.DICE, t("Wylosuj mocne hasło", "Generate a strong password")) { val r = java.security.SecureRandom(); pass = (1..18).map { "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789!#%+"[r.nextInt(60)] }.joinToString(""); Clip.text(pass); again() }; if (f == "7z") toggle(Ic.EYE_OFF, t("Ukryj też nazwy plików", "Encrypt file names"), S.nameCrypt) else choice(Ic.LOCK, t("Szyfrowanie", "Encryption"), S.zipCrypt, listOf("AES-256", "AES-128", "ZipCrypto")) }
      if (!Zip7.one(f)) { gap(); val names = volumes.map { it.second }; val own = volumes.none { it.first == S.volume.v }; lateinit var r: android.view.View; r = row(Ic.SPLIT, t("Podziel na części", "Split into parts"), value = if (own) S.volume.v else volumes.first { it.first == S.volume.v }.second) { Sheet(t("Rozmiar części", "Part size")) { fun set(s: String, n: String) { S.volume.v = s; r.findViewWithTag<TextView>("value").text = n; close() }; names.forEachIndexed { i, n -> row(null, if (i == 0) t("Nie dziel", "Do not split") else n) { set(volumes[i].first, n) } }; val e: EditText = field(t("Własny, np. 25 MB", "Custom, e.g. 25 MB")); button(t("Ustaw", "Set")) { Regex("(?i)^\\s*(\\d{1,6})\\s*([kmg])?b?\\s*$").find(e.text)?.let { if (it.groupValues[1].toInt() > 0) set(it.groupValues[1] + it.groupValues[2].lowercase().ifEmpty { "m" }, e.text.toString()) else null } ?: toast(t("Wpisz liczbę i jednostkę, np. 25 MB", "Enter a number and unit, e.g. 25 MB")) } } } }
      if (src.size > 1 && !Zip7.one(f)) { val x = Toggle(separate); row(Ic.LAYERS, t("Osobne archiwum dla każdego", "Separate archive for each"), end = x) { separate = !separate; x.set(separate) } }; toggle(Ic.TRASH, t("Usuń pliki po spakowaniu", "Delete files afterwards"), S.dropSource); toggle(Ic.TEST, t("Sprawdź archiwum po spakowaniu", "Test the archive afterwards"), S.testAfter)
      if (ms != null) { section(t("Zaawansowane", "Advanced")); choice(Ic.CPU, t("Metoda", "Method"), S.method, ms) { again() }; if (m in listOf("LZMA2", "LZMA", "FLZMA2", "PPMd")) choice(Ic.BOOK, t("Słownik", "Dictionary"), S.dict, dicts.map { it.ifEmpty { "auto" }.uppercase() }); if (m in listOf("LZMA2", "LZMA", "Deflate", "Deflate64")) choice(Ic.TEXT, t("Słowo", "Word size"), S.word, words.map { it.ifEmpty { "auto" } }); if (f == "7z") toggle(Ic.MERGE, t("Archiwum ciągłe", "Solid archive"), S.solid, t("Mniejszy plik, ale wolniejsze wyjmowanie pojedynczych plików", "Smaller, but slower to extract single files")) }
      pinned(t("Utwórz archiwum", "Create archive")) {
        if (Files.bad(title.trim())) return@pinned toast(t("Niedozwolona nazwa", "Invalid name")); if (f == "zip" && pass.any { it.code > 126 }) return@pinned toast(t("ZIP obsługuje tylko hasła bez polskich znaków. Wybierz 7z.", "ZIP supports ASCII passwords only")); close(); val one = Zip7.one(f)
        val list = if (one) src.flatMap { if (it.isDirectory) it.walkTopDown().filter { x -> x.isFile }.toList() else listOf(it) } else src; if (list.isEmpty()) return@pinned toast(t("Brak plików do spakowania", "Nothing to pack"))
        val jobs = if (one || separate) list.map { listOf(it) to (if (one) it.name else base(it)) } else listOf(list to title.trim()); val pw = if (crypt) pass else ""; if (pw.isNotEmpty()) remember(title, pw); val drop = S.dropSource.v; val check = S.testAfter.v; val vol = if (one) "" else S.volume.v
        Tasks.add(Task(t("Pakowanie: ", "Packing: ") + if (jobs.size == 1) jobs[0].second + ".$f" else items(jobs.size), Ic.ARCHIVE, dir, { act.files.refresh() }) { task ->
          for ((s, n) in jobs) { var out = Files.free(dir, "$n.$f"); if (vol.isNotEmpty()) { var k = 2; while (File(out.path + ".001").exists()) out = File(dir, "$n (${k++}).$f") }; Zip7.pack(task, Pack(out, f, S.level.v, m, dicts[S.dict.v], words[S.word.v], S.solid.v, pw, S.nameCrypt.v, vol), s)
            val made = if (vol.isEmpty()) out else File(out.path + ".001"); if (check || drop) Zip7.test(task, Zip7.open(made, pw)); Files.scan(listOf(made.path)) }
          if (drop) { if (S.trash.v) Trash.put(src) else Files.delete(task, src) } })
      }
    }
  }
}
