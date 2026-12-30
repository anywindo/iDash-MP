package space.arwndoprtma.ibooth.dash.bridge

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.FileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.system.exitProcess
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import space.arwndoprtma.ibooth.dash.platform.KeyValueStore

/**
 * Runs the core as a child process of the WinUI app on Windows ARM64, where Kotlin/Native
 * has no target. The core stays out of the app's process because the JVM's exception
 * handler on Windows ARM64 treats routine COM exceptions as fatal.
 *
 * Frames travel over stdin and stdout as a 4-byte big-endian length followed by a payload.
 * Mirrors the C ABI in mingwX64Main, and every entry point is serialized onto one thread.
 */
object JvmHost {
    // Host to core.
    private const val REQUEST = 0
    private const val STORE_REPLY = 1

    // Core to host.
    private const val RESPONSE = 0
    private const val FAILURE = 1
    private const val STORE = 2
    private const val EVENT = 3

    private const val STORE_GET_STRING = 0
    private const val STORE_PUT_STRING = 1
    private const val STORE_GET_BOOLEAN = 2
    private const val STORE_PUT_BOOLEAN = 3
    private const val STORE_READ_SECRET = 4
    private const val STORE_WRITE_SECRET = 5
    private const val STORE_ASSET = 6

    private const val EVENT_SESSION = 0
    private const val EVENT_CHANGE = 1
    private const val EVENT_NOTICE = 2
    private const val EVENT_DONE = 3

    private val input = DataInputStream(BufferedInputStream(FileInputStream(FileDescriptor.`in`), 1 shl 16))
    private val output = DataOutputStream(BufferedOutputStream(FileOutputStream(FileDescriptor.out), 1 shl 16))

