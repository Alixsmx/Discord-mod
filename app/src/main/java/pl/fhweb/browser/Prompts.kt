package pl.fhweb.browser

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.BasePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.IsoFields

/** Okna stron: alert/confirm/prompt, logowanie, listy <select>, pliki, daty. */
class Prompts(private val b: Browser, private val tab: Tab) : PromptDelegate {

    private fun <P : BasePrompt> show(
        prompt: P,
        text: String = "",
        ok: String? = "OK",
        cancel: String? = "Anuluj",
        inputs: List<Ask.Input> = emptyList(),
        options: List<Ask.Option> = emptyList(),
        multiple: Boolean = false,
        respond: (Ask.Answer?) -> PromptResponse,
    ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        val ask = Ask(prompt.title?.ifBlank { null } ?: prettyUrl(tab.url), text, ok, cancel, inputs, options, multiple, tab) {
            if (!prompt.isComplete) result.complete(respond(it))
        }
        prompt.setDelegate(object : PromptDelegate.PromptInstanceDelegate {
            override fun onPromptDismiss(dismissed: BasePrompt) = b.answer(ask, null)
        })
        b.ask(ask)
        return result
    }

    override fun onAlertPrompt(session: GeckoSession, prompt: PromptDelegate.AlertPrompt) =
        show(prompt, prompt.message.orEmpty(), cancel = null) { prompt.dismiss() }

    override fun onButtonPrompt(session: GeckoSession, prompt: PromptDelegate.ButtonPrompt) =
        show(prompt, prompt.message.orEmpty()) {
            prompt.confirm(
                if (it != null) PromptDelegate.ButtonPrompt.Type.POSITIVE else PromptDelegate.ButtonPrompt.Type.NEGATIVE
            )
        }

    override fun onTextPrompt(session: GeckoSession, prompt: PromptDelegate.TextPrompt) =
        show(prompt, prompt.message.orEmpty(), inputs = listOf(Ask.Input("", prompt.defaultValue.orEmpty()))) {
            if (it != null) prompt.confirm(it.texts[0]) else prompt.dismiss()
        }

    override fun onAuthPrompt(session: GeckoSession, prompt: PromptDelegate.AuthPrompt): GeckoResult<PromptResponse> {
        val options = prompt.authOptions
        val onlyPassword = options.flags and PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD != 0
        val password = Ask.Input("Hasło", options.password.orEmpty(), password = true)
        val inputs = if (onlyPassword) listOf(password) else listOf(Ask.Input("Login", options.username.orEmpty()), password)
        return show(prompt, prompt.message.orEmpty(), ok = "Zaloguj", inputs = inputs) {
            when {
                it == null -> prompt.dismiss()
                onlyPassword -> prompt.confirm(it.texts[0])
                else -> prompt.confirm(it.texts[0], it.texts[1])
            }
        }
    }

    override fun onChoicePrompt(session: GeckoSession, prompt: PromptDelegate.ChoicePrompt): GeckoResult<PromptResponse> {
        val options = mutableListOf<Ask.Option>()
        fun add(choices: Array<out PromptDelegate.ChoicePrompt.Choice>) {
            for (choice in choices) {
                if (choice.separator) continue
                val group = choice.items
                options += Ask.Option(choice.id, choice.label, choice.selected, !choice.disabled && group == null)
                group?.let(::add)
            }
        }
        add(prompt.choices)
        val multiple = prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE
        return show(prompt, prompt.message.orEmpty(), if (multiple) "OK" else null, options = options, multiple = multiple) {
            when {
                it == null -> prompt.dismiss()
                multiple -> prompt.confirm(it.picked.toTypedArray())
                else -> prompt.confirm(it.picked.first())
            }
        }
    }

    override fun onColorPrompt(session: GeckoSession, prompt: PromptDelegate.ColorPrompt) =
        show(prompt, "Kolor w formacie #RRGGBB", inputs = listOf(Ask.Input("", prompt.defaultValue ?: "#000000"))) {
            val color = it?.texts?.first()?.trim().orEmpty()
            if (Regex("#[0-9a-fA-F]{6}").matches(color)) prompt.confirm(color) else prompt.dismiss()
        }

