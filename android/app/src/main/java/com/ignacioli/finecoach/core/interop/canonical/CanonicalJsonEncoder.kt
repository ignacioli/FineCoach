package com.ignacioli.finecoach.core.interop.canonical

import java.io.ByteArrayOutputStream

/**
 * Hand-written deterministic UTF-8 canonical JSON encoder (spec.md Q10).
 *
 * Contract references:
 * - No extra whitespace: fcbk-v1.md:168; fcpa-v1.md:151; payload-schema.md:613
 * - Object key order (UTF-16 code unit ascending for FCBK): fcbk-v1.md:169; payload-schema.md:595,619
 * - String escaping & raw UTF-8 non-ASCII / slash: fcbk-v1.md:170; fcpa-v1.md:151; payload-schema.md:595,618
 * - String UTF-8 byte ceiling (64 KiB for FCBK): fcbk-v1.md:171
 * - Nesting depth ceiling (16, root = 0 for FCBK): fcbk-v1.md:172
 * - Booleans / integers / no floats in v1 payload / null: fcbk-v1.md:173-175,178
 * - Arrays preserve input order: fcbk-v1.md:182; fcpa-v1.md:152
 */
object CanonicalJsonEncoder {
    private val HEX_LOWER = byteArrayOf(
        '0'.code.toByte(), '1'.code.toByte(), '2'.code.toByte(), '3'.code.toByte(),
        '4'.code.toByte(), '5'.code.toByte(), '6'.code.toByte(), '7'.code.toByte(),
        '8'.code.toByte(), '9'.code.toByte(), 'a'.code.toByte(), 'b'.code.toByte(),
        'c'.code.toByte(), 'd'.code.toByte(), 'e'.code.toByte(), 'f'.code.toByte(),
    )
    private val HEX_UPPER = byteArrayOf(
        '0'.code.toByte(), '1'.code.toByte(), '2'.code.toByte(), '3'.code.toByte(),
        '4'.code.toByte(), '5'.code.toByte(), '6'.code.toByte(), '7'.code.toByte(),
        '8'.code.toByte(), '9'.code.toByte(), 'A'.code.toByte(), 'B'.code.toByte(),
        'C'.code.toByte(), 'D'.code.toByte(), 'E'.code.toByte(), 'F'.code.toByte(),
    )

    private val BYTES_TRUE = "true".toByteArray(Charsets.US_ASCII)
    private val BYTES_FALSE = "false".toByteArray(Charsets.US_ASCII)
    private val BYTES_NULL = "null".toByteArray(Charsets.US_ASCII)

    /**
     * UTF-16 code unit lexicographical comparator (fcbk-v1.md:169; FineCoachBackupV1.swift:360-362).
     * Kotlin `Char` is an unsigned 16-bit UTF-16 code unit (0x0000..0xFFFF).
     */
    internal val UTF16_CODE_UNIT_COMPARATOR: Comparator<String> = Comparator { lhs, rhs ->
        val minLen = minOf(lhs.length, rhs.length)
        for (i in 0 until minLen) {
            val diff = lhs[i].code - rhs[i].code
            if (diff != 0) return@Comparator diff
        }
        lhs.length - rhs.length
    }

    internal val UTF8_BYTE_COMPARATOR: Comparator<String> = Comparator { lhs, rhs ->
        val a = lhs.toByteArray(Charsets.UTF_8)
        val b = rhs.toByteArray(Charsets.UTF_8)
        val minLen = minOf(a.size, b.size)
        for (i in 0 until minLen) {
            val diff = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (diff != 0) return@Comparator diff
        }
        a.size - b.size
    }

    private sealed interface EncodeTask {
        data class Value(val value: JsonValue, val depth: Int) : EncodeTask
        data class RawAscii(val byte: Int) : EncodeTask
        data class ObjectKey(val key: String) : EncodeTask
    }

