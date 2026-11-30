package com.ignacioli.finecoach.core.interop.canonical

import java.math.BigDecimal
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.Locale

/**
 * Strict, iterative, pure-Kotlin RFC 8259 JSON decoder (spec.md Q10).
 *
 * Rejects fail-closed:
 * - Malformed UTF-8 or UTF-8 BOM (`INVALID_UTF8`)
 * - Duplicate object keys including escape-normalized duplicates (`DUPLICATE_KEY`)
 * - Trailing non-whitespace content (`TRAILING_CONTENT`)
 * - Illegal escapes, malformed `\uXXXX`, unpaired UTF-16 surrogates (`INVALID_ESCAPE`)
 * - Unescaped control chars U+0000..U+001F inside strings (`INVALID_STRING_CHARACTER`)
 * - `NaN`, `Infinity`, `-Infinity`, `+Infinity` (`NON_FINITE_NUMBER`)
 * - Non-RFC-8259 numbers: leading `+`, leading zeros, `.5`, `1.`, incomplete exponent (`INVALID_NUMBER`)
 * - Exceeded depth / string UTF-8 / input length / numeric exponent ceilings (`LIMIT_EXCEEDED`; fcbk-v1.md:171-172)
 * - Trailing commas, comments, single-quoted strings, empty input (`MALFORMED_JSON`)
 */
object CanonicalJsonDecoder {
    private const val MAX_NUMBER_TOKEN_LENGTH = 1_024

    fun decode(
        utf8Bytes: ByteArray,
        profile: CanonicalJsonProfile = CanonicalJsonProfile.FCBK,
    ): JsonValue {
        if (profile.maxInputBytes != null && utf8Bytes.size > profile.maxInputBytes) {
            throw CanonicalJsonException(
                CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                "Input JSON byte length ${utf8Bytes.size} exceeds limit ${profile.maxInputBytes}",
            )
        }
        if (utf8Bytes.size >= 3 &&
            utf8Bytes[0] == 0xEF.toByte() &&
            utf8Bytes[1] == 0xBB.toByte() &&
            utf8Bytes[2] == 0xBF.toByte()
        ) {
            throw CanonicalJsonException(
                CanonicalJsonErrorCode.INVALID_UTF8,
                "UTF-8 BOM is forbidden in strict JSON",
            )
        }
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(utf8Bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            throw CanonicalJsonException(
                CanonicalJsonErrorCode.INVALID_UTF8,
                "Invalid UTF-8 byte sequence in JSON input",
                e,
            )
        }
        return Parser(text, profile).parseRoot()
    }

    fun decode(
        text: String,
        profile: CanonicalJsonProfile = CanonicalJsonProfile.FCBK,
    ): JsonValue {
        val utf8Count = CanonicalJsonEncoder.validatedUtf8ByteCount(text)
        if (profile.maxInputBytes != null && utf8Count > profile.maxInputBytes) {
            throw CanonicalJsonException(
                CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                "Input JSON byte length $utf8Count exceeds limit ${profile.maxInputBytes}",
            )
        }
        if (text.isNotEmpty() && text[0] == '\uFEFF') {
            throw CanonicalJsonException(
                CanonicalJsonErrorCode.INVALID_UTF8,
                "BOM character is forbidden in strict JSON",
            )
        }
        return Parser(text, profile).parseRoot()
    }

    private sealed interface ContainerFrame {
        val depth: Int

        class ArrayFrame(
            override val depth: Int,
            val elements: MutableList<JsonValue> = ArrayList(),
        ) : ContainerFrame

        class ObjectFrame(
            override val depth: Int,
            val entries: LinkedHashMap<String, JsonValue> = LinkedHashMap(),
            var pendingKey: String? = null,
        ) : ContainerFrame
    }

    private enum class Expect {
        VALUE,
        ARRAY_FIRST_OR_END,
        ARRAY_COMMA_OR_END,
        OBJECT_FIRST_KEY_OR_END,
        OBJECT_KEY,
        OBJECT_COMMA_OR_END,
        EOF,
    }

