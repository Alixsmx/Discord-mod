package pl.fhweb.browser.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.combine
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Tab
import pl.fhweb.browser.prettyUrl

@Immutable
private data class Shortcut(val url: String, val title: String, val pinned: Boolean)

@Composable
fun HomeScreen(b: Browser, tab: Tab, top: Dp) {
    val logo = remember { Animatable(0f) }
    val panel = remember { Animatable(0f) }
    LaunchedEffect(Unit) { logo.animateTo(1f, tween(400, easing = FastOutSlowInEasing)) }
    LaunchedEffect(Unit) { panel.animateTo(1f, tween(350, 90, FastOutSlowInEasing)) }
    val rise = Modifier.graphicsLayer {
        alpha = panel.value
        scaleX = 0.94f + 0.06f * panel.value
        scaleY = scaleX
        translationY = (1 - panel.value) * 24.dp.toPx()
    }

    Column(
        Modifier.fillMaxSize().background(if (tab.incognito) Panel else Base).clickable(null, null) { }
            .verticalScroll(rememberScrollState())
            .padding(top = top).padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (tab.incognito) IncognitoInfo(rise) else {
            val shortcuts by remember {
                combine(b.pages.bookmarks(), b.pages.mostVisited()) { saved, visited ->
                    (saved.map { Shortcut(it.url, it.title, true) } + visited.map { Shortcut(it.url, it.title, false) })
                        .distinctBy { if (it.pinned) it.url else prettyUrl(it.url) }
                        .let { all -> all.filter { s -> s.pinned || all.none { it.pinned && prettyUrl(it.url) == prettyUrl(s.url) } } }
                        .take(8)
                }
            }.collectAsState(emptyList())
            if (shortcuts.isNotEmpty()) Shortcuts(b, shortcuts, rise)
            Column(
                Modifier.padding(top = if (shortcuts.isEmpty()) 120.dp else 72.dp).graphicsLayer {
                    alpha = logo.value
                    scaleX = 0.85f + 0.15f * logo.value
                    scaleY = scaleX
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Logo(80.dp)
                Text("FHweb", Modifier.padding(top = 16.dp), Accent, style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}

@Composable
private fun Shortcuts(b: Browser, shortcuts: List<Shortcut>, modifier: Modifier) = Column(
    modifier.widthIn(max = 560.dp).fillMaxWidth().clip(Soft).background(Panel).padding(horizontal = 8.dp, vertical = 14.dp),
) {
    shortcuts.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { page ->
                Column(
                    Modifier.weight(1f).clip(Rounded).combinedClickable(
                        onLongClickLabel = "Opcje skrótu",
                        hapticFeedbackEnabled = false, // wibruje askShortcut, zgodnie z ustawieniem
                        onLongClick = { b.askShortcut(page.url, page.title, page.pinned) },
                    ) { b.load(page.url) }.padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SiteIcon(page.url, 56.dp)
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (page.pinned) Icon(Icons.Outlined.PushPin, "Przypięte", Modifier.padding(end = 2.dp).size(12.dp), Muted)
                        Text(
                            page.title.ifBlank { prettyUrl(page.url) }, color = Ink, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            repeat(4 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun IncognitoInfo(modifier: Modifier) = Column(
    modifier.padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Box(Modifier.size(80.dp).background(PanelHigh, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(36.dp), Accent)
    }
    Text("Tryb incognito", Modifier.padding(top = 16.dp), Accent, style = MaterialTheme.typography.headlineSmall)
    Text(
        "Historia, pliki cookie i dane stron znikną po zakończeniu incognito. Pobrane pliki i zakładki zostają.",
        Modifier.padding(top = 8.dp).widthIn(max = 340.dp), Muted, textAlign = TextAlign.Center,
    )
}
