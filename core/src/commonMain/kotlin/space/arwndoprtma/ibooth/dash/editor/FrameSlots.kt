package space.arwndoprtma.ibooth.dash.editor

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SlotBox(val x: Int, val y: Int, val width: Int, val height: Int, val area: Double, val fill: Double) {
    val score get() = area * fill
    val cx get() = x + width / 2.0
    val cy get() = y + height / 2.0
}

fun fallbackSlots(w: Int, h: Int): List<Layer> {
    val marginX = (w * 0.075).roundToInt()
    val top = (h * 0.045).roundToInt()
    val colGap = (w * 0.055).roundToInt()
    val rowGap = (h * 0.021).roundToInt()
    val footer = (h * 0.07).roundToInt()
    val sw = (w - marginX * 2 - colGap) / 2
    val sh = (h - top - footer - rowGap * 2) / 3
    return (0 until 6).map { i -> slot(i, marginX + (i / 3) * (sw + colGap), top + (i % 3) * (sh + rowGap), sw, sh) }
}

private fun alphaOpen(p: Int) = (p ushr 24) < 128

private fun brightOpen(p: Int): Boolean {
    val r = (p shr 16) and 0xFF
    val g = (p shr 8) and 0xFF
    val b = p and 0xFF
    return 0.2126 * r + 0.7152 * g + 0.0722 * b > 246 && maxOf(r, g, b) - minOf(r, g, b) < 16
}

private fun hasTransparency(px: IntArray, w: Int, h: Int): Boolean {
    val stride = maxOf(1, floor(sqrt(w.toDouble() * h / 40000)).toInt())
    var open = 0
    var total = 0
    for (y in 0 until h step stride) for (x in 0 until w step stride) {
        if (alphaOpen(px[y * w + x])) open++
        total++
    }
    val ratio = if (total == 0) 0.0 else open.toDouble() / total
    return ratio in 0.005..0.96
}

private fun collect(px: IntArray, w: Int, h: Int, step: Int, minFill: Double, open: (Int) -> Boolean): List<SlotBox> {
    val cols = ceil(w.toDouble() / step).toInt()
    val rows = ceil(h.toDouble() / step).toInt()
    val mask = BooleanArray(cols * rows)
    for (gy in 0 until rows) for (gx in 0 until cols) {
        mask[gy * cols + gx] = open(px[minOf(h - 1, gy * step) * w + minOf(w - 1, gx * step)])
    }
    val queue = IntArray(mask.size)
    val total = w.toDouble() * h
    val boxes = mutableListOf<SlotBox>()
    for (sy in 1 until rows - 1) for (sx in 1 until cols - 1) {
        val start = sy * cols + sx
        if (!mask[start]) continue
        var head = 0
        var tail = 0
        queue[tail++] = start
        mask[start] = false
        var minX = sx; var maxX = sx; var minY = sy; var maxY = sy
        var edge = false
        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % cols
            val cy = cur / cols
            if (cx < minX) minX = cx
            if (cx > maxX) maxX = cx
            if (cy < minY) minY = cy
            if (cy > maxY) maxY = cy
            if (cx == 0 || cy == 0 || cx == cols - 1 || cy == rows - 1) edge = true
            if (cx + 1 < cols && mask[cur + 1]) { mask[cur + 1] = false; queue[tail++] = cur + 1 }
            if (cx > 0 && mask[cur - 1]) { mask[cur - 1] = false; queue[tail++] = cur - 1 }
            if (cy + 1 < rows && mask[cur + cols]) { mask[cur + cols] = false; queue[tail++] = cur + cols }
            if (cy > 0 && mask[cur - cols]) { mask[cur - cols] = false; queue[tail++] = cur - cols }
        }
        val x = minX * step
        val y = minY * step
        val bw = minOf(w - x, (maxX - minX + 1) * step)
        val bh = minOf(h - y, (maxY - minY + 1) * step)
        val area = tail.toDouble() * step * step
        val fill = area / maxOf(1, bw * bh)
        val aspect = bw.toDouble() / maxOf(1, bh)
        if (edge && (fill < 0.72 || area > total * 0.5)) continue
        if (area >= total * 0.01 && area <= total * 0.78 && bw >= w * 0.1 && bh >= h * 0.045 && aspect in 0.4..2.8 && fill >= minFill) {
            val box = SlotBox(x, y, bw, bh, area, fill)
            boxes += if (step > 1) refine(box, px, w, h, step, open) else box
        }
    }
    val merged = mutableListOf<SlotBox>()
    for (b in boxes.sortedByDescending { it.score }) if (merged.none { overlap(it, b) > 0.45 }) merged += b
    return merged
}

