package app.fhhiver

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.*
import android.text.InputType
import android.text.Spannable
import android.text.style.ForegroundColorSpan
import android.view.*
import android.widget.*
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.nio.charset.Charset

object View2 {
  fun open(i: Item, list: List<Item>, a: Arc? = null, from: Item? = null) = when {
    i.kind == Kind.IMAGE && i.ext != "dng" -> { val l = list.filter { it.kind == Kind.IMAGE }; act.push(ImagePage(l, l.indexOfFirst { it.path == i.path }.coerceAtLeast(0))) }
    i.kind == Kind.TEXT || i.size < 200_000 && i.ext.isEmpty() -> act.push(TextPage(i.file, a, from)); i.kind == Kind.APK -> apk(i.file); else -> Files.external(i.file) }
  /** Zwykły APK otwiera instalator systemu, a paczkę z częściami instaluje sesja. */
  private fun apk(f: File) = Sheet(f.name) {
    val p = app.packageManager.getPackageArchiveInfo(f.path, 0); if (p != null) note(p.packageName + "\n" + t("Wersja ", "Version ") + p.versionName + "\n" + Files.size(f.length())) else note(t("Paczka z częściami aplikacji", "Split app package") + "\n" + Files.size(f.length()))
    button(t("Zainstaluj", "Install")) { close(); if (f.extension.equals("apk", true)) act.start(Intent(Intent.ACTION_VIEW).setDataAndType(Files.uri(f), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) else split(f) }; gap(); row(Ic.EYE, t("Zajrzyj do środka", "Look inside")) { close(); act.go(1); act.files.archive(f) }
  }
  private fun split(f: File) { if (!app.packageManager.canRequestPackageInstalls()) return act.start(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + app.packageName)))
    Tasks.add(Task(t("Instalowanie: ", "Installing: ") + f.name, Ic.APK) { task -> val a = Zip7.open(f); val l = a.items.filter { it.ext == "apk" }; if (l.isEmpty()) throw java.io.IOException(t("Brak plików APK w paczce", "No APK files inside")); val d = Cache.dir(); Zip7.extract(task, a, l, "", d, 1)
      val pi = app.packageManager.packageInstaller; val id = pi.createSession(android.content.pm.PackageInstaller.SessionParams(1)); pi.openSession(id).use { s -> l.forEachIndexed { n, x -> val src = File(d, x.path); s.openWrite("$n.apk", 0, src.length()).use { o -> src.inputStream().use { it.copyTo(o, 1 shl 16) }; s.fsync(o) } }; s.commit(android.app.PendingIntent.getBroadcast(app, id, Intent(app, Installed::class.java), android.app.PendingIntent.FLAG_MUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT).intentSender) }; d.deleteRecursively() }) }
}
class Installed : android.content.BroadcastReceiver() { override fun onReceive(c: android.content.Context, i: Intent) { @Suppress("DEPRECATION") when (val s = i.getIntExtra("android.content.pm.extra.STATUS", 1)) { -1 -> i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { act.start(it) }; 0 -> toast(t("Aplikacja zainstalowana", "App installed")); else -> toast(t("Nie zainstalowano: ", "Not installed: ") + (i.getStringExtra("android.content.pm.extra.STATUS_MESSAGE") ?: s)) } } }

