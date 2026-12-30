package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.*

fun AppViewModel.sendCommand(d: KioskDevice, type: String, payload: JsonObject = EmptyJson, onDone: () -> Unit = {}) = run(onDone) {
    api("POST", "/api/devices/${d.id}/command", jsonOf("commandType" to type, "payload" to payload))
    strings("devices.commandSent", "command" to strings.commandLabel(type, payload), "name" to d.name)
}

@Composable
fun CameraDialog(vm: AppViewModel, d: KioskDevice, pendingTest: DeviceCommand?, onDismiss: () -> Unit) {
    val t = LocalStrings.current
    val hw = d.hardware
    val cameras = hw.objs("cameras")
    var id by remember { mutableStateOf(hw.obj("cameraSettings").str("deviceId")) }
    var label by remember { mutableStateOf(hw.obj("cameraSettings").str("deviceLabel")) }
    val options = buildList {
        add("" to t("devices.systemDefaultOption"))
        if (id.isNotEmpty() && cameras.none { it.str("deviceId") == id }) {
            add(id to "${label.ifEmpty { t("devices.savedCamera") }} ${t("devices.notDetected")}")
        }
        cameras.forEachIndexed { i, c -> add(c.str("deviceId") to c.str("label").ifEmpty { t("devices.cameraN", "n" to i + 1) }) }
    }
    FormDialog(
        title = t("devices.cameraTitle"),
        confirm = t("devices.applyToKiosk"),
        busy = vm.busy,
        onDismiss = onDismiss,
        onConfirm = {
            vm.sendCommand(d, "update_hardware_settings", jsonOf("cameraSettings" to jsonOf("deviceId" to id, "deviceLabel" to label)), onDismiss)
        },
    ) {
        Text("${t("devices.cameraDescBefore")} ${d.name}${t("devices.cameraDescAfter")}")
        Picker(t("devices.cameraDevice"), options, id) { next ->
            id = next
            label = cameras.firstOrNull { it.str("deviceId") == next }?.str("label").orEmpty()
        }
        if (cameras.isEmpty()) Muted(t("devices.camerasUnavailable"))
        val test = hw["cameraTest"] as? JsonObject
        if (pendingTest != null || test != null) {
            val ready = test != null && (pendingTest == null || test.str("commandId") == pendingTest.id)
            Row {
                Text(t("devices.cameraTestResult"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                test?.string("testedAt")?.let { Muted(formatWib(it, t.locale)) }
            }
            when {
                pendingTest != null && !ready -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.height(20.dp))
                    Muted("  ${t("devices.capturingSnapshot")}")
                }
                test != null && test.bool("ok") -> {
                    SourceImage(test.string("snapshotDataUrl"), Modifier.fillMaxWidth().height(180.dp), description = t("devices.cameraSnapshotAlt"))
                    val size = if (test.int("width") > 0 && test.int("height") > 0) " · ${test.int("width")}×${test.int("height")}" else ""
                    Muted(test.str("deviceLabel").ifEmpty { t("devices.activeCamera") } + size)
                }
                else -> Text(test?.str("error").orEmpty().ifEmpty { t("devices.cameraTestFailed") }, color = MaterialTheme.colorScheme.error)
            }
        }
        OutlinedButton(enabled = !vm.busy, modifier = Modifier.fillMaxWidth(), onClick = {
            vm.sendCommand(d, "test_camera", if (id.isNotEmpty()) jsonOf("deviceId" to id) else EmptyJson)
        }) { Text(t("devices.cmdTestCamera")) }
    }
}

