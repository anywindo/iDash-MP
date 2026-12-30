package space.arwndoprtma.ibooth.dash.editor

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.arwndoprtma.ibooth.dash.ui.*
import kotlin.math.roundToInt

@Composable
private fun Heading(text: String, note: String? = null) {
    Column {
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (note != null) Muted(note)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(content: @Composable () -> Unit) {
    if (LocalLayout.current.width >= 840.dp) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

@Composable
private fun Action(label: String, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedButton(onClick, enabled = enabled) { Text(label, maxLines = 1) }

@Composable
private fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit) =
    OutlinedIconButton(onClick) { Icon(icon, label) }

@Composable
private fun Pair2(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { a(Modifier.weight(1f)); b(Modifier.weight(1f)) }
}

@Composable
fun ThemePickers(theme: String, onTheme: (String) -> Unit, style: String, onStyle: (String) -> Unit) {
    val t = LocalStrings.current
    Picker(t("editor.settings.theme"), TemplateThemes.map { it to t("editor.themes.$it") }, theme, onTheme)
    Picker(t("editor.settings.colorStyle"), ColorStyles.map { it to t("editor.colorStyles.$it") }, style, onStyle)
}

@Composable
fun SettingsPanel(s: EditorSession, pickFrame: () -> Unit) {
    val t = LocalStrings.current
    val tpl = s.template
    var tags by remember { mutableStateOf(tpl.tags.joinToString(", ")) }
    LaunchedEffect(tpl.tags) { if (parseTags(tags) != tpl.tags) tags = tpl.tags.joinToString(", ") }

    Heading(t("editor.settings.infoTitle"), t("editor.settings.infoNote"))
    Field(tpl.name, { s.update(tpl.copy(name = it.take(120)), "name") }, t("editor.settings.name"))
    Field(tpl.description, { s.update(tpl.copy(description = it.take(1000)), "description") }, t("editor.settings.description"), lines = 2)
    Field(tags, { tags = it; s.update(tpl.copy(tags = parseTags(it)), "tags") }, t("editor.settings.tags"), placeholder = t("editor.settings.tagsPlaceholder"))
    ThemePickers(tpl.theme, { s.update(tpl.copy(theme = it)) }, tpl.colorStyle, { s.update(tpl.copy(colorStyle = it)) })

    if (s.scope == "local") {
        Heading(t("editor.settings.syncTitle"), t("editor.settings.syncNote"))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("editor.settings.activeOnKiosk"), Modifier.weight(1f))
            Switch(tpl.isActive, { s.update(tpl.copy(isActive = it)) })
        }
        Picker(
            t("editor.settings.distributionMode"),
            listOf("all" to t("editor.settings.syncAll"), "selected" to t("editor.settings.syncSelected"), "none" to t("editor.settings.syncNone")),
            tpl.syncMode,
        ) { s.update(tpl.copy(syncMode = it)) }
        if (tpl.syncMode == "selected") DeviceChecks(s.devices, tpl.targetDeviceIds, t("editor.settings.noDevices")) { s.update(tpl.copy(targetDeviceIds = it)) }
    }

    Heading(t("editor.settings.frameTitle"), t("editor.settings.frameNote"))
    if (tpl.frameImage.isNotEmpty()) {
        SourceImage(tpl.frameImage, Modifier.fillMaxWidth().height(120.dp), description = t("editor.settings.frameAlt"))
        Buttons {
            Action(t("editor.settings.uploadFrame"), onClick = pickFrame)
            Action(t("editor.settings.autoMatch"), onClick = s::matchSlots)
            Action(t("editor.settings.removeFrame")) { s.update(tpl.copy(frameImage = "")) }
        }
    } else Action(t("editor.settings.uploadFrame"), onClick = pickFrame)

    Heading(t("editor.settings.canvasTitle"), t("editor.settings.canvasNote"))
    Picker(t("editor.settings.preset"), CanvasPresets.map { it.id to t(it.nameKey) }, tpl.presetId, s::changePreset)
    ColorField(t("editor.settings.background"), tpl.backgroundColor, { s.update(tpl.copy(backgroundColor = it), "bg") })
    val p = canvasPreset(tpl.presetId)
    Muted("${t("editor.settings.pixels")}: ${tpl.width} × ${tpl.height} px\n${t("editor.settings.print")}: ${formatDecimal(p.mmWidth)} × ${formatDecimal(p.mmHeight)} mm")
}

@Composable
fun LayersPanel(s: EditorSession) {
    val t = LocalStrings.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(t("editor.layers.title", "count" to s.layers.size), Modifier.weight(1f), fontWeight = FontWeight.Bold)
        Action(t("editor.layers.addSlot")) { s.add("slot") }
    }
    if (s.layers.isEmpty()) Muted(t("editor.layers.empty"))
    Column {
        s.layers.asReversed().forEach { l ->
            key(l.id) {
                val selected = l.id in s.selection
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, MaterialTheme.shapes.small)
                        .clickable { s.select(l.id) }.padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(LayerIcons[l.type] ?: Icons.Outlined.Folder, null)
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text(l.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        Muted(t.orElse("editor.layerTypes.${l.type}", l.type) + if (l.type == "group") " (${l.children.size})" else "", maxLines = 1)
                    }
                    IconButton({ s.edit(l.id, "locked" to !l.locked) }, Modifier.width(40.dp)) {
                        Icon(if (l.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen, t(if (l.locked) "editor.layers.unlock" else "editor.layers.lock"))
                    }
                    IconButton({ s.edit(l.id, "visible" to !l.visible) }, Modifier.width(40.dp)) {
                        Icon(if (l.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, t(if (l.visible) "editor.layers.hide" else "editor.layers.show"))
                    }
                    IconButton({ s.delete(listOf(l.id)) }, Modifier.width(40.dp)) { Icon(Icons.Outlined.Delete, t("editor.layers.delete")) }
                }
                if (selected) Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small).padding(end = 4.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton({ s.move(1, l.id) }, Modifier.height(36.dp)) { Icon(Icons.Outlined.KeyboardArrowUp, t("editor.context.bringForward")) }
                    IconButton({ s.move(-1, l.id) }, Modifier.height(36.dp)) { Icon(Icons.Outlined.KeyboardArrowDown, t("editor.context.sendBackward")) }
                }
            }
        }
    }
}

