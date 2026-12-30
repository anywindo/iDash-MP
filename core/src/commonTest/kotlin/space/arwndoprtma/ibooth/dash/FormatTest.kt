package space.arwndoprtma.ibooth.dash

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertNull
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.data.AppJson
import space.arwndoprtma.ibooth.dash.data.KioskDevice
import space.arwndoprtma.ibooth.dash.data.Legal
import space.arwndoprtma.ibooth.dash.data.Tenant
import space.arwndoprtma.ibooth.dash.data.Transaction
import space.arwndoprtma.ibooth.dash.data.dailyRevenue
import space.arwndoprtma.ibooth.dash.data.effectiveStatus
import space.arwndoprtma.ibooth.dash.data.isDeviceOnline
import space.arwndoprtma.ibooth.dash.data.isWithinOperatingHours
import space.arwndoprtma.ibooth.dash.data.jsonOf
import space.arwndoprtma.ibooth.dash.data.Instant
import space.arwndoprtma.ibooth.dash.data.LocalDate

class FormatTest {
    private val now = Instant.parse("2026-12-28T05:00:00Z")

    @Test
    fun deviceOnlineWindow() {
        assertTrue(isDeviceOnline("2026-12-28T04:59:00.123456+00:00", now))
        assertFalse(isDeviceOnline("2026-12-28T04:50:00+00:00", now))
        assertFalse(isDeviceOnline(null, now))
    }

    @Test
    fun revenueUsesJakartaDays() {
        val paid = listOf(
            Transaction("1", amountIdr = 25000, status = "paid", paidAt = "2026-12-27T18:00:00+00:00"),
            Transaction("2", amountIdr = 10000, status = "paid", type = "reprint", paidAt = "2026-12-28T01:00:00+00:00"),
        )
        val series = dailyRevenue(paid, LocalDate.of(2026, 12, 28))
        assertEquals(30, series.size)
        assertEquals(35000, series.last().total)
        assertEquals(10000, series.last().reprint)
    }

    @Test
    fun overnightOperatingHours() {
        val device = KioskDevice("d", operatingHoursEnabled = true, openTime = "20:00", closeTime = "02:00")
        assertFalse(isWithinOperatingHours(device, now))
        assertTrue(isWithinOperatingHours(device, Instant.parse("2026-12-28T17:00:00Z")))
    }

    @Test
    fun overduePendingIsExpired() {
        assertEquals("expired", Transaction("t", expiresAt = "2026-12-28T04:00:00+00:00").effectiveStatus(now))
    }

    @Test
    fun legalAcceptance() {
        val ok = jsonOf("legal_version" to Legal.VERSION, "legal_accepted_at" to "x", "legal_age_confirmed" to true)
        assertTrue(Legal.isAccepted(ok))
        assertFalse(Legal.isAccepted(jsonOf("legal_version" to "old")))
    }

    @Test
    fun nullColumnsFallBackToDefaults() {
        val tenant = AppJson.decodeFromString<Tenant>("""{"id":"1","merchant_name":"A","alert_low_paper_threshold":null,"slug":"a"}""")
        assertEquals(15, tenant.alertLowPaperThreshold)
    }

    @Test
    fun calendarAndFormatting() {
        assertEquals("2028-02-29", LocalDate.of(2028, 3, 1).minusDays(1).toString())
        assertEquals(-1, LocalDate.of(1969, 12, 31).epochDay)
        assertEquals(Instant.parse("2026-12-28T05:00:00Z"), Instant.parse("2026-12-28T12:00:00+07:00"))
        assertEquals("2026-12-27T17:00:00Z", wibStart(LocalDate.of(2026, 12, 28)).toString())
        assertNull(parseInstant("2026-02-30T00:00:00Z"))
        assertEquals("Rp 1.250.000", formatIdr(1_250_000))
        assertEquals("-1,000", formatNumber(-1000, AppLocale.EN))
        assertEquals("28 Agu, 12:05", formatWib("2026-08-28T05:05:09Z", AppLocale.ID))
        assertEquals("28 Aug 2026, 12:05:09", formatWibFull("2026-08-28T05:05:09Z", AppLocale.EN))
        assertEquals("1.5 GB", formatDiskMb(1536))
        assertEquals("-0.25", fixed(-0.25, 2))
    }

    @Test
    fun colors() {
        assertEquals(0x80FF0000.toInt(), parseCssColor("rgba(255, 0, 0, 0.5)"))
        assertEquals(0xFF112233.toInt(), parseCssColor("#123"))
        for (c in listOf("#6366f1", "#10b981", "#ffffff", "#000000", "#f59e0b")) {
            val hsv = colorToHsv(parseCssColor(c))
            assertEquals(c, toHex(hsvToColor(hsv[0], hsv[1], hsv[2])))
        }
    }
}
