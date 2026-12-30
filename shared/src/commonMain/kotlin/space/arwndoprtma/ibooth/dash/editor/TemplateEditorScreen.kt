package space.arwndoprtma.ibooth.dash.editor

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import space.arwndoprtma.ibooth.dash.platform.Host
import space.arwndoprtma.ibooth.dash.platform.BackHandler
import space.arwndoprtma.ibooth.dash.platform.rememberImagePicker
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.arwndoprtma.ibooth.dash.ui.*
import kotlin.math.roundToInt

val LayerIcons: Map<String, ImageVector> = linkedMapOf(
    "slot" to Icons.Outlined.CropPortrait,
    "rect" to Icons.Outlined.Rectangle,
    "ellipse" to Icons.Outlined.Circle,
    "star" to Icons.Outlined.StarOutline,
    "polygon" to Icons.Outlined.Hexagon,
    "line" to Icons.Outlined.HorizontalRule,
    "arrow" to Icons.AutoMirrored.Outlined.ArrowRightAlt,
    "text" to Icons.Outlined.TextFields,
    "image" to Icons.Outlined.Image,
)

@Composable
fun TemplateEditorScreen(vm: AppViewModel, route: Route.Editor, nav: Navigator) {
    val t = LocalStrings.current
    val width = LocalLayout.current.width
    val wide = width >= 720.dp
    val s = remember(route) { vm.editor?.takeIf { it.route == route } ?: EditorSession(vm, route).also { vm.editor = it } }
    var confirmLeave by remember { mutableStateOf(false) }
    val leave = { vm.editor = null; nav.back() }
    val requestLeave = { if (s.loaded && s.dirty && s.past.isNotEmpty()) confirmLeave = true else leave() }
    BackHandler(priority = 1) { if (s.panel != null) s.panel = null else requestLeave() }

    if (!s.loaded) {
        Box(Modifier.fillMaxSize()) {
            val error = s.error
            if (error != null) ErrorState(error, s::load) else LoadingState()
            IconButton(onClick = leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("editor.toolbar.back")) }
        }
        return
    }

    val tpl = s.template
    val assetKey = remember(tpl.layers, tpl.frameImage) {
        flatten(tpl.layers).mapNotNull { l -> when (l.type) { "image" -> l.str("src"); "text" -> fontKey(l); else -> null } }.toSet() + tpl.frameImage
    }
    LaunchedEffect(assetKey) { if (s.assets.prepare(s.template)) s.assetsVersion++ }

    var replaceImage by remember { mutableStateOf<String?>(null) }
    val pickFrame = rememberImagePicker(s::uploadFrame)
    val pickImage = rememberImagePicker { uri -> s.imageLayer(uri, replaceImage); replaceImage = null }
    var editingText by remember { mutableStateOf<Layer?>(null) }

    val addLayer: (String) -> Unit = { type ->
        s.panTool = false
        if (type == "image") { replaceImage = null; pickImage() } else s.add(type)
    }
    val replace: (String) -> Unit = { id -> replaceImage = id; pickImage() }
    val canvasFocus = remember { FocusRequester() }
    val canvas: @Composable (Modifier) -> Unit = { mod ->
        Box(mod) {
            EditorCanvas(s, Modifier.focusRequester(canvasFocus).focusable(), onPress = { canvasFocus.requestFocus() }) { editingText = it }
            if (s.selection.isNotEmpty() && s.panel == null) Box(Modifier.align(Alignment.BottomCenter)) { SelectionBar(s, wide) }
            s.contextMenu?.let { at ->
                val offset = with(LocalDensity.current) { at.x.toDp() to at.y.toDp() }
                Box(Modifier.offset(offset.first, offset.second)) {
                    DropdownMenu(true, { s.contextMenu = null }) {
                        if (s.selection.isEmpty()) DropdownMenuItem({ Text(t("editor.context.paste")) }, { s.contextMenu = null; s.paste() })
                        else LayerActions(s) { s.contextMenu = null }
                    }
                }
            }
        }
    }
    val inputFocus = remember { InputFocus() }
    var hasFocus by remember { mutableStateOf(false) }
    val modal = s.wizard || s.savedModal || confirmLeave || editingText != null || s.contextMenu != null
    // Shortcuts only arrive while something inside this screen holds focus.
    LaunchedEffect(hasFocus, modal) {
        if (!hasFocus && !modal && Host.platform.isDesktop) runCatching { canvasFocus.requestFocus() }
    }

    Box(
        Modifier.fillMaxSize()
            .onFocusChanged { hasFocus = it.hasFocus }
            .onPreviewKeyEvent { fileShortcut(s, it) }
            .onKeyEvent { !inputFocus.active && !modal && canvasShortcut(s, it) },
    ) { CompositionLocalProvider(LocalInputFocus provides inputFocus) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = requestLeave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("editor.toolbar.backTitle")) }
                Column(Modifier.weight(1f)) {
                    Text(tpl.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Muted(
                        "${t(if (s.scope == "cloud") "editor.toolbar.scopeCloud" else "editor.toolbar.scopeLocal")} · " +
                            t(if (s.dirty) "editor.toolbar.unsaved" else "editor.toolbar.saved"),
                        maxLines = 1,
                    )
                }
                if (wide && width >= 900.dp) ViewBar(s, Modifier)
                IconButton(onClick = s::undo, enabled = s.past.isNotEmpty()) { Icon(Icons.AutoMirrored.Outlined.Undo, t("editor.toolbar.undo")) }
                IconButton(onClick = s::redo, enabled = s.future.isNotEmpty()) { Icon(Icons.AutoMirrored.Outlined.Redo, t("editor.toolbar.redo")) }
                if (wide) Button(onClick = { s.save() }, enabled = !s.working, modifier = Modifier.padding(start = 8.dp)) {
                    Icon(Icons.Outlined.Save, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("editor.toolbar.saveTemplate"), maxLines = 1)
                } else IconButton(onClick = { s.save() }, enabled = !s.working) { Icon(Icons.Outlined.Save, t("editor.toolbar.saveTemplate"), tint = MaterialTheme.colorScheme.primary) }
                MenuButton(Icons.Outlined.MoreVert, t("editor.toolbar.file")) { close ->
                    if (s.scope == "local") DropdownMenuItem({ Text(t("editor.toolbar.saveAndSync")) }, { close(); s.save(sync = true) })
                    DropdownMenuItem({ Text(t("editor.toolbar.newTemplate")) }, { close(); s.wizard = true })
                    DropdownMenuItem({ Text(t("editor.toolbar.uploadFrame")) }, { close(); pickFrame() })
                    DropdownMenuItem({ Text(t("editor.context.paste")) }, { close(); s.paste() }, enabled = s.clipboard.isNotEmpty())
                }
            }
            Divider()
            if (wide) {
                if (width < 900.dp) { ViewBar(s); Divider() }
                WideEditor(s, width >= 1200.dp, width < 900.dp, canvas, addLayer, pickFrame, replace)
            }
            else {
                ViewBar(s)
                canvas(Modifier.weight(1f))
                s.panel?.let { panel ->
                    Divider()
                    Box(Modifier.fillMaxWidth().fillMaxHeight(0.48f).background(MaterialTheme.colorScheme.surface)) {
                        PanelBody(s, panel, pickFrame, replace)
                    }
                }
                Divider()
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    MenuButton(Icons.Outlined.AddCircle, t("editor.tools.ariaLabel")) { close ->
                        LayerIcons.forEach { (type, icon) ->
                            DropdownMenuItem(
                                text = { Text(t("editor.tools.$type")) },
                                leadingIcon = { Icon(icon, null) },
                                onClick = { close(); addLayer(type) },
                            )
                        }
                    }
                    listOf(
                        "template" to t("editor.settings.tabTemplate"),
                        "layers" to t("editor.settings.tabLayers"),
                        "layout" to t("editor.inspector.layoutTitle"),
                        "inspector" to t("editor.inspector.title"),
                    ).forEach { (id, label) ->
                        FilterChip(s.panel == id, { s.panel = if (s.panel == id) null else id }, { Text(label) }, Modifier.padding(end = 6.dp))
                    }
                }
            }
        }
        if (s.working) Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.25f)).pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            },
            contentAlignment = Alignment.Center,
        ) { CircularProgressIndicator() }
    } }

    if (s.wizard) CreationWizard(s)
    if (s.savedModal) AlertDialog(
        onDismissRequest = { s.savedModal = false },
        title = { Text(t("editor.saveModal.title")) },
        text = { Text(t(if (s.scope == "cloud") "editor.saveModal.cloudBody" else "editor.saveModal.localBody")) },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (s.scope == "local") TextButton(onClick = s::syncKiosks, enabled = !s.working) {
                    Text(t(if (s.working) "editor.saveModal.syncing" else "editor.saveModal.syncKiosk"))
                }
                TextButton(onClick = { s.savedModal = false; leave() }) { Text(t("editor.saveModal.templateList")) }
                TextButton(onClick = { s.savedModal = false }) { Text(t("editor.saveModal.continueEdit")) }
            }
        },
    )
    if (confirmLeave) FormDialog(
        t("mobile.discardTitle"), t("mobile.discard"), onConfirm = { confirmLeave = false; leave() }, onDismiss = { confirmLeave = false }, destructive = true,
    ) { Text(t("mobile.discardBody")) }
    editingText?.let { layer ->
        var value by remember(layer.id) { mutableStateOf(layer.str("text")) }
        FormDialog(t("editor.inspector.text"), t("common.save"), onConfirm = { s.edit(layer.id, "text" to value); editingText = null }, onDismiss = { editingText = null }) {
            Field(value, { value = it }, t("editor.inspector.text"), lines = 3)
        }
    }
}

