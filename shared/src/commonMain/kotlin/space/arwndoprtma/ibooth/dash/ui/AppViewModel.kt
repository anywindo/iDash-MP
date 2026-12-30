package space.arwndoprtma.ibooth.dash.ui

import space.arwndoprtma.ibooth.dash.data.NetworkException
import space.arwndoprtma.ibooth.dash.platform.Host
import space.arwndoprtma.ibooth.dash.platform.Platform
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import space.arwndoprtma.ibooth.dash.data.watchTenant
import space.arwndoprtma.ibooth.dash.data.string
import space.arwndoprtma.ibooth.dash.editor.EditorSession
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.ApiException
import space.arwndoprtma.ibooth.dash.data.DashClient
import space.arwndoprtma.ibooth.dash.data.Legal
import space.arwndoprtma.ibooth.dash.data.Membership
import space.arwndoprtma.ibooth.dash.data.Repository
import space.arwndoprtma.ibooth.dash.data.Storage
import space.arwndoprtma.ibooth.dash.data.Tenant
import space.arwndoprtma.ibooth.dash.data.field
import space.arwndoprtma.ibooth.dash.data.jsonOf

sealed interface AppState {
    data object Loading : AppState
    data object SignedOut : AppState
    data object NeedsLegal : AppState
    data class Failed(val message: String) : AppState
    data class Ready(val memberships: List<Membership>, val active: Membership) : AppState {
        val tenant: Tenant get() = active.tenant!!
        val isOwner: Boolean get() = active.role == "owner"
    }
}

class AppViewModel(private val platform: Platform = Host.platform) : ViewModel() {
    val storage = Storage(platform.store)
    val client = DashClient(storage)
    val repo = Repository(client)

    var state by mutableStateOf<AppState>(AppState.Loading)
        private set
    var strings by mutableStateOf(Strings.load(storage.language))
        private set
    var theme by mutableStateOf(storage.theme)
        private set
    var busy by mutableStateOf(false)
        private set
    /** Bumped after mutations so visible screens reload. */
    var revision by mutableIntStateOf(0)
        private set

    /** Live table changes from Supabase Realtime. */
    val changes = MutableSharedFlow<String>(extraBufferCapacity = 32)
    var sound by mutableStateOf(storage.sound)
        private set
    var menuGrid by mutableStateOf(storage.menuGrid)
        private set
    var navigator: Navigator? = null
    var editor: EditorSession? = null
    private var liveJob: Job? = null

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()
    private var bootJob: Job? = null

    val ready: AppState.Ready get() = state as AppState.Ready

    init {
        viewModelScope.launch {
            client.session.distinctUntilChangedBy { it?.userId }.collect { session ->
                bootJob?.cancel()
                if (session == null) {
                    liveJob?.cancel()
                    navigator = null
                    editor = null
                    state = AppState.SignedOut
                } else boot()
            }
        }
    }

    fun boot() {
        bootJob?.cancel()
        state = AppState.Loading
        bootJob = viewModelScope.launch {
            state = try {
                val user = client.currentUser()
                if (!Legal.isAccepted(user.metadata)) {
                    AppState.NeedsLegal
                } else {
                    val memberships = repo.bootMemberships(user)
                    if (memberships.isEmpty()) {
                        AppState.Failed(strings("login.onboardingFailed"))
                    } else {
                        val active = memberships.firstOrNull { it.tenant?.id == storage.tenantId } ?: memberships.first()
                        activate(active)
                        AppState.Ready(memberships, active)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (client.session.value == null) AppState.SignedOut else AppState.Failed(describe(e))
            }
        }
    }

    private fun activate(membership: Membership) {
        val id = membership.tenant?.id ?: return
        client.tenantId = id
        storage.tenantId = id
        navigator = null
        editor = null
        liveJob?.cancel()
        liveJob = viewModelScope.launch {
            val pending = mutableSetOf<String>()
            var flush: Job? = null
            client.watchTenant(id) { table ->
                launch {
                    pending += table
                    if (flush?.isActive != true) flush = launch {
                        delay(1_500)
                        pending.forEach { changes.tryEmit(it) }
                        pending.clear()
                    }
                }
            }
        }
    }

    fun updateSound(value: Boolean) {
        storage.sound = value
        sound = value
    }

    fun updateMenuGrid(value: Boolean) {
        storage.menuGrid = value
        menuGrid = value
    }

    fun refresh() { revision++ }

    fun switchTenant(membership: Membership) {
        val current = state as? AppState.Ready ?: return
        activate(membership)
        state = current.copy(active = membership)
    }

    fun updateTenant(tenant: Tenant) {
        val current = state as? AppState.Ready ?: return
        val updated = current.memberships.map { if (it.tenant?.id == tenant.id) it.copy(tenant = tenant) else it }
        state = AppState.Ready(updated, updated.first { it.tenant?.id == tenant.id })
    }

    fun setLanguage(language: String) {
        storage.language = language
        strings = Strings.load(language)
    }

    fun updateTheme(value: String) {
        storage.theme = value
        theme = value
    }

    fun signOut() {
        viewModelScope.launch { client.signOut() }
    }

    fun toast(message: String) {
        _messages.tryEmit(message)
        if (sound) platform.playSound()
    }

    override fun onCleared() {
        platform.releaseSound()
    }

    fun describe(e: Throwable): String = describeError(e, strings, client.session.value != null)

    /** Runs a mutation, reports the outcome, and refreshes visible data on success. */
    fun run(onDone: () -> Unit = {}, block: suspend () -> String?) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()?.let(::toast)
                revision++
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(describe(e))
            } finally {
                busy = false
            }
        }
    }

    suspend fun api(method: String, path: String, body: JsonObject? = null) = client.api(method, path, body)

    suspend fun saveTenant(body: JsonObject) {
        updateTenant(api("PATCH", "/api/tenant/settings", body).field("tenant"))
    }
}

