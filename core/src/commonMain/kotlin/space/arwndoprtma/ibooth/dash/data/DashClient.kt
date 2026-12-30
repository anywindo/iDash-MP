package space.arwndoprtma.ibooth.dash.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import space.arwndoprtma.ibooth.dash.AppConfig
import kotlin.concurrent.Volatile

class NetworkException(cause: Throwable) : Exception(cause.message, cause)

class ApiException(val status: Int, message: String) : Exception(message)

fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

fun jsonOf(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(pairs.associate { (k, v) -> k to v.toJson() })

private fun Any?.toJson(): JsonElement = when (this) {
    null -> JsonNull
    is JsonElement -> this
    is String -> JsonPrimitive(this)
    is Double -> if (this % 1.0 == 0.0 && kotlin.math.abs(this) < 1e15) JsonPrimitive(toLong()) else JsonPrimitive(this)
    is Float -> toDouble().toJson()
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is Collection<*> -> JsonArray(map { it.toJson() })
    is Map<*, *> -> JsonObject(entries.associate { (k, v) -> k.toString() to v.toJson() })
    else -> JsonPrimitive(toString())
}

@Serializable
data class AuthUser(
    val id: String,
    val email: String? = null,
    @SerialName("user_metadata") val metadata: JsonObject = JsonObject(emptyMap()),
)

@Serializable
private data class AuthResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long = 3600,
    val user: AuthUser,
)

class DashClient(private val storage: Storage) {
    private val http = HttpClient {
        expectSuccess = false
        install(HttpTimeout) { connectTimeoutMillis = 15_000; socketTimeoutMillis = 120_000 }
        install(WebSockets)
    }
    private val supabaseUrl = AppConfig.SUPABASE_URL.trimEnd('/')
    val dashUrl = AppConfig.DASH_API_URL.trimEnd('/')
    private val refreshLock = Mutex()

    private val _session = MutableStateFlow(storage.loadSession())
    val session: StateFlow<Session?> = _session.asStateFlow()

    @Volatile
    var tenantId: String? = null

    val isConfigured: Boolean get() = supabaseUrl.isNotBlank() && AppConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()

