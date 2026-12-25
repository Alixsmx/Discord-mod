@file:OptIn(ExperimentalSharedTransitionApi::class)

package pl.fhweb.browser.ui

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.mozilla.geckoview.GeckoView
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Screen
import kotlin.math.roundToInt

@Composable
fun App(b: Browser) = FHTheme {
    CompositionLocalProvider(LocalContentColor provides Ink, LocalTextStyle provides MaterialTheme.typography.bodyMedium, LocalIcons provides b.icons) {
        SystemEffects(b)
        BackHandler(
            enabled = b.editing || b.screen != Screen.Browser || b.current.run { !isHome || fullscreen }
        ) { b.back() }

        SharedTransitionLayout(Modifier.fillMaxSize().background(Base)) {
            val covered = b.screen != Screen.Browser
            Box(if (covered) Modifier.clearAndSetSemantics { } else Modifier) { BrowserLayer(b) }

            AnimatedContent(
                targetState = b.screen,
                transitionSpec = {
                    val panel = setOf(Screen.Bookmarks, Screen.History, Screen.Settings)
                    if (targetState in panel || initialState in panel) {
                        (fadeIn(tween(220)) + slideInVertically(bouncy()) { it / 10 }) togetherWith
                            (fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 12 })
                    } else {
                        (fadeIn(tween(240)) + scaleIn(bouncy(), 0.94f)) togetherWith fadeOut(tween(220))
                    }
                },
                contentKey = { if (it == Screen.History) Screen.Bookmarks else it },
                label = "screen",
            ) { screen ->
                when (screen) {
                    Screen.Browser -> PageGhost(b, this@SharedTransitionLayout, this@AnimatedContent)
                    Screen.Tabs -> TabsScreen(b, this@SharedTransitionLayout, this@AnimatedContent)
                    Screen.Bookmarks, Screen.History -> LibraryScreen(b)
                    Screen.Settings -> SettingsScreen(b)
                }
            }
        }
        ShieldWave(b)
        Island(b)
        AskDialog(b)
    }
}

/** Pełny ekran wideo, blokada zrzutów w incognito i haptyka. */
@Composable
private fun SystemEffects(b: Browser) {
    val window = LocalActivity.current?.window
    val fullscreen = b.current.fullscreen
    val incognito = b.current.incognito
    LaunchedEffect(window, fullscreen) {
        val controller = WindowCompat.getInsetsController(window ?: return@LaunchedEffect, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) controller.hide(WindowInsetsCompat.Type.systemBars())
        else controller.show(WindowInsetsCompat.Type.systemBars())
    }
    LaunchedEffect(window, incognito) {
        if (incognito) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(haptics) {
        b.haptic = { if (b.settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
}

@Composable
fun pageInsets() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/** Strona, ekran startowy i pasek. GeckoView zostaje w kompozycji także pod innymi ekranami. */
@Composable
private fun BrowserLayer(b: Browser) {
    val tab = b.current
    var barHeight by remember { mutableIntStateOf(0) }
    val barGone = !b.editing && !tab.isHome && (b.barHidden || tab.fullscreen)
    val hidden = animateFloatAsState(if (barGone) 1f else 0f, bouncy(), label = "bar")
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)

    Box(Modifier.fillMaxSize()) {
        val insets = when {
            tab.fullscreen -> Modifier
            b.editing -> Modifier.windowInsetsPadding(pageInsets())
            else -> Modifier.windowInsetsPadding(pageInsets().union(WindowInsets.ime))
        }
        Box(Modifier.fillMaxSize().then(insets)) {
            Page(b, barHeight, if (tab.fullscreen) null else hidden::value)
            AnimatedContent(
                targetState = if (tab.isHome) tab else null,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(bouncy(), 0.9f)) togetherWith (fadeOut(tween(180)) + scaleOut(tween(180), 1.06f))
                },
                contentKey = { it?.id },
                label = "home",
            ) { home -> if (home != null) HomeScreen(b, home, with(LocalDensity.current) { barHeight.toDp() }) }
        }
        AnimatedVisibility(
            b.editing,
            enter = fadeIn(tween(160)) + slideInVertically(bouncy()) { -it / 12 },
            exit = fadeOut(tween(140)),
        ) { Suggestions(b, with(LocalDensity.current) { barHeight.toDp() }) }

        TopBar(
            b,
            Modifier.align(Alignment.TopCenter)
                .graphicsLayer { translationY = -hidden.value.coerceIn(0f, 1f) * (size.height + statusBar) }
                .background(if (tab.incognito) Panel else Base)
                .windowInsetsPadding(
                    pageInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                )
                .onSizeChanged { barHeight = it.height },
        )
    }
}

/** [hidden]: 0 = pasek widoczny, 1 = schowany; null = pełny ekran bez paska. */
@Composable
private fun Page(b: Browser, barHeight: Int, hidden: (() -> Float)?) {
    val session = b.current.session
    val offset by rememberUpdatedState(hidden)
    val height by rememberUpdatedState(barHeight)
    val view = remember { arrayOfNulls<GeckoView>(1) }
    val visible = { offset?.let { (1f - it().coerceIn(0f, 1f)) * height } ?: 0f }

    AndroidView(
        factory = { context ->
            // Sesję mogła trzymać poprzednia Activity.
            b.view?.releaseSession()
            GeckoView(context).also {
                it.coverUntilFirstPaint(android.graphics.Color.BLACK)
                b.view = it
                view[0] = it
            }
        },
        // Strona zjeżdża pod pasek bez zmiany rozmiaru, więc układ się nie przelicza.
        modifier = Modifier.fillMaxSize().offset { IntOffset(0, visible().roundToInt()) },
        update = { v ->
            if (v.session !== session) {
                v.releaseSession()
                session?.let(v::setSession)
            }
        },
        onRelease = { v ->
            v.releaseSession()
            if (b.view === v) b.view = null
        },
    )
    // Elementy przyklejone do dołu strony: 0 = pasek rozwinięty, -wysokość = schowany.
    LaunchedEffect(session) {
        snapshotFlow { if (offset == null) 0 else height }.collect { view[0]?.setDynamicToolbarMaxHeight(it) }
    }
    LaunchedEffect(session) {
        snapshotFlow { if (offset == null) 0 else visible().roundToInt() - height }
            .collect { view[0]?.setVerticalClipping(it) }
    }
}

/** Miniatura w miejscu strony, widoczna tylko podczas przejścia strona <-> karta. */
@Composable
private fun PageGhost(
    b: Browser,
    shared: SharedTransitionScope,
    scope: AnimatedVisibilityScope,
) = with(shared) {
    val tab = b.current
    Box(Modifier.fillMaxSize().windowInsetsPadding(pageInsets()).padding(top = 65.dp)) {
        Box(Modifier.sharedElement(rememberSharedContentState(tab.id), scope, boundsTransform = { _, _ -> bouncy() }).fillMaxSize()) {
            val image = tab.thumbnail
            if (image != null && isTransitionActive) {
                Image(image, null, Modifier.fillMaxSize(), Alignment.TopCenter, ContentScale.Crop)
            }
        }
    }
}