/** Zdjęcie z powiększaniem dwoma palcami i podwójnym stuknięciem. */
@SuppressLint("ViewConstructor")
class Zoom : ImageView(act) {
  private val m = Matrix(); private var fit = 1f; private var z = 1f; private var px = 0f; private var py = 0f; private var drag = false
  private val pinch = ScaleGestureDetector(act, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(d: ScaleGestureDetector): Boolean { zoom(d.scaleFactor, d.focusX, d.focusY); return true } })
  private val taps = GestureDetector(act, object : GestureDetector.SimpleOnGestureListener() { override fun onDoubleTap(e: MotionEvent): Boolean { val from = z; val to = if (z > 1.1f) 1f else 2.6f; Spring(from, 260f, 32f, 0.004f) { zoom(it / z, e.x, e.y) }.go(to); return true } })
  init { scaleType = ScaleType.MATRIX }
  fun reset() { val d = drawable ?: return; if (width == 0 || d.intrinsicWidth <= 0) return; fit = minOf(width / d.intrinsicWidth.toFloat(), height / d.intrinsicHeight.toFloat()); z = 1f; m.setScale(fit, fit); m.postTranslate((width - d.intrinsicWidth * fit) / 2, (height - d.intrinsicHeight * fit) / 2); imageMatrix = m }
  override fun onSizeChanged(w: Int, h: Int, a: Int, b: Int) { super.onSizeChanged(w, h, a, b); reset() }
  private fun zoom(k: Float, x: Float, y: Float) { val n = (z * k).coerceIn(1f, 12f); m.postScale(n / z, n / z, x, y); z = n; keep() }
  private fun keep() { val d = drawable ?: return; val r = RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat()); m.mapRect(r); fun fix(a: Float, b: Float, s: Int) = if (b - a <= s) (s - b - a) / 2 else if (a > 0) -a else if (b < s) s - b else 0f
    m.postTranslate(fix(r.left, r.right, width), fix(r.top, r.bottom, height)); imageMatrix = m }
  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(e: MotionEvent): Boolean { taps.onTouchEvent(e); pinch.onTouchEvent(e); parent.requestDisallowInterceptTouchEvent(z > 1.02f || e.pointerCount > 1)
    when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { px = e.x; py = e.y; drag = true }; MotionEvent.ACTION_MOVE -> if (drag && e.pointerCount == 1 && z > 1.02f) { m.postTranslate(e.x - px, e.y - py); keep(); px = e.x; py = e.y }; MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> drag = false }; return true }
}
class ImagePage(private val list: List<Item>, private var at: Int) : Page() {
  override val title get() = list.getOrNull(at)?.name ?: ""
  override fun buttons() = listOf(btn(Ic.SHARE, t("Udostępnij", "Share")) { Files.share(listOf(list[at].file)) }, btn(Ic.MORE, t("Więcej", "More")) { act.files.menu(listOf(list[at])) })
  override fun create(): View = RecyclerView(act).apply {
    val lm = LinearLayoutManager(act, 0, false); layoutManager = lm; PagerSnapHelper().attachToRecyclerView(this); setBackgroundColor(alpha(Look.bg, 0.8f)); overScrollMode = View.OVER_SCROLL_NEVER
    adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() { override fun getItemCount() = list.size; override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(Zoom().apply { layoutParams = RecyclerView.LayoutParams(-1, -1) }) {}
      override fun onBindViewHolder(h: RecyclerView.ViewHolder, p: Int) { val v = h.itemView as Zoom; val i = list[p]; v.setImageDrawable(null); v.tag = i; v.contentDescription = i.name; load({ ImageDecoder.decodeDrawable(ImageDecoder.createSource(i.file)) { d, s, _ -> val k = maxOf(s.size.width, s.size.height) / 3000; if (k > 0) d.setTargetSampleSize(k + 1) } }, { if (v.tag === i) toast(t("Nie można pokazać obrazu", "Cannot show the image")) }) { d -> if (v.tag === i) { v.setImageDrawable(d); v.reset(); (d as? android.graphics.drawable.AnimatedImageDrawable)?.start() } } } }
    scrollToPosition(at); addOnScrollListener(object : RecyclerView.OnScrollListener() { override fun onScrollStateChanged(r: RecyclerView, s: Int) { if (s == 0) { val n = lm.findFirstCompletelyVisibleItemPosition(); if (n >= 0 && n != at) { at = n; act.bars() } } } })
  }
}

