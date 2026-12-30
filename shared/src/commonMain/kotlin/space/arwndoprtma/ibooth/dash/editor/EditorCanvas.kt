package space.arwndoprtma.ibooth.dash.editor

import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.FilterQuality
import space.arwndoprtma.ibooth.dash.platform.Host
import kotlin.math.exp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import space.arwndoprtma.ibooth.dash.ui.formatDecimal
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class Drag { None, Pan, Move, Resize, Rotate, Guide }

private class View(val scale: Float, val origin: Offset) {
    fun toCanvas(p: Offset) = (p - origin) / scale
    fun toScreen(x: Double, y: Double) = Offset(origin.x + x.toFloat() * scale, origin.y + y.toFloat() * scale)
}

private fun viewFor(s: EditorSession, size: Size, ruler: Float, pad: Float): View {
    val t = s.template
    val r = if (s.rulers) ruler else 0f
    // Leave room for the floating selection bar.
    val bottom = if (s.panel == null) pad * 3 else 0f
    val aw = (size.width - r - pad * 2).coerceAtLeast(1f)
    val ah = (size.height - r - pad * 2 - bottom).coerceAtLeast(1f)
    val scale = minOf(aw / t.width, ah / t.height) * s.zoom
    val origin = Offset(r + (size.width - r - t.width * scale) / 2, r + (size.height - r - bottom - t.height * scale) / 2) + s.pan
    return View(scale, origin)
}

private fun rotate(p: Offset, degrees: Double): Offset {
    val a = degrees * PI / 180
    val c = cos(a).toFloat(); val s = sin(a).toFloat()
    return Offset(p.x * c - p.y * s, p.x * s + p.y * c)
}

private fun center(l: Layer) = Offset((l.x + l.w / 2).toFloat(), (l.y + l.h / 2).toFloat())

private fun hit(l: Layer, p: Offset, slop: Float) = l.contains(p.x.toDouble(), p.y.toDouble(), slop.toDouble())

private fun handle(l: Layer, v: View, corner: Offset) = v.toScreen(l.x + l.w / 2, l.y + l.h / 2) + rotate(corner * v.scale, l.rotation)

