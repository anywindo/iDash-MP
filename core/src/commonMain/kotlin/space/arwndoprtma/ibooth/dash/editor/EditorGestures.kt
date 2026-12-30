package space.arwndoprtma.ibooth.dash.editor

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Canvas manipulation math shared by every editor UI. Coordinates are in canvas pixels. */
fun rotatePoint(x: Double, y: Double, degrees: Double): Pair<Double, Double> {
    val a = degrees * PI / 180
    val c = cos(a); val s = sin(a)
    return (x * c - y * s) to (x * s + y * c)
}

fun Layer.contains(px: Double, py: Double, slop: Double): Boolean {
    val (lx, ly) = rotatePoint(px - (x + w / 2), py - (y + h / 2), -rotation)
    return abs(lx) <= w / 2 + slop && abs(ly) <= maxOf(h / 2, slop) + slop / 2
}

fun wrapAngle(v: Double): Int = ((((v.roundToInt() + 180) % 360) + 360) % 360) - 180

/** Moves the selection so [anchor] follows the drag, snapping when [threshold] is positive. */
fun EditorDocument.dragMove(base: List<Layer>, anchor: Layer, ddx: Double, ddy: Double, threshold: Double) {
    val cw = template.width; val ch = template.height
    val rawX = anchor.x + ddx
    val rawY = anchor.y + ddy
    val (nx, ny) = if (threshold > 0) {
        val others = base.filter { it.id !in selection && it.visible }
        val r = snap(rawX, rawY, anchor.w, anchor.h, others, cw, ch, guides, threshold)
        snapGuides = r.guides
        r.x to r.y
    } else clampPos(rawX, cw - anchor.w) to clampPos(rawY, ch - anchor.h)
    val dx = (nx - anchor.x).roundToInt()
    val dy = (ny - anchor.y).roundToInt()
    gesture(base.map { l -> if (l.id in selection && !l.locked) constrain(l.with("x" to l.x + dx, "y" to l.y + dy), cw, ch) else l })
}

/** Resizes [l] from its bottom-right handle, keeping the rotated top-left corner fixed. */
fun EditorDocument.dragResize(base: List<Layer>, l: Layer, dx: Double, dy: Double) {
    val (lx, ly) = rotatePoint(dx, dy, -l.rotation)
    val minW = if (l.type == "slot") 60.0 else 12.0
    val minH = if (l.type == "slot") 60.0 else 2.0
    val nw = maxOf(minW, l.w + lx).roundToInt().toDouble()
    val nh = if (l.type == "line") l.h else maxOf(minH, l.h + ly).roundToInt().toDouble()
    val (sx, sy) = rotatePoint((nw - l.w) / 2, (nh - l.h) / 2, l.rotation)
    val cx = l.x + l.w / 2 + sx
    val cy = l.y + l.h / 2 + sy
    var next = l.with("x" to (cx - nw / 2).roundToInt(), "y" to (cy - nh / 2).roundToInt(), "width" to nw, "height" to nh)
    if (l.type == "group") next = next.withChildren(scaleChildren(l.children, nw / l.w, nh / l.h))
    next = constrain(next, template.width, template.height)
    gesture(base.map { if (it.id == l.id) next else it })
}

fun EditorDocument.dragRotate(base: List<Layer>, l: Layer, px: Double, py: Double) {
    var deg = atan2(py - (l.y + l.h / 2), px - (l.x + l.w / 2)) * 180 / PI + 90
    deg = ((deg + 540) % 360) - 180
    val snapped = (deg / 45).roundToInt() * 45.0
    if (abs(deg - snapped) < 4) deg = snapped
    gesture(base.map { if (it.id == l.id) l.with("rotation" to deg.roundToInt()) else it })
}

/** Places an imported image of [width] x [height] pixels, or swaps it into [replace]. */
fun EditorDocument.placeImage(src: String, width: Int, height: Int, replace: String?) {
    val maxDim = minOf(template.width, template.height) * 0.45
    val scale = minOf(1.0, maxDim / maxOf(width, height))
    val w = maxOf(40, (width * scale).roundToInt())
    val h = maxOf(40, (height * scale).roundToInt())
    if (replace != null) edit(replace, "src" to src, "width" to w, "height" to h)
    else add("image", "src" to src, "width" to w, "height" to h, "x" to (template.width - w) / 2, "y" to (template.height - h) / 2)
}

fun EditorTemplate.withFrame(src: String, width: Int, height: Int): EditorTemplate {
    val p = bestPreset(width, height)
    return copy(frameImage = src, presetId = p.id, dpi = p.dpi, width = p.width, height = p.height)
}

/** Keeps a canvas sized from an uploaded frame within what the template API accepts. */
fun wizardCanvasSize(width: Int, height: Int): Pair<Int, Int> {
    val longest = maxOf(width, height)
    val shortest = minOf(width, height)
    val k = when {
        longest > 6000 -> 6000.0 / longest
        shortest < 100 -> minOf(100.0 / shortest, 6000.0 / longest)
        else -> 1.0
    }
    return (width * k).toInt().coerceAtLeast(100) to (height * k).toInt().coerceAtLeast(100)
}

fun wizardTemplate(name: String, description: String, tags: String, theme: String, style: String, frame: String, size: Pair<Int, Int>, slots: List<Layer>): EditorTemplate {
    val p = if (size.first > 0) bestPreset(size.first, size.second) else bestPreset(1200, 1800)
    return EditorTemplate(
        name = name, description = description, tags = parseTags(tags),
        theme = theme, colorStyle = style, presetId = p.id, dpi = p.dpi,
        width = size.first.takeIf { it > 0 } ?: p.width, height = size.second.takeIf { it > 0 } ?: p.height,
        frameImage = frame, layers = slots,
    )
}
