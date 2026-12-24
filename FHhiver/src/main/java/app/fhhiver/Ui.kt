package app.fhhiver

import android.annotation.SuppressLint
import android.graphics.*
import android.text.InputType
import android.text.TextUtils
import android.view.*
import android.widget.*
import kotlin.math.abs

@SuppressLint("StaticFieldLeak") lateinit var act: Main

fun label(s: CharSequence, size: Number = 15, color: Int = Look.text, weight: Int = 0, lines: Int = 1) = TextView(act).style(size, color, weight).apply {
  text = s; maxLines = lines; ellipsize = TextUtils.TruncateAt.END; if (lines > 1) setLineSpacing(0f, 1.15f)
}
fun image(d: String, size: Int = 22, color: Int = Look.text) = ImageView(act).apply { setImageDrawable(Icon(d, color, size)); scaleType = ImageView.ScaleType.CENTER }
fun col(vararg v: View) = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; v.forEach { addView(it, -1, -2) } }
fun line() = LinearLayout(act).apply { gravity = Gravity.CENTER_VERTICAL }
fun lp(w: Int, h: Int, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight).apply { setMargins(dp(l), dp(t), dp(r), dp(b)) }
fun box(w: Int, h: Int, g: Int = Gravity.TOP or Gravity.START) = FrameLayout.LayoutParams(w, h, g)

@SuppressLint("ClickableViewAccessibility")
fun <T : View> T.tap(small: Boolean = true, click: () -> Unit): T {
  val s = Spring(1f, 600f, 34f, 0.001f) { scaleX = it; scaleY = it }
  setOnTouchListener { _, e -> when (e.actionMasked) { MotionEvent.ACTION_DOWN -> s.go(if (small) 0.92f else 0.975f); MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> s.go(1f) }; false }
  setOnClickListener { buzz(this); click() }; return this
}

fun toast(s: String, action: String? = null, click: () -> Unit = {}) { ui.post {
  val m = runCatching { act }.getOrNull() ?: return@post; if (m.isDestroyed) return@post
  m.overlay.findViewWithTag<View>("toast")?.let { m.overlay.removeView(it) }
  val g = Glass(m, m.scene, dpf(22)); g.tag = "toast"
  g.addView(line().apply { setPadding(dp(18), dp(13), dp(18), dp(13)); addView(label(s, 14, weight = 1, lines = 3), lp(0, -2, weight = 1f)); action?.let { a -> addView(label(a, 14, Look.accent, 1).tap { m.overlay.removeView(g); click() }, lp(-2, -2, 14)) } }, -1, -2)
  m.overlay.addView(g, box(minOf(m.root.width - dp(28), dp(460)), -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = m.bottomInset + dp(92) })
  val y = Spring(dpf(90), 380f, 28f, 0.3f) { g.translationY = it; g.alpha = 1 - (it / dpf(90)).coerceIn(0f, 1f) }; g.translationY = dpf(90); y.go(0f)
  ui.postDelayed({ if (g.parent != null) { y.go(dpf(90)); ui.postDelayed({ m.overlay.removeView(g) }, 260) } }, if (action != null) 6000 else 3200)
} }

class Toggle(var on: Boolean) : View(act) {
  private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val s = Spring(if (on) 1f else 0f, 500f, 30f, 0.005f) { invalidate() }
  fun set(x: Boolean) { on = x; s.go(if (x) 1f else 0f) }
  override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(48), dp(28))
  override fun onDraw(c: Canvas) {
    val r = height / 2f; val t = s.x.coerceIn(0f, 1f); p.color = blend(blend(Look.bg, Look.text, 0.22f), Look.accent, t); c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, p)
    val w = dpf(5) * (1 - abs(2 * t - 1)); val x = mix(r, width - r, s.x); p.color = if (t > 0.5f) Look.ink else Color.WHITE; c.drawRoundRect(x - r + dpf(3) - w, dpf(3), x + r - dpf(3) + w, height - dpf(3), r, r, p)
  }
}

