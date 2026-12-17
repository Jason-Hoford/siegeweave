package io.github.hoford.siegeweave.content

import java.math.BigDecimal

/** Thrown when content fails validation. Lists every problem found, each with the file and field it is in. */
class ContentException(
    val problems: List<String>,
) : Exception("Content has ${problems.size} problem(s):\n" + problems.joinToString("\n") { "  $it" })

/**
 * Reads the fields of one JSON object against a schema: each getter checks type and range, records problems in
 * [problems] rather than throwing, and [done] reports any field nobody asked for (usually a typo).
 */
internal class ObjReader(
    private val obj: JsonObject,
    val path: String,
    val problems: MutableList<String>,
) {
    private val used = HashSet<String>()

    fun problem(message: String) {
        problems += "$path: $message"
    }

    fun has(key: String): Boolean = key in obj.fields

    private fun get(key: String): JsonValue? {
        used += key
        return obj.fields[key]
    }

    private fun missing(key: String) = problem("missing \"$key\"")

    fun string(
        key: String,
        default: String? = null,
    ): String =
        when (val v = get(key)) {
            is JsonString -> v.value
            null -> default ?: "".also { missing(key) }
            else -> "".also { problem("\"$key\" must be a string") }
        }

    fun bool(
        key: String,
        default: Boolean,
    ): Boolean =
        when (val v = get(key)) {
            is JsonBool -> v.value
            null -> default
            else -> default.also { problem("\"$key\" must be true or false") }
        }

    /** A whole number in [min]..[max]. */
    fun int(
        key: String,
        min: Int,
        max: Int,
        default: Int? = null,
    ): Int = number(key, 0, min.toLong(), max.toLong(), default)

    /** A decimal with at most 3 places in [min]..[max] (given as whole units), returned in thousandths. */
    fun milli(
        key: String,
        min: Int,
        max: Int,
        default: Int? = null,
    ): Int = number(key, 3, min * 1000L, max * 1000L, default)

    private fun number(
        key: String,
        places: Int,
        min: Long,
        max: Long,
        default: Int?,
    ): Int {
        val v = get(key)
        if (v == null) return default ?: 0.also { missing(key) }
        if (v !is JsonNumber) return 0.also { problem("\"$key\" must be a number") }
        return toScaled(v.value, places, min, max) { problem("\"$key\" $it") }
    }

    inline fun <reified E : Enum<E>> enum(
        key: String,
        default: E? = null,
    ): E {
        val all = enumValues<E>()
        if (!has(key) && default != null) return default.also { used += key }
        val text = string(key)
        return all.firstOrNull { it.name.equals(text, ignoreCase = true) }
            ?: all[0].also { if (text.isNotEmpty()) problem("\"$key\" is \"$text\"; expected one of ${names(all)}") }
    }

    fun names(all: Array<out Enum<*>>): String = all.joinToString(", ") { it.name.lowercase() }

    fun obj(key: String): ObjReader? =
        when (val v = get(key)) {
            is JsonObject -> ObjReader(v, "$path.$key", problems)
            null -> null
            else -> null.also { problem("\"$key\" must be an object") }
        }

    /** The fields of a required object, unread, for callers that merge objects before reading them. */
    fun rawObject(key: String): Map<String, JsonValue> =
        when (val v = get(key)) {
            is JsonObject -> v.fields
            null -> emptyMap<String, JsonValue>().also { missing(key) }
            else -> emptyMap<String, JsonValue>().also { problem("\"$key\" must be an object") }
        }

    fun objects(
        key: String,
        required: Boolean = true,
    ): List<ObjReader> =
        array(key, required).mapIndexedNotNull { i, v ->
            if (v is JsonObject) {
                ObjReader(v, "$path.$key[$i]", problems)
            } else {
                null.also { problem("\"$key\"[$i] must be an object") }
            }
        }

    fun strings(
        key: String,
        required: Boolean = true,
    ): List<String> =
        array(key, required).mapIndexedNotNull { i, v ->
            if (v is JsonString) v.value else null.also { problem("\"$key\"[$i] must be a string") }
        }

    fun array(
        key: String,
        required: Boolean = true,
    ): List<JsonValue> =
        when (val v = get(key)) {
            is JsonArray -> v.items
            null -> emptyList<JsonValue>().also { if (required) missing(key) }
            else -> emptyList<JsonValue>().also { problem("\"$key\" must be an array") }
        }

    /** Every remaining field as a number in thousandths: free-form parameters for behaviour not simulated yet. */
    fun restAsMilli(): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for ((k, v) in obj.fields) {
            if (k in used) continue
            used += k
            if (v is JsonNumber) {
                out[k] = toScaled(v.value, 3, -1_000_000_000L, 1_000_000_000L) { problem("\"$k\" $it") }
            } else {
                problem("\"$k\" must be a number")
            }
        }
        return out
    }

    fun done() {
        for (k in obj.fields.keys) if (k !in used) problem("unknown field \"$k\"")
    }

    companion object {
        /** [value] times 10^[places] as an Int in [min]..[max], calling [fail] and returning 0 if it does not fit. */
        fun toScaled(
            value: BigDecimal,
            places: Int,
            min: Long,
            max: Long,
            fail: (String) -> Unit,
        ): Int {
            val scaled = value.movePointRight(places)
            val exact =
                try {
                    scaled.longValueExact()
                } catch (_: ArithmeticException) {
                    fail(if (places == 0) "must be a whole number" else "can have at most $places decimal places")
                    return 0
                }
            if (exact < min || exact > max) {
                val unit = BigDecimal.TEN.pow(places)
                fail("must be between ${BigDecimal(min).divide(unit)} and ${BigDecimal(max).divide(unit)}")
                return 0
            }
            return exact.toInt()
        }
    }
}
