package space.arwndoprtma.ibooth.dash.graphics

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.nativePaint
import space.arwndoprtma.ibooth.dash.data.ImageException
import space.arwndoprtma.ibooth.dash.platform.AndroidPlatform
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt
import android.graphics.Paint as APaint

private class AndroidRun(val text: String, val paint: APaint) : TextRun {
    override val width = paint.measureText(text)
}

private class AndroidFont(val typeface: Typeface) : FontFace {
    private fun paint(size: Float) = APaint(APaint.ANTI_ALIAS_FLAG or APaint.SUBPIXEL_TEXT_FLAG or APaint.LINEAR_TEXT_FLAG).apply {
        typeface = this@AndroidFont.typeface
        textSize = size
    }

    override fun ascent(size: Float) = -paint(size).fontMetrics.ascent

    override fun layout(text: String, size: Float, spacing: Float): TextRun =
        AndroidRun(text, paint(size).apply { letterSpacing = spacing / size })
}

private fun Rect.native() = RectF(left, top, right, bottom)

actual object Gfx {
    actual fun decode(bytes: ByteArray, maxDim: Int): ImageBitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) throw ImageException("Unsupported image")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: throw ImageException("Unsupported image")
        val scale = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
        val image = bitmap.asImageBitmap()
        if (scale >= 1f) return image
        return scale(image, (bitmap.width * scale).roundToInt().coerceAtLeast(1), (bitmap.height * scale).roundToInt().coerceAtLeast(1))
    }

    actual fun scale(image: ImageBitmap, width: Int, height: Int): ImageBitmap =
        Bitmap.createScaledBitmap(image.asAndroidBitmap(), width, height, true).asImageBitmap()

    @Suppress("DEPRECATION")
    actual fun encode(image: ImageBitmap, format: ImageFormat, quality: Int): ByteArray {
        val f = when (format) {
            ImageFormat.Png -> Bitmap.CompressFormat.PNG
            ImageFormat.Jpeg -> Bitmap.CompressFormat.JPEG
            ImageFormat.Webp -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        }
        return ByteArrayOutputStream().also { image.asAndroidBitmap().compress(f, quality, it) }.toByteArray()
    }

    actual fun create(width: Int, height: Int): ImageBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

    actual fun finish(image: ImageBitmap): ImageBitmap = image

    actual fun pixels(image: ImageBitmap): IntArray {
        val out = IntArray(image.width * image.height)
        image.asAndroidBitmap().getPixels(out, 0, image.width, 0, 0, image.width, image.height)
        return out
    }

    actual fun release(image: ImageBitmap) = image.asAndroidBitmap().recycle()

    actual fun drawImage(canvas: Canvas, image: ImageBitmap, dest: Rect, paint: Paint) {
        val p = paint.nativePaint
        p.isFilterBitmap = true
        p.isAntiAlias = true
        canvas.nativeCanvas.drawBitmap(image.asAndroidBitmap(), null, dest.native(), p)
    }

    actual fun drawImageShadow(canvas: Canvas, image: ImageBitmap, dest: Rect, color: Int, radius: Float) {
        val mask = image.asAndroidBitmap().extractAlpha()
        val s = dest.width / mask.width
        if (s > 0f) {
            val p = APaint(APaint.FILTER_BITMAP_FLAG).apply {
                this.color = color
                maskFilter = BlurMaskFilter(radius / s, BlurMaskFilter.Blur.NORMAL)
            }
            val c = canvas.nativeCanvas
            c.save()
            c.translate(dest.left, dest.top)
            c.scale(s, s)
            c.drawBitmap(mask, 0f, 0f, p)
            c.restore()
        }
        mask.recycle()
    }

    actual fun saveLayer(canvas: Canvas, alpha: Float, blend: String) {
        val paint = APaint().apply {
            this.alpha = (alpha * 255).roundToInt()
            if (Build.VERSION.SDK_INT >= 29) {
                blendMode = when (blend) {
                    "multiply" -> android.graphics.BlendMode.MULTIPLY
                    "screen" -> android.graphics.BlendMode.SCREEN
                    "overlay" -> android.graphics.BlendMode.OVERLAY
                    "darken" -> android.graphics.BlendMode.DARKEN
                    "lighten" -> android.graphics.BlendMode.LIGHTEN
                    else -> null
                }
            } else {
                xfermode = when (blend) {
                    "multiply" -> PorterDuff.Mode.MULTIPLY
                    "screen" -> PorterDuff.Mode.SCREEN
                    "overlay" -> PorterDuff.Mode.OVERLAY
                    "darken" -> PorterDuff.Mode.DARKEN
                    "lighten" -> PorterDuff.Mode.LIGHTEN
                    else -> null
                }?.let(::PorterDuffXfermode)
            }
        }
        canvas.nativeCanvas.saveLayer(null, paint)
    }

    actual fun drawRun(canvas: Canvas, run: TextRun, paint: Paint) {
        run as AndroidRun
        val p = paint.nativePaint
        p.typeface = run.paint.typeface
        p.textSize = run.paint.textSize
        p.letterSpacing = run.paint.letterSpacing
        p.isSubpixelText = true
        p.isLinearText = true
        canvas.nativeCanvas.drawText(run.text, 0f, 0f, p)
    }

    actual fun blur(paint: Paint, radius: Float) {
        paint.nativePaint.maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
    }

    actual fun loadFont(bytes: ByteArray): FontFace {
        val file = File.createTempFile("font", ".ttf", AndroidPlatform.instance.context.cacheDir)
        try {
            file.writeBytes(bytes)
            return AndroidFont(Typeface.createFromFile(file))
        } finally {
            file.delete()
        }
    }

    actual fun systemFont(family: String, weight: Int): FontFace {
        val base = when (family) {
            "Georgia", "Playfair Display" -> Typeface.SERIF
            "Courier New", "Space Mono" -> Typeface.MONOSPACE
            "Impact", "Bebas Neue" -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            "Pacifico" -> Typeface.create("cursive", Typeface.NORMAL)
            else -> Typeface.SANS_SERIF
        }
        val w = weight.coerceIn(1, 1000)
        return AndroidFont(
            if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, w, false)
            else Typeface.create(base, if (w >= 600) Typeface.BOLD else Typeface.NORMAL),
        )
    }
}
