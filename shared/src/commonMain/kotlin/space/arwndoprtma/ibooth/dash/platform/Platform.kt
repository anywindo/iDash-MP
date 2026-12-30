package space.arwndoprtma.ibooth.dash.platform

import space.arwndoprtma.ibooth.dash.ui.Strings
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineDispatcher

/** An image chosen by the user; decoded lazily at the requested size. */
fun interface PickedImage {
    suspend fun decode(maxDim: Int): ImageBitmap
}

interface Platform {
    val isDesktop: Boolean
    val store: KeyValueStore
    fun readAsset(path: String): ByteArray
    fun readCache(name: String): ByteArray?
    fun writeCache(name: String, bytes: ByteArray?)
    fun copyText(text: String)
    fun openUrl(url: String)
    val canShare: Boolean
    fun shareText(text: String)
    fun playSound()
    fun releaseSound()
}

object Host {
    private lateinit var installed: Platform
    var platform: Platform
        get() = installed
        set(value) {
            installed = value
            Strings.assetReader = { value.readAsset(it).decodeToString() }
        }
}

val LocalPlatform = staticCompositionLocalOf<Platform> { Host.platform }

fun readAssetText(path: String) = Host.platform.readAsset(path).decodeToString()

expect val ioDispatcher: CoroutineDispatcher

/** Returns a launcher that lets the user pick a PNG, WebP, or JPEG image. */
@Composable
expect fun rememberImagePicker(onPicked: (PickedImage) -> Unit): () -> Unit

/** Returns a launcher (file name, contents) that saves a text file where the user chooses. */
@Composable
expect fun rememberFileSaver(mime: String, onResult: (Result<Unit>) -> Unit): (String, ByteArray) -> Unit

/** Handles the system back action. A higher [priority] wins on desktop. */
@Composable
expect fun BackHandler(enabled: Boolean = true, priority: Int = 0, onBack: () -> Unit)

const val CAPTCHA_MISSING = "page-missing"
const val CAPTCHA_NO_BROWSER = "no-browser"

/** Cloudflare Turnstile challenge shown before authentication. */
@Composable
expect fun Captcha(onToken: (String?) -> Unit, onError: (String) -> Unit)

@Composable
expect fun WithScrollbar(state: LazyListState, content: @Composable () -> Unit)
