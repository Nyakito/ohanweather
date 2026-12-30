package com.ohansoftwares.ohanweather.core

/**
 * A small JSON reader, enough for Open-Meteo's answers, so the core needs no library.
 * Objects become Map<String, Any?>, arrays List<Any?>, numbers Double, plus String, Boolean and null.
 */
object Json {
    fun parse(text: String): Any? = Reader(text).run { val v = value(); space(); require(i == s.length) { "Trailing text at $i" }; v }

    private class Reader(val s: String) {
        var i = 0
        fun space() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            space()
            require(i < s.length) { "Unexpected end" }
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", null)
                else -> if (c == '-' || c.isDigit()) num() else error("Unexpected '$c' at $i")
            }
        }
        fun word(w: String, v: Any?): Any? { require(s.startsWith(w, i)) { "Bad word at $i" }; i += w.length; return v }
        fun num(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            return s.substring(start, i).toDouble()
        }
        fun str(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                require(i < s.length) { "Unclosed string" }
                when (val c = s[i++]) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        when (val e = s[i++]) {
                            'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                            'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
        fun arr(): List<Any?> {
            i++
            val out = ArrayList<Any?>()
            space()
            if (s[i] == ']') { i++; return out }
            while (true) {
                out += value(); space()
                when (s[i++]) { ',' -> continue; ']' -> return out; else -> error("Expected , or ] at ${i - 1}") }
            }
        }
        fun obj(): Map<String, Any?> {
            i++
            val out = LinkedHashMap<String, Any?>()
            space()
            if (s[i] == '}') { i++; return out }
            while (true) {
                space(); val k = str(); space()
                require(s[i++] == ':') { "Expected : at ${i - 1}" }
                out[k] = value(); space()
                when (s[i++]) { ',' -> continue; '}' -> return out; else -> error("Expected , or } at ${i - 1}") }
            }
        }
    }

    /** Writes a string as a JSON string literal. */
    fun quote(s: String) = buildString {
        append('"')
        for (c in s) when (c) {
            '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
            else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
        }
        append('"')
    }
}

@Suppress("UNCHECKED_CAST")
internal fun Any?.obj(key: String): Map<String, Any?>? = (this as? Map<String, Any?>)?.get(key) as? Map<String, Any?>
internal fun Any?.list(key: String): List<Any?> = ((this as? Map<*, *>)?.get(key) as? List<Any?>).orEmpty()
internal fun Any?.num(key: String): Double? = (this as? Map<*, *>)?.get(key) as? Double
internal fun Any?.str(key: String): String? = (this as? Map<*, *>)?.get(key) as? String
