package pl.fhweb.browser.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RemoveModerator
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Mark
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Element wjeżdża z kolejką: im większy [index], tym później. */
fun Modifier.appear(index: Int = 0): Modifier = composed {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(420, index.coerceAtMost(9) * 45, FastOutSlowInEasing)) }
    graphicsLayer {
        alpha = shown.value
        translationY = (1 - shown.value) * 28.dp.toPx()
        scaleX = 0.92f + 0.08f * shown.value
        scaleY = scaleX
    }
}

/** Sprężyste wciśnięcie. */
fun Modifier.press(source: InteractionSource, depth: Float = 0.8f): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) depth else 1f, spring(0.42f, Spring.StiffnessMedium), label = "press")
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** Zmienia zawartość z obrotem i sprężyną, np. tarcza włączona/wyłączona. */
@Composable
fun <T> Morph(state: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) = AnimatedContent(
    state, modifier,
    transitionSpec = {
        (scaleIn(spring(0.45f, Spring.StiffnessMediumLow), 0.2f) + fadeIn(tween(120))) togetherWith
            (scaleOut(tween(140), 0.2f) + fadeOut(tween(120)))
    },
    contentAlignment = Alignment.Center,
    label = "morph",
) { content(it) }

/** Liczba przewijająca się jak licznik. */
@Composable
fun RollingNumber(value: Int, content: @Composable (Int) -> Unit) = AnimatedContent(
    value,
    transitionSpec = {
        val up = if (targetState > initialState) 1 else -1
        (slideInVertically(bouncy()) { it * up } + fadeIn()) togetherWith (slideOutVertically(tween(160)) { -it * up } + fadeOut())
    },
    contentAlignment = Alignment.Center,
    label = "number",
) { content(it) }

/** Logo z obracającym się pierścieniem światła. */
@Composable
fun LivingLogo(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val spin = rememberInfiniteTransition(label = "ring")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "spin")
    Box(modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { rotationZ = spin.value }.drawBehind {
                drawCircle(
                    Brush.sweepGradient(listOf(Ground.copy(alpha = 0f), Muted.copy(alpha = 0.3f), Accent, Ground.copy(alpha = 0f))),
                    radius = size.minDimension / 2 - 2.dp.toPx(), style = Stroke(2.dp.toPx()),
                )
            }
        )
        content()
    }
}

/** Dryfujące punkty połączone liniami. Rysowane bez rekompozycji, jedna pętla trwa minutę. */
@Composable
fun Constellation(modifier: Modifier) {
    val time = rememberInfiniteTransition(label = "stars")
        .animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "time")
    // x, y, promień orbity, prędkość (całkowita, żeby pętla była płynna)
    val stars = remember {
        val random = kotlin.random.Random(7)
        List(26) { floatArrayOf(random.nextFloat(), random.nextFloat(), 0.03f + random.nextFloat() * 0.06f, random.nextInt(1, 4).toFloat()) }
    }
    val points = remember { FloatArray(stars.size * 2) }
    Canvas(modifier) {
        val t = time.value
        val reach = 110.dp.toPx()
        stars.forEachIndexed { i, (x, y, orbit, speed) ->
            points[2 * i] = (x + orbit * cos(t * speed + i)) * size.width
            points[2 * i + 1] = (y + orbit * sin(t * speed + i * 2)) * size.height
        }
        for (i in stars.indices) {
            val from = Offset(points[2 * i], points[2 * i + 1])
            for (j in i + 1 until stars.size) {
                val distance = hypot(from.x - points[2 * j], from.y - points[2 * j + 1])
                if (distance < reach) {
                    drawLine(Accent, from, Offset(points[2 * j], points[2 * j + 1]), 1.dp.toPx(), alpha = 0.32f * (1 - distance / reach))
                }
            }
            drawCircle(Accent, (1 + i % 3 * 0.5f).dp.toPx(), from, alpha = 0.35f + i % 4 * 0.12f)
        }
    }
}

/** Środek przycisku tarczy we współrzędnych okna. */
var shieldCenter = Offset.Zero

/** Fala z przycisku tarczy: rozchodzi się przy włączeniu, zbiega przy wyłączeniu. */
@Composable
fun ShieldWave(b: Browser) {
    val wave = remember { Animatable(1f) }
    LaunchedEffect(b.shieldWave) {
        if (b.shieldWave == 0) return@LaunchedEffect
        wave.snapTo(0f)
        wave.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
    }
    val on = b.settings.adBlock
    Canvas(Modifier.fillMaxSize()) {
        val v = wave.value
        if (v >= 1f) return@Canvas
        val reach = hypot(size.width, size.height)
        val radius = reach * (if (on) v else 1 - v)
        val color = if (on) Accent else Muted
        val fade = if (on) 1 - v else v * (1 - v) * 4
        drawCircle(color, radius, shieldCenter, alpha = 0.10f * fade)
        drawCircle(color, radius, shieldCenter, alpha = 0.7f * fade, style = Stroke(3.dp.toPx()))
        drawCircle(color, radius * 0.8f, shieldCenter, alpha = 0.35f * fade, style = Stroke(1.5.dp.toPx()))
    }
}

/** Komunikat, który wyrasta z punktu u góry ekranu i zwija się z powrotem. */
@Composable
fun Island(b: Browser) {
    val notice = b.notice
    var last by remember { mutableStateOf(notice) }
    if (notice != null) last = notice
    val open = remember { Animatable(0f) }
    LaunchedEffect(notice) {
        if (notice == null) {
            open.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
            last = null
        } else {
            open.snapTo(0f)
            open.animateTo(1f, spring(0.62f, Spring.StiffnessMediumLow))
            delay(1700)
            b.notice = null
        }
    }
    val shown = last ?: return
    Box(Modifier.fillMaxWidth().windowInsetsPadding(pageInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(top = 6.dp, start = 24.dp, end = 24.dp), Alignment.TopCenter) {
        Row(
            Modifier
                .graphicsLayer {
                    scaleX = 0.25f + 0.75f * open.value
                    scaleY = 0.5f + 0.5f * open.value
                    alpha = (open.value * 2).coerceIn(0f, 1f)
                    translationY = (1 - open.value) * -36.dp.toPx()
                }
                .widthIn(max = 420.dp).clip(CircleShape).background(Ground).border(1.dp, PanelHighest, CircleShape)
                .clickable { b.notice = null }
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val strong = shown.mark != Mark.ShieldOff && shown.mark != Mark.Info
            Box(
                Modifier.size(38.dp).graphicsLayer { rotationZ = (1 - open.value) * -120f }
                    .background(if (strong) Accent else PanelHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(shown.mark.icon(), null, Modifier.size(20.dp), if (strong) Ground else Ink) }
            Text(
                shown.text, Modifier.padding(start = 12.dp), Ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

private fun Mark.icon() = when (this) {
    Mark.Info -> Icons.Outlined.Info
    Mark.ShieldOn -> Icons.Outlined.Shield
    Mark.ShieldOff -> Icons.Outlined.RemoveModerator
    Mark.Bookmark -> Icons.Outlined.BookmarkAdded
    Mark.Download -> Icons.Outlined.Download
    Mark.Tab -> Icons.Outlined.Tab
    Mark.Done -> Icons.Outlined.Check
}
