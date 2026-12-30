package space.arwndoprtma.ibooth.dash.bridge

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.posix.memcpy

/** Detects slots in premultiplied RGBA pixels, the layout Core Graphics produces. */
@OptIn(ExperimentalForeignApi::class)
fun EditorBridge.detectSlots(rgba: NSData, width: Int, height: Int, done: (String) -> Unit) {
    val count = width * height
    if (rgba.bytes == null || count <= 0 || rgba.length.toLong() < count * 4L) {
        return detectSlots(ByteArray(0), width, height, done)
    }
    val bytes = ByteArray(count * 4)
    bytes.usePinned { memcpy(it.addressOf(0), rgba.bytes, (count * 4).toULong()) }
    detectSlots(bytes, width, height, done)
}
