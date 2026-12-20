@file:OptIn(ExperimentalObjCRefinement::class)

package org.json

import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC

/*
 * Android's org.json, as far as the shared code uses it, for the iOS build: the same names and the same rules (numbers
 * as text, text as numbers, JSON null as JSONObject.NULL).
 */

class JSONException(message: String) : RuntimeException(message)

private object JsonNull {
    override fun toString() = "null"
}

/** Text as Android's org.json gives it: numbers and null too. */
private fun asString(v: Any?): String? = when (v) {
    null -> null
    is String -> v
    else -> v.toString()
}

private fun asDouble(v: Any?): Double? = when (v) {
    is Double -> v
    is Number -> v.toDouble()
    is String -> v.trim().toDoubleOrNull()
    else -> null
}

private fun asInt(v: Any?): Int? = when (v) {
    is Int -> v
    is Number -> v.toInt()
    is String -> v.trim().toDoubleOrNull()?.toInt()
    else -> null
}

private fun asLong(v: Any?): Long? = when (v) {
    is Long -> v
    is Number -> v.toLong()
    is String -> v.trim().toDoubleOrNull()?.toLong()
    else -> null
}

private fun asBoolean(v: Any?): Boolean? = when (v) {
    is Boolean -> v
    is String -> when (v.lowercase()) { "true" -> true; "false" -> false; else -> null }
    else -> null
}

private fun mismatch(where: Any, v: Any?, type: String) = JSONException("Value $v at $where of type ${v?.let { it::class.simpleName }} cannot be converted to $type")

class JSONObject {
    internal val map = LinkedHashMap<String, Any?>()

    constructor()

    constructor(json: String) {
        val v = JsonReader(json).document()
        if (v !is JSONObject) throw JSONException("Value is not a JSONObject")
        map.putAll(v.map)
    }

    fun length(): Int = map.size
    fun has(name: String): Boolean = map.containsKey(name)
    fun isNull(name: String): Boolean = map[name].let { it == null || it === NULL }
    fun keys(): Iterator<String> = map.keys.iterator()
    fun opt(name: String): Any? = map[name]
    fun get(name: String): Any = map[name] ?: throw JSONException("No value for $name")

    fun getString(name: String): String = get(name).let { asString(it) ?: throw mismatch(name, it, "String") }
    fun getInt(name: String): Int = get(name).let { asInt(it) ?: throw mismatch(name, it, "int") }
    fun getLong(name: String): Long = get(name).let { asLong(it) ?: throw mismatch(name, it, "long") }
    fun getDouble(name: String): Double = get(name).let { asDouble(it) ?: throw mismatch(name, it, "double") }
    fun getBoolean(name: String): Boolean = get(name).let { asBoolean(it) ?: throw mismatch(name, it, "boolean") }
    fun getJSONObject(name: String): JSONObject = get(name).let { it as? JSONObject ?: throw mismatch(name, it, "JSONObject") }
    fun getJSONArray(name: String): JSONArray = get(name).let { it as? JSONArray ?: throw mismatch(name, it, "JSONArray") }

    fun optString(name: String, fallback: String = ""): String = asString(opt(name)) ?: fallback
    fun optInt(name: String, fallback: Int = 0): Int = asInt(opt(name)) ?: fallback
    fun optLong(name: String, fallback: Long = 0L): Long = asLong(opt(name)) ?: fallback
    fun optDouble(name: String, fallback: Double = Double.NaN): Double = asDouble(opt(name)) ?: fallback
    fun optBoolean(name: String, fallback: Boolean = false): Boolean = asBoolean(opt(name)) ?: fallback
    fun optJSONObject(name: String): JSONObject? = opt(name) as? JSONObject
    fun optJSONArray(name: String): JSONArray? = opt(name) as? JSONArray

    fun put(name: String, value: Any?): JSONObject {
        if (value == null) map.remove(name) else map[name] = value
        return this
    }

    companion object {
        /** JSON's null, as Android has it. Not for Swift: there NULL is C's. */
        @HiddenFromObjC
        val NULL: Any = JsonNull
    }
}

class JSONArray {
    internal val list = ArrayList<Any?>()

    constructor()

    constructor(json: String) {
        val v = JsonReader(json).document()
        if (v !is JSONArray) throw JSONException("Value is not a JSONArray")
        list.addAll(v.list)
    }

    constructor(items: Collection<*>) {
        list.addAll(items)
    }

    fun length(): Int = list.size
    fun opt(index: Int): Any? = list.getOrNull(index)
    fun get(index: Int): Any = list.getOrNull(index) ?: throw JSONException("Index $index out of range [0..${list.size})")
    fun isNull(index: Int): Boolean = opt(index).let { it == null || it === JSONObject.NULL }