@SuppressLint("ViewConstructor")
class Slider(private val min: Int, private val max: Int, var value: Int, private val step: Int = 1, private val move: (Int, Boolean) -> Unit) : View(act) {
  private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val grow = Spring(k = 400f, c = 28f, eps = 0.01f) { invalidate() }
  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(e: MotionEvent): Boolean {
    val r = dpf(13); val f = ((e.x - r) / (width - 2 * r)).coerceIn(0f, 1f); val n = (min + Math.round(f * (max - min) / step) * step).coerceIn(min, max)
    when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); grow.go(1f) }; MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> grow.go(0f) }
    val end = e.actionMasked == MotionEvent.ACTION_UP; if (n != value || end) { if (n != value && (n == min || n == max)) buzz(this); value = n; move(n, end) }; invalidate(); return true
  }
  override fun onDraw(c: Canvas) {
    val y = height / 2f; val h = dpf(3); val r = dpf(13); val x = r + (width - 2 * r) * (value - min) / (max - min).coerceAtLeast(1); p.color = alpha(Look.text, 0.16f); c.drawRoundRect(r, y - h, width - r, y + h, h, h, p)
    p.color = Look.accent; c.drawRoundRect(r, y - h, x, y + h, h, h, p); val g = grow.x; val w = dpf(12) + dpf(5) * g; val b = dpf(9) + dpf(3) * g
    p.setShadowLayer(dpf(4), 0f, dpf(1), 0x50000000); p.color = Color.WHITE; c.drawRoundRect(x - w, y - b, x + w, y + b, b, b, p); p.clearShadowLayer()
  }
}

