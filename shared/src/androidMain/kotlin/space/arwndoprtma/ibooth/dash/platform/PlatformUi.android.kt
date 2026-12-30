package space.arwndoprtma.ibooth.dash.platform

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.withContext
import space.arwndoprtma.ibooth.dash.AppConfig
import space.arwndoprtma.ibooth.dash.data.ImageException
import space.arwndoprtma.ibooth.dash.graphics.Gfx
import space.arwndoprtma.ibooth.dash.ui.LocalDark
import space.arwndoprtma.ibooth.dash.ui.LocalStrings
import space.arwndoprtma.ibooth.dash.ui.WEB_DASH_URL
import kotlin.math.roundToInt

/** Lets pending file saves survive activity recreation on rotation. */
private var pendingSave: ByteArray? = null

@Composable
actual fun rememberImagePicker(onPicked: (PickedImage) -> Unit): () -> Unit {
    val callback by rememberUpdatedState(onPicked)
    val context = LocalContext.current.applicationContext
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { callback(PickedImage { maxDim -> fromUri(context, it, maxDim) }) }
    }
    return { launcher.launch(arrayOf("image/png", "image/webp", "image/jpeg")) }
}

private suspend fun fromUri(context: Context, uri: Uri, maxDim: Int): ImageBitmap = withContext(ioDispatcher) {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val scale = maxDim.toFloat() / maxOf(w, h)
            if (scale < 1f) decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
        }.asImageBitmap()
    } else {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw ImageException("Unreadable image")
        val image = Gfx.decode(bytes, maxDim)
        val orientation = runCatching { ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
        val degrees = when (orientation) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
        if (degrees == 0f) image
        else {
            val b = image.asAndroidBitmap()
            Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(degrees) }, true).asImageBitmap()
        }
    }
}

@Composable
actual fun rememberFileSaver(mime: String, onResult: (Result<Unit>) -> Unit): (String, ByteArray) -> Unit {
    val callback by rememberUpdatedState(onResult)
    val context = LocalContext.current
    val contract = remember(mime) { ActivityResultContracts.CreateDocument(mime) }
    val launcher = rememberLauncherForActivityResult(contract) { uri ->
        val bytes = pendingSave
        pendingSave = null
        if (uri != null && bytes != null) callback(runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) } })
    }
    return { name, bytes -> pendingSave = bytes; launcher.launch(name) }
}

@Composable
actual fun BackHandler(enabled: Boolean, priority: Int, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

@Composable
actual fun WithScrollbar(state: LazyListState, content: @Composable () -> Unit) = content()

private class TurnstileBridge(val onToken: (String?) -> Unit, val onError: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun success(token: String) { main.post { onToken(token) } }

    @JavascriptInterface
    fun expired() { main.post { onToken(null) } }

    @JavascriptInterface
    fun failed(code: String) { main.post { onError(code) } }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun Captcha(onToken: (String?) -> Unit, onError: (String) -> Unit) {
    val token by rememberUpdatedState(onToken)
    val failure by rememberUpdatedState(onError)
    val theme = if (LocalDark.current) "dark" else "light"
    val language = LocalStrings.current.language
    Box(Modifier.fillMaxWidth().height(72.dp)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(Color.TRANSPARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    addJavascriptInterface(TurnstileBridge({ token(it) }, { failure(it) }), "Bridge")
                    val html = """
                        <!doctype html><html><head>
                        <meta name="viewport" content="width=device-width, initial-scale=1">
                        <style>html,body{margin:0;padding:0;background:transparent}</style>
                        <script>
                        function ready(){turnstile.render('#w',{sitekey:'${AppConfig.TURNSTILE_SITE_KEY}',theme:'$theme',language:'$language',size:'flexible',
                          callback:function(t){Bridge.success(t)},'expired-callback':function(){Bridge.expired()},
                          'error-callback':function(c){Bridge.failed(String(c))}})}
                        </script>
                        <script src="https://challenges.cloudflare.com/turnstile/v0/api.js?onload=ready&render=explicit" async defer onerror="Bridge.failed('network')"></script>
                        </head><body><div id="w"></div></body></html>
                    """.trimIndent()
                    loadDataWithBaseURL("$WEB_DASH_URL/", html, "text/html", "utf-8", null)
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
