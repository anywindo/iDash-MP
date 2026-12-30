package space.arwndoprtma.ibooth.dash.graphics

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.skiaPaint
import androidx.compose.ui.graphics.toSkiaRect
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Typeface
import org.jetbrains.skia.paragraph.FontCollection
import org.jetbrains.skia.paragraph.Paragraph
import org.jetbrains.skia.paragraph.ParagraphBuilder
import org.jetbrains.skia.paragraph.ParagraphStyle
import org.jetbrains.skia.paragraph.TextStyle
import org.jetbrains.skia.paragraph.TypefaceFontProvider
import java.util.WeakHashMap
import kotlin.math.roundToInt
import org.jetbrains.skia.Canvas as SkCanvas
import org.jetbrains.skia.Paint as SkPaint
import org.jetbrains.skia.Rect as SkRect

private val sampling = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)

/** Converts an Android blur radius to a Skia sigma. */
private fun sigma(radius: Float) = 0.57735f * radius + 0.5f

private val fontLock = Any()
private val manager by lazy { FontMgr.default }
private val collection by lazy { FontCollection().setDefaultFontManager(manager) }

private class SkiaRun(val font: SkiaFont, val text: String, val size: Float, val spacing: Float, measured: Paragraph) : TextRun {
    override val width = measured.maxIntrinsicWidth
    val baseline = measured.alphabeticBaseline
}

private class SkiaFont(private val fonts: FontCollection, private val family: String, private val style: FontStyle) : FontFace {
    fun build(text: String, size: Float, spacing: Float, paint: SkPaint = SkPaint()): Paragraph = synchronized(fontLock) {
        val ts = TextStyle()
        ts.setFontFamilies(arrayOf(family))
        ts.fontSize = size
        ts.fontStyle = style
        ts.letterSpacing = spacing
        ts.foreground = paint
        val ps = ParagraphStyle()
        ps.maxLinesCount = 1
        ps.disableHinting()
        ParagraphBuilder(ps, fonts).use { it.pushStyle(ts).addText(text).popStyle().build() }.layout(Float.POSITIVE_INFINITY)
    }

    override fun ascent(size: Float) = build("Hg", size, 0f).use { it.alphabeticBaseline }

    override fun layout(text: String, size: Float, spacing: Float): TextRun = build(text, size, spacing).use { SkiaRun(this, text, size, spacing, it) }
}

private fun bitmap(w: Int, h: Int) = Bitmap().apply { allocN32Pixels(w, h); erase(0) }

private fun Image.bounds() = SkRect.makeWH(width.toFloat(), height.toFloat())

