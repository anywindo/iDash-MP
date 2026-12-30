package space.arwndoprtma.ibooth.dash.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

val EmptyJson = JsonObject(emptyMap())

fun JsonElement?.asBool(): Boolean? = (this as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

fun JsonElement?.asDouble(): Double? = (this as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }

fun JsonObject.str(key: String, default: String = ""): String = string(key) ?: default

fun JsonObject.bool(key: String, default: Boolean = false): Boolean = this[key].asBool() ?: default

fun JsonObject.num(key: String, default: Double = 0.0): Double = this[key].asDouble() ?: default

fun JsonObject.int(key: String, default: Int = 0): Int = num(key, default.toDouble()).toInt()

fun JsonObject.obj(key: String): JsonObject = this[key] as? JsonObject ?: EmptyJson

fun JsonObject.objs(key: String): List<JsonObject> = (this[key] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

fun JsonObject.has(key: String): Boolean = this[key].let { it != null && it !is JsonNull }

fun JsonObject.with(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(this + jsonOf(*pairs))

fun JsonObject.with(other: JsonObject): JsonObject = JsonObject(this + other)

fun JsonObject.without(vararg keys: String): JsonObject = JsonObject(this - keys.toSet())
