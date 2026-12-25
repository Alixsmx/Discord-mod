package pl.fhweb.browser.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Page
import pl.fhweb.browser.Screen
import pl.fhweb.browser.Tab
import pl.fhweb.browser.prettyUrl
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Immutable
private data class Shortcut(val url: String, val title: String, val pinned: Boolean)

@Composable
fun HomeScreen(b: Browser, tab: Tab, top: Dp) {
    // Przy wpisywaniu adresu strona główna odjeżdża w górę, w stronę paska.
    val away = animateFloatAsState(if (b.editing) 1f else 0f, tween(260, easing = FastOutSlowInEasing), label = "away")
    Box(Modifier.fillMaxSize().background(if (tab.incognito) Panel else Base).clickable(null, null) { }) {
        // Tło żyje tylko wtedy, gdy je widać.
        if (b.screen == Screen.Browser && !b.editing) Constellation(Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    alpha = 1 - away.value
                    translationY = -away.value * 90.dp.toPx()
                }
                .verticalScroll(rememberScrollState())
                .padding(top = top).padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (tab.incognito) IncognitoHome(b) else NormalHome(b)
        }
    }
}

@Composable
private fun NormalHome(b: Browser) {
    LivingLogo(Modifier.padding(top = 12.dp).appear()) { Logo(84.dp) }
    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Dzień dobry"
            in 12..17 -> "Miłego dnia"
            in 18..21 -> "Dobry wieczór"
            else -> "Dobrej nocy"
        }
    }
    Text(greeting, Modifier.padding(top = 18.dp).appear(1), Accent, style = MaterialTheme.typography.headlineSmall)
    Text(remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")) }, Modifier.padding(top = 2.dp).appear(1), Muted)
    SearchPill(b, listOf("Szukaj w ${b.settings.engine.label}", "Wpisz adres strony", "Czego dziś szukasz?"), Modifier.appear(2))

    val shortcuts by remember {
        combine(b.pages.bookmarks(), b.pages.mostVisited()) { saved, visited ->
            (saved.map { Shortcut(it.url, it.title, true) } + visited.map { Shortcut(it.url, it.title, false) })
                .distinctBy { if (it.pinned) it.url else prettyUrl(it.url) }
                .let { all -> all.filter { s -> s.pinned || all.none { it.pinned && prettyUrl(it.url) == prettyUrl(s.url) } } }
                .take(8)
        }
    }.collectAsState(emptyList())
    if (shortcuts.isNotEmpty()) Shortcuts(b, shortcuts, Modifier.appear(3))

    Row(
        Modifier.padding(horizontal = 16.dp).padding(top = 12.dp).widthIn(max = 560.dp).fillMaxWidth().appear(4),
        Arrangement.spacedBy(12.dp),
    ) {
        Tile(Icons.Outlined.VisibilityOff, "Incognito") { b.newTab(true) }
        Tile(Icons.Outlined.Bookmarks, "Zakładki") { b.screen = Screen.Bookmarks }
        Tile(Icons.Outlined.History, "Historia") { b.screen = Screen.History }
    }
    BlockedCard(b, Modifier.appear(5))

    val recent by remember {
        b.pages.history().map { visits -> visits.distinctBy { prettyUrl(it.url) }.take(8).map { Page(it.url, it.title) } }
    }.collectAsState(emptyList())
    if (recent.isNotEmpty()) Recent(b, recent, Modifier.appear(6))
}

