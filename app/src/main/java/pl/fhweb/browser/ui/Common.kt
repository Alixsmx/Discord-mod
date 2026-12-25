package pl.fhweb.browser.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pl.fhweb.browser.prettyUrl

/** Ikona strony w kółku, a gdy jej nie ma – pierwsza litera domeny. */
@Composable
fun SiteIcon(url: String, size: Dp = 44.dp) {
    val icons = LocalIcons.current
    LaunchedEffect(url) { icons?.load(url) }
    val icon = icons?.get(url)
    Box(Modifier.size(size).background(PanelHigh, CircleShape), contentAlignment = Alignment.Center) {
        if (icon != null) Image(icon, null, Modifier.size(size * 0.55f).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Fit)
        else Text(prettyUrl(url).take(1).uppercase(), color = Ink, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun PageRow(
    title: String,
    url: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
) = Row(
    modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    SiteIcon(url)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(title.ifBlank { prettyUrl(url) }, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        Text(prettyUrl(url), color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    trailing()
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) = Row(
    Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    BarButton(Icons.AutoMirrored.Outlined.ArrowBack, "Wróć", onClick = onBack)
    Text(title, Modifier.padding(start = 8.dp), Accent, style = MaterialTheme.typography.titleLarge)
}

/** Przełącznik zakładek z przesuwanym podświetleniem. */
@Composable
fun Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val position = animateFloatAsState(selected.toFloat(), bouncy(), label = "segment")
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(48.dp)
            .clip(Rounded).background(Panel)
            .drawBehind {
                val inset = 4.dp.toPx()
                val width = size.width / labels.size
                drawRoundRect(
                    PanelHighest, Offset(position.value * width + inset, inset),
                    Size(width - 2 * inset, size.height - 2 * inset), CornerRadius(12.dp.toPx()),
                )
            },
        Arrangement.Center,
    ) {
        labels.forEachIndexed { index, label ->
            val color by animateColorAsState(if (index == selected) Accent else Muted, label = "segmentText")
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(Rounded)
                    .selectable(index == selected, role = Role.Tab) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) { Text(label, color = color, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
        }
    }
}
