package space.arwndoprtma.ibooth.dash.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

val AppJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = true
}

@Serializable
data class Tenant(
    val id: String,
    @SerialName("merchant_name") val merchantName: String = "",
    @SerialName("default_price_idr") val defaultPriceIdr: Long = 0,
    @SerialName("reprint_price_idr") val reprintPriceIdr: Long? = null,
    @SerialName("qris_expiry_seconds") val qrisExpirySeconds: Int = 300,
    @SerialName("alerts_enabled") val alertsEnabled: Boolean = false,
    @SerialName("alert_webhook_url") val alertWebhookUrl: String? = null,
    @SerialName("alert_telegram_chat_id") val alertTelegramChatId: String? = null,
    @SerialName("alert_low_paper_threshold") val alertLowPaperThreshold: Int = 15,
)

@Serializable
data class Membership(
    val role: String,
    val tenant: Tenant? = null,
)

@Serializable
data class KioskDevice(
    val id: String,
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("device_name") val name: String = "",
    @SerialName("license_status") val licenseStatus: String = "active",
    @SerialName("license_expires_at") val licenseExpiresAt: String? = null,
    @SerialName("maintenance_mode") val maintenanceMode: Boolean = false,
    @SerialName("maintenance_message") val maintenanceMessage: String? = null,
    @SerialName("operation_mode") val operationMode: String = "paid",
    @SerialName("price_override_idr") val priceOverrideIdr: Long? = null,
    @SerialName("reprint_price_override_idr") val reprintPriceOverrideIdr: Long? = null,
    @SerialName("operating_hours_enabled") val operatingHoursEnabled: Boolean = false,
    @SerialName("open_time") val openTime: String? = null,
    @SerialName("close_time") val closeTime: String? = null,
    @SerialName("app_version") val appVersion: String? = null,
    @SerialName("os_platform") val osPlatform: String? = null,
    @SerialName("disk_free_mb") val diskFreeMb: Long? = null,
    @SerialName("uptime_seconds") val uptimeSeconds: Long? = null,
    @SerialName("printer_name") val printerName: String? = null,
    @SerialName("camera_status") val cameraStatus: String = "",
    @SerialName("printer_status") val printerStatus: String = "",
    @SerialName("print_count") val printCount: Int = 0,
    @SerialName("paper_capacity") val paperCapacity: Int = 0,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("hardware_config") val hardwareConfig: JsonObject? = null,
    @SerialName("kiosk_active") val kioskActiveFlag: JsonElement? = null,
    @SerialName("local_templates") val localTemplates: List<LocalTemplateSummary> = emptyList(),
) {
    val hardware: JsonObject get() = hardwareConfig ?: EmptyJson
    val kioskActive: Boolean get() = kioskActiveFlag.asBool() ?: hardware.obj("kioskOptions").bool("kioskActive")
    val paperRemaining: Int? get() = if (paperCapacity > 0) maxOf(0, paperCapacity - printCount) else null
    val isFreeEvent: Boolean get() = operationMode == "free_event"

    companion object {
        const val COLUMNS = "id,device_id,device_name,license_status,license_expires_at,maintenance_mode," +
            "maintenance_message,operation_mode,price_override_idr,reprint_price_override_idr," +
            "operating_hours_enabled,open_time,close_time,app_version,os_platform,disk_free_mb," +
            "uptime_seconds,printer_name,camera_status,printer_status,print_count,paper_capacity,last_seen_at," +
            "kiosk_active:hardware_config->kioskOptions->kioskActive"
        val FULL = COLUMNS.substringBefore(",kiosk_active") + ",hardware_config"
        val WITH_TEMPLATES = "$COLUMNS,local_templates:hardware_config->localTemplates"
    }
}

@Serializable
data class LocalTemplateSummary(
    val id: String = "",
    val name: String = "",
    val managedByDash: Boolean = false,
)

@Serializable
data class Transaction(
    val id: String,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("order_id") val orderId: String = "",
    @SerialName("transaction_type") val type: String = "session",
    @SerialName("provider_tx_id") val providerTxId: String? = null,
    @SerialName("amount_idr") val amountIdr: Long = 0,
    val status: String = "pending",
    @SerialName("paid_at") val paidAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
) {
    val isReprint: Boolean get() = type == "reprint"

    companion object {
        const val COLUMNS = "id,device_id,order_id,transaction_type,provider_tx_id,amount_idr,status,paid_at,expires_at,created_at"
    }
}

