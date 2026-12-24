package app.fhhiver

import android.annotation.SuppressLint
import android.graphics.*
import android.text.TextUtils
import android.view.*
import android.widget.*
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import kotlin.math.abs

/** Miejsce, które pokazuje przeglądarka. */
sealed class Place { class Dir(val file: File) : Place(); class In(val arc: Arc, val path: String) : Place(); class Set(val name: String, val load: () -> List<Item>) : Place() }

/** Wiersz albo kafelek listy: jeden widok bez zagnieżdżeń, więc przewija się płynnie. */
@SuppressLint("ViewConstructor")
class FileCell(private val grid: Boolean) : View(act) {
  var item: Item? = null; private set
  private var chosen = false; private var bmp: Bitmap? = null; private var sub = ""; private val k = S.rowSize.v / 100f; private val compact = S.view.v == 1; private val gallery = S.view.v == 3
  private val name = Look.paint(if (grid) 12.5f else 15f, weight = 1); private val small = Look.paint(12, Look.muted); private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val m = Matrix(); private val rf = RectF(); private var layout: android.text.StaticLayout? = null
  private val press = Spring(k = 500f, c = 36f, eps = 0.01f) { invalidate() }
  fun bind(i: Item, sel: Boolean) {
    item = i; chosen = sel; bmp = null; layout = null; contentDescription = i.name
    sub = if (compact || grid) "" else listOfNotNull(if (i.dir) (if (S.showCount.v && i.count >= 0) items(i.count) else null) else if (S.showSize.v) Files.size(i.size) else null, if (S.showDate.v) Files.date(i.time).ifEmpty { null } else null, if (S.showRights.v && i.mode != 0) Files.rights(i.mode) else null, if (i.locked) t("hasło", "password") else null).joinToString("  ·  ")
    if (Thumbs.can(i)) { bmp = Thumbs.get(i); if (bmp == null) Thumbs.load(i, { item === i }) { if (item === i) { bmp = it; invalidate() } } }; invalidate()
  }
  fun choose(x: Boolean) { if (chosen != x) { chosen = x; invalidate() } }
  override fun onMeasure(w: Int, h: Int) { val ww = MeasureSpec.getSize(w); setMeasuredDimension(ww, if (!grid) dp((if (compact) 46 else if (S.lines2.v) 76 else 66) * k) else if (gallery) ww + dp(4) else (ww + dp(26))) }
  override fun drawableStateChanged() { super.drawableStateChanged(); press.go(if (isPressed) 1f else 0f) }
  private fun text(): String = item!!.run { if (S.showExt.v || dir) name else name.substringBeforeLast('.', name) }
  override fun onDraw(c: Canvas) {
    val i = item ?: return; val w = width.toFloat(); val h = height.toFloat(); val a = if (chosen) 0.2f else 0.08f * press.x; val g = dpf(if (grid) 4 else 8)
    if (a > 0.004f) { p.shader = null; p.color = alpha(if (chosen) Look.accent else Look.text, a); c.drawRoundRect(g, dpf(1), w - g, h - dpf(1), Look.corner * 0.7f, Look.corner * 0.7f, p) }
    if (grid) {
      val s = w - dpf(16); val x = dpf(8); if (gallery && bmp != null) pic(c, dpf(3), dpf(3), w - dpf(6)) else { val q = s * 0.78f; icon(c, i, (w - q) / 2, dpf(9), q) }
      if (!gallery || bmp == null) { val l = layout ?: android.text.StaticLayout.Builder.obtain(text(), 0, text().length, name, s.toInt()).setAlignment(android.text.Layout.Alignment.ALIGN_CENTER).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.MIDDLE).setIncludePad(false).build().also { layout = it }; c.save(); c.translate(x, h - dpf(38)); l.draw(c); c.restore() }
    } else {
      val s = dpf((if (compact) 30 else 44) * k); icon(c, i, dpf(18), (h - s) / 2, s); val x = dpf(32) + s; val tw = (w - x - dpf(if (chosen) 50 else 18)).toInt()
      if (S.lines2.v && !compact) { val l = layout ?: android.text.StaticLayout.Builder.obtain(text(), 0, text().length, name, tw).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build().also { layout = it }; val th = l.height + if (sub.isEmpty()) 0f else dpf(16); c.save(); c.translate(x, (h - th) / 2); l.draw(c); c.restore(); if (sub.isNotEmpty()) c.drawText(sub, x, (h + th) / 2 - dpf(2), small) }
      else { val n = TextUtils.ellipsize(text(), name, tw.toFloat(), TextUtils.TruncateAt.MIDDLE).toString(); if (sub.isEmpty()) c.drawText(n, x, h / 2 - (name.ascent() + name.descent()) / 2, name) else { c.drawText(n, x, h / 2 - dpf(3), name); c.drawText(TextUtils.ellipsize(sub, small, tw.toFloat(), TextUtils.TruncateAt.END).toString(), x, h / 2 + dpf(3) - small.ascent(), small) } }
    }
    if (chosen) { val r = dpf(11); val x = w - dpf(if (grid) 20 else 32); val y = if (grid) dpf(20) else h / 2; p.color = Look.accent; c.drawCircle(x, y, r, p); check.hue = Look.ink; check.setBounds((x - r * 0.65f).toInt(), (y - r * 0.65f).toInt(), (x + r * 0.65f).toInt(), (y + r * 0.65f).toInt()); check.draw(c) }
  }
  private val check = Icon(Ic.CHECK)
  private fun icon(c: Canvas, i: Item, x: Float, y: Float, s: Float) { if (bmp != null) pic(c, x, y, s) else FileIcon.draw(c, i, x, y, s, p) }
  private fun pic(c: Canvas, x: Float, y: Float, s: Float) { val b = bmp!!; val apk = item!!.kind == Kind.APK; val z = if (apk) s / maxOf(b.width, b.height) else s / minOf(b.width, b.height); m.setScale(z, z); m.postTranslate(x + (s - b.width * z) / 2, y + (s - b.height * z) / 2); p.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }; p.color = Color.BLACK; rf.set(x, y, x + s, y + s); val r = if (apk) 0f else minOf(s * 0.24f, Look.corner); c.drawRoundRect(rf, r, r, p); p.shader = null }
}