/** Lista wierszy używana w panelach i na stronach. */
open class Rows(private val inSheet: Boolean = false) : LinearLayout(act) {
  init { orientation = VERTICAL }
  private var card: LinearLayout? = null
  fun section(s: String) { card = null; addView(label(s, 13, Look.muted, 1), lp(-1, -2, 18, 20, 18, 8)) }
  fun put(v: View, h: Int = -2) { val c = card ?: LinearLayout(act).apply { orientation = VERTICAL; background = round(Look.card, Look.corner); setPadding(0, dp(4), 0, dp(4)) }.also { card = it; addView(it, lp(-1, -2, if (inSheet) 0 else 14, 0, if (inSheet) 0 else 14, 10)) }; c.addView(v, -1, h) }
  fun gap() { card = null }
  fun row(icon: String?, title: String, sub: String? = null, value: String? = null, tint: Int = Look.text, end: View? = null, click: (() -> Unit)? = null): LinearLayout {
    val r = line().apply {
      minimumHeight = dp(54); setPadding(dp(16), dp(9), dp(16), dp(9)); icon?.let { addView(image(it, 22, if (tint == Look.text) Look.accent else tint), lp(dp(24), dp(24), r = 14)) }
      addView(col(label(title, 15, tint, if (sub != null) 1 else 0, 2)).apply { sub?.let { addView(label(it, 12.5f, Look.muted, lines = 4), lp(-1, -2, t = 3)) } }, lp(0, -2, weight = 1f))
      value?.let { addView(label(it, 14, Look.muted, 1).apply { tag = "value"; maxWidth = dp(170); gravity = Gravity.END }, lp(-2, -2, 10)) }; end?.let { addView(it, lp(-2, -2, 12)) }
    }
    click?.let { r.tap(false, it) }; put(r); return r
  }
  fun toggle(icon: String?, title: String, o: Opt<Boolean>, sub: String? = null, after: () -> Unit = {}) { val s = Toggle(o.v); row(icon, title, sub, end = s) { o.v = !o.v; s.set(o.v); after() }.contentDescription = title }
  fun slider(title: String, o: Opt<Int>, min: Int, max: Int, unit: String = "", step: Int = 1, show: (Int) -> String = { "$it$unit" }, live: () -> Unit = {}, after: () -> Unit = {}) {
    val v = label(show(o.v), 14, Look.accent, 1)
    put(col(line().apply { addView(label(title, 15), lp(0, -2, weight = 1f)); addView(v) }).apply { clipToPadding = false; setPadding(dp(16), dp(11), dp(16), dp(3)); addView(Slider(min, max, o.v, step) { n, end -> o.v = n; v.text = show(n); live(); if (end) after() }.apply { contentDescription = title }, lp(-1, dp(40), -8, 0, -8)) })
  }
  fun choice(icon: String?, title: String, o: Opt<Int>, names: List<String>, sub: String? = null, after: () -> Unit = {}) {
    lateinit var r: View
    r = row(icon, title, sub, names.getOrElse(o.v) { "" }) { Sheet(title) { names.forEachIndexed { i, n -> row(if (i == o.v) Ic.CHECK else null, n) { o.v = i; r.findViewWithTag<TextView>("value").text = n; close(); after() } } } }
  }
  fun chips(names: List<String>, selected: Int, pick: (Int) -> Unit): HorizontalScrollView {
    val l = line().apply { setPadding(dp(12), dp(6), dp(12), dp(6)) }; val h = HorizontalScrollView(act).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; addView(l) }
    fun mark(k: Int) { for (i in 0 until l.childCount) (l.getChildAt(i) as TextView).apply { setTextColor(if (i == k) Look.ink else Look.text); background = round(if (i == k) Look.accent else Look.raised, dpf(18)); isSelected = i == k } }
    names.forEachIndexed { i, n -> l.addView(label(n, 14, weight = 1).apply { gravity = Gravity.CENTER; setPadding(dp(15), 0, dp(15), 0) }.tap { mark(i); pick(i) }, lp(-2, dp(36), r = 7)) }
    mark(selected); put(h); if (selected > 2) h.post { h.scrollTo(l.getChildAt(selected).left - dp(60), 0) }; return h
  }
  fun field(hint: String, value: String = "", secret: Boolean = false, change: (String) -> Unit = {}): EditText {
    val e = EditText(act).style(15).apply { setHint(hint); contentDescription = hint; setHintTextColor(Look.muted); setText(value); isSingleLine = true; background = round(Look.raised, dpf(14)); setPadding(dp(14), 0, dp(14), 0)
      if (secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; typeface = Look.face(0)
      addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}; override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}; override fun afterTextChanged(s: android.text.Editable) = change(s.toString()) }) }
    val l = FrameLayout(act).apply { setPadding(dp(12), dp(6), dp(12), dp(6)); addView(e, -1, dp(48)) }
    if (secret) { var show = false; val eye = image(Ic.EYE, 20, Look.muted); e.setPadding(dp(14), 0, dp(50), 0); eye.contentDescription = t("Pokaż hasło", "Show password"); l.addView(eye.tap { show = !show; e.inputType = InputType.TYPE_CLASS_TEXT or if (show) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD; e.typeface = Look.face(0); e.setSelection(e.length()); eye.setImageDrawable(Icon(if (show) Ic.EYE_OFF else Ic.EYE, Look.muted, 20)) }, box(dp(48), dp(48), Gravity.END)) }
    put(l); return e
  }
  fun note(s: String, color: Int = Look.muted): TextView = label(s, 14, color, lines = 60).also { it.setPadding(dp(16), dp(8), dp(16), dp(8)); put(it) }
  fun button(s: String, danger: Boolean = false, click: () -> Unit) { card = null; addView(label(s, 15.5f, if (danger) Color.WHITE else Look.ink, 1).apply { gravity = Gravity.CENTER; background = round(if (danger) 0xFFC2321C.toInt() else Look.accent, dpf(26)) }.tap(false, click), lp(-1, dp(52), if (inSheet) 0 else 14, 6, if (inSheet) 0 else 14, 6)) }
  /** Kafelki z ikonami, po [n] w rzędzie. */
  fun tiles(list: List<Triple<String, String, () -> Unit>>, n: Int = 4) { card = null; list.chunked(n).forEach { part -> addView(line().apply {
    part.forEach { (i, s, f) -> addView(col().apply { gravity = Gravity.CENTER; contentDescription = s; background = round(Look.card, Look.corner); setPadding(dp(4), dp(13), dp(4), dp(11)); addView(image(i, 24, Look.accent), lp(-1, dp(26))); addView(label(s, 12, weight = 1, lines = 2).apply { gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER }, lp(-1, dp(32), t = 6)) }.tap(click = f), lp(0, -2, 4, 4, 4, 4, 1f)) }
    repeat(n - part.size) { addView(View(act), lp(0, 1, 4, 0, 4, 0, 1f)) }
  }, lp(-1, -2, if (inSheet) -4 else 10, 0, if (inSheet) -4 else 10)) } }
}