@Serializable
data class DeviceCommand(
    val id: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("command_type") val type: String,
    val status: String,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("acknowledged_at") val acknowledgedAt: String? = null,
    val count: JsonElement? = null,
    val minutes: JsonElement? = null,
    val note: String? = null,
    @SerialName("kiosk_active") val kioskActiveFlag: JsonElement? = null,
    @SerialName("kiosk_slice") val kioskSlice: JsonElement? = null,
    @SerialName("branding_slice") val brandingSlice: JsonElement? = null,
    @SerialName("camera_slice") val cameraSlice: JsonElement? = null,
    @SerialName("printer_slice") val printerSlice: JsonElement? = null,
    @SerialName("export_slice") val exportSlice: JsonElement? = null,
) {
    val kioskActive: Boolean? get() = kioskActiveFlag.asBool()

    companion object {
        /** Projects only the payload fields needed for labels; branding payloads can be very large. */
        const val COLUMNS = "id,device_id,command_type,status,created_at,acknowledged_at," +
            "count:payload->count,minutes:payload->minutes,note:payload->>note," +
            "kiosk_active:payload->kioskOptions->kioskActive," +
            "kiosk_slice:payload->kioskOptions," +
            "branding_slice:payload->brandingOptions->welcomeEnabled," +
            "camera_slice:payload->cameraSettings->deviceId," +
            "printer_slice:payload->printerSettings->enabled," +
            "export_slice:payload->exportSettings->format"
    }
}

@Serializable
data class Voucher(
    val id: String,
    @SerialName("device_id") val deviceId: String? = null,
    val code: String,
    @SerialName("discount_type") val discountType: String,
    @SerialName("discount_value") val discountValue: Long = 0,
    @SerialName("max_uses") val maxUses: Int = 1,
    @SerialName("used_count") val usedCount: Int = 0,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("expires_at") val expiresAt: String? = null,
)

@Serializable
data class UsageLog(
    val id: String,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("event_type") val eventType: String = "",
    val summary: String = "",
    val metadata: JsonObject = JsonObject(emptyMap()),
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class SharedOutput(
    val id: String,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("session_id") val sessionId: String = "",
    @SerialName("template_name") val templateName: String = "",
    @SerialName("share_url") val shareUrl: String = "",
    @SerialName("strip_url") val stripUrl: String? = null,
    @SerialName("live_video_url") val liveVideoUrl: String? = null,
    @SerialName("live_reel_url") val liveReelUrl: String? = null,
    @SerialName("loop_gif_url") val loopGifUrl: String? = null,
    @SerialName("photo_urls") val photoUrls: List<String> = emptyList(),
    @SerialName("total_size_bytes") val totalSizeBytes: Long = 0,
    @SerialName("expires_at") val expiresAt: String = "",
    @SerialName("created_at") val createdAt: String = "",
) {
    val previewUrl: String? get() = stripUrl ?: photoUrls.firstOrNull()
}

@Serializable
data class TemplateRecord(
    val id: String,
    val name: String = "",
    val description: String = "",
    @SerialName("preset_id") val presetId: String = "strip-51x152",
    val dpi: Int = 300,
    val width: Int = 602,
    val height: Int = 1795,
    val bleed: Int = 2,
    @SerialName("background_color") val backgroundColor: String = "#ffffff",
    val slots: List<JsonObject> = emptyList(),
    val layers: List<JsonObject> = emptyList(),
    @SerialName("frame_image_url") val frameImageUrl: String? = null,
    val tags: List<String> = emptyList(),
    val theme: String = "General",
    @SerialName("color_style") val colorStyle: String = "Light",
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("sync_mode") val syncMode: String = "all",
    @SerialName("target_device_ids") val targetDeviceIds: List<String> = emptyList(),
    @SerialName("usage_count") val usageCount: Int? = null,
    @SerialName("updated_at") val updatedAt: String = "",
) {
    companion object {
        const val LOCAL_COLUMNS = "id,name,description,preset_id,dpi,width,height,bleed,background_color,slots," +
            "frame_image_url,tags,theme,color_style,is_active,sync_mode,target_device_ids,updated_at"
    }
}

@Serializable
data class PaymentConfig(
    val environment: String = "sandbox",
    val merchantId: String? = null,
    val serverKeyHint: String? = null,
    val isEnabled: Boolean = false,
    val updatedAt: String? = null,
)

@Serializable
data class TeamMember(
    val userId: String,
    val email: String,
    val role: String,
)
