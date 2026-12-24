package app.fhhiver

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.os.Build
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Sprężyna: płynnie goni [to] i zatrzymuje się sama. */
class Spring(var x: Float = 0f, private val k: Float = 420f, private val c: Float = 32f, private val eps: Float = 0.002f, private val step: (Float) -> Unit) : Choreographer.FrameCallback {
  var to = x; private set
  var v = 0f; private set
  private var last = 0L; private var on = false
  fun go(t: Float) { to = t; if (S.motion.v == 0) { x = t; v = 0f; step(x); return }; if (!on) { on = true; last = 0; Choreographer.getInstance().postFrameCallback(this) } }
  fun jump(t: Float) { x = t; to = t; v = 0f; step(x) }
  override fun doFrame(now: Long) {
    var dt = if (last == 0L) 0.008f else ((now - last) / 1e9f).coerceIn(0.001f, 0.04f); last = now; dt *= S.motion.v / 100f
    while (dt > 0) { val s = minOf(dt, 0.004f); v += ((to - x) * k - v * c) * s; x += v * s; dt -= s }
    if (abs(to - x) < eps && abs(v) < eps * 40) { x = to; v = 0f; on = false }
    step(x); if (on) Choreographer.getInstance().postFrameCallback(this)
  }
}

val liveGlass get() = Build.VERSION.SDK_INT >= 31 && S.glass.v

/** Warstwa, którą widać przez szkło. Szkło trzyma odnośnik do jej zapisu, więc odświeża się tylko wtedy, gdy coś się pod nim zmieni. */
class Backdrop(c: Context) : FrameLayout(c) {
  val node = RenderNode("tlo"); val panes = ArrayList<Glass>()
  override fun dispatchDraw(c: Canvas) {
    if (!liveGlass || !c.isHardwareAccelerated || width == 0 || height == 0) return super.dispatchDraw(c)
    node.setPosition(0, 0, width, height); val r = node.beginRecording()
    try { super.dispatchDraw(r) } finally { node.endRecording() }
    c.drawRenderNode(node); panes.forEach { it.stale() }
  }
  override fun onDescendantInvalidated(child: View, target: View) { super.onDescendantInvalidated(child, target); for (i in panes.indices) panes[i].stale() }
}

private const val SDF = """
float sd(float2 p, float2 h, float r) { float2 q = abs(p) - h + r; return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r; }
float2 slope(float2 p, float2 h, float r) {
  float2 q = abs(p) - h + r;
  float2 g = (q.x > 0.0 && q.y > 0.0) ? normalize(q) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
  return g * float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
}
"""

/** Soczewka: krawędź załamuje tło jak zaokrąglone szkło i rozszczepia kolory. */
private const val LENS = """
uniform shader content; uniform float2 size; uniform float radius; uniform float depth; uniform float bend; uniform float prism;
$SDF
half4 main(float2 xy) {
  float2 h = size * 0.5; float2 p = xy - h; float d = sd(p, h, radius);
  if (d < -depth) return content.eval(xy);
  float k = 1.0 + min(d, 0.0) / depth;
  float m = (1.0 - sqrt(max(1.0 - k * k, 0.0))) * bend;
  float2 n = normalize(slope(p, h, min(radius * 1.5, min(h.x, h.y))) + 0.8 * normalize(p + 0.001));
  float2 q = xy - n * m; float2 s = n * m * prism * (0.25 + 0.75 * abs(p.x * p.y) / (h.x * h.y));
  half4 g = content.eval(q);
  return half4(content.eval(q + s).r, g.g, content.eval(q - s).b, g.a);
}
"""