/** Edytor tekstu z numerami wierszy, kolorowaniem i wykrywaniem kodowania. */
class TextPage(private val f: File, private val arc: Arc? = null, private val inside: Item? = null) : Page() {
  override val title get() = f.name + if (dirty) " •" else ""
  private var dirty = false; private var cs: Charset = Charsets.UTF_8; private var bom = false; private var cut = false; private var edit: EditText? = null; private var saved: String? = null; private val undo = ArrayDeque<String>(); private val redo = ArrayDeque<String>(); private var quiet = false; private var last = 0L; private val limit get() = if (big) 12_000_000 else 200_000; private val big = f.length() > 200_000; private var rows = emptyList<String>(); private var rv: RecyclerView? = null
  override fun buttons() = listOf(btn(Ic.SAVE, t("Zapisz", "Save")) { save() }, btn(Ic.MORE, t("Więcej", "More")) { menu() })
  override fun back(): Boolean { if (!dirty) return false; Sheet(t("Zapisać zmiany?", "Save changes?")) { button(t("Zapisz", "Save")) { close(); save { act.pop() } }; button(t("Odrzuć", "Discard"), true) { close(); dirty = false; act.pop() } }; return true }
  private fun read(): String { val b = f.inputStream().use { s -> val a = ByteArray(minOf(f.length(), limit.toLong()).toInt()); var n = 0; while (n < a.size) { val k = s.read(a, n, a.size - n); if (k < 0) break; n += k }; a.copyOf(n) }; cut = f.length() > limit
    if (b.size > 2 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte()) { bom = true; return String(b, 3, b.size - 3) }; if (b.size > 1 && (b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() || b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte())) { cs = Charsets.UTF_16; return String(b, cs) }
    return try { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString() } catch (e: java.nio.charset.CharacterCodingException) { if (cut) String(b) else { cs = Charset.forName("windows-1250"); String(b, cs) } } }
  /** Duży plik: lista wierszy tylko do odczytu, więc otwiera się bez zacięcia. */
  private fun lines(): View = RecyclerView(act).apply {
    rv = this; layoutManager = LinearLayoutManager(act); clipToPadding = false; setPadding(0, act.topPad, 0, act.bottomInset + dp(20)); setHasFixedSize(true)
    adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() { override fun getItemCount() = rows.size
      override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(TextView(act).style(S.editSize.v).apply { typeface = Typeface.MONOSPACE; layoutParams = RecyclerView.LayoutParams(-1, -2); setPadding(dp(14), dp(2), dp(14), dp(2)); setOnLongClickListener { Clip.text(text.toString()); true } }) {}
      override fun onBindViewHolder(h: RecyclerView.ViewHolder, p: Int) { (h.itemView as TextView).text = if (S.editNumbers.v) android.text.SpannableString("${p + 1}  ${rows[p]}").apply { setSpan(ForegroundColorSpan(Look.muted), 0, "${p + 1}".length, 0) } else rows[p] } }
    if (rows.isEmpty()) load({ ArrayList<String>().also { l -> read().split('\n').forEach { s -> if (s.length <= 2000) l += s else l += s.chunked(2000) } } }) { rows = it; adapter?.notifyDataSetChanged(); toast(t("Duży plik: tylko do odczytu", "Large file: read-only")) }
  }
  private fun findBig(q: String) { val lm = rv?.layoutManager as? LinearLayoutManager ?: return; val from = lm.findFirstVisibleItemPosition() + 1; load({ (from until rows.size).firstOrNull { rows[it].contains(q, true) } ?: rows.indexOfFirst { it.contains(q, true) } }) { if (it < 0) toast(t("Nie znaleziono", "Not found")) else lm.scrollToPositionWithOffset(it, 0) } }
  override fun create(): View {
    if (big) return lines()
    val old = edit?.text?.toString(); val e = object : EditText(act) { private val p = Look.paint(S.editSize.v * 0.75f, Look.muted).apply { typeface = Typeface.MONOSPACE; textAlign = Paint.Align.RIGHT }
      override fun onDraw(c: Canvas) { if (S.editNumbers.v) layout?.let { l -> val top = l.getLineForVertical(scrollY - totalPaddingTop); val bot = l.getLineForVertical(scrollY + height); var n = 1; val s = text!!; for (k in 0 until l.getLineStart(top)) if (s[k] == '\n') n++
        for (k in top..bot) { val a = l.getLineStart(k); if (a == 0 || s[a - 1] == '\n') { if (k > top) n++; c.drawText("$n", scrollX + totalPaddingLeft - dpf(10), (l.getLineBaseline(k) + totalPaddingTop).toFloat(), p) } } }; super.onDraw(c) } }
    e.style(S.editSize.v); e.typeface = Typeface.MONOSPACE; e.background = null; e.gravity = Gravity.TOP; e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; e.isSingleLine = false; e.setHorizontallyScrolling(!S.editWrap.v); e.setPadding(dp(if (S.editNumbers.v) 48 else 16), act.topPad, dp(14), act.bottomInset + dp(20)); e.contentDescription = f.name; edit = e
    fun put(s: String) { quiet = true; e.setText(s); quiet = false; saved = s; color(e) }
    if (old != null) put(old) else load({ read() }) { put(it); e.setSelection(0) }
    e.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) { if (!quiet && s.length < 300_000 && (undo.isEmpty() || System.currentTimeMillis() - last > 700)) { undo.addLast(s.toString()); if (undo.size > 40) undo.removeFirst(); redo.clear() }; if (!quiet) last = System.currentTimeMillis() }; override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}; override fun afterTextChanged(s: android.text.Editable) { if (!quiet && !dirty) { dirty = true; act.bars() }; e.removeCallbacks(paint); e.postDelayed(paint, 500) } }); return e
  }
  private val paint = Runnable { edit?.let(::color) }
  private fun color(e: EditText) { val s = e.text; s.getSpans(0, s.length, ForegroundColorSpan::class.java).forEach(s::removeSpan); if (!S.editColors.v || s.length > 60_000 || f.extension.lowercase() in listOf("txt", "log", "")) return; val c = intArrayOf(Look.muted, Look.good, Look.readable(0xFF86B8FF.toInt(), Look.bg), Look.accent); rx.findAll(s).forEach { m -> val g = (1..4).first { m.groups[it] != null }; s.setSpan(ForegroundColorSpan(c[g - 1]), m.range.first, m.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) } }
  private fun step(a: ArrayDeque<String>, b: ArrayDeque<String>) { val e = edit ?: return; if (a.isEmpty()) return; b.addLast(e.text.toString()); val at = e.selectionStart; quiet = true; e.setText(a.removeLast()); quiet = false; e.setSelection(at.coerceIn(0, e.length())); dirty = true; act.bars() }
  private fun save(then: () -> Unit = {}) { if (big) return toast(t("Dużego pliku nie można tu zapisać", "Large files cannot be saved here")); val s = edit?.text?.toString() ?: return
    load({ val tmp = File(f.parentFile, ".${f.name}.fhtmp"); try { tmp.outputStream().use { o -> if (bom) o.write(byteArrayOf(-17, -69, -65)); o.write(s.toByteArray(if (cs == Charsets.UTF_8 || cs.newEncoder().canEncode(s)) cs else Charsets.UTF_8)) }; if (!tmp.renameTo(f)) f.writeText(s, cs) } finally { tmp.delete() } }) { dirty = false; act.bars(); if (arc != null && inside != null && arc.editable) act.files.edit(arc, t("Zapis do ", "Saving to ") + arc.file.name, Ic.SAVE) { Zip7.add(it, arc, inside.path.substringBeforeLast('/', ""), listOf(f)) } else toast(t("Zapisano", "Saved")); then() } }
  private fun menu() = Sheet(f.name) { tiles(listOf(btn(Ic.UNDO, t("Cofnij", "Undo")) { step(undo, redo) }, btn(Ic.REDO, t("Ponów", "Redo")) { step(redo, undo) }, btn(Ic.SEARCH, t("Znajdź", "Find")) { close(); prompt(t("Znajdź", "Find"), "", t("Szukaj", "Search")) { q -> val e = edit ?: return@prompt findBig(q); val s = e.text.toString(); var i = s.indexOf(q, e.selectionEnd, true); if (i < 0) i = s.indexOf(q, 0, true); if (i < 0) toast(t("Nie znaleziono", "Not found")) else { e.requestFocus(); e.setSelection(i, i + q.length) } } }, btn(Ic.SHARE, t("Udostępnij", "Share")) { close(); Files.share(listOf(f)) })); fun redo2() { val v = view; view = null; if (v != null) { act.rebuild() } }
    slider(t("Rozmiar tekstu", "Text size"), S.editSize, 9, 26, live = { edit?.setTextSize(2, Look.sp(S.editSize.v)) }); toggle(Ic.WRAP, t("Zawijaj wiersze", "Wrap lines"), S.editWrap) { redo2() }; toggle(Ic.NUMBERS, t("Numery wierszy", "Line numbers"), S.editNumbers) { redo2() }; toggle(Ic.PALETTE, t("Kolorowanie składni", "Syntax colors"), S.editColors) { edit?.let(::color) }; row(Ic.LANGUAGE, t("Kodowanie", "Encoding"), value = cs.name()) }
  companion object { private val rx = Regex("(//[^\\n]*|(?m:^\\s*#[^\\n]*)|/\\*[\\s\\S]*?\\*/|<!--[\\s\\S]*?-->)|(\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*')|(\\b\\d[\\w.]*\\b)|(\\b(?:fun|val|var|class|object|if|else|for|while|return|when|import|package|function|const|let|new|public|private|static|void|int|def|from|as|in|is|try|catch|except|finally|throw|async|await|true|false|null|None|True|False|this|self|struct|enum|switch|case|break|continue|do|echo|then|fi|done|export|default)\\b)") }
}
