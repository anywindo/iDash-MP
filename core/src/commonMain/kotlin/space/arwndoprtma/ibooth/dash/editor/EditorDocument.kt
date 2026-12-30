package space.arwndoprtma.ibooth.dash.editor

import space.arwndoprtma.ibooth.dash.data.nowMillis
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.reflect.KProperty

/** Storage for observable editor state, so each UI toolkit can observe it its own way. */
interface Cell<T> {
    operator fun getValue(thisRef: Any?, property: KProperty<*>): T
    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T)
}

interface CellFactory {
    fun <T> cell(initial: T): Cell<T>
}

/** Template being edited, with undo history, selection, and layer operations. */
open class EditorDocument(cells: CellFactory) {
    var template by cells.cell(EditorTemplate.blank())
        protected set
    var selection by cells.cell<List<String>>(emptyList())
    var past by cells.cell<List<EditorTemplate>>(emptyList())
        private set
    var future by cells.cell<List<EditorTemplate>>(emptyList())
        private set
    var dirty by cells.cell(true)
        protected set
    var clipboard by cells.cell<List<Layer>>(emptyList())
        private set
    var multiSelect by cells.cell(false)
    var guides by cells.cell<List<Guide>>(emptyList())
    var snapGuides by cells.cell<List<Guide>>(emptyList())
    protected var lastKey: String? = null
    private var lastTime = 0L
    private var gestureStart: EditorTemplate? = null

    val layers get() = template.layers
    val selected get() = layers.filter { it.id in selection }
    val single get() = selected.singleOrNull()

    /** Reports the outcome of an operation as a translation key. */
    open fun notify(key: String, vararg vars: Pair<String, Any>) {}

    fun markSaved(saved: EditorTemplate) {
        template = saved
        dirty = false
        lastKey = null
        pruneSelection()
    }

    fun reset(next: EditorTemplate, unsaved: Boolean = true) {
        template = next
        past = emptyList()
        future = emptyList()
        selection = emptyList()
        dirty = unsaved
        fit()
    }

    open fun fit() {}

    /** Applies a change. Consecutive edits sharing [key] collapse into one undo step. */
    fun update(next: EditorTemplate, key: String? = null) {
        if (next == template) return
        val now = nowMillis()
        if (key == null || key != lastKey || now - lastTime > 1_200) commit(template)
        lastKey = key
        lastTime = now
        template = next
        dirty = true
        pruneSelection()
    }

    private fun commit(previous: EditorTemplate) {
        past = (past + previous).takeLast(50)
        future = emptyList()
    }

    fun pruneSelection() {
        val ids = layers.mapTo(HashSet()) { it.id }
        if (selection.any { it !in ids }) selection = selection.filter { it in ids }
    }

    fun undo() {
        val previous = past.lastOrNull() ?: return
        future = listOf(template) + future
        past = past.dropLast(1)
        template = previous.copy(id = template.id)
        dirty = true; lastKey = null; pruneSelection()
    }

    fun redo() {
        val next = future.firstOrNull() ?: return
        past = past + template
        future = future.drop(1)
        template = next.copy(id = template.id)
        dirty = true; lastKey = null; pruneSelection()
    }

    fun beginGesture() { gestureStart = template; lastKey = null }

    fun gesture(next: List<Layer>) { template = template.copy(layers = next) }

    fun endGesture() {
        val start = gestureStart ?: return
        gestureStart = null
        snapGuides = emptyList()
        if (start != template) { commit(start); dirty = true }
    }

    fun cancelGesture() {
        gestureStart?.let { template = it }
        gestureStart = null
        snapGuides = emptyList()
    }

    fun setLayers(next: List<Layer>, key: String? = null) = update(template.copy(layers = next), key)

    fun select(id: String?) {
        selection = when {
            id == null -> if (multiSelect) selection else emptyList()
            multiSelect -> if (id in selection) selection - id else selection + id
            else -> listOf(id)
        }
    }

    fun edit(id: String, vararg changes: Pair<String, Any?>) {
        val next = layers.map { if (it.id == id) constrain(it.with(*changes), template.width, template.height) else it }
        setLayers(next, "$id:${changes.first().first}")
    }

    fun editMany(changes: Map<String, List<Pair<String, Any?>>>) {
        if (changes.isEmpty()) return
        setLayers(layers.map { l -> changes[l.id]?.let { constrain(l.with(*it.toTypedArray()), template.width, template.height) } ?: l })
    }

    fun add(type: String, vararg overrides: Pair<String, Any?>) {
        val count = layers.count { it.type == type } + 1
        var layer = createLayer(type, "name" to "${type.replaceFirstChar(Char::uppercase)} $count")
        val w = minOf(layer.w, template.width.toDouble())
        val h = minOf(layer.h, template.height.toDouble())
        layer = layer.with("width" to w, "height" to h, "x" to ((template.width - w) / 2).roundToInt(), "y" to ((template.height - h) / 2).roundToInt())
            .with(*overrides)
        layer = constrain(
            layer.with("x" to clampPos(layer.x, template.width - layer.w), "y" to clampPos(layer.y, template.height - layer.h)),
            template.width, template.height,
        )
        setLayers(layers + layer)
        selection = listOf(layer.id)
    }

    fun delete(ids: Collection<String> = selection) {
        setLayers(layers.filter { it.id !in ids })
        selection = selection.filter { it !in ids }
    }

