package space.arwndoprtma.ibooth.dash.ui

import space.arwndoprtma.ibooth.dash.data.Instant
import space.arwndoprtma.ibooth.dash.data.nowMillis
import space.arwndoprtma.ibooth.dash.platform.LocalPlatform
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.ApiException
import space.arwndoprtma.ibooth.dash.data.HHMM
import space.arwndoprtma.ibooth.dash.data.KioskDevice
import space.arwndoprtma.ibooth.dash.data.formatIdr
import space.arwndoprtma.ibooth.dash.data.formatWib
import space.arwndoprtma.ibooth.dash.data.isDeviceOnline
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.data.isWithinOperatingHours
import space.arwndoprtma.ibooth.dash.data.jsonOf
import space.arwndoprtma.ibooth.dash.data.parseInstant

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceBadges(d: KioskDevice) {
    val t = LocalStrings.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        t.deviceBadges(d).forEach { Pill(it.text, it.tone) }
    }
}

@Composable
private fun PaperBar(d: KioskDevice, threshold: Int) {
    val t = LocalStrings.current
    val remaining = d.paperRemaining
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (remaining != null) {
            LinearProgressIndicator(
                progress = { remaining.toFloat() / d.paperCapacity },
                modifier = Modifier.fillMaxWidth(),
                color = if (remaining <= threshold) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Muted(t("devices.paperRemaining", "remaining" to remaining, "capacity" to d.paperCapacity))
        } else {
            Muted(t("devices.printedCount", "count" to d.printCount))
        }
    }
}

