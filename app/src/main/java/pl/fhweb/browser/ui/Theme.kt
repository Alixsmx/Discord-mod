package pl.fhweb.browser.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.RemoveModerator
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.fhweb.browser.SiteIcons

val Ground = Color(0xFF000000)
val Base = Color(0xFF0E0E0E)
val Panel = Color(0xFF1C1C1C)
val PanelHigh = Color(0xFF2A2A2A)
val PanelHighest = Color(0xFF3A3A3A)
val Ink = Color(0xFFEDEDED)
val Muted = Color(0xFF8A8A8A)
val Accent = Color(0xFFFFFFFF)

val Rounded = RoundedCornerShape(16.dp)
val Soft = RoundedCornerShape(28.dp)

val LocalIcons = staticCompositionLocalOf<SiteIcons?> { null }

private val colors = darkColorScheme(
    primary = Accent, onPrimary = Ground, primaryContainer = PanelHigh, onPrimaryContainer = Ink,
    inversePrimary = Ground, secondary = Ink, onSecondary = Ground, secondaryContainer = PanelHigh,
    onSecondaryContainer = Ink, tertiary = Ink, onTertiary = Ground, tertiaryContainer = PanelHigh,
    onTertiaryContainer = Ink, background = Ground, onBackground = Ink, surface = Base, onSurface = Ink,
    surfaceVariant = PanelHigh, onSurfaceVariant = Muted, surfaceTint = Base, inverseSurface = Ink,
    inverseOnSurface = Ground, error = Ink, onError = Ground, errorContainer = PanelHigh, onErrorContainer = Ink,
    outline = Muted, outlineVariant = PanelHigh, scrim = Ground, surfaceBright = PanelHigh, surfaceDim = Ground,
    surfaceContainerLowest = Ground, surfaceContainerLow = Base, surfaceContainer = Panel,
    surfaceContainerHigh = Panel, surfaceContainerHighest = PanelHigh,
)

private val typography = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun FHTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = colors,
    typography = typography,
    shapes = Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(12.dp), Rounded, Rounded, Rounded),
    content = content,
)

/** Wspólna sprężyna ruchu. */
fun <T> bouncy() = spring<T>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)

@Composable
fun Logo(size: Dp, modifier: Modifier = Modifier) = Box(
    modifier.size(size).background(Accent, CircleShape),
    contentAlignment = Alignment.Center,
) {
    Text("FH", color = Ground, fontWeight = FontWeight.Black, fontSize = (size.value * 0.38f).sp, letterSpacing = 0.sp)
}

/** Przycisk z ikoną: sprężyna przy dotknięciu i płynna zamiana ikony. */
@Composable
fun BarButton(
    icon: ImageVector, label: String, enabled: Boolean = true, tint: Color = Ink, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    IconButton(onClick, modifier.press(source), enabled, interactionSource = source) {
        Morph(icon) { Icon(it, label, tint = if (enabled) tint else Color(0xFF4A4A4A)) }
    }
}

fun shieldIcon(on: Boolean) = if (on) Icons.Outlined.Shield else Icons.Outlined.RemoveModerator

/** Przełącznik z ikoną ✓/✕ w gałce; kliknięcie obsługuje wiersz. */
@Composable
fun FHSwitch(checked: Boolean) = Switch(checked, null, thumbContent = {
    Morph(checked) {
        Icon(if (it) Icons.Outlined.Check else Icons.Outlined.Close, null, Modifier.size(16.dp), if (it) Accent else Panel)
    }
})
