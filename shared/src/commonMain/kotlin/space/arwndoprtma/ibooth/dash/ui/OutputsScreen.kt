package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.foundation.layout.width
import space.arwndoprtma.ibooth.dash.data.Instant
import space.arwndoprtma.ibooth.dash.data.nowMillis
import space.arwndoprtma.ibooth.dash.platform.LocalPlatform
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import space.arwndoprtma.ibooth.dash.data.SharedOutput
import space.arwndoprtma.ibooth.dash.data.field
import space.arwndoprtma.ibooth.dash.data.formatBytes
import space.arwndoprtma.ibooth.dash.data.formatWib
import space.arwndoprtma.ibooth.dash.data.parseInstant

@Composable
fun Preview(url: String?, modifier: Modifier, fallback: String, scale: ContentScale = ContentScale.Fit) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        if (url.isNullOrBlank()) Muted(fallback)
        else AsyncImage(model = url, contentDescription = null, contentScale = scale, modifier = Modifier.fillMaxSize())
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OutputsScreen(vm: AppViewModel) {
    val t = LocalStrings.current
    val platform = LocalPlatform.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    var device by rememberSaveable { mutableStateOf("all") }
    var gallery by rememberSaveable { mutableStateOf(true) }
    val wide = LocalLayout.current.medium
    var selected by remember { mutableStateOf<SharedOutput?>(null) }
    var deleting by remember { mutableStateOf<SharedOutput?>(null) }

    Loadable(vm, live = setOf("shared_outputs"), load = {
        coroutineScope {
            val outputs = async { vm.repo.outputs() }
            val devices = async { vm.repo.devices() }
            outputs.await() to devices.await()
        }
    }) { (outputs, devices) ->
        val names = remember(devices) { devices.associate { it.id to it.name } }
        val shown = outputs.filter { o ->
            val q = query.trim()
            (device == "all" || o.deviceId == device) &&
                (q.isEmpty() || o.templateName.contains(q, true) || o.sessionId.contains(q, true) || names[o.deviceId]?.contains(q, true) == true) &&
                when (filter) {
                    "active" -> o.isActive()
                    "expired" -> !o.isActive()
                    else -> true
                }
        }
        ScreenList(ListStyle.Wide) {
            item {
                Panel {
                    Row(Modifier.padding(14.dp)) {
                        listOf(
                            t("outputs.totalOutputs") to "${outputs.size}",
                            t("outputs.activeLinks") to "${outputs.count { it.isActive() }}",
                            t("outputs.totalSize") to formatBytes(outputs.sumOf { it.totalSizeBytes }),
                        ).forEach { (label, value) ->
                            Column(Modifier.weight(1f)) {
                                Muted(label)
                                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            item { SearchField(query, { query = it }, t("outputs.searchPlaceholder")) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Picker(t("outputs.colDevice"), listOf("all" to t("outputs.allDevices")) + devices.sortedBy { it.name }.map { it.id to it.name }, device) { device = it }
                    }
                    IconButton(onClick = { gallery = !gallery }) {
                        Icon(if (gallery) Icons.AutoMirrored.Outlined.List else Icons.Outlined.GridView, t(if (gallery) "outputs.listAria" else "outputs.galleryAria"))
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Chips(
                            listOf("all" to t("outputs.all"), "active" to t("outputs.active"), "expired" to t("outputs.expired")),
                            filter,
                        ) { filter = it }
                    }
                    TextButton(enabled = !vm.busy, onClick = {
                        vm.run {
                            val res = vm.api("POST", "/api/tenant/shared-outputs/sync")
                            val synced = res["syncedCount"]?.let { res.field<Int>("syncedCount") } ?: 0
                            if (synced > 0) t("outputs.syncImported", "count" to synced)
                            else t("outputs.syncDone", "count" to (res["totalR2Sessions"]?.let { res.field<Int>("totalR2Sessions") } ?: 0))
                        }
                    }) { Text(t("outputs.syncR2")) }
                }
            }
            if (shown.isEmpty()) item { EmptyState(t("outputs.emptyTitle"), t("outputs.emptyDesc")) }
            if (!gallery) grid(shown, 460.dp, key = { it.id }) { o ->
                Panel {
                    ItemRow(
                        o.templateName,
                        "${names[o.deviceId] ?: t("outputs.deviceDeleted")} · ${t.media(o)} · ${formatBytes(o.totalSizeBytes)}\n${formatWib(o.createdAt, t.locale)}",
                        onClick = { selected = o },
                        leading = { Preview(if (o.isActive()) o.previewUrl else null, Modifier.size(56.dp), "", ContentScale.Crop) },
                    ) { Pill(t.remaining(o), if (o.isActive()) Tone.Ok else Tone.Neutral) }
                }
            } else grid(shown, if (wide) 210.dp else 140.dp, key = { it.id }) { o ->
                Panel(onClick = { selected = o }) {
                    Preview(
                        if (o.isActive()) o.previewUrl else null,
                        Modifier.fillMaxWidth().height(200.dp),
                        t(if (o.isActive()) "outputs.noPreview" else "outputs.mediaExpired"),
                    )
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(o.templateName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Muted(names[o.deviceId] ?: t("outputs.deviceDeleted"), maxLines = 1)
                        Muted(t.media(o), maxLines = 1)
                        Muted(formatWib(o.createdAt, t.locale))
                        Pill(t.remaining(o), if (o.isActive()) Tone.Ok else Tone.Neutral)
                    }
                }
            }
        }

        selected?.let { o ->
            DetailSheet(o.templateName, onDismiss = { selected = null }) {
                if (!LocalSheetHasTitle.current) Text(o.templateName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (o.isActive()) {
                    Preview(o.previewUrl, Modifier.fillMaxWidth().height(320.dp), t("outputs.noPreview"))
                    if (o.photoUrls.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(o.photoUrls) { url -> Preview(url, Modifier.height(90.dp).width(120.dp).clickable { platform.openUrl(url) }, "", ContentScale.Crop) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val media = listOfNotNull(
                            o.stripUrl?.let { t("outputs.photoStrip") to it },
                            o.liveVideoUrl?.let { t("outputs.liveVideo") to it },
                            o.liveReelUrl?.let { t("outputs.liveReel") to it },
                            o.loopGifUrl?.let { t("outputs.loopGif") to it },
                        ) + o.photoUrls.mapIndexed { i, url -> t("outputs.photoN", "n" to i + 1) to url }
                        media.filter { it.second.isNotBlank() }.forEach { (label, url) ->
                            AssistChip(onClick = { platform.openUrl(url) }, label = { Text(label) })
                        }
                    }
                }
                DetailLine(t("outputs.sessionId"), o.sessionId)
                DetailLine(t("outputs.device"), names[o.deviceId] ?: t("outputs.deviceDeleted"))
                DetailLine(t("outputs.created"), formatWib(o.createdAt, t.locale))
                DetailLine(t("outputs.totalSizeLabel"), formatBytes(o.totalSizeBytes))
                if (o.isActive() && o.shareUrl.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { platform.copyText(o.shareUrl); vm.toast(t("outputs.copySuccess")) }, Modifier.weight(1f)) {
                        Text(t("outputs.copyLink"))
                    }
                    Button(onClick = { platform.openUrl(o.shareUrl) }, Modifier.weight(1f)) { Text(t("mobile.open")) }
                    if (platform.canShare) IconButton(onClick = {
                        platform.shareText(o.shareUrl)
                    }) { Icon(Icons.Outlined.Share, t("mobile.share")) }
                }
                TextButton(onClick = { deleting = o; selected = null }, Modifier.fillMaxWidth()) {
                    Text(t("outputs.deletePermanent"), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        deleting?.let { o ->
            FormDialog(
                title = t("outputs.deleteTitle"),
                confirm = t("outputs.deleteShort"),
                busy = vm.busy,
                destructive = true,
                onDismiss = { deleting = null },
                onConfirm = {
                    vm.run(onDone = { deleting = null }) {
                        val res = vm.api("DELETE", "/api/tenant/shared-outputs/${o.id}")
                        t("outputs.deleteSuccess", "count" to res.field<Int>("deletedObjectsCount"))
                    }
                },
            ) { Text("${t("outputs.deleteDescBefore")} ${o.sessionId} ${t("outputs.deleteDescAfter")}") }
        }
    }
}