/** Ikony plików: szklane, pełne, kontur albo jednokolorowe. */
object FileIcon {
  private val path = Path(); private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }; private val glyphs = HashMap<String, Icon>()
  fun draw(c: Canvas, i: Item, x: Float, y: Float, s: Float, p: Paint) {
    val st = S.iconStyle.v; val dir = i.dir; val col = if (st == 3) Look.muted else if (dir) Look.folder else Look.readable(i.kind.color, Look.bg, 2.2); p.shader = null; p.style = Paint.Style.FILL; c.save(); c.translate(x, y); val r = s * 0.17f
    if (dir) {
      path.rewind(); path.addRoundRect(s * 0.04f, s * 0.12f, s * 0.52f, s * 0.5f, r * 0.8f, r * 0.8f, Path.Direction.CW); path.addRoundRect(s * 0.04f, s * 0.21f, s * 0.96f, s * 0.86f, r, r, Path.Direction.CW)
      if (st == 2) { p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.045f; p.color = col; path.rewind(); path.addRoundRect(s * 0.06f, s * 0.24f, s * 0.94f, s * 0.84f, r, r, Path.Direction.CW); path.moveTo(s * 0.12f, s * 0.24f); path.quadTo(s * 0.13f, s * 0.14f, s * 0.22f, s * 0.14f); path.lineTo(s * 0.4f, s * 0.14f); path.lineTo(s * 0.5f, s * 0.24f); c.drawPath(path, p); p.style = Paint.Style.FILL }
      else { p.color = blend(col, Color.BLACK, if (st == 1) 0.22f else 0.38f); c.drawPath(path, p); p.shader = LinearGradient(0f, s * 0.32f, 0f, s * 0.88f, if (st == 1) col else blend(col, Color.WHITE, 0.16f), if (st == 1) col else blend(col, Color.BLACK, 0.12f), Shader.TileMode.CLAMP); p.color = Color.BLACK; c.drawRoundRect(s * 0.04f, s * 0.33f, s * 0.96f, s * 0.88f, r, r, p); p.shader = null
        if (st == 0) { p.color = 0x59FFFFFF; p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.022f; c.drawArc(s * 0.055f, s * 0.342f, s * 0.055f + r * 2, s * 0.342f + r * 2, 180f, 90f, false, p); c.drawLine(s * 0.055f + r, s * 0.342f, s * 0.945f - r, s * 0.342f, p); p.style = Paint.Style.FILL } }
      special(i.name)?.let { g -> glyph(c, g, if (st == 2) col else alpha(if (androidx.core.graphics.ColorUtils.calculateLuminance(col) > 0.36) 0xFF16120A.toInt() else Color.WHITE, 0.75f), s * 0.5f, s * 0.61f, s * 0.32f) }
    } else {
      val box = s * 0.1f; if (st == 2) { p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.045f; p.color = col } else p.color = if (st == 1) col else alpha(col, if (Look.light) 0.2f else 0.18f)
      c.drawRoundRect(box, s * 0.04f, s - box, s * 0.96f, r * 1.25f, r * 1.25f, p); if (st == 0) { p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.02f; p.color = alpha(col, 0.45f); c.drawRoundRect(box, s * 0.04f, s - box, s * 0.96f, r * 1.25f, r * 1.25f, p) }; p.style = Paint.Style.FILL
      val fg = if (st == 1) (if (androidx.core.graphics.ColorUtils.calculateLuminance(col) > 0.36) 0xFF16120A.toInt() else Color.WHITE) else col; val e = i.ext.take(5); glyph(c, i.kind.icon, fg, s * 0.5f, if (e.isEmpty()) s * 0.5f else s * 0.39f, s * 0.4f)
      if (e.isNotEmpty()) { text.typeface = Look.face(1); text.textSize = s * if (e.length > 4) 0.17f else 0.2f; text.color = fg; c.drawText(e.uppercase(), s * 0.5f, s * 0.82f, text) }
    }
    c.restore()
  }
  private fun glyph(c: Canvas, d: String, col: Int, x: Float, y: Float, s: Float) { val g = glyphs.getOrPut(d) { Icon(d) }; g.hue = col; g.setBounds((x - s / 2).toInt(), (y - s / 2).toInt(), (x + s / 2).toInt(), (y + s / 2).toInt()); g.draw(c) }
  private fun special(n: String) = when (n.lowercase()) { "download", "downloads", "pobrane" -> Ic.DOWNLOAD; "dcim", "camera" -> Ic.CAMERA; "pictures", "obrazy" -> Ic.IMAGE; "movies", "video" -> Ic.VIDEO; "music", "muzyka" -> Ic.MUSIC; "documents", "dokumenty" -> Ic.TEXT; "android" -> Ic.PHONE; else -> null }
}

class Browser : Page() {
  override val title get() = t("Pliki", "Files")
  private val trail = ArrayList<Place>(); private var list = emptyList<Item>(); private val chosen = LinkedHashMap<String, Item>(); private val spots = HashMap<String, Int>(); private var key = 0
  private lateinit var rv: RecyclerView; private lateinit var empty: LinearLayout; private lateinit var wait: Ring; private val prefs by lazy { app.getSharedPreferences("foldery", 0) }
  private var query: String? = null; private var kindFilter = 0; private var deep = true; private var hits = 0
  val place get() = trail.lastOrNull(); val folder get() = (place as? Place.Dir)?.file
  private var myView = 0; private var mySort = 0; private var myDesc = false
  private fun id(p: Place? = place) = when (p) { is Place.Dir -> p.file.path; is Place.In -> p.arc.file.path + "//" + p.path; is Place.Set -> p.name; null -> "" }

