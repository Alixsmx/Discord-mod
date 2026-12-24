package app.fhhiver

import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.animation.PathInterpolator
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser

fun dp(v: Number) = (v.toFloat() * app.resources.displayMetrics.density).toInt()
fun dpf(v: Number) = v.toFloat() * app.resources.displayMetrics.density
fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
fun alpha(color: Int, a: Float) = (color and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
fun blend(a: Int, b: Int, t: Float) = ColorUtils.blendARGB(a, b, t.coerceIn(0f, 1f))
fun round(color: Int, radius: Float = Look.corner * 0.7f) = GradientDrawable().apply { setColor(color); cornerRadius = radius }
val EASE = PathInterpolator(0.2f, 0f, 0f, 1f)

/** Kolory, kroje i kształty liczone z ustawień. */
object Look {
  class Base(val pl: String, val en: String, val color: Int)
  val bases = listOf(Base("AMOLED", "AMOLED", 0xFF000000.toInt()), Base("Noc", "Night", 0xFF08080B.toInt()), Base("Grafit", "Graphite", 0xFF17181C.toInt()), Base("Szary", "Gray", 0xFF2D2F36.toInt()),
    Base("Srebrny", "Silver", 0xFFD5D7DC.toInt()), Base("Biały", "White", Color.WHITE), Base("Perłowy", "Pearl", 0xFFF1F1F4.toInt()), Base("Kremowy", "Cream", 0xFFF6EFE2.toInt()),
    Base("Granat", "Navy", 0xFF0A1122.toInt()), Base("Las", "Forest", 0xFF0B1711.toInt()), Base("Śliwka", "Plum", 0xFF190E1F.toInt()), Base("Własny", "Custom", 0))
  val accents = intArrayOf(0xFFFFB23E.toInt(), 0xFFFF7A5C.toInt(), 0xFFFF5C7A.toInt(), 0xFFFF7AC6.toInt(), 0xFFC58BFF.toInt(), 0xFF8F9BFF.toInt(), 0xFF86B8FF.toInt(), 0xFF4FC3F7.toInt(),
    0xFF45D6C4.toInt(), 0xFF6FD3A8.toInt(), 0xFF8EDB5E.toInt(), 0xFFD8E04E.toInt(), 0xFFFFD84D.toInt(), 0xFFF3F1EC.toInt(), 0xFF9AA4B2.toInt())

  var bg = 0; private set
  var text = 0; private set
  var muted = 0; private set
  var card = 0; private set
  var raised = 0; private set
  var line = 0; private set
  var accent = 0; private set
  /** Napis na tle w kolorze accent. */
  var ink = 0; private set
  var danger = 0; private set
  var good = 0; private set
  var light = false; private set
  var amoled = false; private set
  var corner = 0f; private set

  fun update(c: Configuration) {
    val day = c.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
    val b = if (S.auto.v && day) S.dayBase.v else S.base.v
    bg = if (b == bases.lastIndex) S.ownBase.v or (0xFF shl 24) else bases.getOrElse(b) { bases[1] }.color
    // Pod zdjęciem o jasności napisów decyduje przyciemnienie, a nie sam kolor tła.
    light = ColorUtils.calculateLuminance(bg) > 0.35
    amoled = bg == Color.BLACK && S.wall.v.isEmpty()
    text = if (light) 0xFF17171B.toInt() else 0xFFF3F1EC.toInt()
    muted = blend(text, bg, if (light) 0.36f else 0.38f)
    card = if (amoled) 0xFF0F0F12.toInt() else if (light) (if (bg == Color.WHITE) 0x0D101020 else 0x80FFFFFF.toInt()) else 0x14FFFFFF
    raised = if (amoled) 0xFF1C1C20.toInt() else if (light) 0x17101020 else 0x24FFFFFF
    line = alpha(text, 0.09f)
    val raw = if (S.dynamic.v && Build.VERSION.SDK_INT >= 31) app.getColor(if (light) android.R.color.system_accent1_600 else android.R.color.system_accent1_200) else S.accent.v or (0xFF shl 24)
    accent = readable(raw, bg)
    ink = if (ColorUtils.calculateLuminance(accent) > 0.36) 0xFF16120A.toInt() else Color.WHITE
    danger = if (light) 0xFFC2321C.toInt() else 0xFFFF8A7A.toInt()
    good = if (light) 0xFF1B7F4C.toInt() else 0xFF6FD3A8.toInt()
    corner = dpf(S.corner.v)
    faces.clear()
  }

  /** Przyciemnia albo rozjaśnia kolor, aż będzie czytelny na danym tle. */
  fun readable(color: Int, on: Int, ratio: Double = 3.2): Int {
    val hsl = FloatArray(3); ColorUtils.colorToHSL(color, hsl); var c = color or (0xFF shl 24); val step = if (ColorUtils.calculateLuminance(on) > 0.35) -0.03f else 0.03f
    var n = 0; while (ColorUtils.calculateContrast(c, on or (0xFF shl 24)) < ratio && n++ < 30) { hsl[2] = (hsl[2] + step).coerceIn(0f, 1f); c = ColorUtils.HSLToColor(hsl) }
    return c
  }
  fun hue(color: Int, by: Float) = FloatArray(3).let { ColorUtils.colorToHSL(color, it); it[0] = (it[0] + by + 360) % 360; ColorUtils.HSLToColor(it) }
  val folder get() = if (S.folderColor.v == 0) accent else readable(S.folderColor.v, bg, 2.0)

  private val faces = HashMap<Int, Typeface>()
  /** Krój: 0 zwykły, 1 półgruby, 2 tytułowy. */
  fun face(weight: Int): Typeface = faces.getOrPut(weight) {
    val w = intArrayOf(450, 600, 680)[weight] + if (S.textBold.v) 130 else 0
    when (S.font.v) {
      0 -> Typeface.Builder(app.assets, if (weight == 2) "title.ttf" else "body.ttf").setFontVariationSettings("'wght' $w").setWeight(w).build()
      2 -> Typeface.create(Typeface.MONOSPACE, w, false); 3 -> Typeface.create(Typeface.SERIF, w, false); else -> Typeface.create(Typeface.DEFAULT, w, false)
    } ?: Typeface.DEFAULT
  }
  fun sp(size: Number) = size.toFloat() * S.textSize.v / 100f
  fun paint(size: Number, color: Int = text, weight: Int = 0) = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = face(weight); this.color = color; fontFeatureSettings = "tnum"
    textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sp(size), app.resources.displayMetrics)
  }

  /** Gotowe style: każdy ustawia tło, akcent, poświatę i szkło jednym dotknięciem. */
  class Style(val pl: String, val en: String, val base: Int, val accent: Int, val glow: Int, val glowStyle: Int, val glass: Int)
  val styles = listOf(
    Style("FHtube", "FHtube", 1, 0xFFFFB23E.toInt(), 60, 1, 0), Style("AMOLED", "AMOLED", 0, 0xFFF3F1EC.toInt(), 0, 0, 0), Style("Szary", "Gray", 3, 0xFFF3F1EC.toInt(), 25, 0, 1), Style("Biały", "White", 5, 0xFF2563C9.toInt(), 35, 1, 1),
    Style("Srebro", "Silver", 4, 0xFF17171B.toInt(), 30, 0, 2), Style("Zorza", "Aurora", 8, 0xFF45D6C4.toInt(), 95, 2, 2), Style("Zachód", "Sunset", 10, 0xFFFF7A5C.toInt(), 90, 1, 0), Style("Las", "Forest", 9, 0xFF8EDB5E.toInt(), 70, 1, 0),
    Style("Ocean", "Ocean", 8, 0xFF4FC3F7.toInt(), 80, 1, 2), Style("Neon", "Neon", 0, 0xFFFF5CD6.toInt(), 75, 2, 2), Style("Sakura", "Sakura", 6, 0xFFE0457B.toInt(), 55, 1, 1), Style("Kawa", "Coffee", 7, 0xFF9A5B00.toInt(), 45, 1, 1))
  fun use(s: Style) { S.auto.v = false; S.dynamic.v = false; S.base.v = s.base; S.accent.v = s.accent; S.glow.v = s.glow; S.glowStyle.v = s.glowStyle; S.wall.v = ""; useGlass(glasses[s.glass]) }

  /** Gotowe rodzaje szkła: rozmycie, załamanie, głębokość, pryzmat, nasycenie, krycie, krawędź, ziarno, cień wewnątrz. */
  class GlassKind(val pl: String, val en: String, vararg val n: Int)
  val glasses = listOf(GlassKind("Klasyczne", "Classic", 8, 24, 24, 60, 150, 34, 60, 4, 35), GlassKind("Mrożone", "Frosted", 22, 14, 18, 20, 170, 46, 45, 8, 25),
    GlassKind("Kryształ", "Crystal", 2, 40, 30, 100, 135, 14, 95, 0, 50), GlassKind("Woda", "Water", 0, 34, 40, 45, 120, 6, 70, 0, 30), GlassKind("Dymne", "Smoked", 14, 20, 22, 30, 110, 72, 35, 6, 45), GlassKind("Delikatne", "Subtle", 12, 8, 12, 0, 130, 55, 25, 2, 15))
  private val glassOpts get() = listOf(S.gBlur, S.gBend, S.gDepth, S.gPrism, S.gColor, S.gTint, S.gRim, S.gGrain, S.gShade)
  fun useGlass(k: GlassKind) { glassOpts.forEachIndexed { i, o -> o.v = k.n[i] }; S.glass.v = true }
  fun isGlass(k: GlassKind) = glassOpts.withIndex().all { (i, o) -> o.v == k.n[i] }
}

