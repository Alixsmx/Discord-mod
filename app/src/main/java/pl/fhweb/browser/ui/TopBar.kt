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
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.outlined.RemoveModerator
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
fun TopBar(b: Browser, modifier: Modifier) {
    val tab = b.current
    Column(modifier.fillMaxWidth().clickable(null, null) { }) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Collapsing(!b.editing) {
                BarButton(Icons.Outlined.Home, "Ekran startowy") { if (!tab.isHome) b.goHome(tab) }
            }
            AddressPill(b, tab, Modifier.weight(1f))
            Collapsing(!b.editing) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TabCounter(b, tab)
                    val on = b.settings.adBlock
                    BarButton(
                        if (on) Icons.Outlined.Shield else Icons.Outlined.RemoveModerator,
                        if (on) "Blokowanie reklam: włączone" else "Blokowanie reklam: wyłączone",
                        tint = if (on) Ink else Muted,
                    ) { b.toggleAdBlock() }
                    Menu(b, tab)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(PanelHigh)) { if (tab.loading) ProgressLine(tab) }
    }
}

/** Przyciski po bokach pigułki zwijają się, gdy pasek adresu ma fokus. */
@Composable
private fun RowScope.Collapsing(visible: Boolean, content: @Composable () -> Unit) = AnimatedVisibility(
    visible,
    enter = expandHorizontally(bouncy()) + fadeIn(),
    exit = shrinkHorizontally(spring()) + fadeOut(),
) { content() }

@Composable
private fun AddressPill(b: Browser, tab: Tab, modifier: Modifier) {
    val height by animateDpAsState(if (b.editing) 52.dp else 44.dp, bouncy(), label = "pill")
    Row(
        modifier.padding(horizontal = 4.dp).height(height).clip(Soft).background(PanelHigh)
            .clickable(enabled = !b.editing, onClickLabel = "Edytuj adres") { b.editing = true }
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            tab.incognito -> Icon(Icons.Outlined.VisibilityOff, "Incognito", Modifier.size(18.dp), Accent)
            tab.isHome || b.editing -> Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), Muted)
            tab.secure -> Icon(Icons.Outlined.Lock, "Połączenie szyfrowane", Modifier.size(16.dp), Muted)
            else -> Icon(Icons.Outlined.NoEncryption, "Połączenie nieszyfrowane", Modifier.size(16.dp), Muted)
        }
        if (b.editing) {
            AddressField(b, tab, Modifier.weight(1f).padding(start = 12.dp))
        } else {
            Text(
                when {
                    !tab.isHome -> prettyUrl(tab.url)
                    tab.incognito -> "Szukaj incognito"
                    else -> "Szukaj w ${b.settings.engine.label}"
                },
                Modifier.weight(1f).padding(start = 10.dp, end = 14.dp), if (tab.isHome) Muted else Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
            )
            if (!tab.isHome) Icon(
                if (tab.loading) Icons.Outlined.Close else Icons.Outlined.Refresh, if (tab.loading) "Zatrzymaj" else "Odśwież",
                Modifier.size(44.dp).clip(Soft).clickable(role = Role.Button) { b.reloadOrStop() }.padding(12.dp), Muted,
            )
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
fun Suggestions(b: Browser, top: Dp) {
    val text = query.text.trim()
    val incognito = b.current.incognito
    val items by produceState(emptyList<Page>(), text) {
        value = b.pages.suggest(if (text == b.current.url) "" else text).distinctBy { it.url }.take(8)
    }
    val list = rememberLazyListState()
    LaunchedEffect(items) { list.scrollToItem(0) }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().background(if (incognito) Panel else Base)
            .clickable(null, null) { b.editing = false }
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.ime)
            .padding(top = top),
        contentPadding = PaddingValues(vertical = 8.dp),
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
        Modifier.fillMaxWidth().requiredHeight(3.dp).drawBehind {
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
private fun Menu(b: Browser, tab: Tab) = Box {
    var open by remember { mutableStateOf(false) }
    fun run(action: () -> Unit) {
        open = false
        action()
    }
    BarButton(Icons.Outlined.MoreVert, "Menu") { open = true }
    DropdownMenu(open, { open = false }, Modifier.width(264.dp), shape = Soft, containerColor = Panel) {
        val bookmarked by remember(tab.url) {
            if (tab.isHome) flowOf(false) else b.pages.isBookmarked(tab.url)
        }.collectAsState(false)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween) {
            BarButton(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz", enabled = !tab.isHome) { run { b.back() } }
            BarButton(Icons.AutoMirrored.Outlined.ArrowForward, "Dalej", enabled = tab.canGoForward) { run { tab.session?.goForward() } }
            BarButton(
                if (bookmarked) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkBorder,
                if (bookmarked) "Usuń zakładkę" else "Dodaj zakładkę", enabled = !tab.isHome,
            ) { run { b.toggleBookmark(tab, bookmarked) } }
            BarButton(Icons.Outlined.Share, "Udostępnij", enabled = !tab.isHome) { run { b.share(tab.url, tab.title) } }
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = PanelHigh)

        @Composable
        fun item(icon: ImageVector, label: String, action: () -> Unit) = DropdownMenuItem(
            text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
            leadingIcon = { Icon(icon, null, tint = Ink) },
            contentPadding = PaddingValues(horizontal = 20.dp),
            onClick = { run(action) },
        )
        item(Icons.Outlined.Add, "Nowa karta") { b.newTab(false) }
        item(Icons.Outlined.VisibilityOff, "Nowa karta incognito") { b.newTab(true) }
        item(Icons.Outlined.Bookmarks, "Zakładki") { b.screen = Screen.Bookmarks }
        item(Icons.Outlined.History, "Historia") { b.screen = Screen.History }
        item(Icons.Outlined.Settings, "Ustawienia") { b.screen = Screen.Settings }
    }
}

@Composable
private fun TabCounter(b: Browser, tab: Tab) {
    val count by remember(tab.incognito) { derivedStateOf { b.tabs.count { it.incognito == tab.incognito } } }
    Box(
        Modifier.size(44.dp).clip(Soft).clickable(role = Role.Button) { b.showTabs() }
            .semantics { contentDescription = "Karty: $count" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(24.dp).border(2.dp, Ink, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
            Text(if (count > 99) "∞" else "$count", color = Ink, style = MaterialTheme.typography.labelMedium)
        }
    }
}
