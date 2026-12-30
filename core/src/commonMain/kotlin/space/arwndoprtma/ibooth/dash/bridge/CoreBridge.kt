package space.arwndoprtma.ibooth.dash.bridge

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonPrimitive
import space.arwndoprtma.ibooth.dash.AppConfig
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.editor.*
import space.arwndoprtma.ibooth.dash.platform.KeyValueStore
import space.arwndoprtma.ibooth.dash.ui.*

internal fun parseObject(raw: String): JsonObject =
    if (raw.isEmpty()) EmptyJson else AppJson.parseToJsonElement(raw).jsonObject

internal fun JsonObject.strings(key: String): List<String> =
    (this[key] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()

private val Pretty = Json { prettyPrint = true }

fun cssColor(css: String, fallback: Int): Int = parseCssColor(css, fallback)

internal fun Tone.key() = name.lowercase()

/**
 * Entry point for native hosts. Requests and results travel as JSON, and no failure escapes
 * as a Kotlin exception. Use from the main thread; every callback arrives there.
 */
class CoreBridge internal constructor(
    store: KeyValueStore,
    private val readAsset: (String) -> String,
    main: CoroutineContext,
) {
    constructor(store: KeyValueStore, readAsset: (String) -> String) : this(store, readAsset, Dispatchers.Main)

    private val scope = CoroutineScope(SupervisorJob() + main)
    private val storage = Storage(store)
    private val client = DashClient(storage)
    private val repo = Repository(client)
    internal var strings: Strings = load(storage.language)
        private set

    private var memberships = emptyList<Membership>()
    private var active: Membership? = null
    private var liveJob: Job? = null
    private var onChange: (String) -> Unit = {}
    private var transactions = emptyList<Transaction>()
    private val commands = HashMap<String, DeviceCommand>()
    private val devices = LinkedHashMap<String, KioskDevice>()

    private fun load(language: String) = runCatching { Strings.load(language, readAsset) }.getOrElse { Strings(language, emptyMap()) }

    private val tenant get() = active?.tenant ?: Tenant("")
    private val names get() = devices.mapValues { it.value.name }
    private val views get() = Views(strings, names, tenant.alertLowPaperThreshold)

    /** Reports the signed-in user id (or null) now and whenever it changes, and debounced table changes. */
    fun observe(onSession: (String?) -> Unit, onChange: (String) -> Unit) {
        this.onChange = onChange
        scope.launch {
            client.session.distinctUntilChangedBy { it?.userId }.collect { session ->
                if (session == null) clear()
                onSession(session?.userId)
            }
        }
    }

    private fun clear() {
        liveJob?.cancel()
        memberships = emptyList(); active = null
        resetCache()
    }

    private fun resetCache() {
        transactions = emptyList(); commands.clear(); devices.clear()
    }

    fun close() = scope.cancel()

    /** Runs [method] and calls back with exactly one of a JSON result or a localized error. */
    fun call(method: String, args: String, done: (String?, String?) -> Unit) {
        scope.launch {
            val (result, error) = try {
                invoke(method, parseObject(args)).toString() to null
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                null to strings("mobile.networkError")
            } catch (e: Throwable) {
                null to when {
                    e is ApiException && e.message == "invalid_recovery" -> strings("mobile.invalidRecovery")
                    else -> describeError(e, strings, client.session.value != null)
                }
            }
            done(result, error)
        }
    }

    private fun text(value: String) = jsonOf("v" to value).getValue("v")
    private fun result(value: Any?) = jsonOf("v" to value).getValue("v")

    private fun t(key: String, vararg vars: Pair<String, Any>) = strings(key, *vars)

    @kotlin.jvm.JvmName("trackDevices")
    private fun track(list: List<KioskDevice>) = list.onEach { devices[it.id] = it }
    private fun track(list: List<DeviceCommand>) = list.onEach { commands[it.id] = it }

    private suspend fun invoke(method: String, a: JsonObject): JsonElement {
        val id = a.str("id")
        return when (method) {
            "config" -> jsonOf(
                "configured" to client.isConfigured,
                "siteKey" to AppConfig.TURNSTILE_SITE_KEY.trim(),
                "webUrl" to "https://dash.ibooth.arwndoprtma.space",
                "language" to strings.language,
                "strings" to strings.messages,
                "theme" to storage.theme,
                "sound" to storage.sound,
                "email" to storage.rememberedEmail,
                "legalVersion" to Legal.VERSION,
                "legalDocs" to Legal.DOCUMENTS,
                "defaultExport" to DefaultExport,
                "remoteCommands" to RemoteCommands.map { mapOf("type" to it.type, "title" to it.title, "desc" to it.desc) },
                "kioskGroups" to KioskGroups.map { (g, o) -> mapOf("title" to g, "options" to o.map { mapOf("key" to it.first, "label" to it.second) }) },
                "kioskDefaults" to mapOf("options" to RestrictionDefaults, "welcome" to sharedAccent(WelcomeDefaults), "mainUi" to MainUiDefaults),
                "presets" to CanvasPresets.map {
                    mapOf("id" to it.id, "label" to it.nameKey, "mm" to "${formatDecimal(it.mmWidth)} × ${formatDecimal(it.mmHeight)} mm")
                },
                "themes" to TemplateThemes, "colorStyles" to ColorStyles, "fonts" to FontFamilies,
                "googleFonts" to GoogleFonts, "blendModes" to BlendModes,
                "layouts" to LayoutPresets.map { listOf(it.first, it.second) },
            )
            "preferences" -> {
                a.string("language")?.let { storage.language = it; strings = load(it) }
                a.string("theme")?.let { storage.theme = it }
                a["sound"].asBool()?.let { storage.sound = it }
                a.string("email")?.let { storage.rememberedEmail = it }
                if (a.has("language")) result(strings.messages) else JsonNull
            }

            "signIn" -> { client.signIn(a.str("email"), a.str("password"), a.string("captcha")); JsonNull }
            "signUp" -> result(client.signUp(a.str("email"), a.str("password"), a.str("business"), a.string("captcha")))
            "requestReset" -> { client.requestPasswordReset(a.str("email"), a.string("captcha")); JsonNull }
            "verifyRecovery" -> text(client.verifyRecovery(a.str("email"), a.str("input")))
            "updatePassword" -> { client.updatePassword(a.str("token"), a.str("password")); JsonNull }
            "signOut" -> { client.signOut(); JsonNull }
            "acceptLegal" -> { client.acceptLegal(); JsonNull }
            "boot" -> {
                val user = client.currentUser()
                if (!Legal.isAccepted(user.metadata)) jsonOf("needsLegal" to true)
                else {
                    memberships = repo.bootMemberships(user)
                    if (memberships.isEmpty()) throw ApiException(500, t("login.onboardingFailed"))
                    activate(memberships.firstOrNull { it.tenant?.id == storage.tenantId } ?: memberships.first())
                    sessionView()
                }
            }
            "switchTenant" -> {
                memberships.firstOrNull { it.tenant?.id == id }?.let(::activate)
                sessionView()
            }
            "saveTenant" -> {
                val saved = client.api("PATCH", "/api/tenant/settings", a.obj("body")).field<Tenant>("tenant")
                memberships = memberships.map { if (it.tenant?.id == saved.id) it.copy(tenant = saved) else it }
                active = memberships.firstOrNull { it.tenant?.id == saved.id } ?: active
                sessionView()
            }

            "overview" -> {
                val data = repo.overview()
                track(data.devices); track(data.commands)
                views.overview(data)
            }
            "devices" -> result(track(repo.devices()).map(views::device))
            "device" -> coroutineScope {
                val d = async { repo.device(id) ?: throw ApiException(404, t("mobile.deviceMissing")) }
                val c = async { repo.commands(10, id) }
                track(listOf(d.await()))
                jsonOf("device" to views.device(d.await()), "commands" to track(c.await()).map(views::command))
            }
            "fleet" -> {
                val on = a.bool("on")
                val ids = a.strings("ids")
                ids.forEach { client.api("PATCH", "/api/devices/$it", jsonOf("maintenanceMode" to on)) }
                text(t(if (on) "devices.fleetMaintenanceOn" else "devices.fleetMaintenanceOff", "count" to ids.size))
            }
            "command" -> {
                val type = a.str("type")
                val payload = a.obj("payload")
                val password = a.string("password")
                val body = if (password != null) jsonOf("commandType" to type, "password" to password)
                else jsonOf("commandType" to type, "payload" to payload)
                client.api("POST", "/api/devices/$id/command", body)
                text(t("devices.commandSent", "command" to strings.commandLabel(type, payload), "name" to a.str("name")))
            }
            "cancelCommand" -> text(commands[id]?.let { client.cancelCommand(it, strings) } ?: t("devices.commandInactive"))
            "api" -> client.api(a.str("method"), a.str("path"), a["body"] as? JsonObject)

            "kiosk" -> {
                val page = KioskPage.valueOf(a.str("page"))
                result(track(repo.devices(KioskDevice.FULL)).map { d ->
                    views.device(d, slim = true).with("settings" to page.read(d.hardware.obj(page.slice)), "reported" to d.hardware.has(page.slice))
                })
            }
            "push" -> {
                val ids = a.strings("ids")
                val targets = ids.map { devices[it] ?: KioskDevice(it) }
                val page = a.string("page")?.let(KioskPage::valueOf)
                val payload = page?.prepare(a.obj("payload")) ?: a.obj("payload")
                val slice = page?.slice ?: a.str("slice")
                jsonOf("message" to client.pushSettings(strings, targets, slice, payload, a.str("success")), "payload" to payload)
            }

            "transactions" -> coroutineScope {
                val txs = async { repo.transactions() }
                val list = track(repo.devices())
                transactions = txs.await()
                val v = views
                val all = transactions
                withContext(Dispatchers.Default) { v.transactions(all, list) }
            }
            "filterTransactions" -> {
                val all = transactions
                val v = views
                withContext(Dispatchers.Default) { v.filtered(filter(all, a)) }
            }
            "csv" -> jsonOf("name" to "ibooth-transactions-${wibDate(Instant.now())}.csv", "csv" to strings.transactionsCsv(filter(transactions, a), names))
            "webhook" -> repo.transactionWebhook(id)?.let { text(Pretty.encodeToString(JsonObject.serializer(), it)) } ?: JsonNull
            "syncTransaction" -> {
                val updated = client.api("POST", "/api/transactions/$id/sync").field<Transaction>("transaction")
                val key = if (updated.status != a.str("status")) "transactions.statusUpdated" else "transactions.statusUnchanged"
                text(t(key, "orderId" to a.str("orderId"), "status" to strings.txStatus(updated.status)))
            }

            "outputs" -> coroutineScope {
                val out = async { repo.outputs() }
                val list = track(repo.devices())
                views.outputs(out.await(), list)
            }
            "syncOutputs" -> {
                val res = client.api("POST", "/api/tenant/shared-outputs/sync")
                val synced = res.int("syncedCount")
                text(if (synced > 0) t("outputs.syncImported", "count" to synced) else t("outputs.syncDone", "count" to res.int("totalR2Sessions")))
            }
            "vouchers" -> coroutineScope {
                val out = async { repo.vouchers() }
                val list = track(repo.devices())
                jsonOf("vouchers" to out.await().map(views::voucher), "devices" to list.map(views::option))
            }
            "logs" -> coroutineScope {
                val out = async { repo.usageLogs() }
                val cmds = async { repo.commands(200) }
                val list = track(repo.devices())
                views.logs(out.await(), track(cmds.await()), list)
            }
            "payment" -> client.api("GET", "/api/tenant/payment-config").field<PaymentConfig>("config").let {
                jsonOf("environment" to it.environment, "merchantId" to it.merchantId.orEmpty(), "serverKeyHint" to it.serverKeyHint,
                    "isEnabled" to it.isEnabled)
            }
            "team" -> result(repo.team().map { mapOf("id" to it.userId, "email" to it.email, "role" to it.role, "me" to (it.userId == client.session.value?.userId)) })

            "templates" -> coroutineScope {
                val local = async { repo.templates() }
                val cloud = async { repo.cloudTemplates(client.session.value?.userId.orEmpty()) }
                val list = track(repo.devices(KioskDevice.WITH_TEMPLATES))
                val v = views
                val l = local.await(); val c = cloud.await()
                withContext(Dispatchers.Default) {
                    jsonOf("local" to l.map { v.template(it, true) }, "cloud" to c.map { v.template(it, false) },
                        "devices" to list.map { d -> v.device(d) })
                }
            }
            "duplicateTemplate" -> {
                val full = repo.template("local", id) ?: throw ApiException(404, t("templates.duplicateFailed"))
                client.api("POST", "/api/tenant/templates", duplicatePayload(full, "${a.str("name")} (${t("templates.copySuffix")})"))
                text(t("templates.duplicateSuccess"))
            }
            else -> error("Unknown method $method")
        }
    }

    private fun filter(all: List<Transaction>, a: JsonObject) = filterTransactions(
        all, a.str("query"), a.str("status", "all"), a.str("range", "all"), a.str("from"), a.str("to"), a.str("type", "all"), a.str("device", "all"),
    )

    private fun activate(m: Membership) {
        val id = m.tenant?.id ?: return
        liveJob?.cancel()
        resetCache()
        active = m
        client.tenantId = id
        storage.tenantId = id
        liveJob = scope.launch {
            val pending = mutableSetOf<String>()
            var flush: Job? = null
            val outer = this
            client.watchTenant(id) { table ->
                outer.launch {
                    pending += table
                    if (flush?.isActive != true) flush = outer.launch {
                        delay(1_500)
                        val batch = pending.toList()
                        pending.clear()
                        batch.forEach { onChange(it) }
                    }
                }
            }
        }
    }

    private fun sessionView() = jsonOf(
        "needsLegal" to false,
        "userId" to client.session.value?.userId.orEmpty(),
        "email" to client.session.value?.email.orEmpty(),
        "isOwner" to (active?.role == "owner"),
        "tenant" to views.tenant(tenant),
        "memberships" to memberships.map { mapOf("id" to it.tenant!!.id, "name" to it.tenant.merchantName, "role" to it.role) },
    )

    fun voucherCode(): String = randomVoucherCode()

    fun makeEditor(templateScope: String): EditorBridge = EditorBridge(this, repo, scope, templateScope)
}