@Composable
fun PrinterDialog(vm: AppViewModel, d: KioskDevice, onDismiss: () -> Unit) {
    val t = LocalStrings.current
    val hw = d.hardware
    val settings = hw.obj("printerSettings")
    val printers = hw.objs("printers")
    var enabled by remember(settings) { mutableStateOf(settings.bool("enabled")) }
    var name by remember(settings, d.printerName) { mutableStateOf(settings.str("deviceName").ifEmpty { d.printerName.orEmpty() }) }
    var draft by remember(settings) { mutableStateOf(settings.obj("optionsByPrinter")) }
    val options = buildList {
        add("" to t("devices.choosePrinterPlaceholder"))
        if (name.isNotEmpty() && printers.none { it.str("name") == name }) add(name to "$name ${t("devices.notDetected")}")
        printers.forEach { p ->
            val n = p.str("name")
            add(n to if (p.bool("isDefault")) "$n ${t("devices.printerDefault")}" else n)
        }
    }
    FormDialog(
        title = t("devices.printerTitle"),
        confirm = t("devices.applyToKiosk"),
        busy = vm.busy,
        onDismiss = onDismiss,
        onConfirm = {
            val body = jsonOf("enabled" to enabled, "deviceName" to name, "optionsByPrinter" to draft)
            vm.sendCommand(d, "update_hardware_settings", jsonOf("printerSettings" to body), onDismiss)
        },
    ) {
        Text("${t("devices.printerDescBefore")} ${d.name}.")
        CheckRow(enabled, { enabled = it }, t("devices.autoPrint"))
        Muted(t("devices.autoPrintDesc"))
        Picker(t("devices.choosePrinter"), options, name) { name = it }
        if (printers.isEmpty()) Muted(t("devices.printersUnavailable"))
        if (name.isNotEmpty()) {
            val current = draft.obj(name)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("devices.driverOptions"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                if (current.isNotEmpty()) TextButton(onClick = { draft = draft.without(name) }) { Text(t("devices.resetDefault")) }
            }
            val driver = hw.obj("printerOptionsByName").objs(name)
            if (driver.isEmpty()) Muted(t("devices.noDriverOptions"))
            driver.forEach { opt ->
                val key = opt.str("key")
                val choices = opt.objs("choices")
                val def = opt.string("defaultValue")
                val defLabel = choices.firstOrNull { it.str("value") == def }?.str("label") ?: def
                val first = if (!defLabel.isNullOrEmpty()) t("devices.defaultWithLabel", "label" to defLabel) else t("devices.printerDefaultOption")
                Picker(opt.str("label", key), listOf("" to first) + choices.map { it.str("value") to it.str("label") }, current.str(key)) { v ->
                    draft = draft.with(name to if (v.isEmpty()) current.without(key) else current.with(key to v))
                }
            }
            OutlinedButton(enabled = !vm.busy, modifier = Modifier.fillMaxWidth(), onClick = { vm.sendCommand(d, "test_print") }) {
                Text(t("devices.cmdTestPrint"))
            }
        }
    }
}

@Composable
fun ExportDialog(vm: AppViewModel, d: KioskDevice, onDismiss: () -> Unit) {
    val t = LocalStrings.current
    var e by remember { mutableStateOf(exportSettings(d.hardware)) }
    FormDialog(
        title = t("devices.exportTitle"),
        confirm = t("devices.applyToKiosk"),
        busy = vm.busy,
        onDismiss = onDismiss,
        onConfirm = { vm.sendCommand(d, "update_hardware_settings", jsonOf("exportSettings" to e), onDismiss) },
    ) {
        Text("${t("devices.exportDescBefore")} ${d.name}${t("devices.exportDescAfter")}")
        Muted(t("devices.format"))
        Chips(listOf("png" to "PNG", "jpeg" to "JPEG"), e.str("format")) { e = e.with("format" to it) }
        Muted(t("devices.qualityPpi"))
        Chips(listOf(150, 300, 600).map { it to "$it PPI" }, e.int("ppi", 300)) { e = e.with("ppi" to it) }
        Muted(t("devices.colorMode"))
        Chips(listOf("rgb" to t("devices.rgbDigital"), "cmyk" to t("devices.cmykPrint")), e.str("colorMode")) { e = e.with("colorMode" to it) }
        CheckRow(e.bool("includeBleed"), { e = e.with("includeBleed" to it) }, t("devices.includeBleed"))
        Muted(t("devices.includeBleedDesc"))
        if (e.bool("includeBleed")) {
            DecimalField(t("devices.bleedMm"), e.num("bleed", 2.0), { e = e.with("bleed" to it) }, min = 0.0, max = 25.0)
            ColorField(t("devices.bleedColor"), e.str("bleedColor", "#ffffff"), { e = e.with("bleedColor" to it) })
        }
        TextButton(onClick = { e = DefaultExport }) { Text(t("devices.resetDefault")) }
    }
}