/** Powierzchnia szkła w jednym przebiegu: barwa, refleks krawędzi, cień wewnątrz, poświata pod palcem i ziarno. */
private const val SURFACE = """
uniform float2 size; uniform float radius; uniform float px; uniform float2 light; uniform float rim; uniform float shade; uniform float grain; uniform float3 touch;
layout(color) uniform half4 tint;
$SDF
half4 main(float2 xy) {
  float2 h = size * 0.5; float2 p = xy - h; float d = sd(p, h, radius);
  float f = dot(slope(p, h, min(radius * 1.5, min(h.x, h.y))), light);
  float edge = smoothstep(-1.7 * px, -0.3 * px, d); float soft = smoothstep(-13.0 * px, 0.0, d); soft *= soft;
  float w = rim * (edge * (0.14 + 0.86 * abs(f)) + soft * 0.16 * abs(f));
  w += touch.z * 0.34 * exp(-dot(xy - touch.xy, xy - touch.xy) / (2.0 * 44.0 * 44.0 * px * px));
  w += grain * (fract(sin(dot(floor(xy), float2(12.9898, 78.233))) * 43758.5453) - 0.5);
  float b = shade * soft * 0.55 * max(f, 0.0);
  half4 c = half4(tint.rgb * tint.a, tint.a);
  c = half4(c.rgb * (1.0 - b), c.a + (1.0 - c.a) * b);
  float s = clamp(w, 0.0, 1.0);
  return half4(c.rgb * (1.0 - s) + s, c.a + (1.0 - c.a) * s);
}
"""

/**
 * Płynne szkło nad [source]: rozmycie i nasycenie (Android 12+), soczewka i światło krawędzi (Android 13+).
 * Na starszych telefonach zostaje prawie kryjąca tafla z refleksem.
 */