@Composable
fun MenuButton(icon: ImageVector, label: String, content: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(icon, label) }
        DropdownMenu(open, { open = false }) { content { open = false } }
    }
}

@Composable
private fun ViewBar(s: EditorSession, modifier: Modifier = Modifier.fillMaxWidth()) {
    val t = LocalStrings.current
    Row(modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconToggleButton(s.panTool, { s.panTool = it }) { Icon(Icons.Outlined.PanTool, t("editor.tools.hand")) }
        IconToggleButton(s.multiSelect, { s.multiSelect = it }) { Icon(Icons.Outlined.LibraryAddCheck, t("mobile.multiSelect")) }
        IconButton(onClick = { s.zoom = (s.zoom / 1.25f).coerceIn(0.5f, 8f) }) { Icon(Icons.Outlined.ZoomOut, t("editor.canvas.zoomOut")) }
        TextButton(onClick = s::fit) { Text("${(s.zoom * 100).roundToInt()}%") }
        IconButton(onClick = { s.zoom = (s.zoom * 1.25f).coerceIn(0.5f, 8f) }) { Icon(Icons.Outlined.ZoomIn, t("editor.canvas.zoomIn")) }
        MenuButton(Icons.Outlined.Visibility, t("mobile.view")) { close ->
            DropdownMenuItem({ Text(t("editor.canvas.fitTitle")) }, { close(); s.fit() })
            Toggle(t("editor.canvas.preview"), s.preview) { s.preview = it }
            Toggle(t("editor.canvas.snap"), s.snapEnabled) { s.snapEnabled = it }
            Toggle(t("editor.canvas.rulers"), s.rulers) { s.rulers = it }
            DropdownMenuItem({ Text(t("mobile.addGuideH")) }, { close(); s.guides = s.guides + Guide(false, (s.template.height / 2).toDouble()) })
            DropdownMenuItem({ Text(t("mobile.addGuideV")) }, { close(); s.guides = s.guides + Guide(true, (s.template.width / 2).toDouble()) })
            if (s.guides.isNotEmpty()) DropdownMenuItem({ Text("${t("editor.canvas.clearGuides")} (${s.guides.size})") }, { close(); s.guides = emptyList() })
            if (s.template.frameImage.isNotEmpty()) Box(Modifier.padding(horizontal = 16.dp).height(64.dp).fillMaxWidth()) {
                LabeledSlider(t("editor.canvas.frameOpacity"), s.frameOpacity, 0.15f..1f, "${(s.frameOpacity * 100).roundToInt()}%") { s.frameOpacity = it }
            }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    DropdownMenuItem({ Text(label) }, { onChange(!checked) }, trailingIcon = { Checkbox(checked, null) })
}

@Composable
private fun SelectionBar(s: EditorSession, wide: Boolean) {
    val t = LocalStrings.current
    val one = s.single
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(one?.name ?: t("editor.inspector.selectedCount", "count" to s.selection.size), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        if (!wide) IconButton(onClick = { s.panel = "inspector" }) { Icon(Icons.Outlined.Tune, t("editor.inspector.title")) }
        IconButton(onClick = s::duplicate) { Icon(Icons.Outlined.ContentCopy, t("editor.context.duplicate")) }
        IconButton(onClick = { s.delete() }) { Icon(Icons.Outlined.Delete, t("editor.context.delete"), tint = MaterialTheme.colorScheme.error) }
        MenuButton(Icons.Outlined.MoreHoriz, t("editor.toolbar.edit")) { close -> LayerActions(s, close) }
    }
}

@Composable
fun LayerActions(s: EditorSession, close: () -> Unit) {
    val t = LocalStrings.current
    val one = s.single
    @Composable
    fun item(key: String, enabled: Boolean = true, action: () -> Unit) =
        DropdownMenuItem({ Text(t("editor.context.$key")) }, { close(); action() }, enabled = enabled)
    item("copy") { s.copy() }
    item("paste", s.clipboard.isNotEmpty()) { s.paste() }
    item("duplicate") { s.duplicate() }
    item("bringToFront") { s.move(Int.MAX_VALUE / 2) }
    item("bringForward") { s.move(1) }
    item("sendBackward") { s.move(-1) }
    item("sendToBack") { s.move(-Int.MAX_VALUE / 2) }
    if (s.selection.size > 1) item("group") { s.group() }
    if (one?.type == "group") item("ungroup") { s.ungroup() }
    item("flipH") { s.flip("flipX") }
    item("flipV") { s.flip("flipY") }
    if (one != null) {
        item(if (one.locked) "unlock" else "lock") { s.edit(one.id, "locked" to !one.locked) }
        item(if (one.visible) "hide" else "show") { s.edit(one.id, "visible" to !one.visible) }
    }
    item("delete") { s.delete() }
}

private fun isCommand(e: KeyEvent) = e.isCtrlPressed || e.isMetaPressed

/** Shortcuts that are safe even while a text field has focus. */
private fun fileShortcut(s: EditorSession, e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown || s.working || s.wizard) return false
    if (isCommand(e) && e.key == Key.S) { s.save(); return true }
    return false
}

private fun canvasShortcut(s: EditorSession, e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown || s.working || e.isAltPressed) return false
    val step = if (e.isShiftPressed) 10 else 1
    if (isCommand(e)) when (e.key) {
        Key.Z -> if (e.isShiftPressed) s.redo() else s.undo()
        Key.Y -> s.redo()
        Key.C -> s.copy()
        Key.V -> s.paste()
        Key.D -> s.duplicate()
        Key.G -> if (e.isShiftPressed) s.ungroup() else s.group()
        Key.A -> s.selection = s.layers.filter { it.visible && !it.locked }.map { it.id }
        Key.Zero -> s.fit()
        Key.Equals, Key.Plus, Key.NumPadAdd -> s.zoom = (s.zoom * 1.25f).coerceIn(0.5f, 8f)
        Key.Minus, Key.NumPadSubtract -> s.zoom = (s.zoom / 1.25f).coerceIn(0.5f, 8f)
        else -> return false
    } else when (e.key) {
        Key.Delete, Key.Backspace -> if (s.selection.isEmpty()) return false else s.delete(s.selected.filter { !it.locked }.map { it.id })
        Key.DirectionLeft -> s.nudge(-step, 0)
        Key.DirectionRight -> s.nudge(step, 0)
        Key.DirectionUp -> s.nudge(0, -step)
        Key.DirectionDown -> s.nudge(0, step)
        Key.Escape -> if (s.selection.isEmpty()) return false else s.selection = emptyList()
        Key.H -> s.panTool = true
        Key.V -> s.panTool = false
        else -> return false
    }
    return true
}

