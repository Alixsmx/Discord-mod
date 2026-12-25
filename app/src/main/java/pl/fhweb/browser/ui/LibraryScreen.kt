package pl.fhweb.browser.ui

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Screen

@Composable
fun LibraryScreen(b: Browser) {
    // Podczas animacji wyjścia b.screen to już Browser – trzymamy ostatnią zakładkę.
    val memory = remember { booleanArrayOf(b.screen == Screen.History) }
    if (b.screen == Screen.History || b.screen == Screen.Bookmarks) memory[0] = b.screen == Screen.History
    val history = memory[0]

    Column(
        Modifier.fillMaxSize().background(Base).clickable(null, null) { }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
    ) {
        ScreenHeader(if (history) "Historia" else "Zakładki") { b.screen = Screen.Browser }
        Segments(listOf("Zakładki", "Historia"), if (history) 1 else 0) {
            b.screen = if (it == 1) Screen.History else Screen.Bookmarks
        }
        AnimatedContent(
            history,
            Modifier.weight(1f),
            transitionSpec = {
                val side = if (targetState) 1 else -1
                (fadeIn(tween(200)) + slideInHorizontally(bouncy()) { side * it / 5 }) togetherWith
                    (fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { -side * it / 5 })
            },
            label = "library",
        ) { showHistory -> if (showHistory) HistoryList(b) else BookmarkList(b) }
    }
}

@Composable
private fun BookmarkList(b: Browser) {
    val pages by remember { b.pages.bookmarks() }.collectAsState(null)
    val list = pages ?: return
    if (list.isEmpty()) return Empty("Brak zakładek", "Dodasz je ikoną zakładki w pasku adresu.")
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(list, key = { _, it -> it.url }) { i, page ->
            PageRow(page.title, page.url, Modifier.animateItem().appear(i), trailing = {
                BarButton(Icons.Outlined.Delete, "Usuń zakładkę", tint = Muted) { b.scope.launch { b.pages.deleteBookmark(page.url) } }
            }) { b.openHere(page.url) }
        }
    }
}

@Composable
private fun HistoryList(b: Browser) {
    val visits by remember { b.pages.history() }.collectAsState(null)
    val list = visits ?: return
    if (list.isEmpty()) {
        return if (b.settings.saveHistory) Empty("Historia jest pusta", "Tu pojawią się odwiedzone strony.")
        else Empty("Historia jest wyłączona", "Włączysz ją w ustawieniach.")
    }
    // Lista jest posortowana od najnowszych, więc grupowanie zachowuje kolejność dni.
    val days = remember(list) { list.groupBy { java.time.Instant.ofEpochMilli(it.time).atZone(java.time.ZoneId.systemDefault()).toLocalDate() } }
    LazyColumn(Modifier.fillMaxSize()) {
        days.forEach { (day, items) ->
            item(key = day.toString(), contentType = "day") {
                Text(
                    DateUtils.getRelativeTimeSpanString(items.first().time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS)
                        .toString().replaceFirstChar(Char::uppercase),
                    Modifier.animateItem().padding(start = 20.dp, top = 16.dp, bottom = 4.dp), Muted,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            itemsIndexed(items, key = { _, it -> it.url }, contentType = { _, _ -> "page" }) { i, page ->
                PageRow(page.title, page.url, Modifier.animateItem().appear(i), trailing = {
                    BarButton(Icons.Outlined.Delete, "Usuń z historii", tint = Muted) { b.scope.launch { b.pages.deleteVisit(page.url) } }
                }) { b.openHere(page.url) }
            }
        }
    }
}

private fun Browser.openHere(url: String) {
    screen = Screen.Browser
    load(url)
}

@Composable
private fun Empty(title: String, hint: String) = Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Ink, style = MaterialTheme.typography.titleMedium)
        Text(hint, Modifier.padding(top = 6.dp), Muted)
    }
}