actual object Gfx {
    private val images = WeakHashMap<ImageBitmap, Image>()

    private fun native(image: ImageBitmap): Image = synchronized(images) {
        images.getOrPut(image) {
            val b = image.asSkiaBitmap()
            b.setImmutable()
            Image.makeFromBitmap(b)
        }
    }

    private fun wrap(b: Bitmap): ImageBitmap { b.setImmutable(); return b.asComposeImageBitmap() }

    private fun scaled(src: Image, w: Int, h: Int): ImageBitmap {
        val out = bitmap(w, h)
        SkCanvas(out).drawImageRect(src, src.bounds(), SkRect.makeWH(w.toFloat(), h.toFloat()), sampling, null, true)
        return wrap(out)
    }

    actual fun decode(bytes: ByteArray, maxDim: Int): ImageBitmap {
        // Skia applies EXIF orientation when it creates an image from encoded bytes.
        val src = Image.makeFromEncoded(bytes)
        val scale = minOf(1f, maxDim.toFloat() / maxOf(src.width, src.height))
        return scaled(src, (src.width * scale).roundToInt().coerceAtLeast(1), (src.height * scale).roundToInt().coerceAtLeast(1))
    }

    actual fun scale(image: ImageBitmap, width: Int, height: Int): ImageBitmap = scaled(native(image), width, height)

    actual fun encode(image: ImageBitmap, format: ImageFormat, quality: Int): ByteArray {
        val f = when (format) {
            ImageFormat.Png -> EncodedImageFormat.PNG
            ImageFormat.Jpeg -> EncodedImageFormat.JPEG
            ImageFormat.Webp -> EncodedImageFormat.WEBP
        }
        val skia = Image.makeFromBitmap(image.asSkiaBitmap())
        return skia.encodeToData(f, quality)?.bytes ?: error("Encoding failed")
    }

    actual fun create(width: Int, height: Int): ImageBitmap = bitmap(width, height).asComposeImageBitmap()

    actual fun finish(image: ImageBitmap): ImageBitmap { image.asSkiaBitmap().setImmutable(); return image }

    actual fun pixels(image: ImageBitmap): IntArray = IntArray(image.width * image.height).also { image.readPixels(it) }

    actual fun release(image: ImageBitmap) {
        synchronized(images) { images.remove(image) }?.close()
        image.asSkiaBitmap().close()
    }

    actual fun drawImage(canvas: Canvas, image: ImageBitmap, dest: Rect, paint: Paint) {
        val src = native(image)
        canvas.skiaCanvas.drawImageRect(src, src.bounds(), dest.toSkiaRect(), sampling, paint.skiaPaint, true)
    }

    actual fun drawImageShadow(canvas: Canvas, image: ImageBitmap, dest: Rect, color: Int, radius: Float) {
        val src = native(image)
        val s = sigma(radius)
        val p = SkPaint().apply { imageFilter = ImageFilter.makeDropShadowOnly(0f, 0f, s, s, color) }
        canvas.skiaCanvas.drawImageRect(src, src.bounds(), dest.toSkiaRect(), sampling, p, true)
    }

    actual fun saveLayer(canvas: Canvas, alpha: Float, blend: String) {
        val p = SkPaint().apply {
            setAlphaf(alpha)
            blendMode = when (blend) {
                "multiply" -> BlendMode.MULTIPLY
                "screen" -> BlendMode.SCREEN
                "overlay" -> BlendMode.OVERLAY
                "darken" -> BlendMode.DARKEN
                "lighten" -> BlendMode.LIGHTEN
                else -> BlendMode.SRC_OVER
            }
        }
        canvas.skiaCanvas.saveLayer(null, p)
    }

    actual fun drawRun(canvas: Canvas, run: TextRun, paint: Paint) {
        run as SkiaRun
        synchronized(fontLock) {
            // A paragraph keeps the paint it was built with, so lay out one per pass.
            run.font.build(run.text, run.size, run.spacing, paint.skiaPaint).use { it.paint(canvas.skiaCanvas, 0f, -run.baseline) }
        }
    }

    actual fun blur(paint: Paint, radius: Float) {
        paint.skiaPaint.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, sigma(radius))
    }

    actual fun loadFont(bytes: ByteArray): FontFace = synchronized(fontLock) {
        val typeface: Typeface = manager.makeFromData(Data.makeFromBytes(bytes)) ?: error("Unsupported font")
        val provider = TypefaceFontProvider().registerTypeface(typeface, "idash")
        val fonts = FontCollection().setAssetFontManager(provider).setDefaultFontManager(manager)
        SkiaFont(fonts, "idash", typeface.fontStyle)
    }

    actual fun systemFont(family: String, weight: Int): FontFace = synchronized(fontLock) {
        val candidates = when (family) {
            "Georgia", "Playfair Display" -> listOf("Georgia", "Times New Roman")
            "Courier New", "Space Mono" -> listOf("Courier New", "Consolas", "Menlo")
            "Impact", "Bebas Neue" -> listOf("Impact", "Arial Narrow")
            "Pacifico" -> listOf("Segoe Script", "Snell Roundhand", "Comic Sans MS")
            else -> listOf(family, "Segoe UI", "Helvetica Neue", "Arial")
        }
        val style = FontStyle.NORMAL.withWeight(weight.coerceIn(100, 900))
        val resolved = candidates.filter { it.isNotEmpty() }.firstOrNull { manager.matchFamilyStyle(it, style) != null } ?: "Arial"
        SkiaFont(collection, resolved, style)
    }
}

private fun SkPaint.setAlphaf(a: Float) { color = ((a * 255).roundToInt().coerceIn(0, 255) shl 24) }
