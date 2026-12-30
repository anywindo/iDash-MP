package space.arwndoprtma.ibooth.dash.data

import kotlinx.serialization.Serializable
import space.arwndoprtma.ibooth.dash.platform.KeyValueStore

@Serializable
data class Session(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val userId: String,
    val email: String,
)

/** App preferences plus the auth session, which each platform stores encrypted. */
class Storage(private val store: KeyValueStore) {
    var language: String
        get() = store.getString("language") ?: "id"
        set(value) = store.putString("language", value)

    var theme: String
        get() = store.getString("theme") ?: "system"
        set(value) = store.putString("theme", value)

    var rememberedEmail: String
        get() = store.getString("email") ?: ""
        set(value) = store.putString("email", value)

    var tenantId: String?
        get() = store.getString("tenant")
        set(value) = store.putString("tenant", value)

    var sound: Boolean
        get() = store.getBoolean("sound", true)
        set(value) = store.putBoolean("sound", value)

    var menuGrid: Boolean
        get() = store.getBoolean("menuGrid", false)
        set(value) = store.putBoolean("menuGrid", value)

    fun loadSession(): Session? {
        val stored = runCatching { store.readSecret() }.getOrNull() ?: return null
        return runCatching { AppJson.decodeFromString<Session>(stored) }.getOrElse {
            saveSession(null)
            null
        }
    }

    fun saveSession(session: Session?) = store.writeSecret(session?.let { AppJson.encodeToString(it) })
}
