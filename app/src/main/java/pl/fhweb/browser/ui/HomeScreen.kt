package pl.fhweb.browser.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Tab

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(b: Browser, tab: Tab) {
    val logo = remember { Animatable(0f) }
    val bar = remember { Animatable(0f) }
    LaunchedEffect(Unit) { logo.animateTo(1f, tween(400, easing = FastOutSlowInEasing)) }
    LaunchedEffect(Unit) { bar.animateTo(1f, tween(350, 90, FastOutSlowInEasing)) }

    Column(
        Modifier.fillMaxSize().background(if (tab.incognito) Panel else Ground)
            .clickable(null, null) { }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp).padding(top = 48.dp, bottom = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val pop = Modifier.graphicsLayer {
            alpha = logo.value
            scaleX = 0.85f + 0.15f * logo.value
            scaleY = scaleX
        }
        if (tab.incognito) {
            Box(pop.size(88.dp).background(PanelHigh, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(40.dp), Accent)
            }
            Text("Tryb incognito", pop.padding(top = 20.dp), Accent, style = MaterialTheme.typography.headlineSmall)
            Text(
                "Historia, pliki cookie i dane stron znikną po zakończeniu incognito. Pobrane pliki i zakładki zostają.",
                pop.padding(top = 8.dp).widthIn(max = 340.dp), Muted, textAlign = TextAlign.Center,
            )
        } else {
            Logo(88.dp, pop)
            Text("FHweb", pop.padding(top = 20.dp), Accent, style = MaterialTheme.typography.headlineSmall)
        }

        Row(
            Modifier.padding(top = 32.dp)
                .graphicsLayer {
                    alpha = bar.value
                    scaleX = 0.92f + 0.08f * bar.value
                    scaleY = scaleX
                    translationY = (1 - bar.value) * 24.dp.toPx()
                }
                .widthIn(max = 560.dp).fillMaxWidth().height(56.dp)
                .clip(Rounded).background(if (tab.incognito) PanelHigh else Panel)
                .clickable { b.editing = true }
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), Muted)
            Text("Szukaj lub wpisz adres", Modifier.padding(start = 14.dp), Muted, style = MaterialTheme.typography.bodyLarge)
        }

        if (!tab.incognito) {
            val bookmarks by remember { b.pages.bookmarks() }.collectAsState(emptyList())
            FlowRow(
                Modifier.padding(top = 28.dp).widthIn(max = 560.dp).graphicsLayer { alpha = bar.value },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                maxItemsInEachRow = 4,
            ) {
                bookmarks.take(8).forEach { page ->
                    Column(
                        Modifier.width(72.dp).clip(Rounded).clickable { b.load(page.url) }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Initial(page.url)
                        Text(
                            page.title, Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp), Muted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}
