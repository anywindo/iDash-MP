package space.arwndoprtma.ibooth.dash.editor

import kotlin.uuid.Uuid
import kotlin.uuid.ExperimentalUuidApi
import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.*
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

data class CanvasPreset(val id: String, val width: Int, val height: Int, val mmWidth: Double, val mmHeight: Double, val dpi: Int = 300) {
    val nameKey get() = "editor.presets.$id"
}

val CanvasPresets = listOf(
    CanvasPreset("strip-51x152", 602, 1795, 51.0, 152.0),
    CanvasPreset("strip-2x6", 600, 1800, 50.8, 152.4),
    CanvasPreset("print-4x6-portrait", 1200, 1800, 101.6, 152.4),
    CanvasPreset("print-4x6-landscape", 1800, 1200, 152.4, 101.6),
    CanvasPreset("square-4x4", 1200, 1200, 101.6, 101.6),
)

fun canvasPreset(id: String?) = CanvasPresets.firstOrNull { it.id == id } ?: CanvasPresets.first()

fun bestPreset(width: Int, height: Int): CanvasPreset {
    val ratio = width.toDouble() / height
    return CanvasPresets.minBy { p ->
        abs(ratio - p.width.toDouble() / p.height) + (abs(width - p.width).toDouble() / p.width + abs(height - p.height).toDouble() / p.height) * 0.08
    }
}

val TemplateThemes = listOf(
    "General", "Wedding", "Birthday", "Graduation", "Anniversary", "Party & Festival", "Corporate",
    "Baby & Bridal Shower", "Retro & Vintage", "Seasonal & Holiday", "Movie", "Other",
)
val ColorStyles = listOf("Light", "Dark", "Monochrome", "Colorful")
val GoogleFonts = listOf("Inter", "Playfair Display", "Montserrat", "Bebas Neue", "Pacifico", "Poppins", "Space Mono")
val FontFamilies = GoogleFonts + listOf("Georgia", "Courier New", "Impact", "Arial")
val BlendModes = listOf("source-over", "multiply", "screen", "overlay", "darken", "lighten")
val LayoutPresets = listOf(1 to 3, 1 to 4, 2 to 2, 2 to 3, 2 to 4)
val ShapeTypes = setOf("rect", "ellipse", "star", "polygon")

@OptIn(ExperimentalUuidApi::class)
fun uid(): String = Uuid.random().toString().replace("-", "").take(8)

fun parseTags(raw: String) = raw.split(',').map(String::trim).filter(String::isNotEmpty)

/** A template layer backed by its raw JSON so fields the app doesn't edit are preserved. */
@kotlin.jvm.JvmInline
value class Layer(val json: JsonObject) {
    val id get() = json.str("id")
    val type get() = json.str("type", "slot")
    val name get() = json.str("name")
    val x get() = json.num("x")
    val y get() = json.num("y")
    val w get() = json.num("width", 100.0)
    val h get() = json.num("height", 100.0)
    val rotation get() = json.num("rotation")
    val opacity get() = json.num("opacity", 1.0)
    val visible get() = json.bool("visible", true)
    val locked get() = json.bool("locked")
    val children get() = json.objs("children").map(::Layer)

    fun str(key: String, default: String = "") = json.str(key, default)
    fun num(key: String, default: Double = 0.0) = json.num(key, default)
    fun bool(key: String, default: Boolean = false) = json.bool(key, default)
    fun with(vararg pairs: Pair<String, Any?>) = Layer(json.with(*pairs))
    fun withChildren(list: List<Layer>) = with("children" to list.map { it.json })
}