  private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    override fun getItemCount() = list.size
    override fun getItemViewType(p: Int) = S.view.v
    override fun onCreateViewHolder(g: ViewGroup, t: Int): RecyclerView.ViewHolder { val v = FileCell(t > 1).apply { layoutParams = RecyclerView.LayoutParams(-1, -2) }; v.setOnClickListener { v.item?.let { i -> if (i.path == UP) act.page.back() else if (chosen.isNotEmpty()) toggle(i) else { buzz(v); tap(i) } } }; v.setOnLongClickListener { v.item?.let { i -> if (i.path != UP) { buzz(v, true); if (S.holdAction.v == 1 && chosen.isEmpty()) menu(listOf(i)) else hold(i) } }; true }; return object : RecyclerView.ViewHolder(v) {} }
    override fun onBindViewHolder(h: RecyclerView.ViewHolder, p: Int) = (h.itemView as FileCell).bind(list[p], list[p].path in chosen)
  }
  @SuppressLint("ClickableViewAccessibility")
  override fun create(): View {
    val f = FrameLayout(act); rv = object : RecyclerView(act) { override fun onSizeChanged(w: Int, h: Int, a: Int, b: Int) { super.onSizeChanged(w, h, a, b); if (w != a) post { layoutManager = manager() } } }
    rv.apply { clipToPadding = false; setHasFixedSize(true); itemAnimator = null; overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS; setItemViewCacheSize(8); layoutManager = manager(); adapter = this@Browser.adapter; setPadding(0, act.topPad, 0, act.bottomPad); addOnScrollListener(object : RecyclerView.OnScrollListener() { var y = 0; override fun onScrolled(r: RecyclerView, dx: Int, dy: Int) { y = (y + dy).coerceAtLeast(0); act.scrolled(y) } }) }
    empty = col().apply { gravity = Gravity.CENTER; setPadding(dp(36), 0, dp(36), 0); visibility = View.GONE }; wait = Ring(act).apply { visibility = View.GONE }
    f.addView(rv, -1, -1); f.addView(empty, -1, -1); f.addView(wait, box(dp(38), dp(38), Gravity.CENTER)); if (S.fastScroll.v) f.addView(FastScroll(rv) { list.getOrNull(it)?.run { when (mySort) { 1 -> java.text.SimpleDateFormat("LLL yyyy", locale).format(java.util.Date(time)); 2 -> Files.size(size); 3 -> ext.uppercase(); else -> name.take(1).uppercase() } } ?: "" }, box(dp(150), -1, Gravity.END).apply { topMargin = act.topPad; bottomMargin = act.bottomPad })
    return f
  }
  private fun manager() = GridLayoutManager(act, if (S.view.v < 2) 1 else { val n = S.columns.v; if (act.root.width > act.root.height && act.root.width > 0) n * 2 else n })
  override fun shown() {
    if (!Files.allowed()) { list = emptyList(); adapter.notifyDataSetChanged(); info(Ic.SHIELD, t("Potrzebny dostęp do plików", "File access needed"), t("FHhiver czyta i zapisuje pliki tylko na Twoje polecenie. Niczego nie wysyła.", "FHhiver reads and writes files only when you ask. It sends nothing."), t("Włącz dostęp", "Allow access")) { act.permission() }; return }
    if (trail.isEmpty()) { val f = listOf(if (S.lastDir.v) S.lastPath.v else "", S.startDir.v).firstOrNull { it.isNotEmpty() && File(it).isDirectory }?.let(::File) ?: Files.main; trail += path(f) }
    refresh()
  }
  private fun path(f: File): List<Place> { val r = Files.disks().map { it.dir }.filter { (f.path + "/").startsWith(it.path + "/") }.maxByOrNull { it.path.length } ?: return listOf(Place.Dir(f)); val l = ArrayList<Place>(); var x: File? = f; while (x != null) { l.add(0, Place.Dir(x)); if (x == r) break; x = x.parentFile }; return l }
  private fun info(icon: String, a: String, b: String?, btn: String? = null, f: () -> Unit = {}) { empty.removeAllViews(); empty.addView(image(icon, 46, Look.muted), lp(-1, dp(56))); empty.addView(label(a, 18, weight = 2, lines = 3).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 14)); b?.let { empty.addView(label(it, 14, Look.muted, lines = 8).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 8)) }; btn?.let { empty.addView(label(it, 15, Look.ink, 1).apply { gravity = Gravity.CENTER; setPadding(dp(24), 0, dp(24), 0); background = round(Look.accent, dpf(24)) }.tap(click = f), lp(-2, dp(48), t = 20)) }; empty.visibility = View.VISIBLE }

  /** Wczytuje bieżące miejsce. Stary wynik, który przyszedł za późno, jest pomijany. */
  fun refresh(focus: String? = null) {
    if (view == null || !::rv.isInitialized || !Files.allowed()) return; val p = place ?: return; val n = ++key; val q = query
    val w = prefs.getString(id(), null)?.takeIf { S.ownSort.v }?.split(','); mySort = w?.getOrNull(1)?.toIntOrNull() ?: S.sort.v; myDesc = w?.getOrNull(2)?.toBoolean() ?: S.sortDesc.v; myView = w?.getOrNull(0)?.toIntOrNull() ?: base; if (S.view.v != myView) { S.view.v = myView; rv.adapter = adapter; rv.layoutManager = manager() }
    empty.visibility = View.GONE; ui.postDelayed({ if (n == key && loading) { wait.set(0f, true); wait.visibility = View.VISIBLE } }, 180); loading = true
    load({
      if (q != null) find(p, q, n) else { val l = when (p) { is Place.Dir -> Files.list(p.file, S.showCount.v && S.view.v == 0); is Place.In -> p.arc.list(p.path); is Place.Set -> p.load() }.filter { S.hidden.v || !it.name.startsWith(".") }; if (p is Place.Set && w == null) l else Files.sort(l, mySort, myDesc) }
    }, { e -> if (n == key) { loading = false; wait.visibility = View.GONE; list = emptyList(); adapter.notifyDataSetChanged(); info(Ic.WARN, e.message ?: "", (p as? Place.Dir)?.takeIf { it.file.path.contains("/Android/") }?.let { t("Android blokuje ten folder dla wszystkich aplikacji.", "Android blocks this folder for all apps.") }) } }) { l ->
      if (n != key) return@load; loading = false; wait.visibility = View.GONE; list = if (S.upItem.v && q == null && canUp) listOf(Item(UP, true, 0, 0)) + l else l; adapter.notifyDataSetChanged(); chosen.keys.retainAll(l.map { it.path }.toHashSet())
      if (l.isEmpty()) info(if (q != null) Ic.SEARCH else Ic.FOLDER, if (q != null) (if (q.isEmpty()) t("Wpisz nazwę", "Type a name") else t("Nic nie znaleziono", "Nothing found")) else t("Pusto", "Empty"), null)
      val at = focus?.let { f -> l.indexOfFirst { it.path == f } } ?: -1; if (at >= 0) (rv.layoutManager as GridLayoutManager).scrollToPositionWithOffset(at, dp(120)) else (rv.layoutManager as GridLayoutManager).scrollToPositionWithOffset(spots.remove(id()) ?: if (lastId == id()) return@load else 0, 0); lastId = id()
    }
  }
  private var loading = false; private var lastId = ""; private val canUp get() = trail.size > 1; private val base get() = prefs.getInt("*widok", 0)
  /** Szukanie po nazwie: zwykły tekst albo wzór z * i ?. */
  private fun find(p: Place, q: String, n: Int): List<Item> {
    if (q.isEmpty() && kindFilter == 0) return emptyList(); val rx = if (q.any { it in "*?" }) Regex(q.map { when (it) { '*' -> ".*"; '?' -> "."; else -> Regex.escape(it.toString()) } }.joinToString(""), RegexOption.IGNORE_CASE) else null
    fun ok(i: Item) = (rx?.matches(i.name) ?: i.name.contains(q, true)) && (kindFilter == 0 || i.kind == Kind.entries[kindFilter])
    val out = ArrayList<Item>()
    when (p) { is Place.In -> p.arc.items.filterTo(out) { it.path.startsWith(if (p.path.isEmpty()) "" else p.path + "/") && ok(it) }; is Place.Set -> p.load().filterTo(out, ::ok)
      is Place.Dir -> if (!deep) Files.list(p.file).filterTo(out, ::ok) else p.file.walkTopDown().onEnter { n == key && (S.hidden.v || it == p.file || !it.name.startsWith(".")) }.forEach { if (it != p.file && out.size < 5000 && (rx?.matches(it.name) ?: it.name.contains(q, true))) Files.item(it.path)?.takeIf(::ok)?.let(out::add) } }
    return Files.sort(out, mySort, myDesc)
  }

  // Poruszanie się
  private fun leave() { if (::rv.isInitialized && view != null) spots[id()] = (rv.layoutManager as? GridLayoutManager)?.findFirstVisibleItemPosition()?.coerceAtLeast(0) ?: 0; chosen.clear(); query = null; act.hideKeyboard() }
  private fun enter(p: Place) { leave(); spots.remove(id(p)); trail += p; if (p is Place.Dir) S.lastPath.v = p.file.path; act.bars(); refresh(); slide(1) }
  private fun slide(d: Int) { if (S.motion.v == 0 || view == null) return; val s = Spring(1f, 380f, 36f, 0.004f) { rv.translationX = dpf(34) * d * it; rv.alpha = 1 - it.coerceIn(0f, 1f) * 0.8f }; s.go(0f) }
  fun open(f: File, focus: String? = null) { leave(); trail.clear(); trail += path(f); S.lastPath.v = f.path; act.bars(); refresh(focus) }
  fun open(p: Place) { if (act.page !== this) act.go(1); leave(); trail.clear(); trail += path(Files.main); trail += p; act.bars(); refresh() }
  fun home() { if (chosen.isNotEmpty()) { chosen.clear(); marks() } else if (canUp) { leave(); val r = trail[0]; trail.clear(); trail += r; act.bars(); refresh(); slide(-1) } else rv.smoothScrollToPosition(0) }
  override val canBack get() = query != null || canUp || chosen.isNotEmpty()
  override fun back(): Boolean = when { chosen.isNotEmpty() -> { chosen.clear(); marks(); true }; query != null -> { leave(); act.bars(); refresh(); true }; canUp -> { leave(); trail.removeAt(trail.lastIndex); folder?.let { S.lastPath.v = it.path }; act.bars(); refresh(); slide(-1); true }; else -> false }

  // Szkło u góry i u dołu
  override fun head(): View {
    if (chosen.isNotEmpty()) return label(t("Zaznaczone: ", "Selected: ") + chosen.size + chosen.values.filter { !it.dir }.sumOf { it.size }.let { if (it > 0) "  ·  " + Files.size(it) else "" }, 16, weight = 1).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), 0, dp(12), 0) }
    query?.let { q -> val e = EditText(act).style(15).apply { hint = t("Szukaj tutaj", "Search here"); setHintTextColor(Look.muted); setText(q); isSingleLine = true; background = null; setPadding(dp(18), 0, dp(12), 0); setSelection(length()); imeOptions = 3 }
      e.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}; override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}; override fun afterTextChanged(s: android.text.Editable) { query = s.toString(); val n = ++hits; ui.postDelayed({ if (n == hits && query != null) refresh() }, 260) } }); e.post { act.keyboard(e) }; return e }
    val l = line().apply { setPadding(dp(8), 0, dp(12), 0) }; trail.forEachIndexed { i, p -> if (i > 0) l.addView(image(Ic.RIGHT, 14, Look.muted), dp(14), dp(20)); val n = when (p) { is Place.Dir -> if (i == 0) (if (p.file == Files.main) t("Pamięć", "Storage") else p.file.name) else p.file.name; is Place.In -> if (p.path.isEmpty()) p.arc.file.name else p.path.substringAfterLast('/'); is Place.Set -> p.name }
      l.addView(label(n, 15, if (i == trail.lastIndex) Look.text else Look.muted, 1).apply { gravity = Gravity.CENTER; setPadding(dp(9), 0, dp(9), 0) }.tap { if (i < trail.lastIndex) { leave(); while (trail.size > i + 1) trail.removeAt(trail.lastIndex); act.bars(); refresh(); slide(-1) } else Clip.text(id()) }, -2, -1) }
    return HorizontalScrollView(act).apply { isHorizontalScrollBarEnabled = false; isFillViewport = true; addView(l, -2, -1); post { fullScroll(View.FOCUS_RIGHT) } }
  }
  override fun buttons() = if (chosen.isNotEmpty()) listOf(btn(Ic.SELECT_ALL, t("Zaznacz wszystko", "Select all")) { val all = list.filter { it.path != UP }; if (chosen.size == all.size) chosen.clear() else all.forEach { chosen[it.path] = it }; marks() }, btn(Ic.INVERT, t("Odwróć zaznaczenie", "Invert")) { val old = chosen.keys.toSet(); chosen.clear(); list.filter { it.path != UP && it.path !in old }.forEach { chosen[it.path] = it }; marks() })
    else if (query != null) listOf(btn(Ic.FILTER, t("Filtr", "Filter")) { filters() }) else listOf(btn(Ic.SEARCH, t("Szukaj", "Search")) { search() }, btn(Ic.MORE, t("Więcej", "More")) { options() })
  override val plus: (() -> Unit)? get() = if (Files.allowed() && (place is Place.Dir || (place as? Place.In)?.arc?.editable == true)) ::create2 else null
  override fun footer(): View? { if (chosen.isEmpty()) return null; val l = chosen.values.toList(); val arc = place as? Place.In
    fun b(i: String, n: String, tint: Int = Look.text, f: () -> Unit) = col().apply { gravity = Gravity.CENTER; contentDescription = n; addView(image(i, 21, tint), lp(-1, dp(24))); addView(label(n, 10.5f, tint, 1).apply { gravity = Gravity.CENTER }, lp(-1, -2, t = 3)) }.tap(click = f)
    return line().apply { setPadding(dp(6), 0, dp(6), 0); val x = if (arc != null) listOfNotNull(b(Ic.UNPACK, t("Rozpakuj", "Extract")) { Pak.extractSheet(arc.arc, l, arc.path) }, if (arc.arc.editable) b(Ic.TRASH, t("Usuń", "Delete"), Look.danger) { delete(l) } else null, b(Ic.MORE, t("Więcej", "More")) { menu(l) }) else listOf(b(Ic.COPY, t("Kopiuj", "Copy")) { take(l, false) }, b(Ic.CUT, t("Przenieś", "Move")) { take(l, true) }, if (l.all { it.kind == Kind.ARCHIVE }) b(Ic.UNPACK, t("Rozpakuj", "Extract"), Look.accent) { clear(); Pak.extractMany(l.map { it.file }) } else b(Ic.ARCHIVE, t("Spakuj", "Pack"), Look.accent) { clear(); Pak.create(l.map { it.file }, folder ?: Files.downloads) }, b(Ic.TRASH, t("Usuń", "Delete"), Look.danger) { delete(l) }, b(Ic.MORE, t("Więcej", "More")) { menu(l) }); x.forEach { addView(it, lp(0, -1, weight = 1f)) } } }
  private fun marks() { for (i in 0 until rv.childCount) (rv.getChildAt(i) as FileCell).run { choose(item?.path in chosen) }; rv.adapter?.notifyItemRangeChanged(0, list.size); act.bars() }
  private fun toggle(i: Item) { if (chosen.remove(i.path) == null) chosen[i.path] = i; marks() }
  /** Drugie przytrzymanie zaznacza cały zakres. */
  private fun hold(i: Item) { val a = list.indexOfFirst { it.path == chosen.keys.lastOrNull() }; val b = list.indexOf(i); if (a >= 0 && i.path !in chosen) for (k in minOf(a, b)..maxOf(a, b)) chosen[list[k].path] = list[k] else chosen[i.path] = i; marks() }
  private fun clear() { chosen.clear(); if (view != null) marks() }
  fun search() { chosen.clear(); query = ""; act.bars(); refresh() }

  fun tap(i: Item, external: Boolean = false) {
    val a = place as? Place.In; if (a != null && !external) { if (i.dir) enter(Place.In(a.arc, i.path)) else Pak.view(a.arc, i); return }
    if (i.dir) return if (external) open(i.file) else enter(Place.Dir(i.file)); Files.visited(i.path)
    when (i.kind) { Kind.ARCHIVE -> if (external || S.tapArchive.v == 0) archive(i.file) else if (S.tapArchive.v == 1) Sheet(i.name) { row(Ic.EYE, t("Otwórz", "Open")) { close(); archive(i.file) }; row(Ic.UNPACK, t("Rozpakuj", "Extract")) { close(); Pak.extractFile(i.file) } } else Pak.extractFile(i.file, true); else -> View2.open(i, list) }
  }
  fun archive(f: File) = Pak.open(f) { enter(Place.In(it, "")) }
  fun take(l: List<Item>, move: Boolean) { val f = l.map { it.file }; clear(); act.pending = Pending((if (move) t("Przenieś: ", "Move: ") else t("Kopiuj: ", "Copy: ")) + if (f.size == 1) f[0].name else items(f.size), t("Tutaj", "Here")) { d -> Pak.paste(f, d, move) } }
  fun delete(l: List<Item>) {
    val a = place as? Place.In; val what = if (l.size == 1) l[0].name else items(l.size)
    if (a != null) return ask(t("Usunąć z archiwum?", "Delete from the archive?"), what, t("Usuń", "Delete"), true) { clear(); edit(a.arc, t("Usuwanie z ", "Deleting from ") + a.arc.file.name, Ic.TRASH) { Zip7.remove(it, a.arc, l) } }
    val files = l.map { it.file }; val go = { bin: Boolean -> clear(); Tasks.add(Task((if (bin) t("Do kosza: ", "To trash: ") else t("Usuwanie: ", "Deleting: ")) + what, Ic.TRASH, then = ::refresh) { t -> if (bin) Trash.put(files) else Files.delete(t, files); Files.scan(files.map { it.path }) }) }
    if (!S.askDelete.v) return go(S.trash.v); Sheet(t("Usunąć?", "Delete?")) { note(what); if (S.trash.v) { button(t("Przenieś do kosza", "Move to trash")) { close(); go(true) }; button(t("Usuń na zawsze", "Delete forever"), true) { close(); go(false) } } else button(t("Usuń na zawsze", "Delete forever"), true) { close(); go(false) } }
  }
  /** Zmiana w archiwum, a po niej ponowne wczytanie listy. */
  fun edit(a: Arc, name: String, icon: String, work: (Task) -> Unit) = Tasks.add(Task(name, icon, then = { val p = place; if (p is Place.In && p.arc === a) load({ Zip7.open(a.file, a.password) }) { n -> if (place === p) { trail.indices.forEach { i -> (trail[i] as? Place.In)?.let { if (it.arc === a) trail[i] = Place.In(n, it.path) } }; while ((place as? Place.In)?.let { !it.arc.has(it.path) } == true) trail.removeAt(trail.lastIndex); act.bars(); refresh() } } else refresh() }, work = work))
  private fun create2() { val d = folder; val a = place as? Place.In
    if (a != null) return sheet(t("Dodaj do archiwum", "Add to the archive")) { note(t("Wybierz w telefonie plik lub folder: zaznacz go, użyj „Więcej” i „Dodaj do archiwum”. Możesz też dodać ostatnio kopiowane.", "Select a file, use “More” and “Add to archive”.")); row(Ic.NEW_FOLDER, t("Nowy folder w archiwum", "New folder in the archive")) { close(); prompt(t("Nazwa folderu", "Folder name"), "", t("Utwórz", "Create")) { n -> if (Files.bad(n)) toast(t("Niedozwolona nazwa", "Invalid name")) else edit(a.arc, t("Nowy folder", "New folder"), Ic.NEW_FOLDER) { t -> val x = File(Cache.dir(), n).apply { mkdirs() }; Zip7.add(t, a.arc, a.path, listOf(x)) } } } }
    d ?: return; fun make(dir: Boolean) = prompt(if (dir) t("Nowy folder", "New folder") else t("Nowy plik", "New file"), if (dir) "" else "nowy.txt", t("Utwórz", "Create")) { n -> val f = File(d, n); if (Files.bad(n)) toast(t("Niedozwolona nazwa", "Invalid name")) else if (f.exists()) toast(t("Taka nazwa już istnieje", "This name already exists")) else load({ if (!(if (dir) f.mkdir() else f.createNewFile())) throw java.io.IOException(t("Nie udało się utworzyć", "Could not create")) }) { refresh(f.path) } }
    Sheet(t("Dodaj", "Add")) { tiles(listOf(btn(Ic.NEW_FOLDER, t("Folder", "Folder")) { close(); make(true) }, btn(Ic.NEW_FILE, t("Plik tekstowy", "Text file")) { close(); make(false) }, btn(Ic.ARCHIVE, t("Archiwum z folderu", "Archive folder")) { close(); d.listFiles()?.toList()?.takeIf { it.isNotEmpty() }?.let { Pak.create(it, d, d.name) } ?: toast(t("Folder jest pusty", "The folder is empty")) }), 3) }
  }
  private fun save(v: Int = myView, s: Int = mySort, d: Boolean = myDesc) { if (S.ownSort.v) prefs.edit().putString(id(), "$v,$s,$d").apply() else { prefs.edit().putInt("*widok", v).apply(); S.sort.v = s; S.sortDesc.v = d }; lastId = ""; refresh() }
  private fun options() = Sheet(title) {
    section(t("Widok", "View")); chips(listOf(t("Lista", "List"), t("Zwarta", "Compact"), t("Siatka", "Grid"), t("Galeria", "Gallery")), myView) { save(v = it) }; if (myView > 1) slider(t("Kolumny", "Columns"), S.columns, 2, 6) { rv.layoutManager = manager() }
    section(t("Sortowanie", "Sorting")); chips(listOf(t("Nazwa", "Name"), t("Data", "Date"), t("Rozmiar", "Size"), t("Typ", "Type")), mySort) { save(s = it) }; chips(listOf(t("Rosnąco", "Ascending"), t("Malejąco", "Descending")), if (myDesc) 1 else 0) { save(d = it == 1) }
    gap(); toggle(Ic.FOLDER, t("Foldery na górze", "Folders first"), S.dirsFirst) { refresh() }; toggle(Ic.EYE, t("Pokaż ukryte", "Show hidden"), S.hidden) { refresh() }
    folder?.let { d -> gap(); row(Ic.STAR, if (d.path in Files.lines(S.favorites)) t("Usuń z ulubionych", "Remove from favorites") else t("Dodaj do ulubionych", "Add to favorites")) { close(); Files.star(d.path) }; row(Ic.PIE, t("Co zajmuje miejsce", "What takes space")) { close(); act.push(SpacePage(d)) }; row(Ic.HOME, t("Ustaw jako folder startowy", "Set as start folder")) { close(); S.startDir.v = d.path; S.lastDir.v = false; toast(t("Zapisano", "Saved")) } }
    (place as? Place.In)?.let { a -> gap(); row(Ic.UNPACK, t("Rozpakuj wszystko", "Extract all")) { close(); Pak.extractSheet(a.arc, null, "") }; row(Ic.TEST, t("Testuj archiwum", "Test archive")) { close(); Pak.test(a.arc) }; row(Ic.INFO, t("Informacje o archiwum", "Archive info")) { close(); Pak.info(a.arc) } }
  }
  private fun filters() = Sheet(t("Filtr", "Filter")) { chips(listOf(t("Wszystko", "All")) + Kind.entries.drop(1).map { it.title }, kindFilter) { kindFilter = it; refresh() }; val o = Toggle(deep); row(Ic.LAYERS, t("Szukaj w podfolderach", "Search subfolders"), end = o) { deep = !deep; o.set(deep); refresh() }; note(t("Wzory: *.zip, foto_??.jpg", "Patterns: *.zip, photo_??.jpg")) }

  /** Wszystkie działania dla zaznaczonych elementów. */
  fun menu(l: List<Item>) {
    val i = l.singleOrNull(); val f = l.map { it.file }; val a = place as? Place.In
    Sheet(i?.name ?: items(l.size)) {
      fun go(x: () -> Unit) = { close(); x() }
      if (a != null) { row(Ic.UNPACK, t("Rozpakuj do…", "Extract to…"), click = go { Pak.extractSheet(a.arc, l, a.path) }); if (i != null && !i.dir) row(Ic.EYE, t("Podgląd", "View"), click = go { Pak.view(a.arc, i) }); if (i != null && a.arc.editable) row(Ic.EDIT, t("Zmień nazwę", "Rename"), click = go { prompt(t("Nowa nazwa", "New name"), i.name, t("Zmień", "Rename")) { n -> if (Files.bad(n)) toast(t("Niedozwolona nazwa", "Invalid name")) else { clear(); edit(a.arc, t("Zmiana nazwy", "Renaming"), Ic.EDIT) { t -> Zip7.rename(t, a.arc, i, n) } } } })
        if (a.arc.editable) row(Ic.TRASH, t("Usuń", "Delete"), tint = Look.danger, click = go { delete(l) }); i?.let { row(Ic.INFO, t("Szczegóły", "Details"), listOf(Files.size(it.size), Files.date(it.time), a.arc.method.getOrNull(a.arc.items.indexOf(it)).orEmpty(), a.arc.crc.getOrNull(a.arc.items.indexOf(it)).orEmpty().let { c -> if (c.isEmpty()) "" else "CRC $c" }).filter { s -> s.isNotEmpty() }.joinToString("  ·  ")) }; return@Sheet }
      val zip = i?.kind == Kind.ARCHIVE; tiles(listOfNotNull(btn(Ic.COPY, t("Kopiuj", "Copy"), go { take(l, false) }), btn(Ic.CUT, t("Przenieś", "Move"), go { take(l, true) }), if (i != null) btn(Ic.EDIT, t("Zmień nazwę", "Rename"), go { rename(i) }) else btn(Ic.RENAME, t("Zmień nazwy", "Rename all"), go { clear(); act.push(RenamePage(f)) }), btn(Ic.TRASH, t("Usuń", "Delete"), go { delete(l) }), btn(Ic.ARCHIVE, t("Spakuj", "Pack"), go { clear(); Pak.create(f, folder ?: Files.downloads) }), btn(Ic.SHARE, t("Udostępnij", "Share"), go { Files.share(f) }), if (i != null && !i.dir) btn(Ic.OPEN, t("Otwórz w…", "Open with…"), go { Files.external(i.file) }) else null, btn(Ic.STAR, t("Ulubione", "Favorite"), go { f.forEach { Files.star(it.path) }; clear() })))
      if (zip) { gap(); row(Ic.EYE, t("Otwórz archiwum", "Open archive"), click = go { clear(); archive(i!!.file) }); row(Ic.UNPACK, t("Rozpakuj tutaj", "Extract here"), click = go { clear(); Pak.extractFile(i!!.file, true) }); row(Ic.FOLDER, t("Rozpakuj do…", "Extract to…"), click = go { clear(); Pak.extractFile(i!!.file) }); row(Ic.TEST, t("Testuj archiwum", "Test archive"), click = go { Pak.open(i!!.file) { Pak.test(it) } }) }
      gap(); if (!zip && i != null && !i.dir) row(Ic.ZIP, t("Otwórz jako archiwum", "Open as archive"), t("Także APK, DOCX, EXE, ISO i JAR", "Also APK, DOCX, EXE, ISO and JAR"), click = go { clear(); archive(i.file) }); row(Ic.PLUS, t("Dodaj do archiwum…", "Add to archive…"), click = go { clear(); Pak.addTo(f) }); if (i != null && !i.dir) { row(Ic.TEXT, t("Otwórz jako tekst", "Open as text"), click = go { act.push(TextPage(i.file)) }); row(Ic.HASH, t("Sumy kontrolne", "Checksums"), click = go { act.push(HashPage(i.file)) }) }
      row(Ic.LINK, t("Kopiuj ścieżkę", "Copy path"), click = go { Clip.text(f.joinToString("\n") { it.path }) }); if (query != null || place is Place.Set) i?.let { row(Ic.FOLDER, t("Pokaż w folderze", "Show in folder"), click = go { open(it.file.parentFile!!, it.path) }) }; row(Ic.INFO, t("Właściwości", "Properties"), click = go { props(l) })
    }
  }
  private fun rename(i: Item) = prompt(t("Nowa nazwa", "New name"), i.name, t("Zmień", "Rename"), i.name.length - if (i.dir) 0 else Files.tail(i.name).length) { n -> val to = File(i.file.parentFile, n); if (n != i.name) { if (Files.bad(n)) toast(t("Niedozwolona nazwa", "Invalid name")) else if (to.exists() && !n.equals(i.name, true)) toast(t("Taka nazwa już istnieje", "This name already exists")) else { clear(); load({ if (!i.file.renameTo(to)) throw java.io.IOException(t("Nie udało się zmienić nazwy", "Could not rename")); Files.scan(listOf(i.path, to.path)) }) { refresh(to.path) } } } }
  private fun props(l: List<Item>) = Sheet(l.singleOrNull()?.name ?: items(l.size)) {
    val s = row(null, t("Rozmiar", "Size"), value = "…"); val c = row(null, t("Zawartość", "Contents"), value = "…"); l.singleOrNull()?.let { i -> row(null, t("Typ", "Type"), value = if (i.dir) t("Folder", "Folder") else i.ext.uppercase().ifEmpty { "?" } + " · " + i.kind.title); row(null, t("Zmieniono", "Modified"), value = Files.date(i.time)); row(null, t("Uprawnienia", "Permissions"), value = Files.rights(i.mode)); row(null, t("Folder", "Folder"), i.file.parent) { Clip.text(i.path) }
      load({ detail(i) }, {}) { d -> d.forEach { (a, b) -> row(null, a, value = b) } } }
    load({ l.map { Files.total(it.file) } }) { r -> val n = r.sumOf { it[0] }; s.findViewWithTag<TextView>("value").text = Files.size(n) + if (n > 1024) " ($n B)" else ""; c.findViewWithTag<TextView>("value").text = filesOf(r.sumOf { it[1] }.toInt()) + r.sumOf { it[2] }.let { if (it > 0) ", " + t("foldery: ", "folders: ") + it else "" } }
  }
  private fun detail(i: Item): List<Pair<String, String>> = when (i.kind) {
    Kind.IMAGE -> BitmapFactory.Options().run { inJustDecodeBounds = true; BitmapFactory.decodeFile(i.path, this); listOf(t("Wymiary", "Dimensions") to "$outWidth × $outHeight") }
    Kind.VIDEO, Kind.AUDIO -> android.media.MediaMetadataRetriever().run { try { setDataSource(i.path); fun g(k: Int) = extractMetadata(k)
      listOfNotNull(g(9)?.toLongOrNull()?.let { t("Czas", "Duration") to Files.time(it / 1000) }, g(18)?.let { w -> t("Wymiary", "Dimensions") to "$w × ${g(19)}" }, g(2)?.let { t("Wykonawca", "Artist") to it }, g(7)?.let { t("Tytuł", "Title") to it }, g(20)?.toLongOrNull()?.let { t("Przepływność", "Bitrate") to "${it / 1000} kb/s" }) } finally { release() } }
    Kind.APK -> app.packageManager.getPackageArchiveInfo(i.path, 0)?.let { p -> listOf(t("Pakiet", "Package") to p.packageName, t("Wersja", "Version") to "${p.versionName} (${p.longVersionCode})", "Android" to "API ${p.applicationInfo?.minSdkVersion}+") } ?: emptyList(); else -> emptyList() }
  companion object { const val UP = ".." }
}
object Clip { fun text(s: String) { act.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("", s)); toast(t("Skopiowano", "Copied")) } }

