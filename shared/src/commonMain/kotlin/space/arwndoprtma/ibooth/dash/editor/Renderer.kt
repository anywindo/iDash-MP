package space.arwndoprtma.ibooth.dash.editor

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import space.arwndoprtma.ibooth.dash.data.BLACK
import space.arwndoprtma.ibooth.dash.data.Images
import space.arwndoprtma.ibooth.dash.data.WHITE
import space.arwndoprtma.ibooth.dash.data.parseCssColor
import space.arwndoprtma.ibooth.dash.graphics.FontFace
import space.arwndoprtma.ibooth.dash.graphics.Gfx
import space.arwndoprtma.ibooth.dash.platform.Host
import space.arwndoprtma.ibooth.dash.platform.ioDispatcher
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private fun family(l: Layer) = l.str("fontFamily", "Inter").substringBefore(',').trim().trim('"', '\'').ifEmpty { "Inter" }
private fun weight(l: Layer) = l.str("fontWeight", "700").let { it.toIntOrNull() ?: if (it == "normal") 400 else 700 }
fun fontKey(l: Layer) = "${family(l)}|${weight(l)}"

class EditorAssets {
    val images = HashMap<String, ImageBitmap>()
    val fonts = HashMap<String, FontFace>()
    private val failed = HashSet<String>()
    private val lock = Mutex()

