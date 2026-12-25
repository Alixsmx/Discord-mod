package pl.fhweb.browser.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NoEncryption
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.flowOf
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Page
import pl.fhweb.browser.Screen
import pl.fhweb.browser.Tab
import pl.fhweb.browser.prettyUrl

@Composable
fun BottomBar(b: Browser, modifier: Modifier) {
    val tab = b.current
    Column(modifier.fillMaxWidth().background(if (tab.incognito) Panel else Ground).clickable(null, null) { }) {
        if (tab.loading) ProgressLine(tab)
        AnimatedVisibility(
            !tab.isHome || b.editing,
            enter = expandVertically(bouncy()) + fadeIn(),
            exit = shrinkVertically(spring()) + fadeOut(),
        ) { AddressPill(b, tab) }
        AnimatedVisibility(
            !b.editing,
            enter = expandVertically(bouncy()) + fadeIn(),
            exit = shrinkVertically(spring()) + fadeOut(),
        ) { Navigation(b, tab) }
    }
}

@Composable
private fun AddressPill(b: Browser, tab: Tab) {
    val height by animateDpAsState(if (b.editing) 56.dp else 46.dp, bouncy(), label = "pill")
    val side by animateDpAsState(if (b.editing) 8.dp else 16.dp, bouncy(), label = "side")
    Row(
        Modifier
            .padding(horizontal = side.coerceAtLeast(0.dp), vertical = 8.dp)
            .fillMaxWidth()
            .height(height)
            .clip(Rounded)
            .background(if (tab.incognito || b.editing) PanelHigh else Panel)
            .clickable(enabled = !b.editing, onClickLabel = "Edytuj adres") { b.editing = true }
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            tab.incognito -> {
                Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(18.dp), Accent)
                if (!b.editing) Text("Incognito", Modifier.padding(start = 6.dp), Accent, style = MaterialTheme.typography.labelMedium)
            }
            b.editing -> Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), Muted)
            tab.secure -> Icon(Icons.Outlined.Lock, "Połączenie szyfrowane", Modifier.size(16.dp), Muted)
            else -> Icon(Icons.Outlined.NoEncryption, "Połączenie nieszyfrowane", Modifier.size(16.dp), Muted)
        }
        if (b.editing) {
            AddressField(b, tab, Modifier.weight(1f).padding(start = 12.dp))
        } else {
            Text(
                prettyUrl(tab.url), Modifier.weight(1f).padding(horizontal = 10.dp), Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
            )
            val bookmarked by remember(tab.url) {
                if (tab.isHome) flowOf(false) else b.pages.isBookmarked(tab.url)
            }.collectAsState(false)
            BarButton(
                if (bookmarked) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                if (bookmarked) "Usuń zakładkę" else "Dodaj zakładkę",
                tint = if (bookmarked) Accent else Muted,
            ) { b.toggleBookmark(tab, bookmarked) }
            if (tab.loading) BarButton(Icons.Outlined.Close, "Zatrzymaj") { b.reloadOrStop() }
            else BarButton(Icons.Outlined.Refresh, "Odśwież") { b.reloadOrStop() }
        }
    }
}

/** Tekst w pasku adresu, współdzielony z listą podpowiedzi. */
private var query by mutableStateOf(TextFieldValue())

@Composable
private fun AddressField(b: Browser, tab: Tab, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        query = TextFieldValue(tab.url, TextRange(0, tab.url.length))
        focus.requestFocus()
    }
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        if (query.text.isEmpty()) Text("Szukaj lub wpisz adres", color = Muted, style = MaterialTheme.typography.bodyLarge)
        BasicTextField(
            query, { query = it },
            Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Pasek adresu" },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
            cursorBrush = SolidColor(Accent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,

                autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { b.load(query.text) }),
        )
    }
    BarButton(Icons.Outlined.Close, if (query.text.isEmpty()) "Zamknij" else "Wyczyść", tint = Muted) {
        if (query.text.isEmpty()) b.editing = false else query = TextFieldValue()
    }
}

@Composable
fun Suggestions(b: Browser, bottom: Dp) {
    val text = query.text.trim()
    val incognito = b.current.incognito
    val items by produceState(emptyList<Page>(), text) {
        value = b.pages.suggest(if (text == b.current.url) "" else text).distinctBy { it.url }.take(8)
    }
    LazyColumn(
        Modifier.fillMaxSize().background(if (incognito) Panel else Ground)
            .clickable(null, null) { b.editing = false }
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.ime)
            .padding(bottom = bottom),
        reverseLayout = true,
        verticalArrangement = Arrangement.Top,
    ) {
        items(items, key = { it.url }) { page ->
            PageRow(page.title, page.url, Modifier.animateItem()) { b.load(page.url) }
        }
    }
}

@Composable
private fun ProgressLine(tab: Tab) {
    val progress = animateFloatAsState(tab.progress / 100f, spring(stiffness = 200f), label = "progress")
    val shift = rememberInfiniteTransition(label = "shimmer")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "shift")
    Box(
        Modifier.fillMaxWidth().height(3.dp).drawBehind {
            val band = size.width / 2
            val start = shift.value * band
            drawRect(
                Brush.linearGradient(
                    listOf(Muted, Accent, Muted), Offset(start, 0f), Offset(start + band, 0f), TileMode.Repeated,
                ),
                size = Size(size.width * progress.value.coerceIn(0f, 1f), size.height),
            )
        }
    )
}

@Composable
private fun Navigation(b: Browser, tab: Tab) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(52.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz", enabled = !tab.isHome) { b.back() }
        BarButton(Icons.AutoMirrored.Outlined.ArrowForward, "Dalej", enabled = tab.canGoForward) { tab.session?.goForward() }
        BarButton(Icons.Outlined.Add, "Nowa karta") { b.newTab(tab.incognito) }
        TabCounter(b, tab)
        Box {
            var open by remember { mutableStateOf(false) }
            BarButton(Icons.Outlined.MoreVert, "Menu") { open = true }
            DropdownMenu(open, { open = false }, shape = Rounded, containerColor = PanelHigh) {
                @Composable
                fun item(icon: ImageVector, label: String, action: () -> Unit) = DropdownMenuItem(
                    text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(icon, null, tint = Ink) },
                    onClick = {
                        open = false
                        action()
                    },
                )
                item(Icons.Outlined.Add, "Nowa karta") { b.newTab(false) }
                item(Icons.Outlined.VisibilityOff, "Nowa karta incognito") { b.newTab(true) }
                item(Icons.Outlined.Bookmarks, "Zakładki") { b.screen = Screen.Bookmarks }
                item(Icons.Outlined.History, "Historia") { b.screen = Screen.History }
                if (!tab.isHome) {
                    item(Icons.Outlined.Share, "Udostępnij") { b.share(tab.url, tab.title) }
                    item(Icons.Outlined.Home, "Ekran startowy") { b.goHome(tab) }
                }
                item(Icons.Outlined.Settings, "Ustawienia") { b.screen = Screen.Settings }
            }
        }
    }
}

@Composable
private fun TabCounter(b: Browser, tab: Tab) {
    val count by remember(tab.incognito) { derivedStateOf { b.tabs.count { it.incognito == tab.incognito } } }
    Box(
        Modifier.size(48.dp).clip(Rounded).clickable(role = Role.Button) { b.showTabs() }
            .semantics { contentDescription = "Karty: $count" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(22.dp).border(2.dp, Ink, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
            Text(if (count > 99) "∞" else "$count", color = Ink, style = MaterialTheme.typography.labelMedium)
        }
    }
}
