package space.arwndoprtma.ibooth.dash.ui

import space.arwndoprtma.ibooth.dash.platform.rememberImagePicker
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.*
import kotlin.math.roundToInt

private class KioskDraft(val device: KioskDevice, val value: JsonObject, val update: (JsonObject) -> Unit)

private suspend fun AppViewModel.pushSettings(targets: List<KioskDevice>, slice: String, payload: JsonObject, success: String): String =
    client.pushSettings(strings, targets, slice, payload, success)

@Composable
private fun KioskSettingsPage(
    vm: AppViewModel,
    nav: Navigator,
    prefix: String,
    slice: String,
    read: (JsonObject) -> JsonObject,
    prepare: (JsonObject) -> JsonObject = { it },
    sentOne: String,
    sentAll: String,
    content: ScreenScope.(KioskDraft) -> Unit,
) {
    val t = LocalStrings.current
    var selectedId by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf(EmptyJson) }
    var dirty by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<JsonObject?>(null) }

    Loadable(vm, pollMillis = 20_000, live = setOf("kiosk_devices"), load = { vm.repo.devices(KioskDevice.FULL) }) { devices ->
        if (devices.isEmpty()) {
            ScreenList {
                item { EmptyState(t("kioskShared.noDevicesTitle"), t("$prefix.emptyDesc")) }
                item { Button(onClick = { nav.tab(Tab.Devices) }, Modifier.fillMaxWidth()) { Text(t("kioskShared.openDevices")) } }
            }
            return@Loadable
        }
        val device = devices.firstOrNull { it.id == selectedId } ?: devices.firstOrNull { isDeviceOnline(it.lastSeenAt) } ?: devices.first()
        val incoming = read(device.hardware.obj(slice))
        LaunchedEffect(device.id, incoming, dirty) {
            if (selectedId != device.id) {
                selectedId = device.id
                draft = incoming
                dirty = false
                pending = null
                return@LaunchedEffect
            }
            if (dirty) return@LaunchedEffect
            val waiting = pending
            if (waiting != null) {
                if (!sameValues(waiting, incoming)) return@LaunchedEffect
                pending = null
            }
            draft = incoming
        }
        val value = if (selectedId == device.id && draft.isNotEmpty()) draft else incoming
        val state = KioskDraft(device, value) { draft = it; dirty = true }

        fun save(all: Boolean) {
            val targets = if (all) devices.filter { isDeviceOnline(it.lastSeenAt) } else listOf(device)
            if (targets.isEmpty()) {
                vm.toast(t("kioskShared.noOnlineDevices"))
                return
            }
            val payload = prepare(value)
            vm.run(onDone = { pending = payload; draft = payload; dirty = false }) {
                val msg = if (all) t("$prefix.$sentAll", "count" to targets.size) else t("$prefix.$sentOne", "device" to device.name)
                vm.pushSettings(targets, slice, payload, msg)
            }
        }

        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                ScreenList(ListStyle.Columns) {
                    item(full = true) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Picker(
                                t("kioskShared.targetDevice"),
                                devices.map { d ->
                                    d.id to t("kioskShared.deviceOption", "name" to d.name, "status" to t(if (isDeviceOnline(d.lastSeenAt)) "kioskShared.online" else "kioskShared.offline"))
                                },
                                device.id,
                            ) { id ->
                                devices.firstOrNull { it.id == id }?.let { d ->
                                    selectedId = id
                                    draft = read(d.hardware.obj(slice))
                                    dirty = false
                                    pending = null
                                }
                            }
                            if (!device.hardware.has(slice)) Muted(t("$prefix.waitingHeartbeat"))
                        }
                    }
                    content(state)
                }
            }
            Divider()
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (dirty) Row(verticalAlignment = Alignment.CenterVertically) {
                    Muted("${t("$prefix.unsavedBefore")} ${device.name}${t("$prefix.unsavedAfter")}", Modifier.weight(1f))
                    TextButton(onClick = { draft = incoming; dirty = false; pending = null }) { Text(t("kioskShared.discardChanges")) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (devices.size > 1) OutlinedButton(onClick = { save(true) }, enabled = !vm.busy, modifier = Modifier.weight(1f)) {
                        Text(t("kioskShared.applyAllOnline"), maxLines = 1)
                    }
                    Button(onClick = { save(false) }, enabled = !vm.busy, modifier = Modifier.weight(1f)) {
                        Text(t(if (vm.busy) "kioskShared.sendingShort" else "kioskShared.applyToKiosk"), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun KioskOptionsScreen(vm: AppViewModel, nav: Navigator) {
    val t = LocalStrings.current
    var confirmReset by remember { mutableStateOf<KioskDevice?>(null) }
    var optimistic by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    KioskSettingsPage(
        vm, nav, "kioskOptions", "kioskOptions",
        read = KioskPage.Options::read,
        sentOne = "appliedToDevice", sentAll = "appliedToOnline",
    ) { s ->
        val d = s.device
        val o = s.value
        val reported = d.kioskActive
        val active = optimistic?.takeIf { it.first == d.id }?.second ?: reported
        item {
            LaunchedEffect(reported, d.id) { if (optimistic?.second == reported) optimistic = null }
            Section(t("kioskOptions.modeTitle"), footer = t("kioskOptions.modeFooter")) {
                Padded {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t("kioskOptions.statusLabel"), fontWeight = FontWeight.SemiBold)
                        Pill(t(if (active) "kioskOptions.statusOn" else "kioskOptions.statusOff"), if (active) Tone.Ok else Tone.Neutral)
                    }
                    Muted(t("kioskOptions.modeDesc"))
                    Button(enabled = !vm.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                        val next = !active
                        vm.run(onDone = { optimistic = d.id to next }) {
                            vm.pushSettings(
                                listOf(d), "kioskOptions", jsonOf("kioskActive" to next),
                                t(if (next) "kioskOptions.enterSent" else "kioskOptions.exitSent", "device" to d.name),
                            )
                        }
                    }) { Text(t(if (active) "kioskOptions.exitMode" else "kioskOptions.enterMode")) }
                    if (active) OutlinedButton(enabled = !vm.busy, modifier = Modifier.fillMaxWidth(), onClick = { confirmReset = d }) {
                        Text(t("kioskOptions.resetHome"))
                    }
                }
            }
        }
        item {
            Section(t("kioskOptions.sessionTitle"), footer = t("kioskOptions.sessionFooter")) {
                Padded {
                    DecimalField(t("kioskOptions.sessionTimer"), o.num("sessionDurationMinutes", 10.0), { s.update(o.with("sessionDurationMinutes" to it.toInt())) }, min = 0.0, max = 120.0, integer = true)
                    Muted(t("kioskOptions.sessionTimerDesc"))
                    DecimalField(t("kioskOptions.maxPrints"), o.num("maxPrintCopies"), { s.update(o.with("maxPrintCopies" to it.toInt())) }, min = 0.0, max = 20.0, integer = true)
                    Muted(t("kioskOptions.maxPrintsDesc"))
                }
            }
        }
        KioskGroups.forEachIndexed { index, (group, options) ->
            item(key = group) {
                Section(
                    t("kioskOptions.$group"),
                    action = if (index == 0) t("kioskShared.resetDefault") else null,
                    onAction = { s.update(o.with(RestrictionDefaults)) },
                    footer = if (index == 0) t("kioskOptions.accessFooter") else null,
                ) {
                    options.forEachIndexed { i, (key, label) ->
                        if (i > 0) Divider()
                        SwitchRow(t("kioskOptions.$label"), o.bool(key), { s.update(o.with(key to it)) }, t("kioskOptions.${label}Desc"))
                    }
                }
            }
        }
    }

    confirmReset?.let { d ->
        FormDialog(
            title = t("kioskOptions.resetHomeTitle"),
            confirm = t("kioskOptions.resetHome"),
            busy = vm.busy,
            onDismiss = { confirmReset = null },
            onConfirm = {
                vm.run(onDone = { confirmReset = null }) {
                    vm.api("POST", "/api/devices/${d.id}/command", jsonOf("commandType" to "reset_to_idle"))
                    t("kioskOptions.resetSent", "device" to d.name)
                }
            },
        ) { Text(t("kioskOptions.resetHomeDesc", "device" to d.name)) }
    }
}

@Composable
fun KioskTermsScreen(vm: AppViewModel, nav: Navigator) {
    val t = LocalStrings.current
    KioskSettingsPage(
        vm, nav, "kioskTerms", "kioskOptions",
        read = { src ->
            pick(TermsDefaults, src).let { if (it.str("termsTitle").isBlank()) it.with("termsTitle" to "Terms & Privacy") else it }
        },
        prepare = { it.with("termsTitle" to it.str("termsTitle").trim().ifEmpty { "Terms & Privacy" }) },
        sentOne = "sentToDevice", sentAll = "sentToOnline",
    ) { s ->
        val o = s.value
        item {
            Section(t("kioskTerms.sectionTitle"), footer = t("kioskTerms.sectionFooter")) {
                SwitchRow(t("kioskTerms.requireAcceptance"), o.bool("termsEnabled", true), { s.update(o.with("termsEnabled" to it)) })
                if (o.bool("termsEnabled", true)) {
                    Divider()
                    Padded {
                        Field(o.str("termsTitle"), { s.update(o.with("termsTitle" to it.take(120))) }, t("kioskTerms.screenTitle"))
                        Field(
                            o.str("customTermsMarkdown"),
                            { s.update(o.with("customTermsMarkdown" to it.take(16_000))) },
                            t("kioskTerms.customMarkdown"),
                            lines = 8,
                            placeholder = t("kioskTerms.markdownPlaceholder"),
                            hint = "${o.str("customTermsMarkdown").length} / 16000",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandingImage(vm: AppViewModel, label: String, upload: String, alt: String, src: String, background: Boolean, onChange: (String) -> Unit) {
    val t = LocalStrings.current
    val scope = rememberCoroutineScope()
    val current by androidx.compose.runtime.rememberUpdatedState(onChange)
    val picker = rememberImagePicker { uri ->
        scope.launch {
            try {
                val bitmap = uri.decode(2048)
                val data = withContext(Dispatchers.Default) { Images.branding(bitmap, background) }
                if (data.length > 340_000) vm.toast(t("kioskBranding.imageTooLarge")) else current(data)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                vm.toast(t("kioskBranding.unsupportedImage"))
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Muted(label)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (src.isNotEmpty()) SourceImage(src, Modifier.size(56.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant), description = alt)
            OutlinedButton(onClick = picker) { Text(upload) }
            if (src.isNotEmpty()) TextButton(onClick = { onChange("") }) { Text(t("kioskShared.remove")) }
        }
    }
}

@Composable
fun BrandingScreen(vm: AppViewModel, nav: Navigator) {
    val t = LocalStrings.current
    var preview by remember { mutableStateOf<JsonObject?>(null) }

    KioskSettingsPage(
        vm, nav, "kioskBranding", "brandingOptions",
        read = KioskPage.Branding::read,
        prepare = KioskPage.Branding::prepare,
        sentOne = "sentToDevice", sentAll = "sentToOnline",
    ) { s ->
        val o = s.value
        fun set(key: String, v: Any) = s.update(o.with(key to v))
        item {
            Section(t("kioskBranding.welcomeTitle"), t("kioskShared.resetDefault"), { s.update(sharedAccent(o.with(WelcomeDefaults))) }, t("kioskBranding.welcomeFooter")) {
                SwitchRow(t("kioskBranding.enableWelcome"), o.bool("welcomeEnabled", true), { set("welcomeEnabled", it) })
                Divider()
                Padded {
                    OutlinedButton(onClick = { preview = o }, Modifier.fillMaxWidth()) { Text(t("kioskBranding.preview")) }
                    Field(o.str("welcomeTitle"), { set("welcomeTitle", it.take(120)) }, t("kioskBranding.titleLabel"))
                    Field(o.str("welcomeSubtitle"), { set("welcomeSubtitle", it.take(240)) }, t("kioskBranding.subtitleLabel"))
                    Field(o.str("welcomeButtonText"), { set("welcomeButtonText", it.take(80)) }, t("kioskBranding.buttonTextLabel"))
                    BrandingImage(vm, t("kioskBranding.customLogo"), t("kioskBranding.uploadLogo"), t("kioskBranding.welcomeLogoAlt"), o.str("welcomeLogoUrl"), false) { set("welcomeLogoUrl", it) }
                    Muted(t("kioskBranding.bgType"))
                    Chips(listOf("color" to t("kioskBranding.bgSolid"), "image" to t("kioskBranding.bgImage")), o.str("welcomeBackgroundType")) { set("welcomeBackgroundType", it) }
                    ColorField(t("kioskBranding.bgColor"), o.str("welcomeBackgroundColor"), { set("welcomeBackgroundColor", it) })
                    ColorField(t("kioskBranding.accentColor"), o.str("welcomeAccentColor"), { s.update(sharedAccent(o, it)) })
                    ColorField(t("kioskBranding.textColor"), o.str("welcomeTextColor"), { set("welcomeTextColor", it) })
                    if (o.str("welcomeBackgroundType") == "image") {
                        BrandingImage(vm, t("kioskBranding.bgImageLabel"), t("kioskBranding.uploadImage"), t("kioskBranding.bgImageAlt"), o.str("welcomeBackgroundImage"), true) { set("welcomeBackgroundImage", it) }
                        val overlay = o.num("welcomeOverlayOpacity", 0.45).coerceIn(0.0, 1.0)
                        Muted(t("kioskBranding.overlayDarkness", "percent" to (overlay * 100).roundToInt()))
                        Slider(overlay.toFloat(), { set("welcomeOverlayOpacity", (it * 100).roundToInt() / 100.0) })
                    }
                }
            }
        }
        item {
            Section(t("kioskBranding.mainUiTitle"), t("kioskShared.resetDefault"), { s.update(o.with(MainUiDefaults)) }, t("kioskBranding.mainUiFooter")) {
                Padded {
                    Field(o.str("mainUiBrandName"), { set("mainUiBrandName", it.take(80)) }, t("kioskBranding.brandName"), placeholder = t("kioskBranding.brandNamePlaceholder"))
                    Picker(
                        t("kioskBranding.themeLabel"),
                        listOf("inherit" to t("kioskBranding.themeInherit"), "light" to t("kioskBranding.themeLight"), "dark" to t("kioskBranding.themeDark")),
                        o.str("mainUiTheme", "inherit"),
                    ) { set("mainUiTheme", it) }
                    BrandingImage(vm, t("kioskBranding.headerLogo"), t("kioskBranding.uploadLogo"), t("kioskBranding.headerLogoAlt"), o.str("mainUiLogoUrl"), false) { set("mainUiLogoUrl", it) }
                }
            }
        }
    }

    preview?.let { o ->
        val text = cssColor(o.str("welcomeTextColor"), Color.White)
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(t("kioskBranding.previewTitle")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Muted(t("kioskBranding.previewDesc"))
                    Box(
                        Modifier.fillMaxWidth().height(380.dp).clip(MaterialTheme.shapes.medium)
                            .background(cssColor(o.str("welcomeBackgroundColor"), Color(0xFF0F172A))),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (o.str("welcomeBackgroundType") == "image") {
                            SourceImage(o.str("welcomeBackgroundImage"), Modifier.fillMaxSize(), ContentScale.Crop)
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = o.num("welcomeOverlayOpacity", 0.45).toFloat().coerceIn(0f, 1f))))
                        }
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (o.str("welcomeLogoUrl").isNotEmpty()) SourceImage(o.str("welcomeLogoUrl"), Modifier.size(80.dp), description = t("kioskBranding.welcomeLogoPreviewAlt"))
                            Text(o.str("welcomeTitle").ifEmpty { "Welcome to iBooth" }, color = text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                            Text(o.str("welcomeSubtitle").ifEmpty { "Tap anywhere to start your photo session" }, color = text.copy(alpha = 0.85f), textAlign = TextAlign.Center)
                            Text(
                                o.str("welcomeButtonText").ifEmpty { "Start Photo Session" },
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(cssColor(o.str("welcomeAccentColor"), Color(0xFF6D28D9)), RoundedCornerShape(50)).padding(horizontal = 20.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { preview = null }) { Text(t("kioskShared.close")) } },
        )
    }
}
