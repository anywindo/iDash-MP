package space.arwndoprtma.ibooth.dash.platform

/** Persistent key-value settings plus encrypted storage for the auth session. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun readSecret(): String?
    fun writeSecret(value: String?)
}

