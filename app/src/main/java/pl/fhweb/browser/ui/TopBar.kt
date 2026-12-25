package pl.fhweb.browser.ui

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NoEncryption
import androidx.compose.material.icons.outlined.NorthWest
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Page
import pl.fhweb.browser.Screen
import pl.fhweb.browser.Tab
import pl.fhweb.browser.prettyUrl
import pl.fhweb.browser.toUrl
import pl.fhweb.browser.webSuggestions

@Composable
fun TopBar(b: Browser, modifier: Modifier) {
    val tab = b.current
    Column(modifier.fillMaxWidth().clickable(null, null) { }) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Collapsing(!b.editing && !tab.isHome) {
                BarButton(Icons.Outlined.Home, "Ekran startowy", modifier = Modifier.width(42.dp)) { b.goHome(tab) }
            }
            // Na stronie głównej pole wyszukiwania jest na środku, więc tu zostaje sama nazwa.
            AnimatedContent(
                tab.isHome && !b.editing,
                Modifier.weight(1f),
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(bouncy(), 0.6f)) togetherWith (fadeOut(tween(120)) + scaleOut(tween(160), 0.8f))
                },
                contentAlignment = Alignment.CenterStart,
                label = "address",
            ) { plain ->
                if (plain) Text(
                    if (tab.incognito) "Incognito" else "FHweb",
                    Modifier.fillMaxWidth().padding(start = 14.dp), Accent, maxLines = 1, style = MaterialTheme.typography.titleLarge,
                ) else AddressPill(b, tab, Modifier.fillMaxWidth())
            }
            Collapsing(!b.editing) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TabCounter(b, tab)
                    val on = b.settings.adBlock
                    Box(Modifier.onGloballyPositioned { shieldCenter = it.boundsInWindow().center }) {
                        BarButton(
                            shieldIcon(on), if (on) "Blokowanie reklam: włączone" else "Blokowanie reklam: wyłączone",
                            tint = if (on) Ink else Muted, modifier = Modifier.width(42.dp),
                        ) { b.toggleAdBlock() }
                        androidx.compose.animation.AnimatedVisibility(
                            on && tab.blocked > 0, Modifier.align(Alignment.TopEnd).padding(top = 4.dp),
                            enter = scaleIn(spring(0.4f, 500f)), exit = scaleOut(),
                        ) {
                            Box(Modifier.clip(Soft).background(Accent).padding(horizontal = 5.dp)) {
                                RollingNumber(tab.blocked) {
                                    Text(if (it > 99) "99+" else "$it", color = Ground, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Menu(b, tab)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(PanelHigh)) {
            androidx.compose.animation.AnimatedVisibility(tab.loading, enter = fadeIn(), exit = fadeOut(tween(450))) { ProgressLine(tab) }
        }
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
            .padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val lead = when {
            tab.incognito -> Icons.Outlined.VisibilityOff to "Incognito"
            tab.isHome || b.editing -> Icons.Outlined.Search to null
            tab.secure -> Icons.Outlined.Lock to "Połączenie szyfrowane"
            else -> Icons.Outlined.NoEncryption to "Połączenie nieszyfrowane"
        }
        Morph(lead) { (icon, label) -> Icon(icon, label, Modifier.size(17.dp), if (tab.incognito) Accent else Muted) }
        if (b.editing) {
            AddressField(b, tab, Modifier.weight(1f).padding(start = 12.dp))
        } else {
            Text(
                prettyUrl(tab.url), Modifier.weight(1f).padding(start = 8.dp), Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
            )
            Box(
                Modifier.width(36.dp).height(44.dp).clip(Soft).clickable(role = Role.Button) { b.reloadOrStop() },
                contentAlignment = Alignment.Center,
            ) {
                Morph(tab.loading) { loading ->
                    Icon(
                        if (loading) Icons.Outlined.Close else Icons.Outlined.Refresh, if (loading) "Zatrzymaj" else "Odśwież",
                        Modifier.size(19.dp), Muted,
                    )
                }
            }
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
    val text = query.text.trim().let { if (it == b.current.url) "" else it }
    val incognito = b.current.incognito
    val pages by produceState(emptyList<Page>(), text) {
        value = b.pages.suggest(text).distinctBy { it.url }.take(if (text.isEmpty()) 8 else 4)
    }
    val phrases by produceState(emptyList<String>(), text) {
        // Adresów nie wysyłamy; krótka zwłoka, żeby nie pytać po każdej literze.
        val ask = b.settings.suggestions && !incognito && text.length > 1 && toUrl(text, b.settings.engine).startsWith(b.settings.engine.url)
        if (!ask) value = emptyList() else {
            delay(180)
            value = webSuggestions(b.runtime, b.settings.engine, text).filter { !it.equals(text, true) }
        }
    }
    val list = rememberLazyListState()
    // Bez tego lista trzyma się starego wiersza i nowe, dodane nad nim, chowają się pod paskiem.
    val content = Triple(text, pages, phrases)
    val shown = remember { arrayOf<Any?>(null) }
    SideEffect {
        if (shown[0] != content) {
            shown[0] = content
            list.requestScrollToItem(0)
        }
    }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().background(if (incognito) Panel else Base)
            .clickable(null, null) { b.editing = false }
            .windowInsetsPadding(pageInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.ime)
            .padding(top = top),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (text.isNotEmpty()) item(key = "?") {
            val address = !toUrl(text, b.settings.engine).startsWith(b.settings.engine.url)
            SuggestionRow(
                if (address) Icons.Outlined.Language else Icons.Outlined.Search, text,
                if (address) "Przejdź do strony" else "Szukaj w ${b.settings.engine.label}", text, Modifier.animateItem().appear(), strong = true,
            ) { b.load(text) }
        }
        itemsIndexed(phrases, key = { _, it -> "s$it" }) { i, phrase ->
            SuggestionRow(Icons.Outlined.Search, phrase, null, text, Modifier.animateItem().appear(i + 1), onFill = {
                query = TextFieldValue("$phrase ", TextRange(phrase.length + 1))
            }) { b.load(phrase) }
        }
        if (pages.isNotEmpty()) item(key = "h") {
            Text(
                if (text.isEmpty()) "Ostatnie i zapisane" else "Twoje strony",
                Modifier.animateItem().appear(1).padding(start = 8.dp, top = 8.dp, bottom = 2.dp), Muted, style = MaterialTheme.typography.labelLarge,
            )
        }
        itemsIndexed(pages, key = { _, it -> it.url }) { i, page ->
            SuggestionRow(
                if (page.saved) Icons.Outlined.BookmarkBorder else Icons.Outlined.History, page.title.ifBlank { prettyUrl(page.url) },
                prettyUrl(page.url), text, Modifier.animateItem().appear(i + 2), site = page.url,
            ) { b.load(page.url) }
        }
    }
}

/** Wiersz podpowiedzi; wpisany fragment jest wyróżniony. */
@Composable
private fun SuggestionRow(
    icon: ImageVector, title: String, hint: String?, match: String, modifier: Modifier, strong: Boolean = false,
    site: String? = null, onFill: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.press(source, 0.96f).fillMaxWidth().clip(Rounded).background(if (strong) PanelHighest else PanelHigh.copy(alpha = 0.6f))
            .clickable(source, null, onClick = onClick).heightIn(min = 54.dp).padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (site != null) SiteIcon(site, 36.dp)
        else Box(Modifier.size(36.dp).clip(Soft).background(if (strong) Accent else PanelHigh), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), if (strong) Ground else Muted)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            val at = if (match.isEmpty()) -1 else title.indexOf(match, ignoreCase = true)
            Text(
                buildAnnotatedString {
                    append(title)
                    if (at >= 0 && !strong) addStyle(SpanStyle(Accent, fontWeight = FontWeight.Black), at, at + match.length)
                },
                color = if (at >= 0 && !strong) Muted else Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (hint != null) Text(hint, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
        }
        if (onFill != null) BarButton(Icons.Outlined.NorthWest, "Wstaw do paska", tint = Muted, onClick = onFill)
        else if (site != null) Icon(icon, null, Modifier.padding(end = 12.dp).size(16.dp), Muted)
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
    BarButton(Icons.Outlined.MoreVert, "Menu", modifier = Modifier.width(38.dp)) { open = true }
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
        fun item(index: Int, icon: ImageVector, label: String, action: () -> Unit) = DropdownMenuItem(
            modifier = Modifier.appear(index),
            text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
            leadingIcon = { Icon(icon, null, tint = Ink) },
            contentPadding = PaddingValues(horizontal = 20.dp),
            onClick = { run(action) },
        )
        item(1, Icons.Outlined.Add, "Nowa karta") { b.newTab(false) }
        item(2, Icons.Outlined.VisibilityOff, "Nowa karta incognito") { b.newTab(true) }
        item(3, Icons.Outlined.Bookmarks, "Zakładki") { b.screen = Screen.Bookmarks }
        item(4, Icons.Outlined.History, "Historia") { b.screen = Screen.History }
        item(5, Icons.Outlined.Settings, "Ustawienia") { b.screen = Screen.Settings }
    }
}

@Composable
private fun TabCounter(b: Browser, tab: Tab) {
    val count by remember(tab.incognito) { derivedStateOf { b.tabs.count { it.incognito == tab.incognito } } }
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.size(42.dp).press(source).clip(Soft).clickable(source, null, role = Role.Button) { b.showTabs() }
            .semantics { contentDescription = "Karty: $count" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(24.dp).border(2.dp, Ink, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
            RollingNumber(count) { Text(if (it > 99) "∞" else "$it", color = Ink, style = MaterialTheme.typography.labelMedium) }
        }
    }
}
