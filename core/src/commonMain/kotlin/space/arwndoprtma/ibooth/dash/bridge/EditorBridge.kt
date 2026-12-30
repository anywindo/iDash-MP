package space.arwndoprtma.ibooth.dash.bridge

import kotlin.reflect.KProperty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.editor.*
import space.arwndoprtma.ibooth.dash.ui.describeError

private object PlainCells : CellFactory {
    override fun <T> cell(initial: T) = object : Cell<T> {
        var value = initial
        override fun getValue(thisRef: Any?, property: KProperty<*>) = value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) { this.value = value }
    }
}

private const val BLOB = "blob:"

/** Exposes an [EditorDocument] to a native host through JSON commands and snapshots. */
class EditorBridge internal constructor(
    private val core: CoreBridge,
    private val repo: Repository,
    private val scope: CoroutineScope,
    private val kind: String,
) {
    var onNotice: ((String) -> Unit)? = null

    private val t get() = core.strings
    private var fits = 0
    private var devices = emptyList<KioskDevice>()
    private var staged = emptyList<Layer>()

    private val doc = object : EditorDocument(PlainCells) {
        override fun notify(key: String, vararg vars: Pair<String, Any>) { onNotice?.invoke(t(key, *vars)) }
        override fun fit() { fits++ }
    }

    // Inline images are swapped for short handles so snapshots stay cheap during drags.
    private val handles = HashMap<String, String>()
    private val blobs = HashMap<String, String>()

    fun intern(src: String): String = if (src.length < 2048 || src.startsWith(BLOB)) src
    else handles.getOrPut(src) { "$BLOB${blobs.size}".also { blobs[it] = src } }

    fun resolve(src: String): String = blobs[src] ?: src

    private fun externalize(o: JsonObject): JsonObject {
        var out = o
        (o["src"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.length >= 2048 }?.let { out = o.with("src" to intern(it)) }
        if (o["children"] is JsonArray) out = out.with("children" to o.objs("children").map(::externalize))
        return out
    }

    private fun run(failure: String?, done: (String?) -> Unit, block: suspend () -> Unit) {
        scope.launch {
            val error = try { block(); null } catch (e: Throwable) {
                if (failure == null || e is ApiException) describeError(e, t, true) else t(failure)
            }
            done(error)
        }
    }

    fun load(id: String?, done: (String?) -> Unit) = run(null, done) {
        devices = try { repo.devices() } catch (_: Exception) { emptyList() }
        if (id != null) doc.reset(EditorTemplate.from(repo.template(kind, id) ?: throw ApiException(404, t("mobile.templateMissing"))), unsaved = false)
        else doc.reset(EditorTemplate.blank(t("editor.untitled")))
    }

    /** Saves the current template; [baked] replaces the frame when the template needed flattening. */
    fun save(baked: String?, done: (String?) -> Unit) = run("editor.toast.saveFailed", done) {
        val target = doc.template
        val endpoint = templateEndpoint(kind)
        val id = target.id
        val body = target.payload(baked ?: target.frameImage)
        val res = if (id != null) repo.client.api("PATCH", "$endpoint/$id", body) else repo.client.api("POST", endpoint, body)
        doc.markSaved(EditorTemplate.from(res.field<TemplateRecord>("template")).copy(layers = target.layers))
    }

    fun syncDevices(done: (String?, String?) -> Unit) {
        var message: String? = null
        run("editor.toast.syncFailed", { done(message, it) }) {
            message = t("editor.toast.syncSent", "count" to repo.client.api("POST", "/api/tenant/templates/sync", EmptyJson).int("syncedDevices"))
        }
    }

    /** Finds slots in ARGB [pixels] and keeps them for the next applySlots or create command. */
    internal fun detect(pixels: IntArray?, width: Int, height: Int, done: (String) -> Unit) {
        scope.launch {
            val boxes = if (pixels == null) emptyList() else withContext(Dispatchers.Default) {
                runCatching { detectSlotBoxes(pixels, width, height) }.getOrDefault(emptyList())
            }
            val key = when {
                pixels == null -> "editor.ai.noFrame"
                boxes.isEmpty() -> "editor.ai.noTransparency"
                else -> "editor.ai.detected"
            }
            staged = if (boxes.isEmpty()) fallbackSlots(width, height) else boxesToSlots(boxes, width, height)
            val message = t(key, "count" to staged.size)
            done(jsonOf(
                "status" to if (boxes.isEmpty()) message else t("editor.toast.wizardDetected", "count" to staged.size),
                "notice" to t("editor.toast.aiResult", "message" to message, "count" to staged.size),
                "slots" to staged.map { listOf(it.x, it.y, it.w, it.h, 0.0) },
            ).toString())
        }
    }

    fun detectNone(width: Int, height: Int, done: (String) -> Unit) = detect(null, width, height, done)

    fun framePreset(width: Int, height: Int): List<Int> = bestPreset(width, height).let { listOf(it.width, it.height) }
    fun wizardSize(width: Int, height: Int): List<Int> = wizardCanvasSize(width, height).toList()

    private var base = emptyList<Layer>()
    private var anchor: Layer? = null

    fun hit(x: Double, y: Double, slop: Double): String? = doc.layers.lastOrNull { it.visible && !it.locked && it.contains(x, y, slop) }?.id

    fun beginDrag(id: String) {
        base = doc.layers
        anchor = base.firstOrNull { it.id == id }
        doc.beginGesture()
    }

    fun drag(mode: String, x: Double, y: Double, threshold: Double) {
        val l = anchor ?: return
        runCatching {
            when (mode) {
                "move" -> doc.dragMove(base, l, x, y, threshold)
                "resize" -> doc.dragResize(base, l, x, y)
                "rotate" -> doc.dragRotate(base, l, x, y)
            }
        }
    }

    fun endDrag() { anchor = null; base = emptyList(); doc.endGesture() }

    fun perform(command: String, args: String) {
        runCatching { apply(command, parseObject(args)) }
    }

    private fun apply(command: String, a: JsonObject) {
        val id = a.string("id")
        val tpl = doc.template
        when (command) {
            "select" -> {
                doc.multiSelect = a.bool("additive")
                doc.select(id)
                doc.multiSelect = false
            }
            "selection" -> doc.selection = a.strings("ids")
            "selectAll" -> doc.selection = doc.layers.filter { it.visible && !it.locked }.map { it.id }
            "undo" -> doc.undo()
            "redo" -> doc.redo()
            "add" -> doc.add(a.str("type"))
            "delete" -> doc.delete(id?.let(::listOf) ?: if (a.bool("unlocked")) doc.selected.filter { !it.locked }.map { it.id } else doc.selection)
            "duplicate" -> doc.duplicate()
            "copy" -> doc.copy()
            "paste" -> doc.paste()
            "move" -> doc.move(a.int("delta"), id ?: doc.selection.firstOrNull())
            "group" -> doc.group()
            "ungroup" -> doc.ungroup(id ?: doc.selection.firstOrNull())
            "flip" -> doc.flip(a.str("axis"))
            "align" -> doc.align(a.str("mode"))
            "alignCanvas" -> doc.single?.let { l ->
                when (a.str("mode")) {
                    "left" -> doc.edit(l.id, "x" to 0)
                    "right" -> doc.edit(l.id, "x" to tpl.width - l.w)
                    "centerH" -> doc.edit(l.id, "x" to kotlin.math.round((tpl.width - l.w) / 2))
                    else -> doc.edit(l.id, "y" to kotlin.math.round((tpl.height - l.h) / 2))
                }
            }
            "turn" -> doc.single?.let { doc.edit(it.id, "rotation" to wrapAngle(it.rotation + a.num("by"))) }
            "nudge" -> doc.nudge(a.int("dx"), a.int("dy"))
            "preset" -> doc.changePreset(id.orEmpty())
            "layout" -> doc.applyLayout(a.int("cols"), a.int("rows"), a.int("margin"), a.int("gap"), a.int("radius"))
            "distribute" -> doc.distributeSlots(a.bool("horizontal"))
            "matchSizes" -> doc.matchSlotSizes()
            "radiusAll" -> doc.radiusAll(a.int("radius"))
            "guides" -> doc.guides = a.objs("guides").map { Guide(it.bool("vertical"), it.num("pos")) }
            "image" -> doc.placeImage(resolve(a.str("src")), a.int("width"), a.int("height"), id)
            "applySlots" -> {
                val frame = a.string("frame")?.let { tpl.withFrame(resolve(it), a.int("width"), a.int("height")) }
                if (frame != null) doc.fit()
                doc.replaceSlots(frame ?: tpl, staged)
            }
            "create" -> doc.reset(
                if (a.bool("blank")) EditorTemplate.blank(t("editor.untitled"))
                else wizardTemplate(
                    a.str("name").trim().ifEmpty { t("editor.untitled") }, a.str("description"), a.str("tags"), a.str("theme"),
                    a.str("style"), resolve(a.str("frame")), a.int("width") to a.int("height"), if (a.has("frame")) staged else emptyList(),
                ),
            )
            "edit" -> {
                val l = doc.layers.firstOrNull { it.id == id } ?: return
                val changes = a.obj("changes").toMutableMap<String, JsonElement>()
                if ("stroke" in changes && l.type != "line" && l.type != "arrow" && l.num("strokeWidth") <= 0) changes["strokeWidth"] = JsonPrimitive(2)
                if (l.type == "line") changes["strokeWidth"]?.let { changes["height"] = it }
                doc.edit(l.id, *changes.toList().toTypedArray())
            }
            "template" -> {
                val c = a.obj("changes")
                fun s(k: String, old: String) = c.str(k, old)
                doc.update(tpl.copy(
                    name = s("name", tpl.name).take(120), description = s("description", tpl.description).take(1000),
                    tags = c.string("tags")?.let(::parseTags) ?: tpl.tags, theme = s("theme", tpl.theme),
                    colorStyle = s("colorStyle", tpl.colorStyle), isActive = c.bool("isActive", tpl.isActive),
                    syncMode = s("syncMode", tpl.syncMode),
                    targetDeviceIds = if (c.has("targets")) c.strings("targets") else tpl.targetDeviceIds,
                    frameImage = c.string("frame")?.let(::resolve) ?: tpl.frameImage,
                    backgroundColor = s("background", tpl.backgroundColor),
                ), a.string("key"))
            }
        }
    }

    fun snapshot(): String {
        val x = doc.template
        fun guides(g: List<Guide>) = g.map { mapOf("vertical" to it.vertical, "pos" to it.pos) }
        return jsonOf(
            "id" to x.id, "name" to x.name, "description" to x.description, "presetId" to x.presetId, "dpi" to x.dpi,
            "width" to x.width, "height" to x.height, "background" to x.backgroundColor, "frame" to intern(x.frameImage),
            "layers" to x.layers.map { externalize(it.json) }, "tags" to x.tags.joinToString(", "), "theme" to x.theme,
            "colorStyle" to x.colorStyle, "isActive" to x.isActive, "syncMode" to x.syncMode, "targets" to x.targetDeviceIds,
            "selection" to doc.selection, "canUndo" to doc.past.isNotEmpty(), "canRedo" to doc.future.isNotEmpty(),
            "dirty" to doc.dirty, "canPaste" to doc.clipboard.isNotEmpty(), "guides" to guides(doc.guides),
            "snapGuides" to guides(doc.snapGuides), "fits" to fits, "slotCount" to x.slots.size,
            "needsBake" to x.needsBake,
            "devices" to devices.map { mapOf("id" to it.id, "label" to it.name) },
        ).toString()
    }
}
