package pl.fhweb.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pl.fhweb.browser.Ask
import pl.fhweb.browser.Browser
import pl.fhweb.browser.Engine
import pl.fhweb.browser.Screen

@Composable
fun SettingsScreen(b: Browser) {
    val s = b.settings
    Column(
        Modifier.fillMaxSize().background(Base).clickable(null, null) { }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
    ) {
        ScreenHeader("Ustawienia") { b.screen = Screen.Browser }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Section("Domyślna wyszukiwarka", 0) {
                Engine.entries.forEach { engine ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .selectable(engine == s.engine, role = Role.RadioButton) { s.engine = engine }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(engine.label, Modifier.weight(1f), Ink, style = MaterialTheme.typography.bodyLarge)
                        RadioButton(engine == s.engine, null)
                    }
                }
            }
            Section("Prywatność", 2) {
                Toggle("Blokowanie reklam", b.adBlock.status, s.adBlock) { b.toggleAdBlock() }
                Toggle(
                    "Podpowiedzi wyszukiwarki", "Wpisywany tekst trafia do: ${s.engine.label}. Nigdy w incognito", s.suggestions,
                ) { s.suggestions = it }
                Toggle("Zapisuj historię", "Nie dotyczy trybu incognito", s.saveHistory) { s.saveHistory = it }
                Column(
                    Modifier.fillMaxWidth().clickable {
                        b.ask(Ask(
                            "Wyczyścić dane?",
                            "Usunięte zostaną historia, pliki cookie, pamięć podręczna i dane stron. Zakładki zostaną.",
                            ok = "Wyczyść",
                        ) { if (it != null) b.clearData() })
                    }.padding(16.dp),
                ) {
                    Text("Wyczyść dane przeglądania", color = Ink, style = MaterialTheme.typography.bodyLarge)
                    Text("Historia, cookies, pamięć podręczna", color = Muted)
                }
            }
            Section("Działanie", 4) {
                Toggle("Wibracje", "Przy zamykaniu kart i długim naciśnięciu", s.haptics) { s.haptics = it }
                Toggle("Zredukuj animacje", "Wyłącza wszystkie animacje aplikacji", s.reduceMotion) { s.reduceMotion = it }
            }
            Text(
                "FHweb 1.1 · silnik Mozilla GeckoView (MPL 2.0) · uBlock Origin (GPLv3)",
                Modifier.padding(start = 4.dp, top = 20.dp), Muted, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun Section(title: String, index: Int, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp).appear(index), Muted, style = MaterialTheme.typography.labelLarge)
    Column(Modifier.appear(index).fillMaxWidth().clip(Rounded).background(Panel), content = content)
}

@Composable
private fun Toggle(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(title, color = Ink, style = MaterialTheme.typography.bodyLarge)
        Text(hint, color = Muted)
    }
    FHSwitch(checked)
}