private fun refine(b: SlotBox, px: IntArray, w: Int, h: Int, r: Int, open: (Int) -> Boolean): SlotBox {
    val ix0 = maxOf(0, b.x); val ix1 = minOf(w - 1, b.x + b.width - 1)
    val iy0 = maxOf(0, b.y); val iy1 = minOf(h - 1, b.y + b.height - 1)
    fun row(y: Int) = (ix0..ix1).any { open(px[y * w + it]) }
    val top = (maxOf(0, b.y - r)..iy1).firstOrNull(::row) ?: iy0
    val bottom = (minOf(h - 1, b.y + b.height - 1 + r) downTo top).firstOrNull(::row) ?: iy1
    fun col(x: Int) = (top..bottom).any { open(px[it * w + x]) }
    val left = (maxOf(0, b.x - r)..ix1).firstOrNull(::col) ?: ix0
    val right = (minOf(w - 1, b.x + b.width - 1 + r) downTo left).firstOrNull(::col) ?: ix1
    return b.copy(x = left, y = top, width = maxOf(1, right - left + 1), height = maxOf(1, bottom - top + 1))
}

private fun overlap(a: SlotBox, b: SlotBox): Double {
    val ow = maxOf(0, minOf(a.x + a.width, b.x + b.width) - maxOf(a.x, b.x))
    val oh = maxOf(0, minOf(a.y + a.height, b.y + b.height) - maxOf(a.y, b.y))
    val smaller = minOf(a.width.toDouble() * a.height, b.width.toDouble() * b.height)
    return if (smaller == 0.0) 0.0 else ow.toDouble() * oh / smaller
}

fun detectSlotBoxes(px: IntArray, w: Int, h: Int): List<SlotBox> {
    val maxDim = maxOf(w, h)
    val step = if (maxDim <= 1800) 1 else ceil(maxDim / 1800.0).toInt()
    var boxes = if (hasTransparency(px, w, h)) collect(px, w, h, step, 0.45, ::alphaOpen) else emptyList()
    if (boxes.isEmpty()) boxes = collect(px, w, h, step, 0.55, ::brightOpen)
    return boxes.sortedByDescending { it.score }.take(24)
}

fun boxesToSlots(boxes: List<SlotBox>, w: Int, h: Int): List<Layer> = sortBoxes(boxes).mapIndexed { i, b ->
    val x = (b.x - 4).coerceIn(0, maxOf(0, w - 60))
    val y = (b.y - 4).coerceIn(0, maxOf(0, h - 60))
    val right = (b.x + b.width + 4).coerceIn(minOf(w, x + 60), w)
    val bottom = (b.y + b.height + 4).coerceIn(minOf(h, y + 60), h)
    slot(i, x, y, right - x, bottom - y)
}

private fun sortBoxes(boxes: List<SlotBox>): List<SlotBox> {
    if (boxes.size <= 1) return boxes
    if (boxes.size >= 4 && boxes.size % 2 == 0) {
        val byX = boxes.sortedBy { it.cx }
        val left = byX.take(boxes.size / 2)
        val right = byX.drop(boxes.size / 2)
        val avgW = boxes.sumOf { it.width }.toDouble() / boxes.size
        fun spread(list: List<SlotBox>) = list.maxOf { it.cx } - list.minOf { it.cx }
        if (right.minOf { it.x } >= left.maxOf { it.x + it.width } - avgW * 0.15 && spread(left) < avgW * 0.5 && spread(right) < avgW * 0.5) {
            return left.sortedBy { it.y } + right.sortedBy { it.y }
        }
    }
    val tolerance = boxes.sumOf { it.height }.toDouble() / boxes.size * 0.4
    val rows = mutableListOf<MutableList<SlotBox>>()
    for (b in boxes.sortedBy { it.cy }) {
        val row = rows.lastOrNull()
        if (row != null && abs(b.cy - row.first().cy) <= tolerance) row += b else rows += mutableListOf(b)
    }
    return rows.flatMap { r -> r.sortedBy { it.x } }
}
