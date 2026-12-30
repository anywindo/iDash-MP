package space.arwndoprtma.ibooth.dash.editor

import androidx.compose.ui.graphics.ImageBitmap
import space.arwndoprtma.ibooth.dash.platform.PickedImage
import space.arwndoprtma.ibooth.dash.graphics.Gfx
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.setValue
import kotlin.reflect.KProperty
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.ui.AppViewModel
import space.arwndoprtma.ibooth.dash.ui.Route
import kotlin.math.roundToInt

private class ComposeCells : CellFactory {
    private class Delegate<T>(val state: MutableState<T>) : Cell<T> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) { state.value = value }
    }
    override fun <T> cell(initial: T): Cell<T> = Delegate(mutableStateOf(initial))
}

class EditorSession(private val vm: AppViewModel, val route: Route.Editor) : EditorDocument(ComposeCells()) {
    val scope = route.scope
    val assets = EditorAssets()
    private val t get() = vm.strings

    var loaded by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var devices by mutableStateOf<List<KioskDevice>>(emptyList())
        private set
    var working by mutableStateOf(false)
        private set
    var assetsVersion by mutableIntStateOf(0)
    var wizard by mutableStateOf(route.id == null)
    var savedModal by mutableStateOf(false)
    /** Context menu anchor in canvas pixels, opened by right-click. */
    var contextMenu by mutableStateOf<Offset?>(null)
    var panTool by mutableStateOf(false)
    var preview by mutableStateOf(true)
    var snapEnabled by mutableStateOf(true)
    var rulers by mutableStateOf(true)
    var rulerUnit by mutableStateOf("px")
    var frameOpacity by mutableFloatStateOf(1f)
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    var panel by mutableStateOf<String?>(null)

    init { load() }

    fun load() {
        error = null
        vm.viewModelScope.launch {
            try {
                devices = runCatching { vm.repo.devices() }.getOrDefault(emptyList())
                val id = route.id
                if (id != null) {
                    val record = vm.repo.template(scope, id) ?: throw ApiException(404, t("mobile.templateMissing"))
                    reset(EditorTemplate.from(record), unsaved = false)
                } else reset(EditorTemplate.blank(t("editor.untitled")), unsaved = true)
                loaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = vm.describe(e)
            }
        }
    }

    override fun fit() { zoom = 1f; pan = Offset.Zero }

    override fun notify(key: String, vararg vars: Pair<String, Any>) = vm.toast(t(key, *vars))

    fun task(failure: String, block: suspend () -> Unit) {
        if (working) return
        working = true
        vm.viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                vm.toast(vm.describe(e))
            } catch (_: Exception) {
                vm.toast(t(failure))
            } finally {
                working = false
            }
        }
    }

    suspend fun importImage(uri: PickedImage, maxDim: Int = 4096, maxBytes: Int = 2 * 1024 * 1024): Pair<String, ImageBitmap> {
        val source = uri.decode(maxDim)
        val result = withContext(Dispatchers.Default) { Images.toWebp(source, maxBytes) }
        assets.images[result.first] = result.second
        return result
    }

    /** Returns detected slots and whether detection succeeded. */
    suspend fun analyze(frame: String, w: Int, h: Int): Pair<List<Layer>, String> {
        if (frame.isEmpty()) return fallbackSlots(w, h) to "editor.ai.noFrame"
        val bitmap = assets.images[frame] ?: Images.load(frame).also { assets.images[frame] = it }
        val boxes = withContext(Dispatchers.Default) {
            val px = Images.stretchedPixels(bitmap, w, h)
            detectSlotBoxes(px, w, h)
        }
        return if (boxes.isEmpty()) fallbackSlots(w, h) to "editor.ai.noTransparency" else boxesToSlots(boxes, w, h) to "editor.ai.detected"
    }

    private suspend fun applyAi(base: EditorTemplate) {
        val (slots, key) = analyze(base.frameImage, base.width, base.height)
        replaceSlots(base, slots)
        vm.toast(t("editor.toast.aiResult", "message" to t(key, "count" to slots.size), "count" to slots.size))
    }

    fun uploadFrame(uri: PickedImage) = task("editor.toast.frameProcessFailed") {
        vm.toast(t("editor.toast.compressingFrame"))
        val (src, bitmap) = importImage(uri)
        fit()
        applyAi(template.withFrame(src, bitmap.width, bitmap.height))
    }

    fun matchSlots() = task("editor.toast.frameProcessFailed") {
        vm.toast(t("editor.toast.analyzingSlots"))
        applyAi(template)
    }

    fun imageLayer(uri: PickedImage, replace: String?) = task("editor.toast.imageLoadFailed") {
        // Image layers are stored inline, so keep them well under the 1.5 MB layer budget.
        val (src, bitmap) = importImage(uri, maxDim = 1600, maxBytes = 400 * 1024)
        placeImage(src, bitmap.width, bitmap.height, replace)
    }

    fun save(target: EditorTemplate = template, sync: Boolean = false) {
        if (target.slots.isEmpty()) { vm.toast(t("editor.toast.needSlot")); return }
        task("editor.toast.saveFailed") {
            var frame = target.frameImage
            if (target.needsBake) {
                assets.prepare(target)
                assetsVersion++
                frame = withContext(Dispatchers.Default) {
                    val baked = Renderer.render(target, assets, bake = true)
                    Images.toWebp(baked).first.also { Gfx.release(baked) }
                }
            }
            val endpoint = templateEndpoint(scope)
            val id = target.id
            val res = if (id != null) vm.api("PATCH", "$endpoint/$id", target.payload(frame)) else vm.api("POST", endpoint, target.payload(frame))
            val saved = EditorTemplate.from(res.field<TemplateRecord>("template")).copy(layers = target.layers)
            markSaved(saved)
            vm.refresh()
            vm.toast(t("editor.toast.saved"))
            if (sync) syncNow() else savedModal = true
        }
    }

    fun syncKiosks() = task("editor.toast.syncFailed") { syncNow() }

    private suspend fun syncNow() {
        val res = vm.api("POST", "/api/tenant/templates/sync", EmptyJson)
        vm.toast(t("editor.toast.syncSent", "count" to res.int("syncedDevices")))
        savedModal = false
    }
}