    suspend fun signIn(email: String, password: String, captchaToken: String?) {
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
            if (captchaToken != null) put("gotrue_meta_security", jsonOf("captcha_token" to captchaToken))
        }
        val auth = AppJson.decodeFromString<AuthResponse>(
            supabase("POST", "/auth/v1/token?grant_type=password", body, token = null),
        )
        setSession(auth.toSession())
    }

    /** Returns true when a session was issued immediately; false when email confirmation is pending. */
    suspend fun signUp(email: String, password: String, businessName: String, captchaToken: String?): Boolean {
        val metadata = Legal.acceptance().let { if (businessName.isBlank()) it else it.with("business_name" to businessName) }
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
            put("data", metadata)
            if (captchaToken != null) put("gotrue_meta_security", jsonOf("captcha_token" to captchaToken))
        }
        val raw = supabase("POST", "/auth/v1/signup" + query(listOf("redirect_to" to "$dashUrl/auth/callback")), body, null)
        val obj = AppJson.parseToJsonElement(raw).jsonObject
        if (!obj.has("access_token")) return false
        setSession(AppJson.decodeFromString<AuthResponse>(raw).toSession())
        return true
    }

    suspend fun requestPasswordReset(email: String, captchaToken: String?) {
        val body = buildJsonObject {
            put("email", email)
            if (captchaToken != null) put("gotrue_meta_security", jsonOf("captcha_token" to captchaToken))
        }
        supabase("POST", "/auth/v1/recover" + query(listOf("redirect_to" to "$dashUrl/auth/callback?next=/auth/reset-password")), body, null)
    }

    /** Exchanges a recovery email link or one-time code for a short-lived recovery token. */
    suspend fun verifyRecovery(email: String, input: String): String {
        val value = input.trim()
        val body = when (val parsed = parseRecoveryInput(value)) {
            is RecoveryInput.Tokens -> return parsed.accessToken
            is RecoveryInput.Hash -> jsonOf("type" to "recovery", "token_hash" to parsed.hash)
            is RecoveryInput.Code -> jsonOf("type" to "recovery", "email" to email, "token" to parsed.code)
            null -> throw ApiException(400, "invalid_recovery")
        }
        return AppJson.decodeFromString<AuthResponse>(supabase("POST", "/auth/v1/verify", body, null)).accessToken
    }

    suspend fun updatePassword(recoveryToken: String, password: String) {
        supabase("PUT", "/auth/v1/user", jsonOf("password" to password), recoveryToken)
        runCatching { supabase("POST", "/auth/v1/logout?scope=local", EmptyJson, recoveryToken) }
    }

    suspend fun accessToken(): String = validToken()

    suspend fun openSocket(path: String): DefaultClientWebSocketSession =
        http.webSocketSession(supabaseUrl.replaceFirst("http", "ws") + path)

    suspend fun signOut() {
        val current = _session.value
        setSession(null)
        storage.tenantId = null
        tenantId = null
        if (current != null) {
            runCatching { supabase("POST", "/auth/v1/logout?scope=local", JsonObject(emptyMap()), current.accessToken) }
        }
    }

    suspend fun currentUser(): AuthUser = AppJson.decodeFromString(authed("GET", "/auth/v1/user"))

    suspend fun acceptLegal() {
        authed("PUT", "/auth/v1/user", jsonOf("data" to Legal.acceptance()))
    }

    suspend inline fun <reified T> select(table: String, columns: String, vararg params: Pair<String, String>): List<T> {
        val raw = rest(table, listOf("select" to columns) + params)
        return withContext(Dispatchers.Default) { AppJson.decodeFromString<List<T>>(raw) }
    }

    suspend fun rest(table: String, params: List<Pair<String, String>>): String = authed("GET", "/rest/v1/$table" + query(params))

    private fun query(params: List<Pair<String, String>>) =
        params.joinToString("&", prefix = "?") { (k, v) -> "${k.encodeURLParameter()}=${v.encodeURLParameter()}" }

    /** Calls a dashboard API route with the user's access token. */
    suspend fun api(method: String, path: String, body: JsonObject? = null): JsonObject {
        val token = validToken()
        val headers = buildMap {
            put("Authorization", "Bearer $token")
            tenantId?.let { put("X-Tenant-Id", it) }
        }
        val raw = execute(method, "$dashUrl$path", headers, body)
        return withContext(Dispatchers.Default) {
            runCatching { AppJson.parseToJsonElement(raw).jsonObject }.getOrDefault(EmptyJson)
        }
    }

    private suspend fun authed(method: String, path: String, body: JsonObject? = null): String {
        val token = validToken()
        return try {
            supabase(method, path, body, token)
        } catch (e: ApiException) {
            if (e.status != 401) throw e
            supabase(method, path, body, refresh(token))
        }
    }

    private suspend fun validToken(): String {
        val current = _session.value ?: throw ApiException(401, "Unauthorized")
        if (current.expiresAt - 60 > nowSeconds()) return current.accessToken
        return refresh(current.accessToken)
    }

    private suspend fun refresh(staleToken: String): String = refreshLock.withLock {
        val current = _session.value ?: throw ApiException(401, "Unauthorized")
        if (current.accessToken != staleToken) return current.accessToken
        try {
            val auth = AppJson.decodeFromString<AuthResponse>(
                supabase(
                    "POST",
                    "/auth/v1/token?grant_type=refresh_token",
                    jsonOf("refresh_token" to current.refreshToken),
                    token = null,
                ),
            )
            setSession(auth.toSession())
            auth.accessToken
        } catch (e: ApiException) {
            if (e.status in 400..403) setSession(null)
            throw e
        }
    }

    private fun setSession(session: Session?) {
        storage.saveSession(session)
        _session.value = session
    }

    private fun AuthResponse.toSession() =
        Session(accessToken, refreshToken, nowSeconds() + expiresIn, user.id, user.email.orEmpty())

    private suspend fun supabase(method: String, path: String, body: JsonObject?, token: String?): String {
        val headers = buildMap {
            put("apikey", AppConfig.SUPABASE_PUBLISHABLE_KEY)
            if (token != null) put("Authorization", "Bearer $token")
        }
        return execute(method, "$supabaseUrl$path", headers, body)
    }

    private suspend fun execute(method: String, url: String, headers: Map<String, String>, body: JsonObject?): String {
        val payload = when {
            body != null -> body.toString()
            method == "POST" || method == "PUT" || method == "PATCH" -> "{}"
            else -> null
        }
        val (status, text) = try {
            val response = http.request(url) {
                this.method = HttpMethod.parse(method)
                headers.forEach { (k, v) -> header(k, v) }
                if (payload != null) setBody(TextContent(payload, ContentType.Application.Json))
            }
            response.status to response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw NetworkException(e)
        }
        if (!status.isSuccess()) throw ApiException(status.value, errorMessage(text) ?: "HTTP ${status.value}")
        return text
    }

    private fun errorMessage(text: String): String? {
        val obj = runCatching { AppJson.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        return listOf("message", "msg", "error_description", "error")
            .firstNotNullOfOrNull { key -> obj.string(key)?.takeIf { it.isNotBlank() } }
    }

    private fun nowSeconds() = nowMillis() / 1000
}

object Legal {
    const val VERSION = "2026-12-26"
    val DOCUMENTS = listOf("terms", "privacy", "cookies", "data-processing")

    fun acceptance(): JsonObject = jsonOf(
        "legal_version" to VERSION,
        "legal_accepted_at" to Instant.now().toString(),
        "legal_documents" to DOCUMENTS,
        "legal_age_confirmed" to true,
    )

    fun isAccepted(metadata: JsonObject): Boolean =
        metadata.string("legal_version") == VERSION &&
            !metadata.string("legal_accepted_at").isNullOrEmpty() &&
            metadata["legal_age_confirmed"] == JsonPrimitive(true)
}

sealed interface RecoveryInput {
    data class Hash(val hash: String) : RecoveryInput
    data class Code(val code: String) : RecoveryInput
    data class Tokens(val accessToken: String) : RecoveryInput
}

fun parseRecoveryInput(value: String): RecoveryInput? {
    val text = value.trim()
    if (text.matches(Regex("\\d{6,10}"))) return RecoveryInput.Code(text)
    if (!text.startsWith("http")) return null
    val params = (text.substringAfter('?', "").substringBefore('#') + "&" + text.substringAfter('#', ""))
        .split('&').mapNotNull { part ->
            val (k, v) = part.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            k to runCatching { v.decodeURLQueryComponent(plusIsSpace = true) }.getOrDefault(v)
        }.toMap()
    params["access_token"]?.takeIf { it.isNotBlank() }?.let { return RecoveryInput.Tokens(it) }
    val hash = params["token_hash"] ?: params["token"]
    return hash?.takeIf { it.isNotBlank() }?.let(RecoveryInput::Hash)
}