open class Glass(c: Context, private val source: Backdrop, var corner: Float = Look.corner, private val drop: Boolean = false) : FrameLayout(c), ViewTreeObserver.OnPreDrawListener {
  var zoom = 1f
  private val node = RenderNode("szklo"); private val at = IntArray(2); private val from = IntArray(2)
  private var ox = 0; private var oy = 0; private var dirty = true; private var effectFor = 0L
  private val tint = Paint(); private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
  private var surface: Any? = null; private var lens: Any? = null
  private var tx = 0f; private var ty = 0f
  private val glow = Spring(k = 260f, c = 28f, eps = 0.01f) { invalidate() }
  private val r get() = minOf(corner, minOf(width, height) / 2f)
  init {
    setWillNotDraw(false); clipToOutline = true
    outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, r); o.alpha = 1f } }
    elevation = dpf(S.gShadow.v / 6f); val s = alpha(Color.BLACK, if (Look.light) 0.35f else 0.8f); outlineAmbientShadowColor = s; outlineSpotShadowColor = s
  }
  fun stale() { if (!dirty) { dirty = true; invalidate() } }
  /** Zmieniły się ustawienia szkła. */
  fun renew() { effectFor = 0; dirty = true; elevation = dpf(S.gShadow.v / 6f); invalidate() }
  override fun onAttachedToWindow() { super.onAttachedToWindow(); source.panes += this; viewTreeObserver.addOnPreDrawListener(this) }
  override fun onDetachedFromWindow() { source.panes -= this; viewTreeObserver.removeOnPreDrawListener(this); super.onDetachedFromWindow() }
  override fun onPreDraw(): Boolean { if (liveGlass && isShown) { place(); if (at[0] - from[0] != ox || at[1] - from[1] != oy) stale() }; return true }
  private fun place() { getLocationInWindow(at); source.getLocationInWindow(from) }
  override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); invalidateOutline(); dirty = true }

  private fun color(live: Boolean): Int {
    val base = blend(if (Look.light) Color.WHITE else if (Look.amoled) Color.BLACK else 0xFF101015.toInt(), Look.accent, S.gAccent.v / 100f * 0.6f)
    val a = S.gTint.v / 100f
    return alpha(base, if (drop) 0.06f else if (!live) 0.95f else if (Look.light) 0.18f + a * 0.8f else if (Look.amoled) 0.25f + a * 0.75f else a)
  }
  override fun onDraw(c: Canvas) {
    val live = liveGlass && c.isHardwareAccelerated && source.node.hasDisplayList() && width > 0
    if (live) { if (dirty) record(); c.drawRenderNode(node) }
    dirty = false
    if (Build.VERSION.SDK_INT >= 33 && c.isHardwareAccelerated) {
      val s = (surface as? RuntimeShader) ?: RuntimeShader(SURFACE).also { surface = it }
      val a = Math.toRadians(S.gAngle.v.toDouble() + tilt); s.setFloatUniform("size", width.toFloat(), height.toFloat()); s.setFloatUniform("radius", r); s.setFloatUniform("px", dpf(1))
      s.setFloatUniform("light", cos(a).toFloat(), sin(a).toFloat()); s.setFloatUniform("rim", S.gRim.v / 100f); s.setFloatUniform("shade", S.gShade.v / 100f); s.setFloatUniform("grain", S.gGrain.v / 100f)
      s.setFloatUniform("touch", tx, ty, glow.x * S.gTouch.v / 100f); s.setColorUniform("tint", color(live)); tint.shader = s; tint.color = Color.BLACK
      c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tint)
    } else {
      tint.color = color(live); c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tint)
      val a = S.gRim.v / 100f; rim.strokeWidth = dpf(1.5f); rim.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), intArrayOf(alpha(Color.WHITE, 0.45f * a), alpha(Color.WHITE, 0.08f * a), alpha(Color.WHITE, 0.2f * a)), null, Shader.TileMode.CLAMP)
      c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, rim)
    }
  }
  private fun record() {
    if (Build.VERSION.SDK_INT < 31) return
    place(); ox = at[0] - from[0]; oy = at[1] - from[1]; val w = width; val h = height; node.setPosition(0, 0, w, h)
    val key = w * 100_000L + h + 1; if (effectFor != key) { effectFor = key; node.setRenderEffect(effect(w, h)) }
    val rec = node.beginRecording()
    try { rec.scale(zoom / scaleX, zoom / scaleY, w / 2f, h / 2f); rec.translate(-ox.toFloat(), -oy.toFloat()); rec.drawColor(Look.bg); rec.drawRenderNode(source.node) } finally { node.endRecording() }
  }
  private fun effect(w: Int, h: Int): RenderEffect? {
    if (Build.VERSION.SDK_INT < 31) return null
    val m = ColorMatrix().apply { setSaturation(if (drop) 1.1f else S.gColor.v / 100f) }; var e = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(m))
    if (!drop && S.gBlur.v > 0) e = RenderEffect.createBlurEffect(dpf(S.gBlur.v), dpf(S.gBlur.v), e, Shader.TileMode.CLAMP)
    if (Build.VERSION.SDK_INT < 33 || S.gBend.v == 0) return e
    val s = (lens as? RuntimeShader) ?: RuntimeShader(LENS).also { lens = it }; val half = minOf(w, h) / 2f
    s.setFloatUniform("size", w.toFloat(), h.toFloat()); s.setFloatUniform("radius", r); s.setFloatUniform("depth", dpf(S.gDepth.v).coerceIn(1f, half)); s.setFloatUniform("bend", dpf(S.gBend.v).coerceAtMost(half)); s.setFloatUniform("prism", S.gPrism.v / 100f * 0.5f)
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(s, "content"), e)
  }

  /** Szklany przycisk: pod palcem rośnie, świeci i odskakuje. */
  @SuppressLint("ClickableViewAccessibility")
  fun button(name: String, hold: (() -> Unit)? = null, click: () -> Unit): Glass {
    contentDescription = name; val s = Spring(1f, 520f, 18f, 0.001f) { scaleX = it; scaleY = it }
    setOnClickListener { buzz(this); click() }; hold?.let { h -> setOnLongClickListener { buzz(this); h(); true } }
    setOnTouchListener { _, e ->
      when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> { s.go(1 + S.gElastic.v / 700f); tx = e.x; ty = e.y; glow.go(1f) }
        MotionEvent.ACTION_MOVE -> { tx = e.x; ty = e.y; invalidate() }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { s.go(1f); glow.go(0f) }
      }
      false
    }
    return this
  }
  companion object { var tilt = 0f }
}