fun createLayer(type: String, vararg overrides: Pair<String, Any?>): Layer {
    val base = jsonOf(
        "id" to uid(), "type" to type, "x" to 80, "y" to 80, "rotation" to 0, "opacity" to 1, "visible" to true,
        "locked" to false, "blendMode" to "source-over", "flipX" to false, "flipY" to false, "shadowEnabled" to false,
        "shadowColor" to "rgba(0,0,0,0.35)", "shadowBlur" to 12, "shadowOffsetX" to 0, "shadowOffsetY" to 6,
    )
    fun shape(name: String, w: Int, h: Int, c1: String, c2: String, vararg extra: Pair<String, Any?>) = jsonOf(
        "name" to name, "width" to w, "height" to h, "fill" to c1, "fillType" to "solid", "gradientColor1" to c1,
        "gradientColor2" to c2, "gradientAngle" to 45, "stroke" to "", "strokeWidth" to 0, *extra,
    )
    val defaults = when (type) {
        "slot" -> jsonOf("name" to "Slot", "width" to 420, "height" to 320, "radius" to 0, "fit" to "cover")
        "rect" -> shape("Rectangle", 240, 180, "#6366f1", "#ec4899", "radius" to 0)
        "ellipse" -> shape("Ellipse", 200, 200, "#ec4899", "#f59e0b")
        "star" -> shape("Star", 180, 180, "#f59e0b", "#ef4444", "numPoints" to 5, "innerRadiusRatio" to 0.45)
        "polygon" -> shape("Polygon", 180, 180, "#10b981", "#06b6d4", "sides" to 6)
        "line" -> jsonOf("name" to "Line", "width" to 260, "height" to 6, "stroke" to "#111827", "strokeWidth" to 6)
        "arrow" -> jsonOf("name" to "Arrow", "width" to 240, "height" to 24, "stroke" to "#111827", "strokeWidth" to 6, "pointerLength" to 18, "pointerWidth" to 18)
        "text" -> jsonOf(
            "name" to "Text", "width" to 320, "height" to 64, "text" to "Double-click to edit", "fontFamily" to "Inter",
            "fontSize" to 44, "fontWeight" to "700", "color" to "#111827", "align" to "center", "letterSpacing" to 0,
            "lineHeight" to 1.2, "stroke" to "", "strokeWidth" to 0,
        )
        "image" -> jsonOf("name" to "Image", "width" to 260, "height" to 260, "src" to "", "fit" to "contain", "radius" to 0)
        "group" -> jsonOf("name" to "Group", "width" to 200, "height" to 200, "children" to emptyList<Any>(), "collapsed" to false)
        else -> jsonOf("name" to "Layer", "width" to 200, "height" to 200)
    }
    return Layer(base.with(defaults).with(*overrides))
}

fun normalizeLayer(raw: JsonObject, index: Int): Layer {
    val defaults = jsonOf(
        "opacity" to 1, "visible" to true, "locked" to false, "rotation" to 0, "blendMode" to "source-over",
        "flipX" to false, "flipY" to false, "shadowEnabled" to false,
    )
    var layer = Layer(
        defaults.with(raw).with(
            "id" to raw.str("id").ifEmpty { uid() },
            "x" to raw.num("x"),
            "y" to raw.num("y"),
            "width" to raw.num("width").takeIf { it != 0.0 }.let { it ?: 100.0 },
            "height" to raw.num("height").takeIf { it != 0.0 }.let { it ?: 100.0 },
            "type" to raw.str("type").ifEmpty { "slot" },
            "name" to raw.str("name").ifEmpty { "Layer ${index + 1}" },
        ),
    )
    if (layer.type == "group") layer = layer.withChildren(raw.objs("children").mapIndexed { i, c -> normalizeLayer(c, i) })
    return layer
}

fun slotLayer(raw: JsonObject, index: Int): Layer = normalizeLayer(
    raw.with(
        "type" to "slot",
        "name" to raw.str("name").ifEmpty { "Slot ${index + 1}" },
        "rotation" to raw.num("rotation"),
        "radius" to raw.num("radius"),
        "fit" to raw.str("fit").ifEmpty { "cover" },
    ),
    index,
)

fun slot(index: Int, x: Number, y: Number, w: Number, h: Number, radius: Number = 0, mirror: Boolean = true): Layer {
    val base = jsonOf("id" to uid(), "name" to "Slot ${index + 1}", "x" to x, "y" to y, "width" to w, "height" to h, "rotation" to 0, "radius" to radius, "fit" to "cover")
    return slotLayer(if (mirror) base.with("mirror" to true) else base, index)
}

fun slotsFromLayers(layers: List<Layer>, ox: Double = 0.0, oy: Double = 0.0): List<JsonObject> = layers.flatMap { l ->
    when (l.type) {
        "slot" -> listOf(
            jsonOf(
                "id" to l.id, "name" to l.name, "x" to (l.x + ox).roundToInt(), "y" to (l.y + oy).roundToInt(),
                "width" to l.w.roundToInt(), "height" to l.h.roundToInt(), "rotation" to l.rotation,
                "radius" to l.num("radius"), "fit" to l.str("fit").ifEmpty { "cover" }, "mirror" to l.bool("mirror", true),
            ),
        )
        "group" -> slotsFromLayers(l.children, ox + l.x, oy + l.y)
        else -> emptyList()
    }
}

