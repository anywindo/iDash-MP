package space.arwndoprtma.ibooth.dash.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.*

val KioskGroups = listOf(
    "accessTitle" to listOf(
        "disableLogin" to "disableLogin", "disableEditing" to "disableEditing", "disableLanguageSwitch" to "hideLang",
        "disableThemeSwitch" to "hideTheme", "disableTutorial" to "disableTutorial",
    ),
    "catalogTitle" to listOf(
        "disableCloudTemplates" to "localOnly", "disableCatalogFilters" to "hideFilters",
        "disableTemplateSocial" to "hideSocial", "allowBackToCatalog" to "allowBackCatalog",
    ),
    "cameraTitle" to listOf(
        "disableCameraSelect" to "lockCamera", "disableEffects" to "disableEffects", "disableRetake" to "disableRetake",
        "disableMirrorToggle" to "hideMirror", "disableTimerControl" to "hideTimer", "disableAutoMode" to "hideAuto",
    ),
    "previewTitle" to listOf(
        "disablePrinting" to "disablePrinting", "disableQrShare" to "disableQr", "allowDirectDownload" to "allowDownload",
        "disableLiveOutputs" to "disableLive", "disableBackToBooth" to "disableBackBooth",
    ),
)

val RestrictionDefaults = jsonOf(
    *KioskGroups.flatMap { it.second }.map { (key, _) -> key to (key in setOf("disableLogin", "disableEditing", "disableCameraSelect")) }.toTypedArray(),
)
val KioskDefaults = jsonOf("sessionDurationMinutes" to 10, "maxPrintCopies" to 0).with(RestrictionDefaults)
val TermsDefaults = jsonOf("termsEnabled" to true, "termsTitle" to "Terms & Privacy", "customTermsMarkdown" to "")

val WelcomeDefaults = jsonOf(
    "welcomeEnabled" to true,
    "welcomeTitle" to "Welcome to iBooth",
    "welcomeSubtitle" to "Tap anywhere to start your photo session",
    "welcomeButtonText" to "Start Photo Session",
    "welcomeLogoUrl" to "",
    "welcomeBackgroundType" to "image",
    "welcomeBackgroundColor" to "#0f172a",
    "welcomeBackgroundImage" to "/mainsite_bg.jpg",
    "welcomeAccentColor" to "#6d28d9",
    "welcomeTextColor" to "#ffffff",
    "welcomeOverlayOpacity" to 0.45,
)
val MainUiDefaults = jsonOf("mainUiBrandName" to "", "mainUiTheme" to "inherit", "mainUiLogoUrl" to "")
val BrandingDefaults = WelcomeDefaults.with(MainUiDefaults).with("mainUiAccentColor" to "#6d28d9")

fun pick(defaults: JsonObject, source: JsonObject): JsonObject =
    JsonObject(defaults.mapValues { (k, v) -> source[k]?.takeIf { source.has(k) } ?: v })

fun sharedAccent(o: JsonObject, accent: String = o.str("welcomeAccentColor").ifEmpty { o.str("mainUiAccentColor", "#6d28d9") }) =
    o.with("welcomeAccentColor" to accent, "mainUiAccentColor" to accent)

fun sameValues(a: JsonObject, b: JsonObject): Boolean = a.keys.all { k ->
    val x = a.str(k)
    val y = b.str(k)
    x.equals(y, ignoreCase = k.endsWith("Color")) || (x.toDoubleOrNull() != null && x.toDoubleOrNull() == y.toDoubleOrNull())
}

suspend fun DashClient.pushSettings(strings: Strings, targets: List<KioskDevice>, slice: String, payload: JsonObject, success: String): String {
    val results = coroutineScope {
        targets.map { d ->
            async {
                try {
                    api("POST", "/api/devices/${d.id}/command", jsonOf("commandType" to "update_hardware_settings", "payload" to jsonOf(slice to payload)))
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e
                }
            }
        }.awaitAll()
    }
    val failed = results.filterNotNull()
    if (failed.size == targets.size) throw failed.first()
    if (failed.isNotEmpty()) return strings("kioskShared.partialUpdate", "success" to targets.size - failed.size, "failed" to failed.size)
    return success
}