    private class Parser(
        private val input: String,
        private val profile: CanonicalJsonProfile,
    ) {
        private var pos: Int = 0

        fun parseRoot(): JsonValue {
            val frames = ArrayDeque<ContainerFrame>()
            var expect = Expect.VALUE
            var root: JsonValue? = null

            fun currentValueDepth(): Int = frames.lastOrNull()?.let { it.depth + 1 } ?: 0

            fun checkDepth(depth: Int) {
                // Match iOS depth counting: root = 0, children = parent + 1, reject when depth > maxDepth
                // (fcbk-v1.md:172; FineCoachBackupV1.swift:276,281,314,370).
                if (profile.maxDepth != null && depth > profile.maxDepth) {
                    throw CanonicalJsonException(
                        CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                        "JSON nesting depth $depth exceeds limit ${profile.maxDepth}",
                    )
                }
            }

            fun deliverValue(value: JsonValue): Expect {
                val parent = frames.lastOrNull()
                if (parent == null) {
                    root = value
                    return Expect.EOF
                }
                return when (parent) {
                    is ContainerFrame.ArrayFrame -> {
                        parent.elements.add(value)
                        Expect.ARRAY_COMMA_OR_END
                    }
                    is ContainerFrame.ObjectFrame -> {
                        val key = parent.pendingKey
                            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.MALFORMED_JSON, "Internal parser state error")
                        parent.pendingKey = null
                        if (parent.entries.containsKey(key)) {
                            throw CanonicalJsonException(
                                CanonicalJsonErrorCode.DUPLICATE_KEY,
                                "Duplicate JSON object key at offset $pos",
                            )
                        }
                        parent.entries[key] = value
                        Expect.OBJECT_COMMA_OR_END
                    }
                }
            }

            while (true) {
                skipWhitespace()
                when (expect) {
                    Expect.EOF -> {
                        if (pos < input.length) {
                            throw CanonicalJsonException(
                                CanonicalJsonErrorCode.TRAILING_CONTENT,
                                "Trailing content at offset $pos",
                            )
                        }
                        return root ?: throw CanonicalJsonException(
                            CanonicalJsonErrorCode.MALFORMED_JSON,
                            "Empty JSON input",
                        )
                    }

                    Expect.ARRAY_FIRST_OR_END -> {
                        if (pos >= input.length) {
                            throw CanonicalJsonException(CanonicalJsonErrorCode.MALFORMED_JSON, "Unterminated JSON array")
                        }
                        if (input[pos] == ']') {
                            pos += 1
                            val completed = frames.removeLast() as ContainerFrame.ArrayFrame
                            expect = deliverValue(JsonArray(completed.elements))
                        } else {
                            expect = Expect.VALUE
                        }
                    }

                    Expect.ARRAY_COMMA_OR_END -> {
                        if (pos >= input.length) {
                            throw CanonicalJsonException(CanonicalJsonErrorCode.MALFORMED_JSON, "Unterminated JSON array")
                        }
                        when (input[pos]) {
                            ',' -> {
                                pos += 1
                                expect = Expect.VALUE
                            }
                            ']' -> {
                                pos += 1
                                val completed = frames.removeLast() as ContainerFrame.ArrayFrame
                                expect = deliverValue(JsonArray(completed.elements))
                            }
                            else -> throw CanonicalJsonException(
                                CanonicalJsonErrorCode.MALFORMED_JSON,
                                "Expected ',' or ']' in array at offset $pos",
                            )
                        }
                    }

                    Expect.OBJECT_FIRST_KEY_OR_END -> {
                        if (pos >= input.length) {
                            throw CanonicalJsonException(CanonicalJsonErrorCode.MALFORMED_JSON, "Unterminated JSON object")
                        }
                        if (input[pos] == '}') {
                            pos += 1
                            val completed = frames.removeLast() as ContainerFrame.ObjectFrame
                            expect = deliverValue(JsonObject.fromMap(completed.entries))
                        } else {
                            expect = Expect.OBJECT_KEY
                        }
                    }

                    Expect.OBJECT_KEY -> {
                        if (pos >= input.length || input[pos] != '"') {
                            throw CanonicalJsonException(
                                CanonicalJsonErrorCode.MALFORMED_JSON,
                                "Expected object string key at offset $pos",
                            )
                        }
                        val key = parseString()
                        val frame = frames.last() as ContainerFrame.ObjectFrame
                        if (frame.entries.containsKey(key)) {
                            throw CanonicalJsonException(
                                CanonicalJsonErrorCode.DUPLICATE_KEY,
                                "Duplicate JSON object key at offset $pos",
                            )
                        }
                        skipWhitespace()
                        if (pos >= input.length || input[pos] != ':') {
                            throw CanonicalJsonException(
                                CanonicalJsonErrorCode.MALFORMED_JSON,
                                "Expected ':' after object key at offset $pos",
                            )
                        }
                        pos += 1
                        frame.pendingKey = key
                        expect = Expect.VALUE
                    }

                    Expect.OBJECT_COMMA_OR_END -> {
                        if (pos >= input.length) {
                            throw CanonicalJsonException(CanonicalJsonErrorCode.MALFORMED_JSON, "Unterminated JSON object")
                        }
                        when (input[pos]) {
                            ',' -> {
                                pos += 1
                                expect = Expect.OBJECT_KEY
                            }
                            '}' -> {
                                pos += 1
                                val completed = frames.removeLast() as ContainerFrame.ObjectFrame
                                expect = deliverValue(JsonObject.fromMap(completed.entries))
                            }
                            else -> throw CanonicalJsonException(
                                CanonicalJsonErrorCode.MALFORMED_JSON,
                                "Expected ',' or '}' in object at offset $pos",
                            )
                        }
                    }

                    Expect.VALUE -> {
                        if (pos >= input.length) {
                            throw CanonicalJsonException(
                                CanonicalJsonErrorCode.MALFORMED_JSON,
                                "Unexpected end of JSON input at offset $pos",
                            )
                        }
                        val depth = currentValueDepth()
                        checkDepth(depth)

                        when (val ch = input[pos]) {
                            '{' -> {
                                pos += 1
                                frames.addLast(ContainerFrame.ObjectFrame(depth))
                                expect = Expect.OBJECT_FIRST_KEY_OR_END
                            }
                            '[' -> {
                                pos += 1
                                frames.addLast(ContainerFrame.ArrayFrame(depth))
                                expect = Expect.ARRAY_FIRST_OR_END
                            }
                            '"' -> {
                                val str = parseString()
                                expect = deliverValue(JsonString(str))
                            }
                            't' -> {
                                expectKeyword("true")
                                expect = deliverValue(JsonBool(true))
                            }
                            'f' -> {
                                expectKeyword("false")
                                expect = deliverValue(JsonBool(false))
                            }
                            'n' -> {
                                expectKeyword("null")
                                expect = deliverValue(JsonNull)
                            }
                            'N' -> {
                                if (matchesTokenPrefix("NaN")) {
                                    throw CanonicalJsonException(
                                        CanonicalJsonErrorCode.NON_FINITE_NUMBER,
                                        "NaN is forbidden in JSON at offset $pos",
                                    )
                                }
                                throw CanonicalJsonException(
                                    CanonicalJsonErrorCode.MALFORMED_JSON,
                                    "Unexpected character '$ch' at offset $pos",
                                )
                            }
                            'I' -> {
                                if (matchesTokenPrefix("Infinity")) {
                                    throw CanonicalJsonException(
                                        CanonicalJsonErrorCode.NON_FINITE_NUMBER,
                                        "Infinity is forbidden in JSON at offset $pos",
                                    )
                                }
                                throw CanonicalJsonException(
                                    CanonicalJsonErrorCode.MALFORMED_JSON,
                                    "Unexpected character '$ch' at offset $pos",
                                )
                            }
                            '+' -> {
                                if (matchesTokenPrefix("+Infinity") || matchesTokenPrefix("+NaN")) {
                                    throw CanonicalJsonException(
                                        CanonicalJsonErrorCode.NON_FINITE_NUMBER,
                                        "Non-finite number is forbidden in JSON at offset $pos",
                                    )
                                }
                                throw CanonicalJsonException(
                                    CanonicalJsonErrorCode.INVALID_NUMBER,
                                    "Leading '+' is forbidden in JSON numbers at offset $pos",
                                )
                            }
                            '-' -> {
                                if (matchesTokenPrefix("-Infinity") || matchesTokenPrefix("-NaN")) {
                                    throw CanonicalJsonException(
                                        CanonicalJsonErrorCode.NON_FINITE_NUMBER,
                                        "Non-finite number is forbidden in JSON at offset $pos",
                                    )
                                }
                                expect = deliverValue(parseNumber())
                            }
                            in '0'..'9' -> {
                                expect = deliverValue(parseNumber())
                            }
                            '.' -> throw CanonicalJsonException(
                                CanonicalJsonErrorCode.INVALID_NUMBER,
                                "Number cannot start with '.' at offset $pos",
                            )
                            else -> throw CanonicalJsonException(
                                CanonicalJsonErrorCode.MALFORMED_JSON,
                                "Unexpected character '$ch' at offset $pos",
                            )
                        }
                    }
                }
            }
        }