fun hasDecorative(layers: List<Layer>): Boolean = layers.any { l ->
    l.visible && if (l.type == "group") hasDecorative(l.children) else l.type != "slot"
}

fun flatten(layers: List<Layer>): List<Layer> = layers.flatMap { if (it.type == "group") listOf(it) + flatten(it.children) else listOf(it) }

fun cloneLayer(l: Layer): Layer = l.with("id" to uid()).let { if (l.type == "group") it.withChildren(l.children.map(::cloneLayer)) else it }

fun groupLayers(layers: List<Layer>, ids: Set<String>): Pair<List<Layer>, String>? {
    val targets = layers.filter { it.id in ids }
    if (targets.size < 2) return null
    val minX = targets.minOf { it.x }
    val minY = targets.minOf { it.y }
    val maxX = targets.maxOf { it.x + it.w }
    val maxY = targets.maxOf { it.y + it.h }
    val group = createLayer(
        "group",
        "name" to "Group ${layers.count { it.type == "group" } + 1}",
        "x" to minX.roundToInt(), "y" to minY.roundToInt(),
        "width" to maxOf(20, (maxX - minX).roundToInt()), "height" to maxOf(20, (maxY - minY).roundToInt()),
    ).withChildren(targets.map { it.with("x" to it.x - minX, "y" to it.y - minY) })
    val last = layers.indexOfLast { it.id in ids }
    val next = layers.mapIndexedNotNull { i, l -> if (i == last) group else if (l.id in ids) null else l }
    return next to group.id
}

fun ungroupLayer(layers: List<Layer>, id: String): Pair<List<Layer>, List<String>>? {
    val group = layers.firstOrNull { it.id == id && it.type == "group" } ?: return null
    val children = group.children.map { it.with("x" to (group.x + it.x).roundToInt(), "y" to (group.y + it.y).roundToInt()) }
    return layers.flatMap { if (it.id == id) children else listOf(it) } to children.map { it.id }
}

fun gridSlots(cols: Int, rows: Int, cw: Int, ch: Int, margin: Int, gap: Int, radius: Int): List<Layer> {
    val m = margin.coerceIn(0, minOf(cw, ch) / 3)
    val g = gap.coerceIn(0, 200)
    val r = radius.coerceIn(0, 160)
    val sw = maxOf(60, floor((cw - m * 2 - g * (cols - 1)).toDouble() / cols).toInt())
    val sh = maxOf(60, floor((ch - m * 2 - g * (rows - 1)).toDouble() / rows).toInt())
    val coords = if (cols == 2 && rows >= 3) (0 until cols).flatMap { c -> (0 until rows).map { c to it } }
    else (0 until rows).flatMap { row -> (0 until cols).map { it to row } }
    return coords.mapIndexed { i, (c, row) ->
        slot(i, (m + c * (sw + g)).coerceIn(0, cw - 60), (m + row * (sh + g)).coerceIn(0, ch - 60), minOf(sw, cw), minOf(sh, ch), r, mirror = false)
    }
}

fun distribute(slots: List<Layer>, horizontal: Boolean): Map<String, Layer> {
    if (slots.size < 3) return emptyMap()
    fun pos(l: Layer) = if (horizontal) l.x else l.y
    fun size(l: Layer) = if (horizontal) l.w else l.h
    val sorted = slots.sortedBy(::pos)
    val start = pos(sorted.first())
    val end = pos(sorted.last()) + size(sorted.last())
    val gap = (end - start - sorted.sumOf(::size)) / (sorted.size - 1)
    var cursor = start + size(sorted.first()) + gap
    return sorted.subList(1, sorted.size - 1).associate { l ->
        val moved = l.with((if (horizontal) "x" else "y") to cursor.roundToInt())
        cursor += size(l) + gap
        l.id to moved
    }
}

data class Guide(val vertical: Boolean, val pos: Double)

data class SnapResult(val x: Double, val y: Double, val guides: List<Guide>)