/** Uchwyt szybkiego przewijania z dymkiem: litera, data albo rozmiar. */
@SuppressLint("ViewConstructor")
class FastScroll(private val rv: RecyclerView, private val tag: (Int) -> String) : View(act) {
  private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val txt = Look.paint(17, Look.ink, 1).apply { textAlign = Paint.Align.CENTER }; private var drag = false; private val show = Spring(k = 260f, c = 32f, eps = 0.01f) { invalidate() }; private val hide = Runnable { if (!drag) show.go(0f) }
  private val span get() = rv.computeVerticalScrollRange() - rv.computeVerticalScrollExtent(); private val h = dpf(46); private val long get() = span > rv.height * 2
  init { rv.addOnScrollListener(object : RecyclerView.OnScrollListener() { override fun onScrolled(r: RecyclerView, dx: Int, dy: Int) { if (dy != 0 && long) { show.go(1f); removeCallbacks(hide); postDelayed(hide, 1400); invalidate() } } }) }
  private fun y() = (height - h) * (rv.computeVerticalScrollOffset().toFloat() / span.coerceAtLeast(1)).coerceIn(0f, 1f)
  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(e: MotionEvent): Boolean {
    if (e.actionMasked == MotionEvent.ACTION_DOWN && (!long || show.x < 0.5f || e.x < width - dp(34) || abs(e.y - y() - h / 2) > h)) return false
    drag = e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL; parent.requestDisallowInterceptTouchEvent(drag); if (drag) { val n = rv.adapter!!.itemCount; (rv.layoutManager as GridLayoutManager).scrollToPositionWithOffset((((e.y - h / 2) / (height - h)).coerceIn(0f, 1f) * (n - 1)).toInt(), 0) } else postDelayed(hide, 1000); invalidate(); return true
  }
  override fun onDraw(c: Canvas) { val a = show.x; if (a < 0.02f || !long) return; val y = y(); val w = width.toFloat(); p.color = alpha(Look.accent, (if (drag) 1f else 0.7f) * a); val t = dpf(if (drag) 7 else 5); c.drawRoundRect(w - dpf(5) - t, y, w - dpf(5), y + h, t, t, p)
    if (drag) { val s = tag((rv.layoutManager as GridLayoutManager).findFirstVisibleItemPosition()); if (s.isNotEmpty()) { val tw = maxOf(txt.measureText(s) + dpf(26), dpf(48)); val r = w - dpf(26); p.color = Look.accent; c.drawRoundRect(r - tw, y - dpf(1), r, y + h + dpf(1), dpf(24), dpf(24), p); c.drawText(s, r - tw / 2, y + h / 2 - (txt.ascent() + txt.descent()) / 2, txt) } } }
}