    fun getString(index: Int): String = get(index).let { asString(it) ?: throw mismatch(index, it, "String") }
    fun getInt(index: Int): Int = get(index).let { asInt(it) ?: throw mismatch(index, it, "int") }
    fun getLong(index: Int): Long = get(index).let { asLong(it) ?: throw mismatch(index, it, "long") }
    fun getDouble(index: Int): Double = get(index).let { asDouble(it) ?: throw mismatch(index, it, "double") }
    fun getBoolean(index: Int): Boolean = get(index).let { asBoolean(it) ?: throw mismatch(index, it, "boolean") }
    fun getJSONObject(index: Int): JSONObject = get(index).let { it as? JSONObject ?: throw mismatch(index, it, "JSONObject") }
    fun getJSONArray(index: Int): JSONArray = get(index).let { it as? JSONArray ?: throw mismatch(index, it, "JSONArray") }

    fun optString(index: Int, fallback: String = ""): String = asString(opt(index)) ?: fallback
    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject
    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray

    fun put(value: Any?): JSONArray {
        list.add(value ?: JSONObject.NULL)
        return this
    }
}

/** Reads JSON text into JSONObject, JSONArray, String, Int, Long, Double, Boolean and JSONObject.NULL. */
private class JsonReader(private val s: String) {
    private var i = 0

    fun document(): Any {
        val v = value()
        space()
        if (i != s.length) fail("Unexpected text after the value")
        return v
    }

    private fun fail(why: String): Nothing = throw JSONException("$why at character $i")

    private fun space() {
        while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
    }

    private fun value(): Any {
        space()
        if (i >= s.length) fail("End of input")
        return when (s[i]) {
            '{' -> obj()
            '[' -> arr()
            '"' -> string()
            't' -> word("true", true)
            'f' -> word("false", false)
            'n' -> word("null", JSONObject.NULL)
            else -> number()
        }
    }

    private fun word(w: String, v: Any): Any {
        if (!s.startsWith(w, i)) fail("Unexpected character")
        i += w.length
        return v
    }

    private fun obj(): JSONObject {
        val o = JSONObject()
        i++
        space()
        if (i < s.length && s[i] == '}') { i++; return o }
        while (true) {
            space()
            if (i >= s.length || s[i] != '"') fail("Expected a name")
            val key = string()
            space()
            if (i >= s.length || s[i] != ':') fail("Expected ':'")
            i++
            o.map[key] = value()
            space()
            if (i >= s.length) fail("Unterminated object")
            when (s[i++]) {
                ',' -> continue
                '}' -> return o
                else -> fail("Expected ',' or '}'")
            }
        }
    }

    private fun arr(): JSONArray {
        val a = JSONArray()
        i++
        space()
        if (i < s.length && s[i] == ']') { i++; return a }
        while (true) {
            a.list.add(value())
            space()
            if (i >= s.length) fail("Unterminated array")
            when (s[i++]) {
                ',' -> continue
                ']' -> return a
                else -> fail("Expected ',' or ']'")
            }
        }
    }

    private fun string(): String {
        i++   // the opening quote
        val start = i
        // Most strings have no escapes: one cut.
        while (i < s.length && s[i] != '"' && s[i] != '\\') i++
        if (i < s.length && s[i] == '"') return s.substring(start, i++)
        val sb = StringBuilder().append(s, start, i)
        while (true) {
            if (i >= s.length) fail("Unterminated string")
            val c = s[i++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (i >= s.length) fail("Unterminated escape")
                    when (val e = s[i++]) {
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'r' -> sb.append('\r')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            if (i + 4 > s.length) fail("Bad escape")
                            sb.append(s.substring(i, i + 4).toInt(16).toChar())
                            i += 4
                        }
                        else -> sb.append(e)
                    }
                }
                else -> sb.append(c)
            }
        }
    }

    private fun number(): Any {
        val start = i
        while (i < s.length && (s[i] in '0'..'9' || s[i] == '-' || s[i] == '+' || s[i] == '.' || s[i] == 'e' || s[i] == 'E')) i++
        if (i == start) fail("Unexpected character '${s[i]}'")
        val t = s.substring(start, i)
        if (t.none { it == '.' || it == 'e' || it == 'E' }) {
            t.toLongOrNull()?.let { return if (it in Int.MIN_VALUE..Int.MAX_VALUE) it.toInt() else it }
        }
        return t.toDoubleOrNull() ?: fail("Bad number $t")
    }
}
