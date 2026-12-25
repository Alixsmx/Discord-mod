@file:OptIn(ExperimentalSharedTransitionApi::class)

package pl.fhweb.browser.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Mark
import pl.fhweb.browser.Screen
import pl.fhweb.browser.Tab

@Composable
fun TabsScreen(b: Browser, shared: SharedTransitionScope, scope: AnimatedVisibilityScope) {
    var incognito by remember { mutableStateOf(b.current.incognito) }
    val shown by remember { derivedStateOf { b.tabs.filter { it.incognito == incognito } } }
    val normalCount by remember { derivedStateOf { b.tabs.count { !it.incognito } } }
    val privateCount by remember { derivedStateOf { b.tabs.count { it.incognito } } }
    val grid = rememberLazyGridState(shown.indexOf(b.current).coerceAtLeast(0))

    Column(
        Modifier.fillMaxSize().background(if (incognito) Panel else Base).clickable(null, null) { }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
    ) {
        Segments(listOf("Karty ($normalCount)", "Incognito ($privateCount)"), if (incognito) 1 else 0) { incognito = it == 1 }
        if (incognito) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(18.dp), Accent)
                Text("Karty incognito nie są zapisywane", Modifier.padding(start = 8.dp), Ink)
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(156.dp), Modifier.weight(1f).fillMaxWidth(), grid,
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(shown, key = { it.id }) { tab ->
                TabCard(b, tab, shared, scope, Modifier.animateItem(placementSpec = bouncy()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
            if (incognito && privateCount > 0) {
                OutlinedButton({
                    b.haptic?.invoke()
                    b.endIncognito()
                    incognito = false
                    b.toast("Dane incognito usunięte", Mark.Done)
                }, Modifier.weight(1f).height(52.dp), shape = Rounded) { Text("Zakończ incognito", color = Ink, maxLines = 1) }
            }
            Button({ b.newTab(incognito) }, Modifier.weight(1f).height(52.dp), shape = Rounded) {
                Icon(Icons.Outlined.Add, null, Modifier.size(20.dp))
                Text("Nowa karta", Modifier.padding(start = 6.dp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun TabCard(b: Browser, tab: Tab, shared: SharedTransitionScope, scope: AnimatedVisibilityScope, modifier: Modifier) {
    val active = tab === b.current
    // 0 = schowana, 1 = na miejscu. Aktywna karta wjeżdża jako shared element, więc startuje z 1.
    val shown = remember { Animatable(if (active) 1f else 0f) }
    val coroutines = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown.animateTo(1f, bouncy()) }

    Column(
        modifier
            .graphicsLayer {
                val v = shown.value
                alpha = v.coerceIn(0f, 1f)
                scaleX = 0.8f + 0.2f * v
                scaleY = scaleX
                translationY = (1 - v) * 40.dp.toPx()
            }
            .clip(Rounded)
            .background(if (tab.incognito) PanelHigh else Panel)
            .border(if (active) 2.dp else 0.dp, if (active) Accent else Panel, Rounded)
            .clickable(enabled = !closing) {
                b.select(tab)
                b.screen = Screen.Browser
            },
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (tab.incognito) Icon(Icons.Outlined.VisibilityOff, "Incognito", Modifier.padding(end = 6.dp).size(16.dp), Accent)
            Text(
                tab.label, Modifier.weight(1f), Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
            BarButton(Icons.Outlined.Close, "Zamknij kartę ${tab.label}", enabled = !closing, tint = Muted) {
                closing = true
                b.haptic?.invoke()
                coroutines.launch {
                    shown.animateTo(0f, tween(180))
                    b.close(tab)
                }
            }
        }
        with(shared) {
            Box(
                Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp).fillMaxWidth().height(190.dp)
                    .sharedElement(rememberSharedContentState(tab.id), scope, boundsTransform = { _, _ -> bouncy() })
                    .clip(Rounded).background(Ground),
                contentAlignment = Alignment.Center,
            ) {
                val image = tab.thumbnail
                when {
                    image != null -> Image(image, null, Modifier.fillMaxSize(), Alignment.TopCenter, ContentScale.Crop)
                    tab.isHome -> Logo(48.dp)
                    else -> SiteIcon(tab.url)
                }
            }
        }
    }
}