    /** Loads any missing images and fonts; returns true if something new arrived. */
    suspend fun prepare(template: EditorTemplate): Boolean = lock.withLock {
        var changed = false
        val layers = flatten(template.layers)
        val sources = layers.filter { it.type == "image" }.map { it.str("src") } + template.frameImage + "/photo-placeholder.webp"
        for (src in sources.distinct()) {
            if (src.isEmpty() || src in images || src in failed) continue
            val bitmap = try { Images.load(src) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (bitmap != null) { images[src] = bitmap; changed = true } else failed += src
        }
        for (l in layers.filter { it.type == "text" }) {
            val key = fontKey(l)
            if (key in fonts) continue
            fonts[key] = loadFont(family(l), weight(l))
            changed = true
        }
        changed
    }

    private suspend fun loadFont(family: String, weight: Int): FontFace = withContext(ioDispatcher) {
        if (family in GoogleFonts) {
            val cache = "fonts/${family.replace(' ', '_')}-$weight.ttf"
            try {
                val host = Host.platform
                val bytes = host.readCache(cache) ?: run {
                    val base = "https://fonts.googleapis.com/css2?family=${family.replace(' ', '+')}"
                    // Google Fonts serves TrueType to clients without a browser user agent.
                    val agent = "iBoothDash/1.0"
                    val css = try {
                        Images.download("$base:wght@$weight", agent)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Images.download(base, agent)
                    }.decodeToString()
                    val url = Regex("url\\((https://[^)]+)\\)").find(css)?.groupValues?.get(1) ?: error("No font url")
                    Images.download(url, agent).also { host.writeCache(cache, it) }
                }
                return@withContext Gfx.loadFont(bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Host.platform.writeCache(cache, null)
            }
        }
        Gfx.systemFont(family, weight)
    }
}

object Renderer {
    private val fallbackFont by lazy { Gfx.systemFont("", 700) }

    private fun color(raw: String, fallback: Int = BLACK) = Color(parseCssColor(raw, fallback))

    private fun fill(color: Color) = Paint().apply { this.color = color; isAntiAlias = true }

    private fun stroke(color: Color, width: Float) = fill(color).apply { style = PaintingStyle.Stroke; strokeWidth = width }

    fun draw(canvas: Canvas, t: EditorTemplate, assets: EditorAssets, frameOpacity: Float = 1f, preview: Boolean = true, bake: Boolean = false) {
        val bounds = Rect(0f, 0f, t.width.toFloat(), t.height.toFloat())
        canvas.drawRect(bounds, fill(color(t.backgroundColor, WHITE)))
        val frame = assets.images[t.frameImage]
        if (bake && frame != null) Gfx.drawImage(canvas, frame, bounds, Paint())
        var slotIndex = 0
        fun walk(layers: List<Layer>) {
            for (l in layers) {
                if (!l.visible) continue
                when (l.type) {
                    "slot" -> {
                        if (!bake) drawSlot(canvas, l, slotIndex, if (preview) assets.images["/photo-placeholder.webp"] else null)
                        slotIndex++
                    }
                    "group" -> transformed(canvas, l) { _, _ ->
                        val layered = beginLayer(canvas, l)
                        walk(l.children)
                        if (layered) canvas.restore()
                    }
                    else -> transformed(canvas, l) { w, h ->
                        val layered = beginLayer(canvas, l)
                        drawContent(canvas, l, w, h, assets)
                        if (layered) canvas.restore()
                    }
                }
            }
        }
        walk(t.layers)
        if (bake) {
            val clear = fill(Color.Black).apply { blendMode = BlendMode.Clear }
            fun punch(layers: List<Layer>) {
                for (l in layers) {
                    if (!l.visible) continue
                    if (l.type == "group") {
                        canvas.save(); canvas.translate(l.x.toFloat(), l.y.toFloat()); punch(l.children); canvas.restore()
                    } else if (l.type == "slot") {
                        canvas.save()
                        val w = l.w.toFloat(); val h = l.h.toFloat()
                        canvas.translate(l.x.toFloat() + w / 2, l.y.toFloat() + h / 2)
                        canvas.rotate(l.rotation.toFloat())
                        canvas.translate(-w / 2, -h / 2)
                        canvas.drawPath(rounded(w, h, l.num("radius").toFloat()), clear)
                        canvas.restore()
                    }
                }
            }
            punch(t.layers)
        } else if (frame != null) {
            Gfx.drawImage(canvas, frame, bounds, Paint().apply { alpha = frameOpacity })
        }
    }

    private fun rounded(w: Float, h: Float, radius: Float) = Path().apply {
        val r = radius.coerceIn(0f, maxOf(0f, minOf(w, h) / 2))
        addRoundRect(RoundRect(Rect(0f, 0f, w, h), CornerRadius(r, r)))
    }

    private inline fun transformed(canvas: Canvas, l: Layer, block: (Float, Float) -> Unit) {
        val w = l.w.toFloat(); val h = l.h.toFloat()
        canvas.save()
        canvas.translate(l.x.toFloat() + w / 2, l.y.toFloat() + h / 2)
        canvas.rotate(l.rotation.toFloat())
        canvas.scale(if (l.bool("flipX")) -1f else 1f, if (l.bool("flipY")) -1f else 1f)
        canvas.translate(-w / 2, -h / 2)
        block(w, h)
        canvas.restore()
    }

    private fun fitted(img: ImageBitmap, w: Float, h: Float, cover: Boolean): Rect {
        val sx = w / img.width; val sy = h / img.height
        val s = if (cover) maxOf(sx, sy) else minOf(sx, sy)
        val dw = img.width * s; val dh = img.height * s
        val left = (w - dw) / 2; val top = (h - dh) / 2
        return Rect(left, top, left + dw, top + dh)
    }

    private fun drawSlot(canvas: Canvas, l: Layer, index: Int, photo: ImageBitmap?) = transformed(canvas, l) { w, h ->
        val path = rounded(w, h, l.num("radius").toFloat())
        canvas.save()
        canvas.clipPath(path)
        canvas.drawRect(0f, 0f, w, h, fill(Color(0xFFE2E8F0)))
        if (photo != null) Gfx.drawImage(canvas, photo, fitted(photo, w, h, l.str("fit", "cover") == "cover"), Paint())
        canvas.restore()
        canvas.drawPath(path, stroke(Color(0xFF6366F1), maxOf(2f, minOf(w, h) / 120)))
        val size = (minOf(w, h) / 6).coerceIn(18f, 64f)
        canvas.drawCircle(Offset(size, size), size * 0.7f, fill(Color(0xCC111827)))
        val run = fallbackFont.layout("${index + 1}", size * 0.8f, 0f)
        canvas.save()
        canvas.translate(size - run.width / 2, size + size * 0.8f * 0.35f)
        Gfx.drawRun(canvas, run, fill(Color.White))
        canvas.restore()
    }

    private fun beginLayer(canvas: Canvas, l: Layer): Boolean {
        val mode = l.str("blendMode", "source-over").ifEmpty { "source-over" }
        val alpha = l.opacity.coerceIn(0.0, 1.0).toFloat()
        if (alpha >= 1f && mode == "source-over") return false
        Gfx.saveLayer(canvas, alpha, mode)
        return true
    }

    /** Draws [paint]'s shape and, when enabled, a blurred drop shadow beneath it. */
    private inline fun shadowed(canvas: Canvas, l: Layer, paint: Paint, source: Color, draw: (Paint) -> Unit) {
        if (l.bool("shadowEnabled") && source.alpha > 0f) {
            val tint = color(l.str("shadowColor").ifEmpty { "rgba(0,0,0,0.35)" })
            val shadow = fill(tint.copy(alpha = tint.alpha * source.alpha)).apply {
                style = paint.style
                strokeWidth = paint.strokeWidth
            }
            Gfx.blur(shadow, l.num("shadowBlur").takeIf { it > 0 }?.toFloat() ?: 12f)
            canvas.save()
            canvas.translate(l.num("shadowOffsetX").toFloat(), l.num("shadowOffsetY").takeIf { it != 0.0 }?.toFloat() ?: 6f)
            draw(shadow)
            canvas.restore()
        }
        draw(paint)
    }

    private fun drawContent(canvas: Canvas, l: Layer, w: Float, h: Float, assets: EditorAssets) {
        val strokeColor = l.str("stroke")
        val strokeWidth = l.num("strokeWidth").toFloat()
        fun path(p: Path, c: Color, width: Float = 0f) =
            shadowed(canvas, l, if (width > 0) stroke(c, width) else fill(c), c) { canvas.drawPath(p, it) }
        when (l.type) {
            "rect", "ellipse", "star", "polygon" -> {
                val shape = shapePath(l, w, h)
                if (l.str("fillType") == "gradient") {
                    val rad = l.num("gradientAngle", 45.0) * PI / 180
                    val len = (abs(w * cos(rad)) + abs(h * sin(rad))) / 2
                    val dx = (cos(rad) * len).toFloat(); val dy = (sin(rad) * len).toFloat()
                    val paint = fill(Color.Black).apply {
                        shader = LinearGradientShader(
                            Offset(w / 2 - dx, h / 2 - dy), Offset(w / 2 + dx, h / 2 + dy),
                            listOf(color(l.str("gradientColor1").ifEmpty { "#6366f1" }), color(l.str("gradientColor2").ifEmpty { "#ec4899" })),
                        )
                    }
                    shadowed(canvas, l, paint, Color.Black) { canvas.drawPath(shape, it) }
                } else if (l.str("fill").isNotEmpty()) {
                    path(shape, color(l.str("fill")))
                }
                if (strokeColor.isNotEmpty() && strokeWidth > 0) path(shape, color(strokeColor), strokeWidth)
            }
            "line" -> {
                val thickness = maxOf(1f, if (strokeWidth > 0) strokeWidth else if (h > 0) h else 4f)
                path(Path().apply { addRect(Rect(0f, 0f, w, thickness)) }, color(strokeColor.ifEmpty { "#111827" }))
            }
            "arrow" -> {
                val c = color(strokeColor.ifEmpty { "#111827" })
                val sw = maxOf(2f, if (strokeWidth > 0) strokeWidth else 6f)
                val pl = l.num("pointerLength").takeIf { it > 0 }?.toFloat() ?: 18f
                val pw = l.num("pointerWidth").takeIf { it > 0 }?.toFloat() ?: 18f
                val end = maxOf(0f, w - pl)
                if (end > 0) path(Path().apply { moveTo(0f, h / 2); lineTo(end, h / 2) }, c, sw)
                path(Path().apply { moveTo(w, h / 2); lineTo(end, h / 2 - pw / 2); lineTo(end, h / 2 + pw / 2); close() }, c)
            }
            "text" -> {
                val size = l.num("fontSize").takeIf { it > 0 }?.toFloat() ?: 44f
                val align = l.str("align").ifEmpty { "center" }
                val font = assets.fonts[fontKey(l)] ?: fallbackFont
                val spacing = l.num("letterSpacing").toFloat()
                val c = color(l.str("color").ifEmpty { "#111827" })
                val body = fill(c)
                val edge = color(strokeColor)
                val outline = if (strokeColor.isNotEmpty() && strokeWidth > 0) stroke(edge, strokeWidth) else null
                val x = when (align) { "center" -> w / 2; "right" -> w; else -> 0f }
                val lineH = size * (l.num("lineHeight").takeIf { it > 0 }?.toFloat() ?: 1.2f)
                val ascent = font.ascent(size)
                l.str("text").split('\n').forEachIndexed { i, line ->
                    if (line.isEmpty()) return@forEachIndexed
                    val run = font.layout(line, size, spacing)
                    canvas.save()
                    canvas.translate(x, i * lineH + ascent)
                    if (run.width > w && w > 0) canvas.scale(w / run.width, 1f)
                    canvas.translate(when (align) { "center" -> -run.width / 2; "right" -> -run.width; else -> 0f }, 0f)
                    if (outline != null) shadowed(canvas, l, outline, edge) { Gfx.drawRun(canvas, run, it) }
                    shadowed(canvas, l, body, c) { Gfx.drawRun(canvas, run, it) }
                    canvas.restore()
                }
            }
            "image" -> assets.images[l.str("src")]?.let { img ->
                val clip = rounded(w, h, l.num("radius").toFloat())
                val dest = fitted(img, w, h, l.str("fit") == "cover")
                if (l.bool("shadowEnabled")) {
                    canvas.save()
                    canvas.translate(l.num("shadowOffsetX").toFloat(), l.num("shadowOffsetY").takeIf { it != 0.0 }?.toFloat() ?: 6f)
                    canvas.clipPath(clip)
                    Gfx.drawImageShadow(
                        canvas, img, dest, parseCssColor(l.str("shadowColor").ifEmpty { "rgba(0,0,0,0.35)" }),
                        l.num("shadowBlur").takeIf { it > 0 }?.toFloat() ?: 12f,
                    )
                    canvas.restore()
                }
                canvas.save()
                canvas.clipPath(clip)
                Gfx.drawImage(canvas, img, dest, Paint())
                canvas.restore()
            }
        }
    }

    private fun shapePath(l: Layer, w: Float, h: Float): Path = when (l.type) {
        "rect" -> rounded(w, h, l.num("radius").toFloat())
        "ellipse" -> Path().apply { addOval(Rect(0f, 0f, w, h)) }
        "star" -> Path().apply {
            val n = maxOf(3, l.num("numPoints", 5.0).toInt().takeIf { it > 0 } ?: 5)
            val outer = minOf(w, h) / 2
            val inner = outer * (l.num("innerRadiusRatio").takeIf { it > 0 }?.toFloat() ?: 0.45f)
            for (i in 0 until n * 2) {
                val r = if (i % 2 == 0) outer else inner
                val a = i * PI / n - PI / 2
                val x = w / 2 + (cos(a) * r).toFloat(); val y = h / 2 + (sin(a) * r).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        else -> Path().apply {
            val n = maxOf(3, l.num("sides", 6.0).toInt().takeIf { it > 0 } ?: 6)
            val r = minOf(w, h) / 2
            for (i in 0 until n) {
                val a = i * 2 * PI / n - PI / 2
                val x = w / 2 + (cos(a) * r).toFloat(); val y = h / 2 + (sin(a) * r).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }

    fun render(t: EditorTemplate, assets: EditorAssets, scale: Float = 1f, frameOpacity: Float = 1f, preview: Boolean = true, bake: Boolean = false): ImageBitmap {
        val bitmap = Gfx.create(maxOf(1, (t.width * scale).toInt()), maxOf(1, (t.height * scale).toInt()))
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width.toFloat() / t.width, bitmap.height.toFloat() / t.height)
        draw(canvas, t, assets, frameOpacity, preview, bake)
        return Gfx.finish(bitmap)
    }
}
