package space.arwndoprtma.ibooth.dash

import kotlin.test.*
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.*
import space.arwndoprtma.ibooth.dash.bridge.CoreBridge
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.platform.KeyValueStore

class BridgeTest {
    private class Memory : KeyValueStore {
        val m = HashMap<String, String>()
        override fun getString(key: String) = m[key]
        override fun putString(key: String, value: String?) { if (value == null) m.remove(key) else m[key] = value }
        override fun getBoolean(key: String, default: Boolean) = m[key]?.toBoolean() ?: default
        override fun putBoolean(key: String, value: Boolean) { m[key] = "$value" }
        override fun readSecret() = m["secret"]
        override fun writeSecret(value: String?) = putString("secret", value)
    }

    private fun core() = CoreBridge(Memory(), { "{}" }, Dispatchers.Unconfined)
    private fun obj(s: String) = AppJson.parseToJsonElement(s).jsonObject

    @Test fun failuresBecomeErrors() {
        val c = core()
        var error: String? = null
        c.call("nope", "") { _, e -> error = e }
        assertNotNull(error)
        var config: String? = null
        c.call("config", "{}") { r, _ -> config = r }
        assertEquals(5, (obj(config!!)["presets"] as JsonArray).size)
    }

    @Test fun editorRoundTripsImagesAndHistory() {
        val e = core().makeEditor("local")
        val image = "data:image/png;base64," + "A".repeat(4096)
        e.perform("image", """{"src":"$image","width":400,"height":200}""")
        var s = obj(e.snapshot())
        val layer = s.objs("layers").last()
        assertEquals(image, e.resolve(layer.str("src")))
        e.beginDrag(layer.str("id"))
        e.drag("move", 0.0, 50.0, 0.0)
        e.endDrag()
        s = obj(e.snapshot())
        assertEquals(layer.num("y") + 50, s.objs("layers").last().num("y"))
        e.perform("undo", "")
        e.perform("undo", "")
        assertFalse(obj(e.snapshot()).bool("canUndo"))
        e.perform("undo-garbage", "not json")
    }
}