@Composable
private fun PanelBody(s: EditorSession, panel: String, pickFrame: () -> Unit, replace: (String) -> Unit) {
    key(panel) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (panel) {
                "template" -> SettingsPanel(s, pickFrame)
                "layers" -> LayersPanel(s)
                "layout" -> LayoutPanel(s)
                "inspector" -> key(s.selection) { InspectorPanel(s, replace) }
            }
        }
    }
}

/** Three-pane editor for tablets and desktops: tools, canvas, and docked side panels. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun WideEditor(
    s: EditorSession,
    roomy: Boolean,
    narrow: Boolean,
    canvas: @Composable (Modifier) -> Unit,
    addLayer: (String) -> Unit,
    pickFrame: () -> Unit,
    replace: (String) -> Unit,
) {
    val t = LocalStrings.current
    var left by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("layers") }
    var right by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("inspector") }
    LaunchedEffect(s.selection) { if (s.selection.isNotEmpty()) right = "inspector" }
    LaunchedEffect(s.panel) { s.panel = null }
    val surface = MaterialTheme.colorScheme.surface
    val line = MaterialTheme.colorScheme.outlineVariant

    @Composable
    fun Side(tabs: List<Pair<String, String>>, current: String, widthDp: Int, onSelect: (String) -> Unit) {
        Column(Modifier.width(widthDp.dp).fillMaxHeight().background(surface)) {
            if (tabs.size > 1) {
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEach { (id, label) -> FilterChip(current == id, { onSelect(id) }, { Text(label) }) }
                }
                Divider()
            }
            Box(Modifier.weight(1f)) { PanelBody(s, current, pickFrame, replace) }
        }
    }

    val layers = "layers" to t("editor.settings.tabLayers")
    val template = "template" to t("editor.settings.tabTemplate")
    val layout = "layout" to t("editor.inspector.layoutTitle")
    val inspector = "inspector" to t("editor.inspector.title")
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.width(56.dp).fillMaxHeight().background(surface).verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LayerIcons.forEach { (type, icon) ->
                val label = t("editor.tools.$type")
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
                    tooltip = { PlainTooltip { Text(label) } },
                    state = rememberTooltipState(),
                ) {
                    IconButton(onClick = { addLayer(type) }) { Icon(icon, label) }
                }
            }
        }
        VerticalDivider(color = line)
        if (roomy) {
            Side(listOf(layers, template, layout), left, 320, { left = it })
            VerticalDivider(color = line)
        }
        canvas(Modifier.weight(1f).fillMaxHeight())
        VerticalDivider(color = line)
        Side(if (roomy) listOf(inspector) else listOf(inspector, layers, template, layout), right, if (narrow) 290 else 320, { right = it })
    }
}