@Composable
fun DevicesScreen(vm: AppViewModel, nav: Navigator) {
    val t = LocalStrings.current
    val threshold = vm.ready.tenant.alertLowPaperThreshold
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    var fleet by remember { mutableStateOf<Boolean?>(null) }
    var auto by rememberSaveable { mutableStateOf(true) }

    Loadable(vm, pollMillis = if (auto) 15_000 else 0, live = setOf("kiosk_devices"), load = { vm.repo.devices() }) { devices ->
        val shown = devices.filter { d ->
            val matches = query.isBlank() || d.name.contains(query, true) || d.deviceId.contains(query, true)
            matches && when (filter) {
                "online" -> isDeviceOnline(d.lastSeenAt)
                "offline" -> !isDeviceOnline(d.lastSeenAt)
                "maintenance" -> d.maintenanceMode
                "paper" -> d.paperRemaining?.let { it <= threshold } == true
                else -> true
            }
        }
        ScreenList(ListStyle.Wide) {
            if (devices.isEmpty()) {
                item { EmptyState(t("devices.noDevicesTitle"), t("overview.noKioskDesc")) }
                return@ScreenList
            }
            item { SearchField(query, { query = it }, t("devices.searchPlaceholder")) }
            item {
                Chips(
                    listOf(
                        "all" to "${t("devices.filterAll")} ${devices.size}",
                        "online" to "${t("devices.filterOnline")} ${devices.count { isDeviceOnline(it.lastSeenAt) }}",
                        "offline" to "${t("devices.filterOffline")} ${devices.count { !isDeviceOnline(it.lastSeenAt) }}",
                        "maintenance" to "${t("devices.filterMaintenance")} ${devices.count { it.maintenanceMode }}",
                        "paper" to "${t("devices.filterLowPaper")} ${devices.count { d -> d.paperRemaining?.let { it <= threshold } == true }}",
                    ),
                    filter,
                ) { filter = it }
            }
            item {
                Panel {
                    SwitchRow(
                        t("devices.autoRefresh"), auto, { auto = it },
                        if (auto) t("devices.autoRefreshEvery", "seconds" to 15) else t("devices.autoRefreshOff"),
                    )
                }
            }
            if (devices.size > 1) item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { fleet = false }, enabled = devices.any { it.maintenanceMode }, modifier = Modifier.weight(1f)) {
                        Text(t("devices.activateAll"), maxLines = 1)
                    }
                    OutlinedButton(onClick = { fleet = true }, enabled = devices.any { !it.maintenanceMode }, modifier = Modifier.weight(1f)) {
                        Text(t("devices.maintainAll"), maxLines = 1)
                    }
                }
            }
            if (shown.isEmpty()) item { EmptyState(t("devices.noMatchTitle"), t("devices.noMatchDesc")) }
            grid(shown, 360.dp, key = { it.id }) { d ->
                Panel(onClick = { nav.open(Route.Device(d.id)) }) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Muted(t.lastSeen(d.lastSeenAt))
                        }
                        DeviceBadges(d)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Dot(hardwareTone(d.cameraStatus))
                            Muted("${t("devices.camera")}: ${d.cameraStatus}")
                            Dot(hardwareTone(d.printerStatus))
                            Muted("${t("devices.printer")}: ${d.printerStatus}")
                        }
                        PaperBar(d, threshold)
                    }
                }
            }
        }

        fleet?.let { on ->
            FormDialog(
                title = t(if (on) "devices.confirmFleetOnTitle" else "devices.confirmFleetOffTitle"),
                confirm = t("devices.confirmContinue"),
                busy = vm.busy,
                onDismiss = { fleet = null },
                onConfirm = {
                    vm.run(onDone = { fleet = null }) {
                        val targets = devices.filter { it.maintenanceMode != on }
                        targets.forEach { vm.api("PATCH", "/api/devices/${it.id}", jsonOf("maintenanceMode" to on)) }
                        t(if (on) "devices.fleetMaintenanceOn" else "devices.fleetMaintenanceOff", "count" to targets.size)
                    }
                },
            ) { Text(t(if (on) "devices.confirmFleetOnDesc" else "devices.confirmFleetOffDesc")) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceDetailScreen(vm: AppViewModel, id: String, nav: Navigator) {
    val t = LocalStrings.current
    val platform = LocalPlatform.current
    val threshold = vm.ready.tenant.alertLowPaperThreshold
    var command by remember { mutableStateOf<RemoteCommand?>(null) }
    var refill by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    var unbind by remember { mutableStateOf(false) }
    var hardware by remember { mutableStateOf<String?>(null) }
    var kioskToggle by remember { mutableStateOf<Boolean?>(null) }

    fun update(body: JsonObject, message: String, onDone: () -> Unit = {}) = vm.run(onDone) {
        vm.api("PATCH", "/api/devices/$id", body)
        message
    }

    Loadable(vm, key = id, pollMillis = if (hardware == "camera") 2_500 else 10_000, live = setOf("kiosk_devices", "device_commands"), load = {
        coroutineScope {
            val device = async {
                vm.repo.device(id)
                    ?: throw ApiException(404, vm.strings("mobile.deviceMissing"))
            }
            val commands = async { vm.repo.commands(10, id) }
            device.await() to commands.await()
        }
    }) { (d, commands) ->
        val pendingCommands = commands.filter { it.isPending() }
        val pending = pendingCommands.map { it.type }.toSet()
        val kioskPending = pendingCommands.any { it.type == "update_hardware_settings" && it.kioskActive != null }
        ScreenList(ListStyle.Columns) {
            item {
                Panel {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(d.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        DeviceBadges(d)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Muted(d.deviceId, Modifier.weight(1f), maxLines = 1)
                            IconButton(onClick = { platform.copyText(d.deviceId); vm.toast(t("devices.deviceIdCopied")) }) {
                                Icon(Icons.Outlined.ContentCopy, t("devices.copyDeviceIdAria", "name" to d.name))
                            }
                        }
                        Muted("${t("devices.lastActive")} ${t.lastSeen(d.lastSeenAt)}")
                        val meta = listOfNotNull(
                            d.osPlatform,
                            d.appVersion?.let { "v$it" },
                            d.diskFreeMb?.let { t("logs.disk", "value" to formatDiskMb(it)) },
                            d.uptimeSeconds?.let { t("logs.uptime", "value" to t.uptime(it)) },
                        )
                        if (meta.isNotEmpty()) Muted(meta.joinToString(" · "))
                    }
                }
            }
            item {
                Section(t("devices.hardwarePaper"), t("devices.edit"), { edit = true }) {
                    val hw = d.hardware
                    ItemRow(
                        t("devices.camera"),
                        hw.obj("cameraSettings").str("deviceLabel").ifEmpty { t("devices.systemDefault") },
                        onClick = { hardware = "camera" }, chevron = true,
                    ) { Pill(d.cameraStatus, hardwareTone(d.cameraStatus)) }
                    Divider()
                    ItemRow(
                        t("devices.printer"),
                        hw.obj("printerSettings").str("deviceName").ifEmpty { d.printerName ?: t("devices.notSelected") },
                        onClick = { hardware = "printer" }, chevron = true,
                    ) { Pill(d.printerStatus, hardwareTone(d.printerStatus)) }
                    Divider()
                    ItemRow(t("devices.export"), exportSummary(exportSettings(hw)), onClick = { hardware = "export" }, chevron = true)
                    Divider()
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PaperBar(d, threshold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${t("devices.counter")}: ${d.printCount}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            OutlinedButton(enabled = !vm.busy && d.printCount > 0, onClick = {
                                val next = d.printCount - 1
                                update(jsonOf("printCount" to next), t("devices.counterDecreased", "name" to d.name, "count" to next))
                            }) { Text("−") }
                            OutlinedButton(enabled = !vm.busy, onClick = {
                                val next = d.printCount + 1
                                update(jsonOf("printCount" to next), t("devices.counterIncreased", "name" to d.name, "count" to next))
                            }) { Text("+") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { refill = true }, modifier = Modifier.weight(1f)) { Text(t("devices.refillRoll")) }
                            OutlinedButton(enabled = !vm.busy && d.printCount > 0, onClick = {
                                update(jsonOf("printCount" to 0), t("devices.counterReset", "name" to d.name))
                            }) { Text(t("devices.reset")) }
                        }
                    }
                }
            }
            item {
                Section(t("devices.remoteControls")) {
                    SwitchRow(t("devices.maintenanceAria"), d.maintenanceMode, { on ->
                        update(jsonOf("maintenanceMode" to on), t(if (on) "devices.maintenanceOn" else "devices.maintenanceOff", "name" to d.name))
                    }, enabled = !vm.busy)
                    if (d.maintenanceMode || !d.maintenanceMessage.isNullOrEmpty()) {
                        var draft by remember(d.maintenanceMessage) { mutableStateOf(d.maintenanceMessage.orEmpty()) }
                        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                            Field(draft, { draft = it.take(240) }, t("devices.maintMessage"), placeholder = t("devices.maintPlaceholder"))
                            if (draft != d.maintenanceMessage.orEmpty()) TextButton(enabled = !vm.busy, onClick = {
                                update(jsonOf("maintenanceMessage" to draft.trim().ifEmpty { null }), t("devices.maintUpdated", "name" to d.name))
                            }) { Text(t("common.save")) }
                        }
                    }
                    Divider()
                    SwitchRow(t("devices.freeEventAria"), d.isFreeEvent, { on ->
                        update(
                            jsonOf("operationMode" to if (on) "free_event" else "paid"),
                            t(if (on) "devices.freeEventOn" else "devices.freeEventOff", "name" to d.name),
                        )
                    }, enabled = !vm.busy)
                    Divider()
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { kioskToggle = !d.kioskActive }, enabled = !vm.busy && !kioskPending, modifier = Modifier.fillMaxWidth()) {
                            Text(t(when {
                                kioskPending -> "devices.waitingKiosk"
                                d.kioskActive -> "devices.cmdExitKioskMode"
                                else -> "devices.cmdEnterKioskMode"
                            }))
                        }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RemoteCommands.filter { it.type != "reset_to_idle" || d.kioskActive }.forEach { cmd ->
                            OutlinedButton(onClick = { command = cmd }, enabled = !vm.busy && cmd.type !in pending) {
                                Text(if (cmd.type in pending) "${t.command(cmd.type)} · ${t("devices.waiting")}" else t.command(cmd.type))
                            }
                        }
                    }
                    }
                }
            }
            item {
                Section(t("overview.recentCommands")) {
                    if (commands.isEmpty()) ItemRow(t("overview.noCommands"))
                    commands.forEachIndexed { i, cmd ->
                        if (i > 0) Divider()
                        CommandRow(cmd, mapOf(d.id to d.name)) { vm.cancelCommand(cmd) }
                    }
                }
            }
            item(full = true) {
                TextButton(onClick = { unbind = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(t("devices.unbind"), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        command?.let { cmd -> CommandDialog(vm, d, cmd) { command = null } }

        when (hardware) {
            "camera" -> CameraDialog(vm, d, pendingCommands.firstOrNull { it.type == "test_camera" }) { hardware = null }
            "printer" -> PrinterDialog(vm, d) { hardware = null }
            "export" -> ExportDialog(vm, d) { hardware = null }
        }

        kioskToggle?.let { enable ->
            FormDialog(
                title = t(if (enable) "devices.confirmEnterKioskTitle" else "devices.confirmExitKioskTitle"),
                confirm = t("devices.confirmContinue"),
                busy = vm.busy,
                onDismiss = { kioskToggle = null },
                onConfirm = {
                    vm.sendCommand(d, "update_hardware_settings", jsonOf("kioskOptions" to jsonOf("kioskActive" to enable))) { kioskToggle = null }
                },
            ) { Text(t(if (enable) "devices.confirmEnterKioskDesc" else "devices.confirmExitKioskDesc", "name" to d.name)) }
        }

        if (refill) {
            var capacity by remember { mutableStateOf(if (d.paperCapacity > 0) "${d.paperCapacity}" else "300") }
            val count = capacity.toIntOrNull() ?: 0
            FormDialog(
                title = t("devices.refillTitle"),
                confirm = t("devices.refillAndReset"),
                busy = vm.busy,
                enabled = count > 0,
                onDismiss = { refill = false },
                onConfirm = {
                    update(
                        jsonOf("paperCapacity" to count, "printCount" to 0),
                        t("devices.refillSuccess", "name" to d.name, "count" to count),
                    ) { refill = false }
                },
            ) {
                Text("${t("devices.refillDescBefore")} ${d.name} ${t("devices.refillDescAfter")}")
                Chips(listOf(100, 300, 700).map { "$it" to t("devices.sheetsPreset", "count" to it) }, capacity) { capacity = it }
                NumberField(capacity, { capacity = it }, t("devices.rollCapacity"))
            }
        }

        if (edit) EditDeviceDialog(vm, d, { edit = false }) { body ->
            update(body, t("devices.settingsSaved", "name" to d.name)) { edit = false }
        }

        if (unbind) {
            var password by remember { mutableStateOf("") }
            FormDialog(
                title = t("devices.confirmUnbindTitle"),
                confirm = t("devices.unbind"),
                busy = vm.busy,
                enabled = password.isNotEmpty(),
                destructive = true,
                onDismiss = { unbind = false },
                onConfirm = {
                    vm.run(onDone = { unbind = false; nav.back() }) {
                        vm.api("DELETE", "/api/devices/$id", jsonOf("password" to password))
                        t("devices.unbindSuccess", "name" to d.name)
                    }
                },
            ) {
                Text(t("devices.confirmUnbindDesc", "name" to d.name))
                Field(password, { password = it }, t("devices.dashboardPassword"), hint = t("devices.passwordHint"), password = true)
            }
        }
    }
}

@Composable
private fun CommandDialog(vm: AppViewModel, d: KioskDevice, cmd: RemoteCommand, onDismiss: () -> Unit) {
    val t = LocalStrings.current
    var count by remember { mutableIntStateOf(1) }
    var note by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val logout = cmd.type == "force_logout"
    FormDialog(
        title = t("devices.${cmd.title}"),
        confirm = t("devices.confirmContinue"),
        busy = vm.busy,
        enabled = !logout || password.isNotEmpty(),
        destructive = logout,
        onDismiss = onDismiss,
        onConfirm = {
            vm.run(onDone = onDismiss) {
                val payload = when (cmd.type) {
                    "grant_free_session" -> if (note.isBlank()) jsonOf("count" to count) else jsonOf("count" to count, "note" to note.trim())
                    "unlock_settings" -> jsonOf("minutes" to 5)
                    else -> JsonObject(emptyMap())
                }
                val body = if (logout) jsonOf("commandType" to cmd.type, "password" to password)
                else jsonOf("commandType" to cmd.type, "payload" to payload)
                vm.api("POST", "/api/devices/${d.id}/command", body)
                t("devices.commandSent", "command" to t.commandLabel(cmd.type, payload), "name" to d.name)
            }
        },
    ) {
        Text(t("devices.${cmd.desc}", "name" to d.name))
        if (cmd.type == "grant_free_session") {
            Muted(t("devices.sessionCount"))
            Chips((1..10).map { it to "$it" }, count) { count = it }
            Field(note, { note = it.take(140) }, t("devices.noteOptional"))
        }
        if (logout) Field(password, { password = it }, t("devices.dashboardPassword"), hint = t("devices.passwordHint"), password = true)
    }
}

@Composable
private fun EditDeviceDialog(vm: AppViewModel, d: KioskDevice, onDismiss: () -> Unit, onSave: (JsonObject) -> Unit) {
    val t = LocalStrings.current
    var name by remember { mutableStateOf(d.name) }
    var capacity by remember { mutableStateOf("${d.paperCapacity}") }
    var message by remember { mutableStateOf(d.maintenanceMessage.orEmpty()) }
    var price by remember { mutableStateOf(d.priceOverrideIdr?.toString().orEmpty()) }
    var reprint by remember { mutableStateOf(d.reprintPriceOverrideIdr?.toString().orEmpty()) }
    var hours by remember { mutableStateOf(d.operatingHoursEnabled) }
    var open by remember { mutableStateOf(d.openTime ?: "09:00") }
    var close by remember { mutableStateOf(d.closeTime ?: "21:00") }
    val valid = name.isNotBlank() && capacity.isNotEmpty() && (!hours || (HHMM.matches(open) && HHMM.matches(close)))

    FormDialog(
        title = t("devices.editTitle"),
        confirm = t("common.save"),
        busy = vm.busy,
        enabled = valid,
        onDismiss = onDismiss,
        onConfirm = {
            val fields = mutableListOf<Pair<String, Any?>>(
                "deviceName" to name.trim(),
                "paperCapacity" to capacity.toInt(),
                "maintenanceMessage" to message.trim().ifEmpty { null },
                "priceOverrideIdr" to price.toLongOrNull(),
                "reprintPriceOverrideIdr" to reprint.toLongOrNull(),
                "operatingHoursEnabled" to hours,
            )
            if (hours) {
                fields += "openTime" to open
                fields += "closeTime" to close
            }
            onSave(jsonOf(*fields.toTypedArray()))
        },
    ) {
        Field(name, { name = it.take(80) }, t("devices.deviceName"))
        NumberField(capacity, { capacity = it }, t("devices.paperCapacity"))
        Field(message, { message = it.take(240) }, t("devices.maintMessage"))
        NumberField(price, { price = it }, t("devices.sessionPriceOverride"), hint = t("devices.followTenantPrice"), prefix = "Rp ")
        NumberField(reprint, { reprint = it }, t("devices.reprintPriceOverride"), hint = t("devices.followDefault"), prefix = "Rp ")
        CheckRow(hours, { hours = it }, t("devices.operatingHours"))
        if (hours) {
            Field(open, { open = it.take(5) }, t("devices.openTime"))
            Field(close, { close = it.take(5) }, t("devices.closeTime"))
        }
    }
}