@Composable
fun LayoutPanel(s: EditorSession) {
    val t = LocalStrings.current
    val slots = s.layers.filter { it.type == "slot" }
    val initial = remember { slots.firstOrNull { it.num("radius") > 0 }?.num("radius")?.roundToInt() }
    var margin by remember { mutableIntStateOf(48) }
    var gap by remember { mutableIntStateOf(24) }
    var rounded by remember { mutableStateOf(initial != null) }
    var radius by remember { mutableIntStateOf(initial ?: 16) }

    Heading(t("editor.inspector.layoutTitle"), t("editor.inspector.layoutNote"))
    Buttons { LayoutPresets.forEach { (c, r) -> Action("$c×$r") { s.applyLayout(c, r, margin, gap, if (rounded) radius else 0) } } }
    Pair2(
        { DecimalField(t("editor.inspector.margin"), margin.toDouble(), { margin = it.toInt() }, it, min = 0.0, max = 2000.0, integer = true) },
        { DecimalField(t("editor.inspector.gap"), gap.toDouble(), { gap = it.toInt() }, it, min = 0.0, max = 200.0, integer = true) },
    )
    Buttons {
        Action(t("editor.inspector.spaceV"), slots.size >= 3) { s.distributeSlots(false) }
        Action(t("editor.inspector.spaceH"), slots.size >= 3) { s.distributeSlots(true) }
        Action(t("editor.inspector.sameSize"), slots.size >= 2, s::matchSlotSizes)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(t("editor.inspector.rounded"), Modifier.weight(1f))
        Switch(rounded, { rounded = it; s.radiusAll(if (it) radius.takeIf { r -> r > 0 } ?: 16 else 0) })
    }
    if (rounded) LabeledSlider(t("editor.inspector.cornerRadiusPx"), radius.toFloat(), 0f..160f, "$radius") {
        radius = it.roundToInt(); s.radiusAll(radius)
    }
}