    fun encodeToUtf8Bytes(
        value: JsonValue,
        profile: CanonicalJsonProfile = CanonicalJsonProfile.FCBK,
    ): ByteArray {
        val output = ByteArrayOutputStream(256)
        val stack = ArrayDeque<EncodeTask>()
        stack.addLast(EncodeTask.Value(value, depth = 0))

        val keyComparator = when (profile.keySortOrder) {
            CanonicalJsonPendingPolicy.KeySortOrder.UTF16_CODE_UNIT -> UTF16_CODE_UNIT_COMPARATOR
            CanonicalJsonPendingPolicy.KeySortOrder.UTF8_BYTE -> UTF8_BYTE_COMPARATOR
        }

        while (stack.isNotEmpty()) {
            when (val task = stack.removeLast()) {
                is EncodeTask.RawAscii -> output.write(task.byte)
                is EncodeTask.ObjectKey -> {
                    appendString(task.key, output, profile)
                    output.write(':'.code)
                }
                is EncodeTask.Value -> {
                    // Depth check: root = 0, children = depth + 1, fail when depth > maxDepth
                    // (fcbk-v1.md:172; FineCoachBackupV1.swift:276,281,314,370).
                    if (profile.maxDepth != null && task.depth > profile.maxDepth) {
                        throw CanonicalJsonException(
                            CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                            "JSON nesting depth ${task.depth} exceeds limit ${profile.maxDepth}",
                        )
                    }
                    when (val v = task.value) {
                        JsonNull -> output.write(BYTES_NULL) // fcbk-v1.md:178
                        is JsonBool -> output.write(if (v.value) BYTES_TRUE else BYTES_FALSE) // fcbk-v1.md:173
                        is JsonString -> appendString(v.value, output, profile) // fcbk-v1.md:170-171
                        is JsonNumber -> {
                            // fcbk-v1.md:174-175; payload-schema.md:598,617
                            if (profile.rejectNonIntegerNumbers && !v.isInteger) {
                                throw CanonicalJsonException(
                                    CanonicalJsonErrorCode.FLOATING_POINT_FORBIDDEN,
                                    "Non-integer JSON number is forbidden by profile: ${v.canonicalText}",
                                )
                            }
                            for (i in v.canonicalText.indices) {
                                output.write(v.canonicalText[i].code)
                            }
                        }
                        is JsonArray -> {
                            // Array preserves exact element order; no extra whitespace (fcbk-v1.md:168,182; fcpa-v1.md:152).
                            output.write('['.code)
                            stack.addLast(EncodeTask.RawAscii(']'.code))
                            val childDepth = task.depth + 1
                            for (i in v.elements.lastIndex downTo 0) {
                                stack.addLast(EncodeTask.Value(v.elements[i], childDepth))
                                if (i > 0) {
                                    stack.addLast(EncodeTask.RawAscii(','.code))
                                }
                            }
                        }
                        is JsonObject -> {
                            // Object keys sorted per profile; no extra whitespace (fcbk-v1.md:168-169; fcpa-v1.md:151).
                            output.write('{'.code)
                            stack.addLast(EncodeTask.RawAscii('}'.code))
                            val sortedKeys = v.entries.keys.sortedWith(keyComparator)
                            val childDepth = task.depth + 1
                            for (i in sortedKeys.lastIndex downTo 0) {
                                val key = sortedKeys[i]
                                val memberValue = v.entries.getValue(key)
                                stack.addLast(EncodeTask.Value(memberValue, childDepth))
                                stack.addLast(EncodeTask.ObjectKey(key))
                                if (i > 0) {
                                    stack.addLast(EncodeTask.RawAscii(','.code))
                                }
                            }
                        }
                    }
                }
            }
        }

        val bytes = output.toByteArray()
        if (profile.maxInputBytes != null && bytes.size > profile.maxInputBytes) {
            throw CanonicalJsonException(
                CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                "Encoded JSON size ${bytes.size} exceeds limit ${profile.maxInputBytes}",
            )
        }
        return bytes
    }

