package com.ignacioli.finecoach.core.interop.canonical

import java.math.BigDecimal
import java.math.BigInteger

/**
 * Pure-Kotlin JSON value AST for deterministic canonical encoding and strict decoding
 * (spec.md Q10; fcbk-v1.md §6; fcpa-v1.md §6).
 */
sealed interface JsonValue

/** JSON `null` literal (fcbk-v1.md:178). */
data object JsonNull : JsonValue

/** JSON boolean literal `true` / `false` (fcbk-v1.md:173). */
data class JsonBool(val value: Boolean) : JsonValue

/** JSON string value (fcbk-v1.md:170-171). */
data class JsonString(val value: String) : JsonValue

/**
 * Canonical JSON number value (fcbk-v1.md:174-175).
 *
 * - Integers: exact base-10 decimal, no leading zeros, `-0` normalized to `0`.
 *   Supports full signed 64-bit (`Long`), unsigned 64-bit (`ULong`), and `BigInteger`.
 * - Finite decimals: `-0.0` normalized to `0`, trailing fractional zeros stripped,
 *   plain decimal representation without scientific notation.
 * - Non-finite values (`NaN`, `Infinity`, `-Infinity`) are always rejected.
 */
class JsonNumber private constructor(
    val canonicalText: String,
    val isInteger: Boolean,
) : JsonValue {
    fun toIntOrNull(): Int? = if (isInteger) canonicalText.toIntOrNull() else null

    fun toLongOrNull(): Long? = if (isInteger) canonicalText.toLongOrNull() else null

    fun toULongOrNull(): ULong? = if (isInteger && !canonicalText.startsWith('-')) {
        canonicalText.toULongOrNull()
    } else {
        null
    }

    fun toBigIntegerOrNull(): BigInteger? = if (isInteger) BigInteger(canonicalText) else null

    fun toBigDecimal(): BigDecimal = BigDecimal(canonicalText)

    override fun equals(other: Any?): Boolean =
        this === other || (other is JsonNumber && canonicalText == other.canonicalText)

    override fun hashCode(): Int = canonicalText.hashCode()

    override fun toString(): String = "JsonNumber($canonicalText)"

    companion object {
        internal const val MAX_DECIMAL_EXPONENT_ABS: Int = 1_000

        fun of(value: Int): JsonNumber = JsonNumber(value.toString(), isInteger = true)

        fun of(value: Long): JsonNumber = JsonNumber(value.toString(), isInteger = true)

        fun of(value: ULong): JsonNumber = JsonNumber(value.toString(), isInteger = true)

        fun of(value: BigInteger): JsonNumber = JsonNumber(value.toString(), isInteger = true)

        /**
         * Creates a finite canonical [JsonNumber] from a [BigDecimal].
         * Normalizes `-0` / `0.00` to `"0"` and strips trailing fractional zeros.
         */
        fun ofDecimal(value: BigDecimal): JsonNumber {
            if (value.compareTo(BigDecimal.ZERO) == 0) {
                return JsonNumber("0", isInteger = true)
            }
            val stripped = value.stripTrailingZeros()
            val scaleAbs = kotlin.math.abs(stripped.scale().toLong())
            if (scaleAbs > MAX_DECIMAL_EXPONENT_ABS) {
                throw CanonicalJsonException(
                    CanonicalJsonErrorCode.LIMIT_EXCEEDED,
                    "Numeric exponent exceeds safety bound ($MAX_DECIMAL_EXPONENT_ABS)",
                )
            }
            val plain = stripped.toPlainString()
            val normalized = if (plain == "-0") "0" else plain
            return JsonNumber(normalized, isInteger = '.' !in normalized)
        }

        /**
         * Creates a finite canonical [JsonNumber] from a [Double].
         * Rejects `NaN`, `+Infinity`, and `-Infinity`; normalizes `-0.0` to `"0"`.
         */
        fun ofDouble(value: Double): JsonNumber {
            if (!value.isFinite()) {
                throw CanonicalJsonException(
                    CanonicalJsonErrorCode.NON_FINITE_NUMBER,
                    "Non-finite JSON number is forbidden: $value",
                )
            }
            if (value == 0.0) {
                return JsonNumber("0", isInteger = true)
            }
            return ofDecimal(BigDecimal.valueOf(value))
        }

        internal fun fromCanonicalInteger(canonical: String): JsonNumber =
            JsonNumber(if (canonical == "-0") "0" else canonical, isInteger = true)
    }
}

/**
 * JSON array value. Element order is always preserved (fcbk-v1.md:182; fcpa-v1.md:152).
 */
data class JsonArray(val elements: List<JsonValue>) : JsonValue {
    val size: Int get() = elements.size
    operator fun get(index: Int): JsonValue = elements[index]

    companion object {
        val EMPTY: JsonArray = JsonArray(emptyList())
        fun of(vararg elements: JsonValue): JsonArray = JsonArray(elements.toList())
    }
}

/**
 * JSON object value. Structural equality is independent of insertion order;
 * the canonical encoder sorts keys deterministically per profile (fcbk-v1.md:169).
 */