fun buzz(v: View, strong: Boolean = false) {
  if (S.haptics.v == 0) return
  v.performHapticFeedback(if (strong || S.haptics.v == 2) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP)
}

/** Dolny pasek. Zaznaczenie jest kroplą szkła, którą można przeciągać palcem. */
@SuppressLint("ViewConstructor")
class NavBar(c: Context, private val items: List<Triple<Int, String, String>>, private val pick: (Int) -> Unit) : FrameLayout(c) {
  private val icons = items.map { Icon(it.third) }; private val text = Look.paint(10.5f, weight = 1).apply { textAlign = Paint.Align.CENTER }; private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
  private var at = 0; private var drag = false; private var downX = 0f; private val slop = ViewConfiguration.get(c).scaledTouchSlop
  var drop: Glass? = null; var bar: View? = null
  private val pad = dpf(5); val cell get() = (width - 2 * pad) / items.size
  private val grow = Spring(k = 300f, c = 30f, eps = 0.01f) { move() }
  private val pos = Spring(k = 430f, c = 31f, eps = 0.5f) { move(); if (!drag && abs(it - centre(at)) < 3) grow.go(0f) }
  private fun centre(i: Int) = pad + cell * (i + 0.5f)
  init { setWillNotDraw(false); items.forEachIndexed { i, it -> addView(View(c).apply { contentDescription = it.second; setOnClickListener { v -> buzz(v); pick(items[i].first) } }) } }
  fun select(id: Int) { at = items.indexOfFirst { it.first == id }.coerceAtLeast(0); if (width > 0) { if (abs(pos.x - centre(at)) > 3) grow.go(1f); pos.go(centre(at)) } }
  override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) { for (i in 0 until childCount) getChildAt(i).layout((pad + cell * i).toInt(), 0, (pad + cell * (i + 1)).toInt(), b - t); if (ch) pos.jump(centre(at)) }
  private fun move() {
    invalidate(); val d = drop ?: return; val g = grow.x
    if (g < 0.02f || !liveGlass || !S.gDrop.v || Build.VERSION.SDK_INT < 33) { d.visibility = View.INVISIBLE; return }
    val w = (cell + dpf(24)).toInt(); val h = height + dp(12); if (d.width != w || d.height != h) { d.layoutParams = LayoutParams(w, h); d.layout(0, 0, w, h) }
    val b = bar!!; val fast = (abs(pos.v) / (cell * 14)).coerceAtMost(1f)
    d.visibility = View.VISIBLE; d.zoom = 1 + 0.16f * g; d.scaleX = mix(cell / w, 1f, g) * (1 + 0.2f * fast); d.scaleY = mix((height - dpf(10)) / h, 1f, g) * (1 - 0.1f * fast)
    d.alpha = (g * 1.8f).coerceAtMost(1f); d.translationX = b.x + pos.x - w / 2f; d.translationY = b.y + b.height / 2f - h / 2f; d.stale(); d.invalidate()
  }
  override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
    if (e.actionMasked == MotionEvent.ACTION_DOWN) downX = e.x
    if (e.actionMasked == MotionEvent.ACTION_MOVE && !drag && abs(e.x - downX) > slop) { drag = true; grow.go(1f) }
    return drag
  }
  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(e: MotionEvent): Boolean {
    if (!drag) return false
    val x = e.x.coerceIn(centre(0), centre(items.lastIndex)); val i = ((x - pad) / cell).toInt().coerceIn(items.indices)
    if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) { drag = false; if (e.actionMasked == MotionEvent.ACTION_UP && i != at) { buzz(this); pick(items[i].first) } else pos.go(centre(at)) } else pos.go(x)
    return true
  }
  override fun onDraw(c: Canvas) {
    val h = height.toFloat(); val rest = if (drop?.visibility == View.VISIBLE) 1 - grow.x.coerceIn(0f, 1f) else 1f; val rr = (h - 2 * pad) / 2
    fill.color = alpha(Look.text, 0.15f * rest); c.drawRoundRect(pos.x - cell / 2, pad, pos.x + cell / 2, h - pad, rr, rr, fill)
    val s = dp(22); val label = S.barLabels.v; val top = if (label) (h - s - dpf(15)) / 2 else (h - s) / 2
    items.forEachIndexed { i, it ->
      val m = centre(i); val near = (1 - abs(m - pos.x) / cell).coerceIn(0f, 1f); val col = blend(Look.muted, Look.accent, near); icons[i].hue = col
      icons[i].setBounds((m - s / 2).toInt(), top.toInt(), (m + s / 2).toInt(), top.toInt() + s); icons[i].draw(c)
      if (label) { text.color = col; c.drawText(it.second, m, top + s + dpf(13), text) }
    }
  }
}

