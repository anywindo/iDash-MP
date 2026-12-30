package space.arwndoprtma.ibooth.dash.data

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.isSuccess
import kotlinx.coroutines.withContext
import space.arwndoprtma.ibooth.dash.graphics.Gfx
import space.arwndoprtma.ibooth.dash.graphics.ImageFormat
import space.arwndoprtma.ibooth.dash.platform.Host
import space.arwndoprtma.ibooth.dash.platform.ioDispatcher
import kotlin.io.encoding.Base64
import kotlin.math.abs
import kotlin.math.roundToInt

class ImageException(message: String) : Exception(message)

object Images {
    private val http by lazy {
        HttpClient {
            expectSuccess = false
            install(HttpTimeout) { connectTimeoutMillis = 15_000; socketTimeoutMillis = 60_000 }
        }
    }
    private val lenientBase64 = Base64.Default.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)

    suspend fun download(url: String, userAgent: String? = null): ByteArray {
        val res = http.get(url) { if (userAgent != null) header("User-Agent", userAgent) }
        if (!res.status.isSuccess()) throw ImageException("HTTP ${res.status.value}")
        return res.bodyAsBytes()
    }

    fun decodeDataUrl(src: String): ByteArray {
        val body = src.substringAfter(',').filterNot(Char::isWhitespace).replace('-', '+').replace('_', '/')
        return lenientBase64.decode(body)
    }

    fun decode(bytes: ByteArray, maxDim: Int = 4096): ImageBitmap = Gfx.decode(bytes, maxDim)

    suspend fun load(src: String, maxDim: Int = 4096): ImageBitmap = withContext(ioDispatcher) {
        val bytes = when {
            src.startsWith("data:") -> decodeDataUrl(src)
            src.startsWith("http://") || src.startsWith("https://") -> download(src)
            src.startsWith("/") -> Host.platform.readAsset("media$src")
            else -> throw ImageException("Unsupported image source")
        }
        decode(bytes, maxDim)
    }

    fun fit(bitmap: ImageBitmap, maxDim: Int): ImageBitmap {
        val scale = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
        if (scale >= 1f) return bitmap
        return Gfx.scale(bitmap, (bitmap.width * scale).roundToInt().coerceAtLeast(1), (bitmap.height * scale).roundToInt().coerceAtLeast(1))
    }

    fun dataUrl(mime: String, bytes: ByteArray) = "data:$mime;base64,${Base64.encode(bytes)}"

    /** Mirrors the dashboard's compressToTransparentWebp. */
    fun toWebp(source: ImageBitmap, maxBytes: Int = 2 * 1024 * 1024): Pair<String, ImageBitmap> {
        var bitmap = source
        var quality = 90
        var bytes = Gfx.encode(bitmap, ImageFormat.Webp, quality)
        var attempt = 1
        while (bytes.size > maxBytes && attempt < 12) {
            if (quality > 50) quality -= 15
            else bitmap = Gfx.scale(bitmap, (bitmap.width * 0.8f).roundToInt().coerceAtLeast(1), (bitmap.height * 0.8f).roundToInt().coerceAtLeast(1))
            bytes = Gfx.encode(bitmap, ImageFormat.Webp, quality)
            attempt++
        }
        return dataUrl("image/webp", bytes) to bitmap
    }

    /** Pixels of [image] stretched to exactly width x height. */
    fun stretchedPixels(image: ImageBitmap, width: Int, height: Int): IntArray {
        val target = Gfx.create(width, height)
        Gfx.drawImage(Canvas(target), image, Rect(0f, 0f, width.toFloat(), height.toFloat()), Paint())
        return Gfx.pixels(target).also { Gfx.release(target) }
    }

    fun branding(source: ImageBitmap, background: Boolean): String {
        val bitmap = fit(source, if (background) 1280 else 400)
        if (!background) return dataUrl("image/png", Gfx.encode(bitmap, ImageFormat.Png, 100))
        val opaque = Gfx.create(bitmap.width, bitmap.height)
        val bounds = Rect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
        Canvas(opaque).apply {
            drawRect(bounds, Paint().apply { color = Color.Black })
            Gfx.drawImage(this, bitmap, bounds, Paint())
        }
        return dataUrl("image/jpeg", Gfx.encode(opaque, ImageFormat.Jpeg, 78))
    }
}