    override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: PromptDelegate.BeforeUnloadPrompt) =
        show(prompt, "Opuścić stronę? Niezapisane zmiany przepadną.", ok = "Opuść", cancel = "Zostań") {
            prompt.confirm(if (it != null) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
        }

    override fun onRepostConfirmPrompt(session: GeckoSession, prompt: PromptDelegate.RepostConfirmPrompt) =
        show(prompt, "Wysłać formularz ponownie?", ok = "Wyślij") {
            prompt.confirm(if (it != null) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
        }

    override fun onSharePrompt(session: GeckoSession, prompt: PromptDelegate.SharePrompt): GeckoResult<PromptResponse> {
        b.share(listOfNotNull(prompt.text, prompt.uri).joinToString("\n"), prompt.title.orEmpty())
        return GeckoResult.fromValue(prompt.confirm(PromptDelegate.SharePrompt.Result.SUCCESS))
    }

    override fun onDateTimePrompt(session: GeckoSession, prompt: PromptDelegate.DateTimePrompt): GeckoResult<PromptResponse> {
        val activity = b.host?.activity ?: return GeckoResult.fromValue(prompt.dismiss())
        val result = GeckoResult<PromptResponse>()
        val default = prompt.defaultValue.orEmpty()
        val date = runCatching { LocalDate.parse(default.take(10)) }.getOrDefault(LocalDate.now())
        val time = runCatching { LocalTime.parse(default.substringAfter('T')) }.getOrDefault(LocalTime.now())

        fun finish(value: String?) {
            if (!prompt.isComplete) result.complete(if (value != null) prompt.confirm(value) else prompt.dismiss())
        }

        fun pickTime(prefix: String) = TimePickerDialog(
            activity, { _, h, m -> finish(prefix + "%02d:%02d".format(java.util.Locale.ROOT, h, m)) }, time.hour, time.minute, true,
        ).apply { setOnCancelListener { finish(null) } }.show()

        if (prompt.type == PromptDelegate.DateTimePrompt.Type.TIME) {
            pickTime("")
            return result
        }
        DatePickerDialog(activity, { _, y, m, d ->
            val picked = LocalDate.of(y, m + 1, d)
            when (prompt.type) {
                PromptDelegate.DateTimePrompt.Type.MONTH -> finish(picked.toString().take(7))
                PromptDelegate.DateTimePrompt.Type.WEEK -> finish(
                    "%04d-W%02d".format(
                        java.util.Locale.ROOT,
                        picked.get(IsoFields.WEEK_BASED_YEAR), picked.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
                    )
                )
                PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> pickTime("${picked}T")
                else -> finish(picked.toString())
            }
        }, date.year, date.monthValue - 1, date.dayOfMonth).apply { setOnCancelListener { finish(null) } }.show()
        return result
    }

    override fun onFilePrompt(session: GeckoSession, prompt: PromptDelegate.FilePrompt): GeckoResult<PromptResponse> {
        val host = b.host ?: return GeckoResult.fromValue(prompt.dismiss())
        val result = GeckoResult<PromptResponse>()
        val multiple = prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE
        // Android rozumie tylko typy MIME, więc rozszerzenia (.pdf) zamieniamy na „wszystko”.
        val types = prompt.mimeTypes.orEmpty().filter { '/' in it }.ifEmpty { listOf("*/*") }.toTypedArray()
        host.pickFiles(types, multiple) { uris ->
            b.scope.launch {
                val files = withContext(Dispatchers.IO) { uris.mapNotNull(::copyToCache) }
                if (prompt.isComplete) return@launch
                result.complete(
                    when {
                        files.isEmpty() -> prompt.dismiss()
                        multiple -> prompt.confirm(b.app, files.toTypedArray())
                        else -> prompt.confirm(b.app, files.first())
                    }
                )
            }
        }
        return result
    }

    /** Gecko czyta pliki po ścieżce, więc content:// kopiujemy do cache. */
    private fun copyToCache(uri: Uri): Uri? = runCatching {
        val resolver = b.app.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "plik"
        val dir = File(b.app.cacheDir, "uploads/${System.nanoTime()}").apply { mkdirs() }
        val file = File(dir, safeName(name))
        resolver.openInputStream(uri)!!.use { input -> file.outputStream().use(input::copyTo) }
        Uri.fromFile(file)
    }.getOrNull()
}
