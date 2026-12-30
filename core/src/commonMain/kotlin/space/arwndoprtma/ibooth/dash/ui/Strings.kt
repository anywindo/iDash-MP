package space.arwndoprtma.ibooth.dash.ui

import kotlinx.serialization.json.*
import space.arwndoprtma.ibooth.dash.data.*

class Strings(val language: String, val messages: Map<String, String>) {
    val locale: AppLocale = if (language == "en") AppLocale.EN else AppLocale.ID

    operator fun invoke(key: String, vararg vars: Pair<String, Any>): String {
        var text = messages[key] ?: key
        for ((name, value) in vars) text = text.replace("{{$name}}", value.toString())
        return text
    }

    fun orElse(key: String, fallback: String): String = messages[key] ?: fallback

    companion object {
        /** Supplies bundled translation files; installed by the host. */
        var assetReader: (String) -> String = { error("No asset reader") }

        fun load(language: String, readAssetText: (String) -> String = assetReader): Strings {
            val messages = HashMap<String, String>()
            for (file in listOf("i18n/$language.json", "i18n/mobile-$language.json")) {
                val raw = readAssetText(file)
                flatten("", AppJson.parseToJsonElement(raw), messages)
            }
            return Strings(language, messages)
        }

        private fun flatten(prefix: String, element: JsonElement, out: MutableMap<String, String>) {
            when (element) {
                is JsonObject -> element.forEach { (k, v) -> flatten(if (prefix.isEmpty()) k else "$prefix.$k", v, out) }
                is JsonPrimitive -> out[prefix] = element.content
                else -> Unit
            }
        }
    }
}
