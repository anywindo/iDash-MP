package space.arwndoprtma.ibooth.dash.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

class AndroidPlatform private constructor(val context: Context) : Platform {
    override val isDesktop = false
    override val store: KeyValueStore = AndroidStore(context)
    private var player: MediaPlayer? = null

    override fun readAsset(path: String): ByteArray = context.assets.open(path).use { it.readBytes() }

    private fun cacheFile(name: String) = File(context.cacheDir, name)

    override fun readCache(name: String): ByteArray? = runCatching { cacheFile(name).takeIf { it.exists() }?.readBytes() }.getOrNull()

    override fun writeCache(name: String, bytes: ByteArray?) {
        runCatching {
            val file = cacheFile(name)
            if (bytes == null) { file.delete(); return }
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeBytes(bytes)
            tmp.renameTo(file)
        }
    }

    override fun copyText(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("iBooth", text))
    }

    override fun openUrl(url: String) {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override val canShare = true

    override fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override fun playSound() {
        runCatching {
            val p = player ?: MediaPlayer().also { mp ->
                context.assets.openFd("media/notif.mp3").use { fd ->
                    mp.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                    )
                    mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
                mp.prepare()
                player = mp
            }
            p.seekTo(0)
            p.start()
        }
    }

    override fun releaseSound() {
        player?.release()
        player = null
    }

    companion object {
        lateinit var instance: AndroidPlatform
            private set

        fun install(context: Context): AndroidPlatform {
            if (!::instance.isInitialized) instance = AndroidPlatform(context.applicationContext)
            Host.platform = instance
            return instance
        }
    }
}

/** Shared preferences; the secret is encrypted with an Android Keystore key. */
private class AndroidStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("idash", Context.MODE_PRIVATE)

    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String?) { prefs.edit().putString(key, value).apply() }
    override fun getBoolean(key: String, default: Boolean) = prefs.getBoolean(key, default)
    override fun putBoolean(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply() }

    override fun readSecret(): String? {
        val stored = prefs.getString("session", null) ?: return null
        return runCatching {
            val (iv, data) = stored.split(":").map { Base64.decode(it, Base64.NO_WRAP) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            cipher.doFinal(data).decodeToString()
        }.getOrElse {
            writeSecret(null)
            null
        }
    }

    override fun writeSecret(value: String?) {
        if (value == null) {
            prefs.edit().remove("session").apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.doFinal(value.encodeToByteArray())
        putString("session", listOf(cipher.iv, data).joinToString(":") { Base64.encodeToString(it, Base64.NO_WRAP) })
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ALIAS = "idash_session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