    private val dispatcher = Executors.newSingleThreadExecutor { task ->
        Thread(task, "IDashCore").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val requests = Executors.newSingleThreadExecutor { task ->
        Thread(task, "IDashRequests").apply { isDaemon = true }
    }
    private val storeReplies = ConcurrentHashMap<Long, CompletableFuture<String?>>()
    private val nextStore = AtomicLong()

    private var core: CoreBridge? = null
    private val editors = HashMap<Long, EditorBridge>()
    private var nextEditor = 1L

    private fun DataOutputStream.str(value: String?) {
        if (value == null) return writeInt(-1)
        val bytes = value.encodeToByteArray()
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.str(): String? {
        val size = readInt()
        if (size < 0) return null
        return ByteArray(size).also(::readFully).decodeToString()
    }

    private fun DataInputStream.text() = str().orEmpty()

    private fun send(kind: Int, id: Long, body: DataOutputStream.() -> Unit = {}) {
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).apply {
            writeByte(kind)
            writeLong(id)
            body()
        }
        synchronized(output) {
            output.writeInt(buffer.size())
            buffer.writeTo(output)
            output.flush()
        }
    }

    private fun store(op: Int, key: String?, value: String? = null): String? {
        val id = nextStore.incrementAndGet()
        val reply = CompletableFuture<String?>()
        storeReplies[id] = reply
        send(STORE, id) { writeByte(op); str(key); str(value) }
        return reply.get()
    }

    private fun event(kind: Int, id: Long, first: String?, second: String? = null) =
        send(EVENT, id) { writeByte(kind); str(first); str(second) }

    private fun done(token: Long, first: String?, second: String? = null) = event(EVENT_DONE, token, first, second)

    private object Store : KeyValueStore {
        override fun getString(key: String): String? = store(STORE_GET_STRING, key)
        override fun putString(key: String, value: String?) { store(STORE_PUT_STRING, key, value) }
        override fun getBoolean(key: String, default: Boolean): Boolean =
            store(STORE_GET_BOOLEAN, key)?.toBooleanStrictOrNull() ?: default
        override fun putBoolean(key: String, value: Boolean) { store(STORE_PUT_BOOLEAN, key, value.toString()) }
        override fun readSecret(): String? = store(STORE_READ_SECRET, null)
        override fun writeSecret(value: String?) { store(STORE_WRITE_SECRET, null, value) }
    }

    private fun <T> onCore(block: () -> T): T = runBlocking(dispatcher) { block() }

    @JvmStatic
    fun main(args: Array<String>) {
        // Keep stray library output off the protocol stream.
        System.setOut(System.err)
        try {
            while (true) {
                val frame = DataInputStream(ByteArrayInputStream(ByteArray(input.readInt()).also(input::readFully)))
                val kind = frame.readUnsignedByte()
                val id = frame.readLong()
                when (kind) {
                    STORE_REPLY -> storeReplies.remove(id)?.complete(frame.str())
                    REQUEST -> requests.execute {
                        try {
                            val result = ByteArrayOutputStream()
                            handle(frame, DataOutputStream(result))
                            send(RESPONSE, id) { result.writeTo(this) }
                        } catch (e: Throwable) {
                            send(FAILURE, id) { str(e.toString()) }
                        }
                    }
                }
            }
        } catch (_: EOFException) {
            // The host closed the pipe.
        } finally {
            exitProcess(0)
        }
    }

    private fun handle(a: DataInputStream, out: DataOutputStream) {
        when (val op = a.readUnsignedByte()) {
            0 -> onCore {
                core?.close()
                editors.clear()
                core = CoreBridge(Store, { path -> store(STORE_ASSET, path).orEmpty().ifEmpty { "{}" } }, dispatcher)
            }
            1 -> onCore {
                core?.observe(
                    { user -> event(EVENT_SESSION, 0, user) },
                    { table -> event(EVENT_CHANGE, 0, table) },
                )
            }
            2 -> {
                val method = a.text(); val body = a.text().ifEmpty { "{}" }; val token = a.readLong()
                onCore {
                    val core = core
                    if (core == null) done(token, null, "Core is not open")
                    else core.call(method, body) { result, error -> done(token, result, error) }
                }
            }
            3 -> out.str(onCore { core?.voucherCode() })
            4 -> out.writeInt(cssColor(a.text(), a.readInt()))
            5 -> {
                val scope = a.text().ifEmpty { "local" }
                out.writeLong(onCore {
                    val core = core ?: return@onCore 0L
                    val id = nextEditor++
                    editors[id] = core.makeEditor(scope)
                    id
                })
            }
            6 -> { val id = a.readLong(); onCore { editors.remove(id)?.onNotice = null } }
            7 -> {
                val id = a.readLong(); val enabled = a.readBoolean()
                onCore { editors[id]?.onNotice = if (enabled) { message -> event(EVENT_NOTICE, id, message) } else null }
            }
            8 -> {
                val id = a.readLong(); val templateId = a.str(); val token = a.readLong()
                onCore {
                    val editor = editors[id]
                    if (editor == null) done(token, "Editor is closed")
                    else editor.load(templateId) { error -> done(token, error) }
                }
            }
            9 -> { val id = a.readLong(); out.str(onCore { editors[id]?.snapshot() }) }
            10 -> {
                val id = a.readLong(); val command = a.text(); val body = a.text().ifEmpty { "{}" }
                onCore { editors[id]?.perform(command, body) }
            }
            11 -> { val id = a.readLong(); val src = a.text(); out.str(onCore { editors[id]?.intern(src) }) }
            12 -> { val id = a.readLong(); val src = a.text(); out.str(onCore { editors[id]?.resolve(src) }) }
            13 -> {
                val id = a.readLong(); val x = a.readDouble(); val y = a.readDouble(); val slop = a.readDouble()
                out.str(onCore { editors[id]?.hit(x, y, slop) })
            }
            14 -> { val id = a.readLong(); val layer = a.text(); onCore { editors[id]?.beginDrag(layer) } }
            15 -> {
                val id = a.readLong(); val mode = a.text()
                val x = a.readDouble(); val y = a.readDouble(); val threshold = a.readDouble()
                onCore { editors[id]?.drag(mode, x, y, threshold) }
            }
            16 -> { val id = a.readLong(); onCore { editors[id]?.endDrag() } }
            17 -> {
                val id = a.readLong(); val baked = a.str(); val token = a.readLong()
                onCore {
                    val editor = editors[id]
                    if (editor == null) done(token, "Editor is closed")
                    else editor.save(baked) { error -> done(token, error) }
                }
            }
            18 -> {
                val id = a.readLong(); val token = a.readLong()
                onCore {
                    val editor = editors[id]
                    if (editor == null) done(token, null, "Editor is closed")
                    else editor.syncDevices { message, error -> done(token, message, error) }
                }
            }
            19 -> {
                val id = a.readLong()
                val rgba = ByteArray(a.readInt()).also(a::readFully)
                val width = a.readInt(); val height = a.readInt(); val token = a.readLong()
                onCore {
                    val editor = editors[id]
                    if (editor == null) done(token, "{}")
                    else editor.detectSlots(rgba, width, height) { json -> done(token, json) }
                }
            }
            20 -> {
                val id = a.readLong(); val width = a.readInt(); val height = a.readInt(); val token = a.readLong()
                onCore {
                    val editor = editors[id]
                    if (editor == null) done(token, "{}")
                    else editor.detectNone(width, height) { json -> done(token, json) }
                }
            }
            21, 22 -> {
                val id = a.readLong(); val width = a.readInt(); val height = a.readInt()
                val size = onCore {
                    editors[id]?.let { if (op == 21) it.framePreset(width, height) else it.wizardSize(width, height) }
                }
                out.writeInt(size?.get(0) ?: 0)
                out.writeInt(size?.get(1) ?: 0)
            }
            else -> error("Unknown core operation $op")
        }
    }
}