/** Szklany panel z dołu ekranu; zsuwa się go palcem. */
class Sheet(title: String?, private val build: Sheet.() -> Unit) : Rows(true) {
  private val m = act; private val shade = View(m).apply { setBackgroundColor(Color.BLACK); alpha = 0f; setOnClickListener { close() } }
  private val glass = Glass(m, m.scene, dpf(32)); private val foot = FrameLayout(m); private var closing = false; var onClose: () -> Unit = {}
  private val y = Spring(1f, 330f, 32f, 0.001f) { glass.translationY = it.coerceAtLeast(-0.03f) * (glass.height + dp(40)); shade.alpha = (1 - it).coerceIn(0f, 1f) * if (Look.amoled) 0.6f else 0.35f }
  init {
    val scroll = object : ScrollView(m) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, MeasureSpec.makeMeasureSpec(minOf(MeasureSpec.getSize(h), (m.root.height * 0.68f).toInt()), MeasureSpec.AT_MOST)) }
    scroll.isVerticalScrollBarEnabled = false; scroll.overScrollMode = View.OVER_SCROLL_NEVER; setPadding(dp(12), 0, dp(12), dp(14)); scroll.addView(this, -1, -2)
    val head = col().apply { gravity = Gravity.CENTER_HORIZONTAL; addView(View(m).apply { background = round(alpha(Look.text, 0.25f), dpf(2)) }, lp(dp(36), dp(4), t = 9)); if (title != null) addView(label(title, 20, weight = 2, lines = 2), lp(-1, -2, 24, 12, 24, 12)) else setPadding(0, 0, 0, dp(14)) }
    var from = 0f
    @SuppressLint("ClickableViewAccessibility")
    head.setOnTouchListener { _, e -> when (e.actionMasked) { MotionEvent.ACTION_DOWN -> from = e.rawY; MotionEvent.ACTION_MOVE -> y.jump(((e.rawY - from) / glass.height).coerceAtLeast(0f)); else -> if (y.x > 0.22f) close() else y.go(0f) }; true }
    glass.isClickable = true; glass.addView(col().apply { addView(head, -1, -2); addView(scroll, lp(-1, -2)); addView(foot, lp(-1, -2)) }, -1, -2)
    m.hideKeyboard(); m.overlay.addView(shade, -1, -1); m.overlay.addView(glass, box(minOf(m.root.width - dp(16), dp(480)), -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)); m.sheets += this; place(); build(); glass.translationY = 9999f; glass.post { y.jump(1f); y.go(0f) }
  }
  fun place() { (glass.layoutParams as FrameLayout.LayoutParams).bottomMargin = maxOf(m.bottomInset, m.keyboard) + dp(8); glass.requestLayout() }
  /** Główny przycisk przypięty pod przewijaną treścią. */
  fun pinned(s: String, click: () -> Unit) { foot.removeAllViews(); foot.setPadding(dp(12), dp(8), dp(12), dp(14)); foot.addView(label(s, 15.5f, Look.ink, 1).apply { gravity = Gravity.CENTER; background = round(Look.accent, dpf(26)) }.tap(false, click), box(-1, dp(52))) }
  fun again() { removeAllViews(); gap(); build() }
  fun close() { if (closing) return; closing = true; m.sheets -= this; m.hideKeyboard(); shade.isClickable = false; y.go(1f); onClose(); ui.postDelayed({ m.overlay.removeView(shade); m.overlay.removeView(glass) }, if (S.motion.v == 0) 0 else 330) }
}
fun ask(title: String, text: String, yes: String, danger: Boolean = false, go: () -> Unit) = sheet(title) { note(text); button(yes, danger) { close(); go() } }
fun prompt(title: String, value: String, ok: String, select: Int = value.length, go: (String) -> Unit) = sheet(title) {
  val e = field(title, value); button(ok) { val s = e.text.toString().trim(); if (s.isNotEmpty()) { close(); go(s) } }; e.post { e.requestFocus(); e.setSelection(0, select.coerceIn(0, e.length())); act.keyboard(e) }
}
fun sheet(title: String?, build: Sheet.() -> Unit) { Sheet(title, build) }
fun btn(icon: String, name: String, go: () -> Unit) = Triple(icon, name, go)