@Composable
fun EditorCanvas(s: EditorSession, modifier: Modifier, onPress: () -> Unit, onEditText: (Layer) -> Unit) {
    val density = LocalDensity.current
    val ruler = with(density) { 20.dp.toPx() }
    val pad = with(density) { 16.dp.toPx() }
    val touch = with(density) { 24.dp.toPx() }
    val grab = with(density) { (if (Host.platform.isDesktop) 13.dp else 24.dp).toPx() }
    val press by rememberUpdatedState(onPress)
    val editText by rememberUpdatedState(onEditText)
    val accent = MaterialTheme.colorScheme.primary
    val rulerBg = MaterialTheme.colorScheme.surface
    val rulerFg = MaterialTheme.colorScheme.onSurfaceVariant
    val t = s.template

    val bitmap = remember(t, s.assetsVersion, s.preview, s.frameOpacity) {
        val scale = minOf(1f, 1600f / maxOf(t.width, t.height))
        Renderer.render(t, s.assets, scale, s.frameOpacity, s.preview)
    }
    val measurer = rememberTextMeasurer(cacheSize = 96)
    val tickStyle = remember(rulerFg, density) { TextStyle(color = rulerFg, fontSize = with(density) { 9.dp.toSp() }) }

    Canvas(
        modifier.fillMaxSize().clipToBounds().background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(s) {
                // Wheel zooms around the cursor; Shift+wheel or a horizontal gesture pans.
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type != PointerEventType.Scroll) continue
                        val c = e.changes.first()
                        val d = c.scrollDelta
                        val mods = e.keyboardModifiers
                        val step = 40f * density.density
                        if (!mods.isCtrlPressed && (mods.isShiftPressed || s.panTool || abs(d.x) > abs(d.y))) {
                            s.pan -= if (mods.isShiftPressed) Offset((d.x + d.y) * step, 0f) else d * step
                        } else if (d.y != 0f) {
                            val view = Size(size.width.toFloat(), size.height.toFloat())
                            val anchor = viewFor(s, view, ruler, pad).toCanvas(c.position)
                            s.zoom = (s.zoom * exp(-d.y.coerceIn(-3f, 3f) * 0.1f)).coerceIn(0.5f, 8f)
                            s.pan += c.position - viewFor(s, view, ruler, pad).toScreen(anchor.x.toDouble(), anchor.y.toDouble())
                        }
                        c.consume()
                    }
                }
            }
            .pointerInput(s) {
            var lastTap = 0L
            var lastTapId: String? = null
            awaitEachGesture {
                val down = if (Host.platform.isDesktop) {
                    // Unlike awaitFirstDown, accept every mouse button.
                    var e = awaitPointerEvent()
                    while (e.type != PointerEventType.Press) e = awaitPointerEvent()
                    e.changes.first()
                } else awaitFirstDown(requireUnconsumed = false)
                val first = currentEvent
                press()
                val mouse = down.type == PointerType.Mouse
                val additive = first.keyboardModifiers.let { it.isShiftPressed || it.isCtrlPressed || it.isMetaPressed }
                val size = Size(this.size.width.toFloat(), this.size.height.toFloat())
                val v = viewFor(s, size, ruler, pad)
                val start = down.position
                val cp = v.toCanvas(start)
                val tpl = s.template
                var mode = Drag.None
                var guideIndex = -1
                val one = s.single?.takeIf { !it.locked && it.visible && !s.panTool }
                val hitLayer = if (s.panTool) null else tpl.layers.lastOrNull { it.visible && !it.locked && hit(it, cp, 4f / v.scale) }

                if (mouse && first.buttons.isSecondaryPressed) {
                    if (hitLayer == null) s.selection = emptyList()
                    else if (hitLayer.id !in s.selection) s.selection = listOf(hitLayer.id)
                    if (hitLayer != null || s.clipboard.isNotEmpty()) s.contextMenu = start
                    return@awaitEachGesture
                }
                if (mouse && first.buttons.isTertiaryPressed) {
                    mode = Drag.Pan
                } else if (s.rulers && (start.y < ruler || start.x < ruler) && !(start.x < ruler && start.y < ruler)) {
                    val vertical = start.x < ruler
                    s.guides = s.guides + Guide(vertical, (if (vertical) cp.x else cp.y).toDouble())
                    guideIndex = s.guides.lastIndex
                    mode = Drag.Guide
                } else if (one != null && (handle(one, v, Offset(one.w.toFloat() / 2, one.h.toFloat() / 2)) - start).getDistance() < grab) {
                    mode = Drag.Resize
                } else if (one != null && (handle(one, v, Offset(0f, -one.h.toFloat() / 2 - touch / v.scale)) - start).getDistance() < grab) {
                    mode = Drag.Rotate
                } else if (s.panTool) {
                    mode = Drag.Pan
                } else if (hitLayer != null) {
                    mode = Drag.Move
                } else {
                    guideIndex = s.guides.indexOfFirst { g ->
                        val screen = v.toScreen(g.pos, g.pos)
                        abs(if (g.vertical) screen.x - start.x else screen.y - start.y) < touch / 2
                    }
                    mode = if (guideIndex >= 0) Drag.Guide else Drag.Pan
                }

                var moved = false
                var multi = false
                var base = tpl.layers
                var position = start
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size > 1) {
                        if (!multi) {
                            multi = true
                            s.cancelGesture()
                            if (mode == Drag.Guide && !moved) s.guides = s.guides.filterIndexed { i, _ -> i != guideIndex }
                        }
                        val zoomChange = event.calculateZoom()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        val panChange = event.calculatePan()
                        if (centroid != Offset.Unspecified) {
                            val before = viewFor(s, size, ruler, pad)
                            val anchor = before.toCanvas(centroid)
                            s.zoom = (s.zoom * zoomChange).coerceIn(0.5f, 8f)
                            val after = viewFor(s, size, ruler, pad)
                            s.pan += centroid + panChange - after.toScreen(anchor.x.toDouble(), anchor.y.toDouble())
                        }
                        event.changes.forEach { it.consume() }
                        continue
                    }
                    if (multi) continue
                    val change = pressed.first()
                    position = change.position
                    if (!moved && (position - start).getDistance() > (if (mouse) 3f * density.density else viewConfiguration.touchSlop)) {
                        moved = true
                        if (mode == Drag.Move && hitLayer != null) {
                            if (hitLayer.id !in s.selection) s.selection = if (s.multiSelect || additive) s.selection + hitLayer.id else listOf(hitLayer.id)
                            base = s.template.layers
                        }
                        if (mode == Drag.Move || mode == Drag.Resize || mode == Drag.Rotate) s.beginGesture()
                    }
                    if (!moved) continue
                    val now = v.toCanvas(position)
                    val delta = now - cp
                    when (mode) {
                        Drag.Pan -> s.pan += change.positionChange()
                        Drag.Guide -> s.guides.getOrNull(guideIndex)?.let { g ->
                            val pos = (if (g.vertical) now.x else now.y).roundToInt().toDouble()
                            s.guides = s.guides.mapIndexed { i, old -> if (i == guideIndex) g.copy(pos = pos) else old }
                        }
                        Drag.Move -> s.dragMove(base, hitLayer!!, delta.x.toDouble(), delta.y.toDouble(), if (s.snapEnabled) 8.0 * density.density / v.scale else 0.0)
                        Drag.Resize -> s.dragResize(base, one!!, delta.x.toDouble(), delta.y.toDouble())
                        Drag.Rotate -> s.dragRotate(base, one!!, now.x.toDouble(), now.y.toDouble())
                        Drag.None -> Unit
                    }
                    change.consume()
                }
                if (multi) return@awaitEachGesture
                if (moved) {
                    s.endGesture()
                    if (mode == Drag.Guide && (position.x < ruler || position.y < ruler)) s.guides = s.guides.filterIndexed { i, _ -> i != guideIndex }
                } else {
                    if (s.rulers && start.x < ruler && start.y < ruler) {
                        s.rulerUnit = when (s.rulerUnit) { "px" -> "mm"; "mm" -> "in"; else -> "px" }
                        return@awaitEachGesture
                    }
                    if (mode == Drag.Guide && (start.x < ruler || start.y < ruler)) {
                        s.guides = s.guides.filterIndexed { i, _ -> i != guideIndex }
                        return@awaitEachGesture
                    }
                    if (s.panTool || (mouse && first.buttons.isTertiaryPressed)) return@awaitEachGesture
                    val time = down.uptimeMillis
                    if (hitLayer != null && hitLayer.id == lastTapId && time - lastTap < 350 && hitLayer.type == "text") {
                        s.selection = listOf(hitLayer.id)
                        editText(hitLayer)
                        lastTap = 0
                    } else {
                        if (mode != Drag.Resize && mode != Drag.Rotate) {
                            if (!additive) s.select(hitLayer?.id)
                            else if (hitLayer != null) s.selection = if (hitLayer.id in s.selection) s.selection - hitLayer.id else s.selection + hitLayer.id
                        }
                        lastTap = time
                        lastTapId = hitLayer?.id
                    }
                }
            }
        },
    ) {
        val v = viewFor(s, size, ruler, pad)
        val w = (t.width * v.scale).roundToInt()
        val h = (t.height * v.scale).roundToInt()
        drawImage(bitmap, dstOffset = IntOffset(v.origin.x.roundToInt(), v.origin.y.roundToInt()), dstSize = IntSize(w.coerceAtLeast(1), h.coerceAtLeast(1)), filterQuality = FilterQuality.Medium)
        drawRect(Color.Black.copy(alpha = 0.2f), v.origin, Size(w.toFloat(), h.toFloat()), style = Stroke(1f))

        for (l in s.selected) {
            val c = v.toScreen(l.x + l.w / 2, l.y + l.h / 2)
            val lw = l.w.toFloat() * v.scale
            val lh = l.h.toFloat() * v.scale
            withTransform({ rotate(l.rotation.toFloat(), c) }) {
                val tl = Offset(c.x - lw / 2, c.y - lh / 2)
                drawRect(accent, tl, Size(lw, lh), style = Stroke(2.dp.toPx(), pathEffect = if (l.locked) PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) else null))
                if (s.selection.size == 1 && !l.locked && !s.panTool) {
                    val knob = 7.dp.toPx()
                    val top = Offset(c.x, tl.y)
                    val rot = Offset(c.x, tl.y - touch)
                    drawLine(accent, top, rot, 2.dp.toPx())
                    drawCircle(Color.White, knob, rot)
                    drawCircle(accent, knob, rot, style = Stroke(2.dp.toPx()))
                    val br = Offset(tl.x + lw, tl.y + lh)
                    drawCircle(Color.White, knob, br)
                    drawCircle(accent, knob, br, style = Stroke(2.dp.toPx()))
                }
            }
        }

        fun guide(g: Guide, color: Color) {
            val p = v.toScreen(g.pos, g.pos)
            if (g.vertical) drawLine(color, Offset(p.x, 0f), Offset(p.x, size.height), 1.dp.toPx())
            else drawLine(color, Offset(0f, p.y), Offset(size.width, p.y), 1.dp.toPx())
        }
        s.guides.forEach { guide(it, Color(0xFF06B6D4)) }
        s.snapGuides.forEach { guide(it, Color(0xFFEC4899)) }

        if (s.rulers) {
            drawRect(rulerBg, Offset.Zero, Size(size.width, ruler))
            drawRect(rulerBg, Offset.Zero, Size(ruler, size.height))
            val (steps, ppu) = when (s.rulerUnit) {
                "mm" -> listOf(5.0, 10.0, 20.0, 50.0, 100.0) to t.dpi / 25.4
                "in" -> listOf(0.25, 0.5, 1.0, 2.0, 5.0) to t.dpi.toDouble()
                else -> listOf(25.0, 50.0, 100.0, 200.0, 500.0, 1000.0) to 1.0
            }
            val step = steps.firstOrNull { it * ppu * v.scale >= 56.dp.toPx() } ?: steps.last()
            val stepPx = (step * ppu * v.scale).toFloat()
            fun label(text: String, x: Float, baseline: Float) {
                val layout = measurer.measure(text, tickStyle)
                drawText(layout, topLeft = Offset(x, baseline - layout.firstBaseline))
            }
            var i = floor((ruler - v.origin.x) / stepPx).toInt()
            while (v.origin.x + i * stepPx < size.width) {
                val x = v.origin.x + i * stepPx
                if (x >= ruler) {
                    drawLine(rulerFg, Offset(x, ruler * 0.5f), Offset(x, ruler), 1f)
                    label(formatDecimal(i * step), x + 3, ruler * 0.5f + 2)
                }
                i++
            }
            i = floor((ruler - v.origin.y) / stepPx).toInt()
            while (v.origin.y + i * stepPx < size.height) {
                val y = v.origin.y + i * stepPx
                if (y >= ruler) {
                    drawLine(rulerFg, Offset(ruler * 0.5f, y), Offset(ruler, y), 1f)
                    rotate(-90f, Offset(ruler * 0.5f, y)) { label(formatDecimal(i * step), ruler * 0.5f + 3, y + 2) }
                }
                i++
            }
            drawRect(accent.copy(alpha = 0.15f), Offset.Zero, Size(ruler, ruler))
            label(s.rulerUnit, 2f, ruler * 0.7f)
        }
    }
}

