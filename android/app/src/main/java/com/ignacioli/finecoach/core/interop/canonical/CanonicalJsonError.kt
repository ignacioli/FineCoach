package com.ignacioli.finecoach.core.interop.canonical

/**
 * Internal canonical JSON error codes with explicit mappings to contract §8 errors.
 *
 * Contract references:
 * - fcbk-v1.md §6 (lines 171-172, 175) & §8 (lines 200-211)
 * - fcpa-v1.md §2.1 (line 61) & §8 (lines 165-184)
 */
enum class CanonicalJsonErrorCode {
    /** Exceeded configured depth, string UTF-8 byte length, input length, or numeric bound (fcbk-v1.md:171-172,209). */
    LIMIT_EXCEEDED,

    /** Structural JSON syntax error: empty input, truncated token, trailing comma, unexpected char, etc. */
    MALFORMED_JSON,

    /** Duplicate member key inside a JSON object (checked after string escape decoding). */
    DUPLICATE_KEY,

    /** Non-whitespace content remaining after the root JSON value. */
    TRAILING_CONTENT,

    /** Unknown escape sequence, malformed \uXXXX hex, or unpaired UTF-16 surrogate escape. */
    INVALID_ESCAPE,

    /** Unescaped control character (U+0000..U+001F) inside a JSON string literal (RFC 8259 §7). */
    INVALID_STRING_CHARACTER,

    /** Malformed UTF-8 byte sequence or disallowed UTF-8 BOM on decode. */
    INVALID_UTF8,

    /** Unpaired UTF-16 surrogate in an in-memory Kotlin String on encode/decode. */
    INVALID_UNICODE,

    /** Non-finite numeric literal or value (NaN, Infinity, -Infinity). */
    NON_FINITE_NUMBER,

    /** Malformed JSON number token (leading '+', leading zeros, trailing dot, missing fraction/exponent digits). */
    INVALID_NUMBER,

    /**
     * Non-integer JSON number emitted under a profile that forbids JSON floats
     * (fcbk-v1.md:175; payload-schema.md:598,617).
     */
    FLOATING_POINT_FORBIDDEN,

    /** Typed wire value violation (invalid UUID, ISO-8601 date, LocalDate/LocalTime, DecimalValue, or enum shape). */
    INVALID_WIRE_VALUE,
    ;

    /**
     * Maps to FCBK §8 error class for T012 (fcbk-v1.md:171-172,209,211).
     * Depth/string/record ceiling violations map to `limitExceeded`; all other JSON errors map to `invalidState`.
     */
    fun toFcbkError(): FcbkJsonError = when (this) {
        LIMIT_EXCEEDED -> FcbkJsonError.LIMIT_EXCEEDED
        MALFORMED_JSON,
        DUPLICATE_KEY,
        TRAILING_CONTENT,
        INVALID_ESCAPE,
        INVALID_STRING_CHARACTER,
        INVALID_UTF8,
        INVALID_UNICODE,
        NON_FINITE_NUMBER,
        INVALID_NUMBER,
        FLOATING_POINT_FORBIDDEN,
        INVALID_WIRE_VALUE,
        -> FcbkJsonError.INVALID_STATE
    }

    /**
     * Maps to FCPA §8 error class for T013 (fcpa-v1.md:61,174,184).
     * Every JSON encode/decode failure in an authenticated FCPA payload maps to `invalidArchive`.
     */
    fun toFcpaError(): FcpaJsonError = FcpaJsonError.INVALID_ARCHIVE
}

/**
 * Subset of FCBK §8 error codes reachable from canonical JSON encoding/decoding (fcbk-v1.md:204-211).
 */
enum class FcbkJsonError(val wireName: String) {
    LIMIT_EXCEEDED("limitExceeded"),
    INVALID_STATE("invalidState"),
}

/**
 * Subset of FCPA §8 error codes reachable from canonical JSON encoding/decoding (fcpa-v1.md:169-174,184).
 */
enum class FcpaJsonError(val wireName: String) {
    INVALID_ARCHIVE("invalidArchive"),
}

class CanonicalJsonException(
    val code: CanonicalJsonErrorCode,
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause) {
    fun toFcbkError(): FcbkJsonError = code.toFcbkError()
    fun toFcpaError(): FcpaJsonError = code.toFcpaError()
}
