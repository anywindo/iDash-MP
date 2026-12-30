package space.arwndoprtma.ibooth.dash.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

data class Overview(
    val today: LocalDate,
    val devices: List<KioskDevice>,
    val paid: List<Transaction>,
    val recent: List<Transaction>,
    val vouchers: List<Voucher>,
    val commands: List<DeviceCommand>,
    val payment: PaymentConfig?,
)

inline fun <reified T> JsonObject.field(key: String): T =
    AppJson.decodeFromJsonElement(this[key] ?: throw ApiException(500, "Missing $key"))

class Repository(val client: DashClient) {
    private val tenantFilter get() = "tenant_id" to "eq.${client.tenantId}"

    suspend fun memberships(userId: String): List<Membership> =
        client.select<Membership>(
            "tenant_members",
            "role,tenant:tenants(*)",
            "user_id" to "eq.$userId",
            "order" to "created_at.asc",
        ).filter { it.tenant != null }.sortedByDescending { it.role == "owner" }

    /** Loads memberships, onboarding a tenant for first-time users. */
    suspend fun bootMemberships(user: AuthUser): List<Membership> {
        val memberships = memberships(user.id)
        if (memberships.isNotEmpty()) return memberships
        val name = user.metadata.string("business_name")
        client.tenantId = null
        client.api("POST", "/api/tenant/onboarding", jsonOf("businessName" to name))
        return memberships(user.id)
    }

    suspend fun devices(columns: String = KioskDevice.COLUMNS): List<KioskDevice> =
        client.select("kiosk_devices", columns, tenantFilter, "order" to "created_at.desc")

    suspend fun device(id: String): KioskDevice? =
        client.select<KioskDevice>("kiosk_devices", KioskDevice.FULL, tenantFilter, "id" to "eq.$id").firstOrNull()

    suspend fun transactionWebhook(id: String): JsonObject? =
        client.select<JsonObject>("transactions", "raw_webhook", tenantFilter, "id" to "eq.$id")
            .firstOrNull()?.get("raw_webhook") as? JsonObject

    suspend fun transactions(limit: Int = 1000): List<Transaction> =
        client.select("transactions", Transaction.COLUMNS, tenantFilter, "order" to "created_at.desc", "limit" to "$limit")

    suspend fun commands(limit: Int = 50, deviceId: String? = null): List<DeviceCommand> {
        val params = buildList {
            add(tenantFilter)
            add("order" to "created_at.desc")
            add("limit" to "$limit")
            if (deviceId != null) add("device_id" to "eq.$deviceId")
        }
        return client.select("device_commands", DeviceCommand.COLUMNS, *params.toTypedArray())
    }

    suspend fun vouchers(limit: Int = 500): List<Voucher> =
        client.select("vouchers", "*", tenantFilter, "order" to "created_at.desc", "limit" to "$limit")

    suspend fun usageLogs(): List<UsageLog> =
        client.select("device_usage_logs", "*", tenantFilter, "order" to "created_at.desc", "limit" to "200")

    suspend fun outputs(): List<SharedOutput> =
        client.select("shared_outputs", "*", tenantFilter, "order" to "created_at.desc", "limit" to "200")

    suspend fun templates(): List<TemplateRecord> =
        client.select("tenant_templates", TemplateRecord.LOCAL_COLUMNS, tenantFilter, "order" to "updated_at.desc")

    suspend fun cloudTemplates(userId: String): List<TemplateRecord> =
        client.select("templates", "*", "owner_id" to "eq.$userId", "order" to "updated_at.desc")

    suspend fun template(scope: String, id: String): TemplateRecord? = if (scope == "cloud") {
        client.select<TemplateRecord>("templates", "*", "id" to "eq.$id", "owner_id" to "eq.${client.session.value?.userId}").firstOrNull()
    } else {
        client.select<TemplateRecord>("tenant_templates", "*", tenantFilter, "id" to "eq.$id").firstOrNull()
    }

    suspend fun paymentConfig(): PaymentConfig = client.api("GET", "/api/tenant/payment-config").field("config")

    suspend fun team(): List<TeamMember> = client.api("GET", "/api/tenant/members").field("members")

    suspend fun overview(): Overview = coroutineScope {
        val today = wibDate(Instant.now())
        val devices = async { devices() }
        val paid = async { paidSince(wibStart(today.minusDays(29))) }
        val recent = async { transactions(5) }
        val vouchers = async { vouchers(20) }
        val commands = async { commands(4) }
        val payment = async { runCatching { paymentConfig() }.getOrNull() }
        Overview(today, devices.await(), paid.await(), recent.await(), vouchers.await(), commands.await(), payment.await())
    }

    private suspend fun paidSince(since: Instant): List<Transaction> {
        val pageSize = 1000
        val result = mutableListOf<Transaction>()
        while (true) {
            val page = client.select<Transaction>(
                "transactions",
                "id,amount_idr,paid_at,transaction_type,device_id,status",
                tenantFilter,
                "status" to "eq.paid",
                "paid_at" to "gte.$since",
                "order" to "paid_at.asc,id.asc",
                "limit" to "$pageSize",
                "offset" to "${result.size}",
            )
            result += page
            if (page.size < pageSize) return result
        }
    }
}
