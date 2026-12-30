package space.arwndoprtma.ibooth.dash

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.editor.*

class EditorTest {
    @Test
    fun detectsTransparentSlots() {
        val w = 600; val h = 1800
        val px = IntArray(w * h) { 0xFF222222.toInt() }
        for (i in 0..2) for (y in 100 + i * 500 until 500 + i * 500) for (x in 50 until 550) px[y * w + x] = 0
        val slots = boxesToSlots(detectSlotBoxes(px, w, h), w, h)
        assertEquals(3, slots.size)
        assertEquals(46.0, slots[0].x, 0.0)
        assertEquals(96.0, slots[0].y, 0.0)
        assertEquals(508.0, slots[0].w, 0.0)
    }

    @Test
    fun groupsKeepSlotPositions() {
        val a = slot(0, 10, 20, 100, 100)
        val b = slot(1, 200, 300, 100, 100)
        val (grouped, id) = groupLayers(listOf(a, b), setOf(a.id, b.id))!!
        assertEquals(1, grouped.size)
        val slots = slotsFromLayers(grouped)
        assertEquals(200, slots[1].int("x"))
        assertEquals(300, slots[1].int("y"))
        assertFalse(hasDecorative(grouped))
        val (flat, ids) = ungroupLayer(grouped, id)!!
        assertEquals(listOf(a.id, b.id), ids)
        assertEquals(200.0, flat[1].x, 0.0)
    }

    @Test
    fun gridAndPayload() {
        val slots = gridSlots(2, 3, 1200, 1800, 48, 24, 0)
        assertEquals(6, slots.size)
        assertEquals(slots[0].x, slots[1].x, 0.0)
        val payload = EditorTemplate.blank().payload()
        assertEquals(3, payload.objs("slots").size)
        assertEquals(3, payload.objs("layers").size)
        assertEquals("strip-51x152", bestPreset(602, 1795).id)
        assertEquals("square-4x4", bestPreset(1000, 1000).id)
    }

    @Test
    fun preservesUnknownLayerFields() {
        val layer = normalizeLayer(jsonOf("type" to "rect", "custom" to "x"), 0).with("x" to 5)
        assertEquals("x", layer.str("custom"))
        assertTrue(layer.visible)
    }

    @Test
    fun recoveryInput() {
        assertEquals(RecoveryInput.Code("123456"), parseRecoveryInput("123456"))
        assertEquals(RecoveryInput.Hash("abc"), parseRecoveryInput("https://x.supabase.co/auth/v1/verify?token=abc&type=recovery"))
        assertEquals(RecoveryInput.Tokens("tok"), parseRecoveryInput("https://x.dev/reset#access_token=tok&type=recovery"))
        assertEquals(null, parseRecoveryInput("nope"))
    }
}
