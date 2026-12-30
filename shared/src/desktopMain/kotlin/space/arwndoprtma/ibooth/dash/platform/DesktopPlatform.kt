package space.arwndoprtma.ibooth.dash.platform

import com.sun.jna.platform.win32.Crypt32Util
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.BufferedInputStream
import java.io.File
import java.io.FileNotFoundException
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

internal val isWindows = System.getProperty("os.name").lowercase().contains("win")

private fun appDir(): File {
    System.getProperty("idash.dataDir")?.let { return File(it) }
    val home = System.getProperty("user.home")
    return when {
        isWindows -> File(System.getenv("LOCALAPPDATA") ?: "$home\\AppData\\Local", "iBoothDashData")
        System.getProperty("os.name").lowercase().contains("mac") -> File(home, "Library/Application Support/iBoothDash")
        else -> File(home, ".iboothdash")
    }
}

private fun File.writeAtomically(bytes: ByteArray) {
    parentFile.mkdirs()
    val tmp = File.createTempFile(name, ".tmp", parentFile)
    tmp.writeBytes(bytes)
    Files.move(tmp.toPath(), toPath(), StandardCopyOption.REPLACE_EXISTING)
}

class DesktopPlatform(private val dir: File = appDir()) : Platform {
    init { dir.mkdirs() }

    override val isDesktop = true
    override val store: KeyValueStore = DesktopStore(dir)
    /** Called when the browser-based security check finishes. */
    var onFocusRequest: () -> Unit = {}
    private var clip: Clip? = null
    private val audio = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "idash-audio").apply { isDaemon = true } }

    override fun readAsset(path: String): ByteArray =
        (javaClass.classLoader.getResourceAsStream(path) ?: throw FileNotFoundException(path)).use { it.readBytes() }

    override fun readCache(name: String): ByteArray? =
        runCatching { File(dir, "cache/$name").takeIf { it.exists() }?.readBytes() }.getOrNull()

    override fun writeCache(name: String, bytes: ByteArray?) {
        runCatching {
            val file = File(dir, "cache/$name")
            if (bytes == null) file.delete() else file.writeAtomically(bytes)
        }
    }

    override fun copyText(text: String) {
        runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
    }

    override fun openUrl(url: String) { browse(url) }

    internal fun browse(url: String): Boolean {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return false
        return runCatching { Desktop.getDesktop().browse(URI(url)); true }.getOrElse {
            isWindows && runCatching { ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start(); true }.getOrDefault(false)
        }
    }

    override val canShare = false
    override fun shareText(text: String) = Unit

    override fun playSound() = audio.execute {
        runCatching {
            val c = clip ?: AudioSystem.getAudioInputStream(BufferedInputStream(readAsset("idash/notif.wav").inputStream())).use { stream ->
                AudioSystem.getClip().also { it.open(stream); clip = it }
            }
            c.stop()
            c.framePosition = 0
            c.start()
        }
    }

    override fun releaseSound() = audio.execute { clip?.close(); clip = null }

    /** Handles Escape / Alt+Left. Returns true when a handler consumed it. */
    fun back(): Boolean {
        val entry = backEntries.asReversed().filter { it.enabled }.maxByOrNull { it.priority } ?: return false
        entry.action()
        return true
    }

    companion object {
        lateinit var instance: DesktopPlatform
            private set

        fun install(): DesktopPlatform {
            if (!::instance.isInitialized) instance = DesktopPlatform()
            Host.platform = instance
            return instance
        }
    }
}

/**
 * Settings live in a properties file. On Windows the session is encrypted with DPAPI,
 * tied to the signed-in Windows user. Other desktop systems keep it in memory only.
 */
internal class DesktopStore(dir: File) : KeyValueStore {
    private val file = File(dir, "settings.properties")
    private val secretFile = File(dir, "session.bin")
    private val props = Properties().apply { runCatching { if (file.exists()) file.reader().use(::load) } }
    @Volatile private var memorySecret: String? = null

    @Synchronized override fun getString(key: String): String? = props.getProperty(key)

    @Synchronized override fun putString(key: String, value: String?) {
        if (props.getProperty(key) == value) return
        if (value == null) props.remove(key) else props.setProperty(key, value)
        runCatching {
            val out = java.io.StringWriter().also { props.store(it, null) }
            file.writeAtomically(out.toString().encodeToByteArray())
        }
    }

    override fun getBoolean(key: String, default: Boolean) = getString(key)?.toBooleanStrictOrNull() ?: default
    override fun putBoolean(key: String, value: Boolean) = putString(key, value.toString())

    override fun readSecret(): String? {
        if (!isWindows) return memorySecret
        if (!secretFile.exists()) return memorySecret
        return runCatching { Crypt32Util.cryptUnprotectData(secretFile.readBytes()).decodeToString() }.getOrElse {
            secretFile.delete()
            null
        }
    }

    override fun writeSecret(value: String?) {
        memorySecret = value
        if (!isWindows) return
        if (value == null) secretFile.delete()
        else runCatching { secretFile.writeAtomically(Crypt32Util.cryptProtectData(value.encodeToByteArray())) }
    }
}