class JsonObject private constructor(
    val entries: Map<String, JsonValue>,
) : JsonValue {
    val size: Int get() = entries.size
    val keys: Set<String> get() = entries.keys

    operator fun get(key: String): JsonValue? = entries[key]
    fun containsKey(key: String): Boolean = entries.containsKey(key)

    /** Treats both omitted key and explicit JSON `null` as `null` (payload-schema.md:614). */
    fun optionalString(key: String): String? = when (val value = entries[key]) {
        null, JsonNull -> null
        is JsonString -> value.value
        else -> throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Expected string or null for field: $key")
    }

    /** Treats both omitted key and explicit JSON `null` as `null` (payload-schema.md:614). */
    fun optionalBool(key: String): Boolean? = when (val value = entries[key]) {
        null, JsonNull -> null
        is JsonBool -> value.value
        else -> throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Expected boolean or null for field: $key")
    }

    fun requireNumber(key: String): JsonNumber {
        val value = entries[key]
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Missing number field: $key")
        return value as? JsonNumber
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Expected number for field: $key")
    }

    fun optionalNumber(key: String): JsonNumber? = when (val value = entries[key]) {
        null, JsonNull -> null
        is JsonNumber -> value
        else -> throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Expected number or null for field: $key")
    }

    fun requireInt(key: String): Int = requireNumber(key).toIntOrNull()
        ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Expected Int for field: $key")

    fun optionalInt(key: String): Int? = optionalNumber(key)?.let { num ->
        num.toIntOrNull()
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Expected Int or null for field: $key")
    }

    fun requireObject(key: String): JsonObject {
        val value = entries[key]
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Missing object field: $key")
        return value as? JsonObject
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Expected object for field: $key")
    }

    fun optionalObject(key: String): JsonObject? = when (val value = entries[key]) {
        null, JsonNull -> null
        is JsonObject -> value
        else -> throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Expected object or null for field: $key")
    }

    fun optionalArray(key: String): JsonArray? = when (val value = entries[key]) {
        null, JsonNull -> null
        is JsonArray -> value
        else -> throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Expected array or null for field: $key")
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is JsonObject && entries == other.entries)

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = "JsonObject($entries)"

    companion object {
        val EMPTY: JsonObject = JsonObject(emptyMap())

        fun of(vararg pairs: Pair<String, JsonValue>): JsonObject {
            val map = LinkedHashMap<String, JsonValue>(pairs.size)
            for ((key, value) in pairs) {
                if (map.containsKey(key)) {
                    throw CanonicalJsonException(
                        CanonicalJsonErrorCode.DUPLICATE_KEY,
                        "Duplicate JSON object key: $key",
                    )
                }
                map[key] = value
            }
            return JsonObject(map)
        }

        fun fromMap(entries: Map<String, JsonValue>): JsonObject =
            JsonObject(LinkedHashMap(entries))

        fun build(block: JsonObjectBuilder.() -> Unit): JsonObject =
            JsonObjectBuilder().apply(block).build()
    }
}

/**
 * Builder for [JsonObject] that rejects duplicate keys and omits `null` optional fields
 * via [putIfPresent] (fcbk-v1.md:178; fcpa-v1.md:150; payload-schema.md:614).
 */
class JsonObjectBuilder internal constructor() {
    private val entries = LinkedHashMap<String, JsonValue>()

    fun put(key: String, value: JsonValue) {
        if (entries.containsKey(key)) {
            throw CanonicalJsonException(
                CanonicalJsonErrorCode.DUPLICATE_KEY,
                "Duplicate JSON object key: $key",
            )
        }
        entries[key] = value
    }

    fun put(key: String, value: String) = put(key, JsonString(value))
    fun put(key: String, value: Boolean) = put(key, JsonBool(value))
    fun put(key: String, value: Int) = put(key, JsonNumber.of(value))
    fun put(key: String, value: Long) = put(key, JsonNumber.of(value))
    fun put(key: String, value: ULong) = put(key, JsonNumber.of(value))
    fun putNull(key: String) = put(key, JsonNull)

    /** Omits [key] when [value] is `null` (Swift Codable `encodeIfPresent`, fcbk-v1.md:178, fcpa-v1.md:150). */
    fun putIfPresent(key: String, value: JsonValue?) {
        if (value != null) put(key, value)
    }

    fun putIfPresent(key: String, value: String?) {
        if (value != null) put(key, JsonString(value))
    }

    fun putIfPresent(key: String, value: Boolean?) {
        if (value != null) put(key, JsonBool(value))
    }

    fun putIfPresent(key: String, value: Int?) {
        if (value != null) put(key, JsonNumber.of(value))
    }

    fun putIfPresent(key: String, value: Long?) {
        if (value != null) put(key, JsonNumber.of(value))
    }

    fun putIfPresent(key: String, value: ULong?) {
        if (value != null) put(key, JsonNumber.of(value))
    }

    internal fun build(): JsonObject = JsonObject.fromMap(entries)
}
