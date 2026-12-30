package space.arwndoprtma.ibooth.dash.graphics

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint

enum class ImageFormat { Png, Jpeg, Webp }

/** A single line of text laid out with a platform font. */
interface TextRun {
    val width: Float
}

interface FontFace {
    /** Distance from the top of a line to the baseline, as a positive number. */
    fun ascent(size: Float): Float
    /** [spacing] is extra advance per glyph in pixels. */
    fun layout(text: String, size: Float, spacing: Float): TextRun
}

expect object Gfx {
    fun decode(bytes: ByteArray, maxDim: Int): ImageBitmap
    fun scale(image: ImageBitmap, width: Int, height: Int): ImageBitmap
    fun encode(image: ImageBitmap, format: ImageFormat, quality: Int): ByteArray
    fun create(width: Int, height: Int): ImageBitmap
    /** Marks an offscreen image as finished so it can be displayed. */
    fun finish(image: ImageBitmap): ImageBitmap
    fun pixels(image: ImageBitmap): IntArray
    fun release(image: ImageBitmap)
    fun drawImage(canvas: Canvas, image: ImageBitmap, dest: Rect, paint: Paint)
    /** Draws the image's alpha silhouette in [color], blurred. */
    fun drawImageShadow(canvas: Canvas, image: ImageBitmap, dest: Rect, color: Int, radius: Float)
    fun saveLayer(canvas: Canvas, alpha: Float, blend: String)
    fun drawRun(canvas: Canvas, run: TextRun, paint: Paint)
    /** Applies a blur in the units of android.graphics.BlurMaskFilter. */
    fun blur(paint: Paint, radius: Float)
    fun loadFont(bytes: ByteArray): FontFace
    fun systemFont(family: String, weight: Int): FontFace
}
