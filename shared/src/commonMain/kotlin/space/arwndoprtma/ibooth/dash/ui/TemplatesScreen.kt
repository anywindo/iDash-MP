package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.editor.CanvasPresets
import space.arwndoprtma.ibooth.dash.editor.canvasPreset
import space.arwndoprtma.ibooth.dash.editor.templateEndpoint

private data class TemplatesData(val local: List<TemplateRecord>, val cloud: List<TemplateRecord>, val devices: List<KioskDevice>)

@Composable
fun TemplatesScreen(vm: AppViewModel, nav: Navigator) {
    val t = LocalStrings.current
    var tab by rememberSaveable { mutableStateOf("local") }
    var search by rememberSaveable { mutableStateOf("") }
    var preset by rememberSaveable { mutableStateOf("all") }
    var target by remember { mutableStateOf<TemplateRecord?>(null) }
    var deleting by remember { mutableStateOf<Pair<String, TemplateRecord>?>(null) }

    fun sync(deviceIds: List<String>? = null) = vm.run {
        val res = vm.api("POST", "/api/tenant/templates/sync", if (deviceIds != null) jsonOf("deviceIds" to deviceIds) else EmptyJson)
        vm.viewModelScope.launch { delay(2_500); vm.refresh(); delay(3_500); vm.refresh() }
        t("templates.syncSent", "count" to res.int("syncedDevices"))
    }

    Loadable(vm, load = {
        coroutineScope {
            val local = async { vm.repo.templates() }
            val cloud = async { vm.repo.cloudTemplates(vm.client.session.value?.userId.orEmpty()) }
            val devices = async { vm.repo.devices(KioskDevice.WITH_TEMPLATES) }
            TemplatesData(local.await(), cloud.await(), devices.await())
        }
    }) { data ->
        val q = search.trim().lowercase()
        val list = (if (tab == "local") data.local else data.cloud).filter { tpl ->
            (preset == "all" || tpl.presetId == preset) &&
                (q.isEmpty() || tpl.name.lowercase().contains(q) || tpl.theme.lowercase().contains(q) || tpl.tags.any { it.lowercase().contains(q) })
        }
        ScreenList(ListStyle.Wide) {
            item {
                Chips(
                    listOf("local" to t("templates.tabLocal", "count" to data.local.size), "cloud" to t("templates.tabCloud", "count" to data.cloud.size)),
                    tab,
                ) { tab = it }
            }
            item { SearchField(search, { search = it }, t("templates.searchPlaceholder")) }
            item {
                Picker(t("templates.filterAria"), listOf("all" to t("templates.allSizes")) + CanvasPresets.map { it.id to t(it.nameKey) }, preset) { preset = it }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { nav.open(Route.Editor(tab, null)) }, Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Add, null)
                        Text(t(if (tab == "local") "templates.createLocal" else "templates.createCloud"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (tab == "local") OutlinedButton(onClick = { sync() }, enabled = !vm.busy && data.devices.isNotEmpty()) {
                        Icon(Icons.Outlined.Sync, null)
                        Text(t(if (vm.busy) "templates.syncing" else "templates.syncBothWays"), maxLines = 1)
                    }
                }
            }
            if (tab == "local") {
                item {
                    Section(t("templates.syncStatus", "count" to data.devices.size), footer = t("templates.syncStatusDesc")) {
                        if (data.devices.isEmpty()) ItemRow(t("templates.noDevicesRegistered"))
                        data.devices.forEachIndexed { i, d ->
                            if (i > 0) Divider()
                            ItemRow(
                                d.name,
                                t("templates.deviceCounts", "local" to d.localTemplates.size, "managed" to d.localTemplates.count { it.managedByDash }),
                                leading = { Dot(if (isDeviceOnline(d.lastSeenAt)) Tone.Ok else Tone.Neutral) },
                            ) {
                                IconButton(onClick = { sync(listOf(d.id)) }, enabled = !vm.busy) { Icon(Icons.Outlined.Sync, t("templates.syncBothWays")) }
                            }
                        }
                    }
                }
            } else {
                item { Muted("${t("templates.cloudInfoBefore")} ${t("templates.copyToLocal")} ${t("templates.cloudInfoAfter")}") }
            }
            if (list.isEmpty()) item {
                if (tab == "local") EmptyState(t("templates.emptyLocalTitle"), t("templates.emptyLocalDesc"))
                else EmptyState(t("templates.emptyCloudTitle"), t("templates.emptyCloudDesc"))
            }
            grid(list, 340.dp, key = { "$tab-${it.id}" }) { tpl ->
                val local = tab == "local"
                val presetName = t(canvasPreset(tpl.presetId).nameKey)
                Panel {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TemplatePreview(tpl.width, tpl.height, if (local) tpl.backgroundColor else "#ffffff", tpl.frameImageUrl, tpl.slots)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tpl.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (local) {
                                val label = when {
                                    !tpl.isActive -> t("templates.inactive")
                                    tpl.syncMode == "all" -> t("templates.allKiosks")
                                    tpl.syncMode == "selected" -> t("templates.selectedKiosks", "count" to tpl.targetDeviceIds.size)
                                    else -> t("templates.draft")
                                }
                                Pill(label, if (!tpl.isActive || tpl.syncMode == "none") Tone.Neutral else Tone.Accent)
                            } else Pill(tpl.theme.ifEmpty { t("templates.generalTheme") }, Tone.Accent)
                        }
                        Muted(
                            if (local) t("templates.slotTheme", "preset" to presetName, "slots" to tpl.slots.size, "theme" to tpl.theme)
                            else t("templates.slotOnly", "preset" to presetName, "slots" to tpl.slots.size) +
                                (tpl.usageCount?.let { " · " + t("templates.usageCount", "count" to it) } ?: ""),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { nav.open(Route.Editor(tab, tpl.id)) }, Modifier.weight(1f)) {
                                Icon(Icons.Outlined.Edit, null)
                                Text(t("templates.edit"))
                            }
                            if (local) {
                                IconButton(onClick = { target = tpl }) { Icon(Icons.Outlined.Tune, t("templates.targetTitleAttr")) }
                                IconButton(enabled = !vm.busy, onClick = {
                                    vm.run {
                                        val full = vm.repo.template("local", tpl.id) ?: throw ApiException(404, t("templates.duplicateFailed"))
                                        vm.api("POST", "/api/tenant/templates", duplicatePayload(full, "${tpl.name} (${t("templates.copySuffix")})"))
                                        t("templates.duplicateSuccess")
                                    }
                                }) { Icon(Icons.Outlined.ContentCopy, t("templates.duplicateTitle")) }
                                IconButton(enabled = !vm.busy, onClick = {
                                    vm.run { vm.api("POST", "/api/tenant/templates/${tpl.id}/publish"); t("templates.publishSuccess") }
                                }) { Icon(Icons.Outlined.CloudUpload, t("templates.publishTitle")) }
                            } else {
                                IconButton(enabled = !vm.busy, onClick = {
                                    vm.run(onDone = { tab = "local" }) {
                                        vm.api("POST", "/api/cloud-templates/${tpl.id}/copy-local")
                                        t("templates.copyLocalSuccess")
                                    }
                                }) { Icon(Icons.Outlined.ContentCopy, t("templates.copyToLocal")) }
                            }
                            IconButton(onClick = { deleting = tab to tpl }) {
                                Icon(Icons.Outlined.Delete, t(if (local) "templates.deleteTitle" else "templates.deleteCloudTitle"), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        target?.let { tpl ->
            var active by remember(tpl.id) { mutableStateOf(tpl.isActive) }
            var mode by remember(tpl.id) { mutableStateOf(tpl.syncMode) }
            var ids by remember(tpl.id) { mutableStateOf(tpl.targetDeviceIds) }
            FormDialog(
                t("templates.targetDialogTitle"), t("templates.saveTarget"), busy = vm.busy,
                onConfirm = {
                    vm.run(onDone = { target = null }) {
                        vm.api("PATCH", "/api/tenant/templates/${tpl.id}", jsonOf("is_active" to active, "sync_mode" to mode, "target_device_ids" to ids))
                        t("templates.targetUpdated")
                    }
                },
                onDismiss = { target = null },
            ) {
                Muted("${t("templates.targetDescBefore")} ${tpl.name} ${t("templates.targetDescAfter")}")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("templates.activeInCatalog"), Modifier.weight(1f))
                    Switch(active, { active = it })
                }
                Picker(
                    t("templates.distributionMode"),
                    listOf("all" to t("templates.modeAll"), "selected" to t("templates.modeSelected"), "none" to t("templates.modeNone")),
                    mode,
                ) { mode = it }
                if (mode == "selected") DeviceChecks(data.devices, ids, t("templates.noDevicesRegistered")) { ids = it }
            }
        }
    }

    deleting?.let { (scope, tpl) ->
        FormDialog(
            t("templates.deleteDialogTitle"), t("templates.deletePermanent"), busy = vm.busy, destructive = true,
            onConfirm = { vm.run(onDone = { deleting = null }) { vm.api("DELETE", "${templateEndpoint(scope)}/${tpl.id}"); t("templates.deleteSuccess") } },
            onDismiss = { deleting = null },
        ) {
            Text("${t("templates.deleteDescBefore")} ${tpl.name} ${t(if (scope == "local") "templates.deleteDescLocalAfter" else "templates.deleteDescCloudAfter")}")
        }
    }
}

@Composable
fun DeviceChecks(devices: List<KioskDevice>, selected: List<String>, empty: String, onChange: (List<String>) -> Unit) {
    if (devices.isEmpty()) Muted(empty)
    devices.forEach { d ->
        val checked = d.id in selected
        val toggle = { onChange(if (checked) selected - d.id else selected + d.id) }
        Row(Modifier.fillMaxWidth().clickable(onClick = toggle), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked, { toggle() })
            Text(d.name, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun TemplatePreview(width: Int, height: Int, background: String, frame: String?, slots: List<JsonObject>, boxHeight: Dp = 200.dp) {
    val t = LocalStrings.current
    val w = maxOf(100, width)
    val h = maxOf(100, height)
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxWidth().height(boxHeight).clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.aspectRatio(w.toFloat() / h, matchHeightConstraintsFirst = h >= w).background(cssColor(background, Color.White))) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size.width / w
                slots.forEach { slot ->
                    val o = Offset(slot.num("x").toFloat() * s, slot.num("y").toFloat() * s)
                    val sz = Size(slot.num("width").toFloat() * s, slot.num("height").toFloat() * s)
                    val r = CornerRadius(slot.num("radius").toFloat() * s)
                    drawRoundRect(accent.copy(alpha = 0.15f), o, sz, r)
                    drawRoundRect(accent.copy(alpha = 0.5f), o, sz, r, style = Stroke(1.dp.toPx()))
                }
            }
            SourceImage(frame, Modifier.fillMaxSize(), ContentScale.Fit, t("templates.framePreviewAlt"))
        }
    }
}