@Composable
fun InspectorPanel(s: EditorSession, replaceImage: (String) -> Unit) {
    val t = LocalStrings.current
    val selected = s.selected
    if (selected.isEmpty()) {
        Heading(t("editor.inspector.noLayerSelected"), t("editor.inspector.emptySelect"))
        return
    }
    if (selected.size > 1) {
        Heading(t("editor.inspector.selectedLayers", "count" to selected.size), t("editor.inspector.multiHint"))
        Buttons {
            IconAction(Icons.AutoMirrored.Outlined.AlignHorizontalLeft, t("editor.inspector.alignLeft")) { s.align("left") }
            IconAction(Icons.Outlined.AlignHorizontalCenter, t("editor.inspector.alignCenterH")) { s.align("centerH") }
            IconAction(Icons.AutoMirrored.Outlined.AlignHorizontalRight, t("editor.inspector.alignRight")) { s.align("right") }
            IconAction(Icons.Outlined.AlignVerticalTop, t("editor.inspector.alignTop")) { s.align("top") }
            IconAction(Icons.Outlined.AlignVerticalCenter, t("editor.inspector.alignCenterV")) { s.align("centerV") }
            IconAction(Icons.Outlined.AlignVerticalBottom, t("editor.inspector.alignBottom")) { s.align("bottom") }
        }
        Nudge(s)
        Buttons {
            Action(t("editor.context.group"), onClick = s::group)
            Action(t("editor.inspector.duplicate"), onClick = s::duplicate)
            Action(t("editor.inspector.flipH")) { s.flip("flipX") }
            Action(t("editor.inspector.flipV")) { s.flip("flipY") }
        }
        TextButton({ s.delete() }) { Text(t("editor.inspector.deleteSelection", "count" to selected.size), color = MaterialTheme.colorScheme.error) }
        return
    }
    val l = selected.first()
    key(l.id) { LayerInspector(s, l, replaceImage) }
}

@Composable
private fun Nudge(s: EditorSession) {
    val t = LocalStrings.current
    var step by remember { mutableIntStateOf(1) }
    Buttons {
        Muted(t("mobile.nudge"))
        IconAction(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "←") { s.nudge(-step, 0) }
        IconAction(Icons.Outlined.KeyboardArrowUp, "↑") { s.nudge(0, -step) }
        IconAction(Icons.Outlined.KeyboardArrowDown, "↓") { s.nudge(0, step) }
        IconAction(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "→") { s.nudge(step, 0) }
        Action("$step px") { step = if (step == 1) 10 else 1 }
    }
}