fun snap(x: Double, y: Double, w: Double, h: Double, others: List<Layer>, cw: Int, ch: Int, user: List<Guide>, threshold: Double): SnapResult {
    val xs = mutableListOf(0.0, cw / 2.0, cw.toDouble())
    val ys = mutableListOf(0.0, ch / 2.0, ch.toDouble())
    others.forEach { o -> xs += listOf(o.x, o.x + o.w / 2, o.x + o.w); ys += listOf(o.y, o.y + o.h / 2, o.y + o.h) }
    user.forEach { (if (it.vertical) xs else ys) += it.pos }
    fun best(start: Double, size: Double, targets: List<Double>): Pair<Double, Double?> {
        var dist = threshold + 1
        var result: Pair<Double, Double?> = 0.0 to null
        for (a in listOf(start, start + size / 2, start + size)) for (t in targets) {
            val d = abs(t - a)
            if (d <= threshold && d < dist) { dist = d; result = (t - a) to t }
        }
        return result
    }
    val (dx, gx) = best(x, w, xs)
    val (dy, gy) = best(y, h, ys)
    return SnapResult(
        clampPos(x + dx, cw - w), clampPos(y + dy, ch - h),
        listOfNotNull(gx?.let { Guide(true, it) }, gy?.let { Guide(false, it) }),
    )
}

fun clampPos(v: Double, max: Double) = v.coerceIn(0.0, maxOf(0.0, max))

data class EditorTemplate(
    val id: String? = null,
    val name: String = "Untitled Template",
    val description: String = "",
    val presetId: String = CanvasPresets.first().id,
    val dpi: Int = 300,
    val width: Int = CanvasPresets.first().width,
    val height: Int = CanvasPresets.first().height,
    val bleed: Int = 2,
    val backgroundColor: String = "#ffffff",
    val frameImage: String = "",
    val layers: List<Layer> = emptyList(),
    val tags: List<String> = emptyList(),
    val theme: String = "General",
    val colorStyle: String = "Light",
    val isActive: Boolean = true,
    val syncMode: String = "all",
    val targetDeviceIds: List<String> = emptyList(),
) {
    val slots get() = slotsFromLayers(layers)
    /** Whether decorations or the background must be flattened into the frame image. */
    val needsBake get() = hasDecorative(layers) || (backgroundColor.isNotEmpty() && backgroundColor != "#ffffff")

    fun payload(frame: String = frameImage): JsonObject = jsonOf(
        "name" to name, "description" to description, "preset_id" to presetId, "dpi" to dpi, "width" to width,
        "height" to height, "bleed" to bleed, "background_color" to backgroundColor, "slots" to slots,
        "layers" to layers.map { it.json }, "frame_image_url" to frame.ifEmpty { null }, "tags" to tags,
        "theme" to theme, "color_style" to colorStyle, "is_active" to isActive, "sync_mode" to syncMode,
        "target_device_ids" to targetDeviceIds,
    )

    companion object {
        fun blank(name: String = "Untitled Template") = EditorTemplate(name = name, layers = (0..2).map { slot(it, 45, 90 + it * 515, 512, 465) })

        fun from(r: TemplateRecord): EditorTemplate {
            val preset = canvasPreset(r.presetId)
            return EditorTemplate(
                id = r.id,
                name = r.name.ifEmpty { "Untitled Template" },
                description = r.description,
                presetId = preset.id,
                dpi = r.dpi.takeIf { it > 0 } ?: preset.dpi,
                width = r.width.takeIf { it > 0 } ?: preset.width,
                height = r.height.takeIf { it > 0 } ?: preset.height,
                bleed = r.bleed,
                backgroundColor = r.backgroundColor.ifEmpty { "#ffffff" },
                frameImage = r.frameImageUrl.orEmpty(),
                layers = if (r.layers.isNotEmpty()) r.layers.mapIndexed { i, l -> normalizeLayer(l, i) }
                else r.slots.mapIndexed { i, s -> slotLayer(s, i) },
                tags = r.tags,
                theme = r.theme.ifEmpty { "General" },
                colorStyle = r.colorStyle.ifEmpty { "Light" },
                isActive = r.isActive,
                syncMode = r.syncMode.takeIf { it in setOf("all", "selected", "none") } ?: "all",
                targetDeviceIds = r.targetDeviceIds,
            )
        }
    }
}

fun constrain(l: Layer, cw: Int, ch: Int): Layer {
    if (l.type == "slot") {
        val x = clampPos(l.x, cw - 60.0)
        val y = clampPos(l.y, ch - 60.0)
        return l.with(
            "x" to x, "y" to y,
            "width" to l.w.coerceIn(60.0, maxOf(60.0, cw - x)),
            "height" to l.h.coerceIn(60.0, maxOf(60.0, ch - y)),
            "radius" to l.num("radius").coerceIn(0.0, 160.0),
        )
    }
    return l.with("width" to maxOf(12.0, l.w), "height" to maxOf(2.0, l.h))
}

fun templateEndpoint(scope: String) = if (scope == "cloud") "/api/cloud-templates" else "/api/tenant/templates"