/** Tło aplikacji: kolor, zdjęcie i poświata, dzięki której szkło ma co załamywać. */
class Wall(c: Context) : View(c) {
  private val p = Paint(); private var photo: Bitmap? = null; private var phase = 0f; private val src = Rect(); private val dst = Rect()
  init { if (S.wall.v.isNotEmpty()) load({ photo(S.wall.v) }, {}) { photo = it; invalidate() } }
  private fun photo(path: String): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true; BitmapFactory.decodeFile(path, this); inJustDecodeBounds = false; inSampleSize = maxOf(1, maxOf(outWidth, outHeight) / 1600) }
    val b = BitmapFactory.decodeFile(path, o) ?: return null; val k = 1 + S.wallBlur.v / 2
    return if (k == 1) b else Bitmap.createScaledBitmap(b, maxOf(2, b.width / k), maxOf(2, b.height / k), true)
  }
  override fun onDraw(c: Canvas) {
    c.drawColor(Look.bg); val w = width.toFloat(); val h = height.toFloat()
    photo?.let { b ->
      val k = maxOf(w / b.width, h / b.height); val sw = (w / k).toInt(); val sh = (h / k).toInt(); src.set((b.width - sw) / 2, (b.height - sh) / 2, (b.width + sw) / 2, (b.height + sh) / 2); dst.set(0, 0, width, height)
      p.shader = null; p.isFilterBitmap = true; p.color = Color.BLACK; c.drawBitmap(b, src, dst, p); c.drawColor(alpha(Look.bg, S.wallDim.v / 100f))
    }
    if (S.glow.v == 0) return
    val a = Look.accent; val s = S.glow.v / 100f * if (Look.light) 0.45f else 0.6f
    val col = when (S.glowStyle.v) { 0 -> intArrayOf(a, a); 1 -> intArrayOf(a, Look.hue(a, -32f)); else -> intArrayOf(a, Look.hue(a, 70f), Look.hue(a, 180f)) }
    val spots = arrayOf(0.1f to 0f, 0.95f to 0.2f, 0.3f to 0.95f); val o = sin(phase) * 0.08f; val q = cos(phase * 0.7f) * 0.05f
    col.forEachIndexed { i, x -> val r = w * (0.95f - i * 0.1f); val sgn = if (i % 2 == 0) 1 else -1
      p.shader = RadialGradient(w * (spots[i].first + o * sgn), h * (spots[i].second + q * sgn), r, intArrayOf(alpha(x, s * (1 - i * 0.2f)), alpha(x, s * 0.4f), alpha(x, 0f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p) }
    if (S.glowMove.v && S.motion.v > 0) { phase += 0.012f; postInvalidateDelayed(33) }
  }
}