    private fun insertCopies(source: List<Layer>) {
        if (source.isEmpty()) return
        val copies = source.map { l ->
            cloneLayer(l).with(
                "name" to "${l.name} Copy",
                "x" to clampPos(l.x + 24, template.width - l.w),
                "y" to clampPos(l.y + 24, template.height - l.h),
            )
        }
        setLayers(layers + copies)
        selection = copies.map { it.id }
    }

    fun duplicate() = insertCopies(selected)

    fun copy() {
        if (selected.isEmpty()) return
        clipboard = selected
        notify("editor.toast.layersCopied", "count" to clipboard.size)
    }

    fun paste() = insertCopies(clipboard)

    fun move(delta: Int, id: String? = selection.firstOrNull()) {
        val index = layers.indexOfFirst { it.id == id }
        val target = (index + delta).coerceIn(0, layers.lastIndex.coerceAtLeast(0))
        if (index < 0 || target == index) return
        val next = layers.toMutableList()
        next.add(target, next.removeAt(index))
        setLayers(next)
    }

    fun group() {
        val (next, id) = groupLayers(layers, selection.toSet()) ?: return
        setLayers(next)
        selection = listOf(id)
        multiSelect = false
    }

    fun ungroup(id: String? = selection.firstOrNull()) {
        val (next, ids) = ungroupLayer(layers, id ?: return) ?: return
        setLayers(next)
        selection = ids
    }

    fun flip(prop: String) = editMany(selected.associate { it.id to listOf(prop to !it.bool(prop)) })

    fun align(mode: String) {
        val targets = selected.filter { !it.locked }
        if (targets.size < 2) return
        val minX = targets.minOf { it.x }; val minY = targets.minOf { it.y }
        val maxX = targets.maxOf { it.x + it.w }; val maxY = targets.maxOf { it.y + it.h }
        editMany(targets.associate { l ->
            l.id to listOf(
                when (mode) {
                    "left" -> "x" to minX
                    "right" -> "x" to maxX - l.w
                    "centerH" -> "x" to ((minX + maxX) / 2 - l.w / 2).roundToInt()
                    "top" -> "y" to minY
                    "bottom" -> "y" to maxY - l.h
                    else -> "y" to ((minY + maxY) / 2 - l.h / 2).roundToInt()
                },
            )
        })
    }

    fun nudge(dx: Int, dy: Int) = editMany(selected.filter { !it.locked }.associate { it.id to listOf("x" to it.x + dx, "y" to it.y + dy) })

    fun changePreset(id: String) {
        val p = canvasPreset(id)
        val nw = (p.mmWidth / 25.4 * p.dpi).roundToInt()
        val nh = (p.mmHeight / 25.4 * p.dpi).roundToInt()
        val sx = nw.toDouble() / template.width
        val sy = nh.toDouble() / template.height
        fun scale(l: Layer): Layer {
            val slot = l.type == "slot"
            val scaled = l.with(
                "x" to (l.x * sx).roundToInt(), "y" to (l.y * sy).roundToInt(),
                "width" to maxOf(if (slot) 60 else 12, (l.w * sx).roundToInt()),
                "height" to maxOf(if (slot) 60 else 4, (l.h * sy).roundToInt()),
            )
            return if (l.type == "group") scaled.withChildren(l.children.map(::scale)) else scaled
        }
        update(template.copy(presetId = p.id, dpi = p.dpi, width = nw, height = nh, layers = layers.map(::scale)))
        fit()
    }

    fun replaceSlots(base: EditorTemplate, slots: List<Layer>) {
        update(base.copy(layers = slots + base.layers.filter { it.type != "slot" }))
        selection = slots.take(1).map { it.id }
    }

    fun applyLayout(cols: Int, rows: Int, margin: Int, gap: Int, radius: Int) {
        val slots = gridSlots(cols, rows, template.width, template.height, margin, gap, radius)
        replaceSlots(template, slots)
        notify("editor.toast.layoutApplied", "cols" to cols, "rows" to rows, "count" to slots.size)
    }

    fun distributeSlots(horizontal: Boolean) {
        val moved = distribute(layers.filter { it.type == "slot" }, horizontal)
        if (moved.isNotEmpty()) setLayers(layers.map { moved[it.id] ?: it })
    }

    fun matchSlotSizes() {
        val slots = layers.filter { it.type == "slot" }
        if (slots.size < 2) return
        val ref = selected.firstOrNull { it.type == "slot" } ?: slots.first()
        val w = ref.w.coerceIn(60.0, template.width.toDouble())
        val h = ref.h.coerceIn(60.0, template.height.toDouble())
        setLayers(layers.map { l ->
            if (l.type == "slot") l.with("width" to w, "height" to h, "x" to clampPos(l.x, template.width - w), "y" to clampPos(l.y, template.height - h)) else l
        })
        notify("editor.toast.slotsMatched", "width" to w.roundToInt(), "height" to h.roundToInt())
    }

    fun radiusAll(radius: Int) = setLayers(layers.map { if (it.type == "slot") it.with("radius" to radius.coerceIn(0, 160)) else it }, "radiusAll")

}

fun scaleChildren(children: List<Layer>, sx: Double, sy: Double): List<Layer> = children.map { c ->
    val n = c.with("x" to c.x * sx, "y" to c.y * sy, "width" to c.w * sx, "height" to c.h * sy)
    if (c.type == "group") n.withChildren(scaleChildren(c.children, sx, sy)) else n
}