/** Ikona rysowana linią; grubość linii wybiera się w ustawieniach. */
class Icon(private val data: String, color: Int = Look.text, private val dpSize: Int = 24, private val filled: Boolean = false) : Drawable() {
  private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE; this.color = color }
  var hue: Int get() = p.color; set(v) { if (p.color != v) { p.color = v; invalidateSelf() } }
  override fun getIntrinsicWidth() = dp(dpSize)
  override fun getIntrinsicHeight() = dp(dpSize)
  override fun draw(c: Canvas) {
    val b = bounds; if (b.isEmpty) return
    val k = minOf(b.width(), b.height()) / 24f; p.strokeWidth = S.iconLine.v / 10f
    c.save(); c.translate(b.exactCenterX() - 12 * k, b.exactCenterY() - 12 * k); c.scale(k, k); c.drawPath(path(data), p); c.restore()
  }
  override fun setAlpha(a: Int) { p.alpha = a; invalidateSelf() }
  override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
  @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
  companion object { private val paths = HashMap<String, Path>(); fun path(d: String): Path = paths.getOrPut(d) { PathParser.createPathFromPathData(d) } }
}

fun <T : TextView> T.style(size: Number, color: Int = Look.text, weight: Int = 0): T {
  typeface = Look.face(weight); setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, Look.sp(size)); setTextColor(color); fontFeatureSettings = "tnum"; includeFontPadding = false; return this
}