@Composable
private fun LayerInspector(s: EditorSession, l: Layer, replaceImage: (String) -> Unit) {
    val t = LocalStrings.current
    fun set(k: String, v: Any?) = s.edit(l.id, k to v)

    @Composable
    fun num(label: String, k: String, m: Modifier = Modifier, min: Double = -100_000.0, max: Double = 100_000.0, default: Double = 0.0, integer: Boolean = true) =
        DecimalField(label, l.num(k, default).let { if (integer) it.roundToInt().toDouble() else it }, { set(k, it) }, m, min, max, integer)

    @Composable
    fun color(label: String, k: String, default: String = "", allowEmpty: Boolean = false, placeholder: String? = null) =
        ColorField(label, l.str(k, default), { set(k, it) }, allowEmpty, placeholder)

    @Composable
    fun fit(default: String) = Picker(t("editor.inspector.fit"), listOf("cover" to t("editor.inspector.cover"), "contain" to t("editor.inspector.contain")), l.str("fit", default)) { set("fit", it) }

    Heading(t("editor.inspector.title"), t.orElse("editor.layerTypes.${l.type}", l.type))
    Field(l.name, { set("name", it) }, t("editor.inspector.name"))
    Pair2({ num("X", "x", it) }, { num("Y", "y", it) })
    Pair2({ num(t("editor.inspector.width"), "width", it, min = 1.0) }, { num(t("editor.inspector.height"), "height", it, min = 1.0) })
    Nudge(s)
    Pair2(
        { num(t("editor.inspector.rotation"), "rotation", it, min = -360.0, max = 360.0) },
        { DecimalField(t("editor.inspector.opacity"), (l.opacity * 100).roundToInt().toDouble(), { v -> set("opacity", v / 100) }, it, 0.0, 100.0, true) },
    )
    Buttons {
        IconAction(Icons.AutoMirrored.Outlined.RotateLeft, t("editor.inspector.rotateLeft")) { set("rotation", wrapAngle(l.rotation - 90)) }
        IconAction(Icons.AutoMirrored.Outlined.RotateRight, t("editor.inspector.rotateRight")) { set("rotation", wrapAngle(l.rotation + 90)) }
        Action("0°", l.rotation.roundToInt() != 0) { set("rotation", 0) }
        IconAction(Icons.Outlined.Flip, t("editor.inspector.flipHorizontal")) { set("flipX", !l.bool("flipX")) }
        Action(t("editor.inspector.flipV")) { set("flipY", !l.bool("flipY")) }
    }
    Picker(t("editor.inspector.blendMode"), BlendModes.map { it to t("editor.blend.$it") }, l.str("blendMode", "source-over")) { set("blendMode", it) }

    when (l.type) {
        "group" -> Action(t("editor.inspector.ungroup", "count" to l.children.size)) { s.ungroup(l.id) }
        "slot" -> {
            num(t("editor.inspector.radius"), "radius", min = 0.0, max = 160.0)
            fit("cover")
        }
        in ShapeTypes -> {
            val fillType = l.str("fillType", "solid")
            Picker(t("editor.inspector.fillType"), listOf("solid" to t("editor.inspector.solid"), "gradient" to t("editor.inspector.linearGradient")), fillType) { set("fillType", it) }
            if (fillType == "gradient") {
                num(t("editor.inspector.angle"), "gradientAngle", min = -360.0, max = 360.0, default = 45.0)
                color(t("editor.inspector.color1"), "gradientColor1", "#6366f1")
                color(t("editor.inspector.color2"), "gradientColor2", "#ec4899")
            } else color(t("editor.inspector.fill"), "fill", allowEmpty = true, placeholder = t("editor.inspector.transparent"))
            ColorField(t("editor.inspector.stroke"), l.str("stroke"), {
                s.edit(l.id, "stroke" to it, "strokeWidth" to (l.num("strokeWidth").takeIf { w -> w > 0 } ?: 2))
            }, allowEmpty = true, placeholder = t("editor.inspector.none"))
            num(t("editor.inspector.strokeWidth"), "strokeWidth", min = 0.0, max = 40.0)
            when (l.type) {
                "rect" -> num(t("editor.inspector.cornerRadius"), "radius", min = 0.0, max = 160.0)
                "star" -> Pair2(
                    { num(t("editor.inspector.points"), "numPoints", it, 3.0, 24.0, 5.0) },
                    { num(t("editor.inspector.innerRatio"), "innerRadiusRatio", it, 0.1, 0.9, 0.45, false) },
                )
                "polygon" -> num(t("editor.inspector.sides"), "sides", min = 3.0, max = 24.0, default = 6.0)
            }
        }
        "line", "arrow" -> {
            color(t("editor.inspector.stroke"), "stroke", "#111827")
            DecimalField(t("editor.inspector.thickness"), l.num("strokeWidth", 6.0), { v ->
                if (l.type == "line") s.edit(l.id, "strokeWidth" to v, "height" to v) else set("strokeWidth", v)
            }, min = 1.0, max = 60.0, integer = true)
        }
        "text" -> {
            Field(l.str("text"), { set("text", it) }, t("editor.inspector.text"), lines = 2)
            Picker(t("editor.inspector.font"), FontFamilies.map { it to it }, l.str("fontFamily", "Inter")) { set("fontFamily", it) }
            num(t("editor.inspector.size"), "fontSize", min = 8.0, max = 300.0, default = 44.0)
            Picker(
                t("editor.inspector.weight"),
                listOf("400" to "weightRegular", "600" to "weightSemibold", "700" to "weightBold", "800" to "weightExtraBold").map { (w, k) -> w to t("editor.inspector.$k") },
                l.str("fontWeight", "700"),
            ) { set("fontWeight", it) }
            Picker(
                t("editor.inspector.textAlign"),
                listOf("left" to t("editor.inspector.alignLeftOption"), "center" to t("editor.inspector.alignCenterOption"), "right" to t("editor.inspector.alignRightOption")),
                l.str("align", "center"),
            ) { set("align", it) }
            Pair2(
                { num(t("editor.inspector.letterSpacing"), "letterSpacing", it, -50.0, 200.0) },
                { num(t("editor.inspector.lineHeight"), "lineHeight", it, 0.6, 3.0, 1.2, false) },
            )
            color(t("editor.inspector.color"), "color", "#111827")
            ColorField(t("editor.inspector.outline"), l.str("stroke"), {
                s.edit(l.id, "stroke" to it, "strokeWidth" to (l.num("strokeWidth").takeIf { w -> w > 0 } ?: 2))
            }, allowEmpty = true, placeholder = t("editor.inspector.none"))
            num(t("editor.inspector.strokeWidth"), "strokeWidth", min = 0.0, max = 20.0)
        }
        "image" -> {
            Action(t("editor.inspector.replaceImage")) { replaceImage(l.id) }
            fit("contain")
            num(t("editor.inspector.radius"), "radius", min = 0.0, max = 160.0)
        }
    }

    if (l.type != "slot" && l.type != "group") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("editor.inspector.dropShadow"), Modifier.weight(1f))
            Switch(l.bool("shadowEnabled"), { set("shadowEnabled", it) })
        }
        if (l.bool("shadowEnabled")) {
            num(t("editor.inspector.blur"), "shadowBlur", min = 0.0, max = 80.0, default = 12.0)
            color(t("editor.inspector.color"), "shadowColor", "rgba(0,0,0,0.35)")
            Pair2(
                { num(t("editor.inspector.offsetX"), "shadowOffsetX", it) },
                { num(t("editor.inspector.offsetY"), "shadowOffsetY", it, default = 6.0) },
            )
        }
    }

    Muted(t("editor.inspector.alignToCanvas"))
    val tpl = s.template
    Buttons {
        IconAction(Icons.AutoMirrored.Outlined.AlignHorizontalLeft, t("editor.inspector.canvasAlignLeft")) { set("x", 0) }
        IconAction(Icons.Outlined.AlignHorizontalCenter, t("editor.inspector.canvasAlignCenterH")) { set("x", ((tpl.width - l.w) / 2).roundToInt()) }
        IconAction(Icons.Outlined.AlignVerticalCenter, t("editor.inspector.canvasAlignCenterV")) { set("y", ((tpl.height - l.h) / 2).roundToInt()) }
        IconAction(Icons.AutoMirrored.Outlined.AlignHorizontalRight, t("editor.inspector.canvasAlignRight")) { set("x", tpl.width - l.w) }
    }
    Buttons {
        Action(t("editor.inspector.duplicate"), onClick = s::duplicate)
        Action(t("editor.inspector.bringForward")) { s.move(1) }
        Action(t("editor.inspector.sendBackward")) { s.move(-1) }
        TextButton({ s.delete(listOf(l.id)) }) { Text(t("editor.inspector.delete"), color = MaterialTheme.colorScheme.error) }
    }
}