    /**
     * Escapes and writes a JSON string (or object key) as UTF-8.
     *
     * Rules (fcbk-v1.md:170-171; FineCoachBackupV1.swift:375-405):
     * - Validate no lone UTF-16 surrogates (fail-closed UTF-8 determinism).
     * - Enforce unescaped UTF-8 byte ceiling (64 KiB for FCBK) on both keys and values.
     * - Escape `"`, `\`, `\b`, `\f`, `\n`, `\r`, `\t`, remaining U+0000..U+001F,
     *   and (for FCBK) U+2028 / U+2029 as `\uXXXX`.
     * - Output `/` (U+002F) and all other non-ASCII Unicode scalars as raw UTF-8.
     */
    private fun appendString(
        value: String,
        output: ByteArrayOutputStream,
        profile: CanonicalJsonProfile,
    ) {
        val utf8ByteCount = validatedUtf8ByteCount(value)
        if (profile.maxStringUtf8Bytes != null && utf8ByteCount > profile.maxStringUtf8Bytes) {
            throw CanonicalJsonException(
                CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                "String UTF-8 length $utf8ByteCount exceeds limit ${profile.maxStringUtf8Bytes}",
            )
        }

        val hexDigits = if (profile.uppercaseControlHex) HEX_UPPER else HEX_LOWER
        output.write('"'.code)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            val codePoint: Int
            if (Character.isHighSurrogate(ch)) {
                // Already validated paired by validatedUtf8ByteCount.
                val low = value[i + 1]
                codePoint = Character.toCodePoint(ch, low)
                i += 2
            } else {
                codePoint = ch.code
                i += 1
            }

            when (codePoint) {
                0x22 -> { output.write('\\'.code); output.write('"'.code) }
                0x5C -> { output.write('\\'.code); output.write('\\'.code) }
                0x08 -> { output.write('\\'.code); output.write('b'.code) }
                0x0C -> { output.write('\\'.code); output.write('f'.code) }
                0x0A -> { output.write('\\'.code); output.write('n'.code) }
                0x0D -> { output.write('\\'.code); output.write('r'.code) }
                0x09 -> { output.write('\\'.code); output.write('t'.code) }
                in 0x00..0x1F -> writeUnicodeEscape(codePoint, hexDigits, output)
                0x2028, 0x2029 -> {
                    if (profile.escapeLineSeparators) {
                        writeUnicodeEscape(codePoint, hexDigits, output)
                    } else {
                        writeUtf8CodePoint(codePoint, output)
                    }
                }
                else -> writeUtf8CodePoint(codePoint, output)
            }
        }
        output.write('"'.code)
    }

    private fun writeUnicodeEscape(codePoint: Int, hexDigits: ByteArray, output: ByteArrayOutputStream) {
        output.write('\\'.code)
        output.write('u'.code)
        output.write(hexDigits[(codePoint ushr 12) and 0xF].toInt())
        output.write(hexDigits[(codePoint ushr 8) and 0xF].toInt())
        output.write(hexDigits[(codePoint ushr 4) and 0xF].toInt())
        output.write(hexDigits[codePoint and 0xF].toInt())
    }

    private fun writeUtf8CodePoint(codePoint: Int, output: ByteArrayOutputStream) {
        when {
            codePoint <= 0x7F -> output.write(codePoint)
            codePoint <= 0x7FF -> {
                output.write(0xC0 or (codePoint ushr 6))
                output.write(0x80 or (codePoint and 0x3F))
            }
            codePoint <= 0xFFFF -> {
                output.write(0xE0 or (codePoint ushr 12))
                output.write(0x80 or ((codePoint ushr 6) and 0x3F))
                output.write(0x80 or (codePoint and 0x3F))
            }
            else -> {
                output.write(0xF0 or (codePoint ushr 18))
                output.write(0x80 or ((codePoint ushr 12) and 0x3F))
                output.write(0x80 or ((codePoint ushr 6) and 0x3F))
                output.write(0x80 or (codePoint and 0x3F))
            }
        }
    }

    internal fun validatedUtf8ByteCount(value: String): Int {
        var bytes = 0
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            when {
                Character.isHighSurrogate(ch) -> {
                    if (i + 1 >= value.length || !Character.isLowSurrogate(value[i + 1])) {
                        throw CanonicalJsonException(
                            CanonicalJsonErrorCode.INVALID_UNICODE,
                            "Unpaired high surrogate at index $i",
                        )
                    }
                    bytes += 4
                    i += 2
                }
                Character.isLowSurrogate(ch) -> {
                    throw CanonicalJsonException(
                        CanonicalJsonErrorCode.INVALID_UNICODE,
                        "Unpaired low surrogate at index $i",
                    )
                }
                ch.code <= 0x7F -> {
                    bytes += 1
                    i += 1
                }
                ch.code <= 0x7FF -> {
                    bytes += 2
                    i += 1
                }
                else -> {
                    bytes += 3
                    i += 1
                }
            }
        }
        return bytes
    }
}
