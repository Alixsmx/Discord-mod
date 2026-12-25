package pl.fhweb.browser

/** Opis okna dialogowego: komunikat, pola tekstowe lub lista opcji. */
class Ask(
    val title: String,
    val text: String = "",
    val ok: String? = "OK",
    val cancel: String? = "Anuluj",
    val inputs: List<Input> = emptyList(),
    val options: List<Option> = emptyList(),
    val multiple: Boolean = false,
    val tab: Tab? = null,
    val done: (Answer?) -> Unit,
) {
    class Input(val label: String, val value: String = "", val password: Boolean = false)
    class Option(val id: String, val label: String, val selected: Boolean = false, val enabled: Boolean = true)
    class Answer(val texts: List<String>, val picked: List<String>)
}
