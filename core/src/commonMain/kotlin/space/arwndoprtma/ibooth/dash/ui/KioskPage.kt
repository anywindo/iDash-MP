package space.arwndoprtma.ibooth.dash.ui

import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.*

/** One page of per-device kiosk settings stored in a hardware config slice. */
enum class KioskPage(val prefix: String, val slice: String, val sentOne: String, val sentAll: String) {
    Options("kioskOptions", "kioskOptions", "appliedToDevice", "appliedToOnline") {
        override fun read(source: JsonObject) = pick(KioskDefaults, source)
    },
    Terms("kioskTerms", "kioskOptions", "sentToDevice", "sentToOnline") {
        override fun read(source: JsonObject) =
            pick(TermsDefaults, source).let { if (it.str("termsTitle").isBlank()) it.with("termsTitle" to "Terms & Privacy") else it }
        override fun prepare(value: JsonObject) = value.with("termsTitle" to value.str("termsTitle").trim().ifEmpty { "Terms & Privacy" })
    },
    Branding("kioskBranding", "brandingOptions", "sentToDevice", "sentToOnline") {
        override fun read(source: JsonObject) = sharedAccent(pick(BrandingDefaults, source))
        override fun prepare(value: JsonObject) = sharedAccent(value)
    };

    abstract fun read(source: JsonObject): JsonObject
    open fun prepare(value: JsonObject): JsonObject = value
}
