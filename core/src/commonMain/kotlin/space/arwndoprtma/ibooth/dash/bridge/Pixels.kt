package space.arwndoprtma.ibooth.dash.bridge

/** Detects slots in premultiplied RGBA pixels. */
fun EditorBridge.detectSlots(rgba: ByteArray, width: Int, height: Int, done: (String) -> Unit) {
    val count = width * height
    if (count <= 0 || rgba.size < count * 4) return detect(IntArray(maxOf(0, count)), width, height, done)
    val px = IntArray(count)
    for (i in 0 until count) {
        val o = i * 4
        val a = rgba[o + 3].toInt() and 0xFF
        fun ch(k: Int): Int {
            val v = rgba[o + k].toInt() and 0xFF
            return if (a == 0 || a == 255) v else minOf(255, v * 255 / a)
        }
        px[i] = (a shl 24) or (ch(0) shl 16) or (ch(1) shl 8) or ch(2)
    }
    detect(px, width, height, done)
}