/** Pole wyszukiwania ze zmieniającymi się podpowiedziami. */
@Composable
private fun SearchPill(b: Browser, hints: List<String>, modifier: Modifier) {
    var hint by remember { mutableIntStateOf(0) }
    LaunchedEffect(hints.size) {
        while (hints.size > 1) {
            delay(3200)
            hint = (hint + 1) % hints.size
        }
    }
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.padding(horizontal = 16.dp).padding(top = 24.dp).press(source, 0.96f)
            .widthIn(max = 560.dp).fillMaxWidth().height(58.dp).clip(CircleShape).background(PanelHigh)
            .border(1.dp, Brush.horizontalGradient(listOf(Muted, PanelHighest, Muted)), CircleShape)
            .clickable(source, null, onClickLabel = "Szukaj") { b.editing = true }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, Modifier.size(22.dp), Accent)
        AnimatedContent(
            hints[hint], Modifier.padding(start = 14.dp),
            transitionSpec = {
                (slideInVertically(bouncy()) { it } + fadeIn()) togetherWith (slideOutVertically(tween(220)) { -it } + fadeOut())
            },
            label = "hint",
        ) { Text(it, color = Muted, maxLines = 1, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
private fun Shortcuts(b: Browser, shortcuts: List<Shortcut>, modifier: Modifier) = Column(
    modifier.padding(horizontal = 16.dp).padding(top = 20.dp).widthIn(max = 560.dp).fillMaxWidth()
        .clip(Soft).background(Panel.copy(alpha = 0.92f)).padding(horizontal = 8.dp, vertical = 14.dp),
) {
    shortcuts.chunked(4).forEachIndexed { line, row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEachIndexed { i, page ->
                val source = remember { MutableInteractionSource() }
                Column(
                    Modifier.weight(1f).appear(4 + line * 4 + i).press(source, 0.86f).clip(Rounded).combinedClickable(
                        source, null,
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
private fun RowScope.Tile(icon: ImageVector, label: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.weight(1f).press(source, 0.92f).clip(Rounded).background(Panel.copy(alpha = 0.92f))
            .clickable(source, null, onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(22.dp), Accent)
        Text(label, Modifier.padding(top = 6.dp), Ink, maxLines = 1, style = MaterialTheme.typography.labelMedium)
    }
}

/** Licznik zablokowanych reklam, który dobija od zera po wejściu na stronę główną. */
@Composable
private fun BlockedCard(b: Browser, modifier: Modifier) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val count by animateIntAsState(if (started) b.settings.blocked else 0, tween(1100, easing = FastOutSlowInEasing), label = "blocked")
    val on = b.settings.adBlock
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.padding(horizontal = 16.dp).padding(top = 12.dp).press(source, 0.97f).widthIn(max = 560.dp).fillMaxWidth()
            .clip(Rounded).background(Panel.copy(alpha = 0.92f))
            .clickable(source, null) { b.toggleAdBlock() }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).background(if (on) Accent else PanelHigh, CircleShape), contentAlignment = Alignment.Center) {
            Morph(on) { Icon(shieldIcon(it), null, Modifier.size(22.dp), if (it) Ground else Muted) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("$count", color = Accent, style = MaterialTheme.typography.titleLarge)
            Text("zablokowanych reklam", color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FHSwitch(on)
    }
}

@Composable
private fun Recent(b: Browser, pages: List<Page>, modifier: Modifier) = Column(modifier.fillMaxWidth().padding(top = 22.dp)) {
    Text("Ostatnio odwiedzane", Modifier.padding(start = 20.dp, bottom = 10.dp), Muted, style = MaterialTheme.typography.labelLarge)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(pages, key = { _, it -> it.url }) { i, page ->
            val source = remember { MutableInteractionSource() }
            Column(
                Modifier.animateItem().appear(6 + i).press(source, 0.94f).width(152.dp).clip(Rounded)
                    .background(Panel.copy(alpha = 0.92f)).clickable(source, null) { b.load(page.url) }.padding(14.dp),
            ) {
                SiteIcon(page.url, 36.dp)
                Text(
                    page.title.ifBlank { prettyUrl(page.url) }, Modifier.padding(top = 10.dp), Ink, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
                )
                Text(prettyUrl(page.url), color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun IncognitoHome(b: Browser) {
    LivingLogo(Modifier.padding(top = 32.dp).appear()) {
        Box(Modifier.size(84.dp).background(PanelHigh, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(38.dp), Accent)
        }
    }
    Text("Tryb incognito", Modifier.padding(top = 18.dp).appear(1), Accent, style = MaterialTheme.typography.headlineSmall)
    SearchPill(b, listOf("Szukaj incognito"), Modifier.appear(2))
    Text(
        "Historia, pliki cookie i dane stron znikną po zakończeniu incognito. Pobrane pliki i zakładki zostają.",
        Modifier.padding(24.dp).widthIn(max = 340.dp).appear(3), Muted, textAlign = TextAlign.Center,
    )
}
