package space.arwndoprtma.ibooth.dash

import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import space.arwndoprtma.ibooth.dash.data.Images
import space.arwndoprtma.ibooth.dash.editor.EditorAssets
import space.arwndoprtma.ibooth.dash.editor.EditorTemplate
import space.arwndoprtma.ibooth.dash.editor.Renderer
import space.arwndoprtma.ibooth.dash.editor.createLayer
import space.arwndoprtma.ibooth.dash.editor.detectSlotBoxes
import space.arwndoprtma.ibooth.dash.editor.fontKey
import space.arwndoprtma.ibooth.dash.graphics.Gfx
import space.arwndoprtma.ibooth.dash.graphics.ImageFormat
import space.arwndoprtma.ibooth.dash.platform.CaptchaListener
import space.arwndoprtma.ibooth.dash.platform.DesktopPlatform
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopTest {
    companion object {
        // Creating a scene registers the Skia-backed Compose graphics implementation.
        init { androidx.compose.ui.ImageComposeScene(1, 1).close() }
    }

    private fun text(s: String, vararg extra: Pair<String, Any?>) =
        createLayer("text", "text" to s, "x" to 20, "y" to 40, "width" to 360, "height" to 120, "align" to "left", *extra)

    @Test
    fun bakedFramePunchesSlotsAndSurvivesWebp() {
        val tpl = EditorTemplate.blank().copy(backgroundColor = "#336699")
        val baked = Renderer.render(tpl, EditorAssets(), bake = true)
        val px = Gfx.pixels(baked)
        assertEquals(0xFF336699.toInt(), px[10 * tpl.width + 10])
        assertEquals(0, px[300 * tpl.width + 300] ushr 24)
        val (src, _) = Images.toWebp(baked)
        val decoded = Images.decode(Images.decodeDataUrl(src))
        assertEquals(tpl.width, decoded.width)
        assertEquals(3, detectSlotBoxes(Images.stretchedPixels(decoded, tpl.width, tpl.height), tpl.width, tpl.height).size)
    }

    @Test
    fun rendersTextWithSpacingAndOutline() {
        val font = Gfx.systemFont("Arial", 700)
        assertTrue(font.layout("Hello", 40f, 10f).width > font.layout("Hello", 40f, 0f).width + 30)
        assertTrue(font.ascent(40f) in 20f..50f)
        val layer = text("Héllo мир 你好", "color" to "#ff0000", "stroke" to "#0000ff", "strokeWidth" to 2, "shadowEnabled" to true)
        val assets = EditorAssets().apply { fonts[fontKey(layer)] = font }
        val px = Gfx.pixels(Renderer.render(EditorTemplate(width = 400, height = 300, layers = listOf(layer)), assets))
        fun r(c: Int) = c shr 16 and 255
        fun b(c: Int) = c and 255
        assertTrue(px.count { r(it) > 200 && b(it) < 80 } > 200, "fill missing")
        assertTrue(px.count { b(it) > 150 && r(it) < 150 } > 20, "outline missing")
        val rows = px.indices.filter { px[it] != -1 }.map { it / 400 }
        assertTrue(rows.min() in 25..80 && rows.max() < 140, "text at ${rows.min()}..${rows.max()}")
    }

    @Test
    fun rendersEveryLayerKind() {
        val img = Renderer.render(EditorTemplate(width = 64, height = 64, backgroundColor = "#00ff00"), EditorAssets())
        val assets = EditorAssets().apply { images["img"] = img }
        val layers = listOf("rect", "ellipse", "star", "polygon", "line", "arrow", "text", "image").mapIndexed { i, type ->
            createLayer(type, "x" to (i % 3) * 300, "y" to (i / 3) * 320, "src" to "img", "shadowEnabled" to true, "rotation" to 10,
                "fillType" to if (i % 2 == 0) "gradient" else "solid", "opacity" to if (i == 1) 0.5 else 1.0,
                "blendMode" to if (i == 2) "multiply" else "source-over", "fontFamily" to "Georgia", "letterSpacing" to 3)
        }
        val out = Renderer.render(EditorTemplate(width = 900, height = 960, layers = layers), assets)
        assertTrue(Gfx.pixels(out).count { it != -1 } > 50_000)
    }

    @Test
    fun captchaListenerAcceptsOnlyMatchingState() = runBlocking {
        CaptchaListener("https://dash.example", "ok").use { l ->
            assertNull(l.parse("GET /callback?state=nope&token=t HTTP/1.1"))
            assertNull(l.parse("GET /other?state=${l.state}&token=t HTTP/1.1"))
            assertTrue(l.pageUrl("en", "dark").startsWith("https://dash.example/auth/desktop-verify?port=${l.port}&state=${l.state}"))
            val result = async { l.await() }
            fun get(q: String) = (URI("http://127.0.0.1:${l.port}/callback?$q").toURL().openConnection() as HttpURLConnection).responseCode
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val idle = java.net.Socket("127.0.0.1", l.port) // Speculative browser connection that never sends.
                assertEquals(400, get("state=bad&token=x"))
                assertEquals(200, get("state=${l.state}&token=a%2Bb"))
                idle.close()
            }
            assertEquals("a+b", result.await())
        }
    }

    @Test
    fun settingsPersist() {
        val dir = Files.createTempDirectory("idash").toFile()
        val a = DesktopPlatform(dir)
        a.store.putString("language", "en")
        a.store.putBoolean("sound", false)
        a.writeCache("fonts/x.ttf", byteArrayOf(1, 2))
        val b = DesktopPlatform(dir)
        assertEquals("en", b.store.getString("language"))
        assertEquals(false, b.store.getBoolean("sound", true))
        assertEquals(2, b.readCache("fonts/x.ttf")?.size)
        assertTrue(b.readAsset("i18n/id.json").isNotEmpty())
        dir.deleteRecursively()
    }
}