        private fun skipWhitespace() {
            // RFC 8259 §2 whitespace ONLY: space, tab, LF, CR.
            while (pos < input.length) {
                when (input[pos]) {
                    ' ', '\t', '\n', '\r' -> pos += 1
                    else -> return
                }
            }
        }

        private fun matchesTokenPrefix(token: String): Boolean {
            if (!input.regionMatches(pos, token, 0, token.length)) return false
            val after = pos + token.length
            return after >= input.length || !input[after].isLetterOrDigit()
        }

        private fun expectKeyword(keyword: String) {
            if (!input.regionMatches(pos, keyword, 0, keyword.length)) {
                throw CanonicalJsonException(
                    CanonicalJsonErrorCode.MALFORMED_JSON,
                    "Invalid literal at offset $pos",
                )
            }
            pos += keyword.length
        }

        private fun parseString(): String {
            pos += 1 // consume opening '"'
            val sb = StringBuilder()
            val maxBytes = profile.maxStringUtf8Bytes
            var utf8Count = 0

            fun addUtf8Bytes(delta: Int) {
                utf8Count += delta
                if (maxBytes != null && utf8Count > maxBytes) {
                    throw CanonicalJsonException(
                        CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                        "Decoded string UTF-8 length exceeds limit $maxBytes",
                    )
                }
            }

            while (pos < input.length) {
                val ch = input[pos]
                when {
                    ch == '"' -> {
                        pos += 1
                        return sb.toString()
                    }
                    ch == '\\' -> {
                        pos += 1
                        if (pos >= input.length) {
                            throw CanonicalJsonException(
                                CanonicalJsonErrorCode.INVALID_ESCAPE,
                                "Unterminated escape sequence at offset $pos",
                            )
                        }
                        when (val esc = input[pos]) {
                            '"' -> { sb.append('"'); addUtf8Bytes(1); pos += 1 }
                            '\\' -> { sb.append('\\'); addUtf8Bytes(1); pos += 1 }
                            '/' -> { sb.append('/'); addUtf8Bytes(1); pos += 1 }
                            'b' -> { sb.append('\b'); addUtf8Bytes(1); pos += 1 }
                            'f' -> { sb.append('\u000C'); addUtf8Bytes(1); pos += 1 }
                            'n' -> { sb.append('\n'); addUtf8Bytes(1); pos += 1 }
                            'r' -> { sb.append('\r'); addUtf8Bytes(1); pos += 1 }
                            't' -> { sb.append('\t'); addUtf8Bytes(1); pos += 1 }
                            'u' -> {
                                pos += 1
                                val unit = parseHex4()
                                val c = unit.toChar()
                                when {
                                    Character.isHighSurrogate(c) -> {
                                        // Must be followed immediately by \uXXXX low surrogate.
                                        if (pos + 2 > input.length || input[pos] != '\\' || input[pos + 1] != 'u') {
                                            throw CanonicalJsonException(
                                                CanonicalJsonErrorCode.INVALID_ESCAPE,
                                                "Unpaired high surrogate escape at offset $pos",
                                            )
                                        }
                                        pos += 2
                                        val lowUnit = parseHex4()
                                        val lowChar = lowUnit.toChar()
                                        if (!Character.isLowSurrogate(lowChar)) {
                                            throw CanonicalJsonException(
                                                CanonicalJsonErrorCode.INVALID_ESCAPE,
                                                "Expected low surrogate after high surrogate at offset $pos",
                                            )
                                        }
                                        sb.append(c).append(lowChar)
                                        addUtf8Bytes(4)
                                    }
                                    Character.isLowSurrogate(c) -> {
                                        throw CanonicalJsonException(
                                            CanonicalJsonErrorCode.INVALID_ESCAPE,
                                            "Unpaired low surrogate escape at offset $pos",
                                        )
                                    }
                                    else -> {
                                        sb.append(c)
                                        addUtf8Bytes(
                                            when {
                                                unit <= 0x7F -> 1
                                                unit <= 0x7FF -> 2
                                                else -> 3
                                            },
                                        )
                                    }
                                }
                            }
                            else -> throw CanonicalJsonException(
                                CanonicalJsonErrorCode.INVALID_ESCAPE,
                                "Illegal escape sequence '\\$esc' at offset $pos",
                            )
                        }
                    }
                    ch.code < 0x20 -> {
                        throw CanonicalJsonException(
                            CanonicalJsonErrorCode.INVALID_STRING_CHARACTER,
                            String.format(Locale.ROOT, "Unescaped control character U+%04X at offset %d", ch.code, pos),
                        )
                    }
                    Character.isHighSurrogate(ch) -> {
                        if (pos + 1 >= input.length || !Character.isLowSurrogate(input[pos + 1])) {
                            throw CanonicalJsonException(
                                CanonicalJsonErrorCode.INVALID_UNICODE,
                                "Unpaired high surrogate in string at offset $pos",
                            )
                        }
                        sb.append(ch).append(input[pos + 1])
                        addUtf8Bytes(4)
                        pos += 2
                    }
                    Character.isLowSurrogate(ch) -> {
                        throw CanonicalJsonException(
                            CanonicalJsonErrorCode.INVALID_UNICODE,
                            "Unpaired low surrogate in string at offset $pos",
                        )
                    }
                    else -> {
                        sb.append(ch)
                        addUtf8Bytes(
                            when {
                                ch.code <= 0x7F -> 1
                                ch.code <= 0x7FF -> 2
                                else -> 3
                            },
                        )
                        pos += 1
                    }
                }
            }

            throw CanonicalJsonException(
                CanonicalJsonErrorCode.MALFORMED_JSON,
                "Unterminated JSON string",
            )
        }

