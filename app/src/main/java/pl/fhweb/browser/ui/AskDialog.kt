package pl.fhweb.browser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.fhweb.browser.Ask
import pl.fhweb.browser.Browser

/** Pokazuje pierwsze pytanie dotyczące bieżącej karty (karty w tle czekają na swoją kolej). */
@Composable
fun AskDialog(b: Browser) {
    val ask = b.asks.firstOrNull { it.tab == null || it.tab === b.current } ?: return
    key(ask) {
        val texts = remember { mutableStateListOf<String>().apply { ask.inputs.forEach { add(it.value) } } }
        val picked = remember { mutableStateListOf<String>().apply { ask.options.forEach { if (it.selected) add(it.id) } } }
        AlertDialog(
            onDismissRequest = { b.answer(ask, null) },
            modifier = Modifier.appear(),
            shape = Rounded,
            containerColor = Panel,
            title = { Text(ask.title, color = Accent, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column {
                    if (ask.text.isNotEmpty()) {
                        Text(ask.text, Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()), Ink)
                    }
                    ask.inputs.forEachIndexed { i, input ->
                        OutlinedTextField(
                            texts[i], { texts[i] = it }, Modifier.fillMaxWidth().padding(top = 10.dp),
                            label = if (input.label.isEmpty()) null else ({ Text(input.label) }),
                            singleLine = true, shape = Rounded,
                            visualTransformation = if (input.password) PasswordVisualTransformation() else VisualTransformation.None,
                        )
                    }
                    if (ask.options.isNotEmpty()) LazyColumn {
                        items(ask.options) { option ->
                            val toggle = {
                                if (ask.multiple) {
                                    if (!picked.remove(option.id)) picked.add(option.id)
                                } else b.answer(ask, Ask.Answer(texts.toList(), listOf(option.id)))
                                Unit
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable(option.enabled, onClick = toggle)
                                    .heightIn(min = 48.dp).padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(option.label, Modifier.weight(1f), if (option.enabled) Ink else Muted, style = MaterialTheme.typography.bodyLarge)
                                if (ask.multiple && option.enabled) Checkbox(option.id in picked, null)
                                else if (option.id in picked) RadioButton(true, null)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (ask.ok != null) TextButton({ b.answer(ask, Ask.Answer(texts.toList(), picked.toList())) }) { Text(ask.ok) }
            },
            dismissButton = if (ask.cancel == null) null else ({
                TextButton({ b.answer(ask, null) }) { Text(ask.cancel, color = Muted) }
            }),
        )
    }
}
