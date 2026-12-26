package com.antigravity.nimilauncher.data.plans

/**
 * Minimal JSON reader and writer for the plans file. `org.json` is only a stub in JVM unit tests,
 * and this avoids adding a dependency. Objects are [Map], arrays [List], numbers [Double].
 * Malformed input throws [IllegalArgumentException].
 */
internal object Json {
    private const val MAX_DEPTH = 32

    /** Serializes maps, lists, strings, booleans, finite numbers and null. */
    fun write(value: Any?): String = StringBuilder().also { write(value, it) }.toString()

    private fun write(value: Any?, out: StringBuilder) {
        when (value) {
            null, is Boolean, is Number -> out.append(value)
            is String -> quote(value, out)
            is Map<*, *> -> {
                out.append('{')
                value.entries.forEachIndexed { index, entry ->
                    if (index > 0) out.append(',')
                    quote(entry.key as String, out)
                    out.append(':')
                    write(entry.value, out)
                }
                out.append('}')
            }
            is List<*> -> {
                out.append('[')
                value.forEachIndexed { index, item ->
                    if (index > 0) out.append(',')
                    write(item, out)
                }
                out.append(']')
            }
            else -> throw IllegalArgumentException("Unsupported value")
        }
    }

    private fun quote(text: String, out: StringBuilder) {
        out.append('"')
        for (c in text) {
            when {
                c == '"' || c == '\\' -> out.append('\\').append(c)
                c < ' ' -> out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> out.append(c)
            }
        }
        out.append('"')
    }

    /** Parses one complete JSON document. */
    fun parse(text: String): Any? = Reader(text).document()

    private class Reader(private val text: String) {
        private var pos = 0

        fun document(): Any? {
            val value = value(0)
            skipSpace()
            require(pos == text.length) { "Trailing data" }
            return value
        }

        private fun value(depth: Int): Any? {
            require(depth < MAX_DEPTH) { "Too deep" }
            skipSpace()
            return when (peek()) {
                '{' -> obj(depth)
                '[' -> array(depth)
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> number()
            }
        }

        private fun obj(depth: Int): Map<String, Any?> {
            val result = LinkedHashMap<String, Any?>()
            pos++
            skipSpace()
            if (peek() == '}') {
                pos++
                return result
            }
            while (true) {
                skipSpace()
                require(peek() == '"') { "Key expected" }
                val key = string()
                skipSpace()
                require(next() == ':') { "Colon expected" }
                result[key] = value(depth + 1)
                skipSpace()
                when (next()) {
                    ',' -> Unit
                    '}' -> return result
                    else -> throw IllegalArgumentException("Bad object")
                }
            }
        }

        private fun array(depth: Int): List<Any?> {
            val result = ArrayList<Any?>()
            pos++
            skipSpace()
            if (peek() == ']') {
                pos++
                return result
            }
            while (true) {
                result += value(depth + 1)
                skipSpace()
                when (next()) {
                    ',' -> Unit
                    ']' -> return result
                    else -> throw IllegalArgumentException("Bad array")
                }
            }
        }

        private fun string(): String {
            val out = StringBuilder()
            pos++
            while (true) {
                val c = next()
                if (c == '"') return out.toString()
                if (c != '\\') {
                    out.append(c)
                    continue
                }
                when (val escape = next()) {
                    '"', '\\', '/' -> out.append(escape)
                    'b' -> out.append('\b')
                    'f' -> out.append('\u000c')
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    'u' -> {
                        require(pos + 4 <= text.length) { "Bad escape" }
                        out.append(text.substring(pos, pos + 4).toInt(16).toChar())
                        pos += 4
                    }
                    else -> throw IllegalArgumentException("Bad escape")
                }
            }
        }

        private fun number(): Double {
            val start = pos
            while (pos < text.length && text[pos] in "+-.eE0123456789") pos++
            return requireNotNull(text.substring(start, pos).toDoubleOrNull()) { "Bad value" }
        }

        private fun literal(word: String, result: Any?): Any? {
            require(text.startsWith(word, pos)) { "Bad value" }
            pos += word.length
            return result
        }

        private fun peek(): Char {
            require(pos < text.length) { "Unexpected end" }
            return text[pos]
        }

        private fun next(): Char = peek().also { pos++ }

        private fun skipSpace() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }
    }
}
