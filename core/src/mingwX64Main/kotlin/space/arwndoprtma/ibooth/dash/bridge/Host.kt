package space.arwndoprtma.ibooth.dash.bridge

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cstr
import kotlinx.cinterop.free
import kotlinx.cinterop.get
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.pointed
import kotlinx.cinterop.set
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.runBlocking
import platform.posix.memcpy
import space.arwndoprtma.ibooth.dash.platform.KeyValueStore
import kotlin.experimental.ExperimentalNativeApi

/**
 * C ABI for the WinUI host. Every entry point is serialized onto one thread.
 * Strings returned directly stay valid until the next call that returns a string.
 * Strings passed into a callback stay valid only for that callback.
 */
@OptIn(ExperimentalForeignApi::class, DelicateCoroutinesApi::class)
private object Host {
    val dispatcher = newSingleThreadContext("IDashCore")
    var core: CoreBridge? = null
    val editors = HashMap<Long, EditorBridge>()
    var nextEditor = 1L
    var held: CPointer<ByteVar>? = null

    fun hold(value: String?): CPointer<ByteVar>? {
        held?.let { nativeHeap.free(it) }
        held = null
        if (value == null) return null
        val bytes = value.encodeToByteArray()
        val ptr = nativeHeap.allocArray<ByteVar>(bytes.size + 1)
        bytes.forEachIndexed { index, byte -> ptr[index] = byte }
        ptr[bytes.size] = 0
        held = ptr
        return ptr
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun CPointer<ByteVar>?.text(): String = this?.toKString().orEmpty()

@OptIn(ExperimentalForeignApi::class)
private inline fun withUtf8(value: String?, block: (CPointer<ByteVar>?) -> Unit) {
    if (value == null) block(null) else memScoped { block(value.cstr.ptr) }
}

@OptIn(ExperimentalForeignApi::class)
private class NativeStore(
    private val getString: CPointer<CFunction<(CPointer<ByteVar>?) -> CPointer<ByteVar>?>>,
    private val putString: CPointer<CFunction<(CPointer<ByteVar>?, CPointer<ByteVar>?) -> Unit>>,
    private val getBoolean: CPointer<CFunction<(CPointer<ByteVar>?, Int) -> Int>>,
    private val putBoolean: CPointer<CFunction<(CPointer<ByteVar>?, Int) -> Unit>>,
    private val readSecret: CPointer<CFunction<() -> CPointer<ByteVar>?>>,
    private val writeSecret: CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>,
) : KeyValueStore {
    override fun getString(key: String): String? {
        var result: String? = null
        withUtf8(key) { result = getString(it)?.toKString() }
        return result
    }

    override fun putString(key: String, value: String?) {
        withUtf8(key) { keyPtr -> withUtf8(value) { valuePtr -> putString(keyPtr, valuePtr) } }
    }

    override fun getBoolean(key: String, default: Boolean): Boolean {
        var result = default
        withUtf8(key) { result = getBoolean(it, if (default) 1 else 0) != 0 }
        return result
    }

    override fun putBoolean(key: String, value: Boolean) {
        withUtf8(key) { putBoolean(it, if (value) 1 else 0) }
    }

    override fun readSecret(): String? = readSecret.invoke()?.toKString()

    override fun writeSecret(value: String?) = withUtf8(value) { writeSecret(it) }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_open")
fun idashOpen(
    getString: CPointer<CFunction<(CPointer<ByteVar>?) -> CPointer<ByteVar>?>>,
    putString: CPointer<CFunction<(CPointer<ByteVar>?, CPointer<ByteVar>?) -> Unit>>,
    getBoolean: CPointer<CFunction<(CPointer<ByteVar>?, Int) -> Int>>,
    putBoolean: CPointer<CFunction<(CPointer<ByteVar>?, Int) -> Unit>>,
    readSecret: CPointer<CFunction<() -> CPointer<ByteVar>?>>,
    writeSecret: CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>,
    readAsset: CPointer<CFunction<(CPointer<ByteVar>?) -> CPointer<ByteVar>?>>,
) {
    runBlocking(Host.dispatcher) {
        Host.core?.close()
        Host.editors.clear()
        val store = NativeStore(getString, putString, getBoolean, putBoolean, readSecret, writeSecret)
        Host.core = CoreBridge(store, { path ->
            var text = ""
            withUtf8(path) { text = readAsset(it)?.toKString().orEmpty() }
            text.ifEmpty { "{}" }
        }, Host.dispatcher)
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_observe")
fun idashObserve(
    onSession: CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>,
    onChange: CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>,
) {
    runBlocking(Host.dispatcher) {
        Host.core?.observe(
            { user -> withUtf8(user) { onSession(it) } },
            { table -> withUtf8(table) { onChange(it) } },
        )
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_call")
fun idashCall(
    method: CPointer<ByteVar>?,
    args: CPointer<ByteVar>?,
    done: CPointer<CFunction<(CPointer<ByteVar>?, CPointer<ByteVar>?) -> Unit>>,
) {
    val name = method.text()
    val body = args.text().ifEmpty { "{}" }
    runBlocking(Host.dispatcher) {
        val core = Host.core
        if (core == null) {
            withUtf8("Core is not open") { done(null, it) }
        } else {
            core.call(name, body) { result, error ->
                withUtf8(result) { resultPtr -> withUtf8(error) { errorPtr -> done(resultPtr, errorPtr) } }
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_voucher_code")
fun idashVoucherCode(): CPointer<ByteVar>? = runBlocking(Host.dispatcher) { Host.hold(Host.core?.voucherCode()) }

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_css_color")
fun idashCssColor(css: CPointer<ByteVar>?, fallback: Int): Int = cssColor(css.text(), fallback)

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_open")
fun idashEditorOpen(scope: CPointer<ByteVar>?): Long = runBlocking(Host.dispatcher) {
    val core = Host.core ?: return@runBlocking 0L
    val id = Host.nextEditor++
    Host.editors[id] = core.makeEditor(scope.text().ifEmpty { "local" })
    id
}

@OptIn(ExperimentalNativeApi::class)
@CName("idash_editor_close")
fun idashEditorClose(id: Long) {
    runBlocking(Host.dispatcher) { Host.editors.remove(id)?.onNotice = null }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_notice")
fun idashEditorNotice(id: Long, notice: CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>?) {
    runBlocking(Host.dispatcher) {
        Host.editors[id]?.onNotice = notice?.let { callback ->
            { message -> withUtf8(message) { callback(it) } }
        }
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_load")
fun idashEditorLoad(id: Long, templateId: CPointer<ByteVar>?, done: CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>) {
    val wanted = templateId?.toKString()
    runBlocking(Host.dispatcher) {
        val editor = Host.editors[id]
        if (editor == null) withUtf8("Editor is closed") { done(it) }
        else editor.load(wanted) { error -> withUtf8(error) { done(it) } }
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_snapshot")
fun idashEditorSnapshot(id: Long): CPointer<ByteVar>? = runBlocking(Host.dispatcher) { Host.hold(Host.editors[id]?.snapshot()) }

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_perform")
fun idashEditorPerform(id: Long, command: CPointer<ByteVar>?, args: CPointer<ByteVar>?) {
    val name = command.text()
    val body = args.text().ifEmpty { "{}" }
    runBlocking(Host.dispatcher) { Host.editors[id]?.perform(name, body) }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_intern")
fun idashEditorIntern(id: Long, src: CPointer<ByteVar>?): CPointer<ByteVar>? {
    val text = src.text()
    return runBlocking(Host.dispatcher) { Host.hold(Host.editors[id]?.intern(text)) }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_resolve")
fun idashEditorResolve(id: Long, src: CPointer<ByteVar>?): CPointer<ByteVar>? {
    val text = src.text()
    return runBlocking(Host.dispatcher) { Host.hold(Host.editors[id]?.resolve(text)) }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_hit")
fun idashEditorHit(id: Long, x: Double, y: Double, slop: Double): CPointer<ByteVar>? =
    runBlocking(Host.dispatcher) { Host.hold(Host.editors[id]?.hit(x, y, slop)) }

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_begin_drag")
fun idashEditorBeginDrag(id: Long, layer: CPointer<ByteVar>?) {
    val name = layer.text()
    runBlocking(Host.dispatcher) { Host.editors[id]?.beginDrag(name) }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_drag")
fun idashEditorDrag(id: Long, mode: CPointer<ByteVar>?, x: Double, y: Double, threshold: Double) {
    val name = mode.text()
    runBlocking(Host.dispatcher) { Host.editors[id]?.drag(name, x, y, threshold) }
}

@OptIn(ExperimentalNativeApi::class)
@CName("idash_editor_end_drag")
fun idashEditorEndDrag(id: Long) {
    runBlocking(Host.dispatcher) { Host.editors[id]?.endDrag() }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_save")
fun idashEditorSave(id: Long, baked: CPointer<ByteVar>?, done: CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>) {
    val image = baked?.toKString()
    runBlocking(Host.dispatcher) {
        val editor = Host.editors[id]
        if (editor == null) withUtf8("Editor is closed") { done(it) }
        else editor.save(image) { error -> withUtf8(error) { done(it) } }
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_sync")
fun idashEditorSync(id: Long, done: CPointer<CFunction<(CPointer<ByteVar>?, CPointer<ByteVar>?) -> Unit>>) {
    runBlocking(Host.dispatcher) {
        val editor = Host.editors[id]
        if (editor == null) withUtf8("Editor is closed") { done(null, it) }
        else editor.syncDevices { message, error ->
            withUtf8(message) { messagePtr -> withUtf8(error) { errorPtr -> done(messagePtr, errorPtr) } }
        }
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_detect")
fun idashEditorDetect(
    id: Long,
    rgba: CPointer<UByteVar>?,
    length: Int,
    width: Int,
    height: Int,
    done: CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>,
) {
    val bytes = if (rgba == null || length <= 0) ByteArray(0) else ByteArray(length).also { out ->
        out.usePinned { memcpy(it.addressOf(0), rgba, length.toULong()) }
    }
    runBlocking(Host.dispatcher) {
        val editor = Host.editors[id]
        if (editor == null) withUtf8("{}") { done(it) }
        else editor.detectSlots(bytes, width, height) { json -> withUtf8(json) { done(it) } }
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_detect_none")
fun idashEditorDetectNone(id: Long, width: Int, height: Int, done: CPointer<CFunction<(CPointer<ByteVar>?) -> Unit>>) {
    runBlocking(Host.dispatcher) {
        val editor = Host.editors[id]
        if (editor == null) withUtf8("{}") { done(it) }
        else editor.detectNone(width, height) { json -> withUtf8(json) { done(it) } }
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_frame_preset")
fun idashEditorFramePreset(id: Long, width: Int, height: Int, outWidth: CPointer<IntVar>?, outHeight: CPointer<IntVar>?) {
    runBlocking(Host.dispatcher) {
        val size = Host.editors[id]?.framePreset(width, height) ?: return@runBlocking
        if (outWidth != null) outWidth.pointed.value = size[0]
        if (outHeight != null) outHeight.pointed.value = size[1]
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("idash_editor_wizard_size")
fun idashEditorWizardSize(id: Long, width: Int, height: Int, outWidth: CPointer<IntVar>?, outHeight: CPointer<IntVar>?) {
    runBlocking(Host.dispatcher) {
        val size = Host.editors[id]?.wizardSize(width, height) ?: return@runBlocking
        if (outWidth != null) outWidth.pointed.value = size[0]
        if (outHeight != null) outHeight.pointed.value = size[1]
    }
}