        private fun parseHex4(): Int {
            if (pos + 4 > input.length) {
                throw CanonicalJsonException(
                    CanonicalJsonErrorCode.INVALID_ESCAPE,
                    "Truncated \\u escape at offset $pos",
                )
            }
            var value = 0
            for (i in 0 until 4) {
                val digit = hexValue(input[pos + i])
                if (digit < 0) {
                    throw CanonicalJsonException(
                        CanonicalJsonErrorCode.INVALID_ESCAPE,
                        "Invalid hex digit '${input[pos + i]}' in \\u escape at offset ${pos + i}",
                    )
                }
                value = (value shl 4) or digit
            }
            pos += 4
            return value
        }

        private fun hexValue(ch: Char): Int = when (ch) {
            in '0'..'9' -> ch.code - '0'.code
            in 'a'..'f' -> ch.code - 'a'.code + 10
            in 'A'..'F' -> ch.code - 'A'.code + 10
            else -> -1
        }

        private fun parseNumber(): JsonNumber {
            val start = pos
            if (input[pos] == '-') {
                pos += 1
            }
            if (pos >= input.length) {
                throw CanonicalJsonException(
                    CanonicalJsonErrorCode.INVALID_NUMBER,
                    "Expected digit after '-' at offset $pos",
                )
            }

            // Integer part: 0 or [1-9][0-9]*
            when (input[pos]) {
                '0' -> {
                    pos += 1
                    if (pos < input.length && input[pos] in '0'..'9') {
                        throw CanonicalJsonException(
                            CanonicalJsonErrorCode.INVALID_NUMBER,
                            "Leading zeros are forbidden in JSON numbers at offset $start",
                        )
                    }
                }
                in '1'..'9' -> {
                    pos += 1
                    while (pos < input.length && input[pos] in '0'..'9') {
                        pos += 1
                    }
                }
                else -> throw CanonicalJsonException(
                    CanonicalJsonErrorCode.INVALID_NUMBER,
                    "Expected digit in JSON number at offset $pos",
                )
            }

            var hasFraction = false
            if (pos < input.length && input[pos] == '.') {
                hasFraction = true
                pos += 1
                val fracStart = pos
                while (pos < input.length && input[pos] in '0'..'9') {
                    pos += 1
                }
                if (pos == fracStart) {
                    throw CanonicalJsonException(
                        CanonicalJsonErrorCode.INVALID_NUMBER,
                        "Expected digit after decimal point at offset $pos",
                    )
                }
            }

            var hasExponent = false
            var exponentStart = -1
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                hasExponent = true
                pos += 1
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) {
                    pos += 1
                }
                exponentStart = pos
                while (pos < input.length && input[pos] in '0'..'9') {
                    pos += 1
                }
                if (pos == exponentStart) {
                    throw CanonicalJsonException(
                        CanonicalJsonErrorCode.INVALID_NUMBER,
                        "Expected digit in exponent at offset $pos",
                    )
                }
            }

            val raw = input.substring(start, pos)
            if (raw.length > MAX_NUMBER_TOKEN_LENGTH) {
                throw CanonicalJsonException(
                    CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                    "JSON number token length ${raw.length} exceeds limit $MAX_NUMBER_TOKEN_LENGTH",
                )
            }

            if (!hasFraction && !hasExponent) {
                // Fast exact integer path (handles arbitrary-width integers including ULong.MAX_VALUE and -0).
                val bigInt = BigInteger(raw)
                return JsonNumber.fromCanonicalInteger(bigInt.toString())
            }

            if (hasExponent) {
                // Guard against exponent-expansion OOM before calling BigDecimal.toPlainString().
                val expDigits = input.substring(exponentStart, pos).trimStart('0')
                if (expDigits.length > 4) {
                    throw CanonicalJsonException(
                        CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                        "Numeric exponent exceeds safety bound at offset $start",
                    )
                }
                val expMagnitude = if (expDigits.isEmpty()) 0 else expDigits.toInt()
                if (expMagnitude > JsonNumber.MAX_DECIMAL_EXPONENT_ABS) {
                    throw CanonicalJsonException(
                        CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                        "Numeric exponent $expMagnitude exceeds safety bound ${JsonNumber.MAX_DECIMAL_EXPONENT_ABS}",
                    )
                }
            }

            return JsonNumber.ofDecimal(BigDecimal(raw))
        }
    }
}
