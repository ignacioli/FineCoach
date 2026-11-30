package com.ignacioli.finecoach.core.interop.canonical

/**
 * Centralized defaults for contract §10 items that cannot be proven solely from iOS app source
 * and MUST be locked by bidirectional golden vectors in T010/T014.
 *
 * Do NOT treat any value here as a contract decision; update here once golden vectors confirm
 * exact Foundation bytes on iOS.
 *
 * References:
 * - fcbk-v1.md §6 (lines 179-180) & §10 (line 224)
 * - fcpa-v1.md §6 (lines 146, 151) & §10 (line 197)
 * - payload-schema.md §4 (lines 553-563), §5 (lines 597, 603-604, 615-619) & §8 (line 673)
 */
object CanonicalJsonPendingPolicy {
    enum class UuidWireCase {
        UPPERCASE,
        LOWERCASE,
    }

    enum class KeySortOrder {
        /** UTF-16 code unit lexicographical order (matches Swift `lhs.utf16.lexicographicallyPrecedes(rhs.utf16)`). */
        UTF16_CODE_UNIT,

        /** Unsigned UTF-8 byte lexicographical order. */
        UTF8_BYTE,
    }

    enum class SubSecondTruncation {
        /** Floor sub-second nanoseconds to whole seconds (`Instant.truncatedTo(ChronoUnit.SECONDS)`). */
        FLOOR_TO_SECOND,
    }

    enum class SubMillisecondTruncation {
        /** Drop the sub-millisecond remainder of the nonnegative nanosecond-of-second field. */
        TRUNCATE_NANO_OF_SECOND,
    }

    /** Pending golden verification (fcpa-v1.md:146,197; payload-schema.md:604,616). */
    val FCPA_DATE_SUBMILLISECOND_POLICY: SubMillisecondTruncation =
        SubMillisecondTruncation.TRUNCATE_NANO_OF_SECOND

    /**
     * Pending golden verification (fcbk-v1.md:179,224; payload-schema.md:615,666):
     * iOS `StableUUID` delegates to Foundation `UUID` Codable without explicit `.uuidString`.
     * Current assumption matches Foundation `UUID.uuidString` (uppercase).
     */
    val FCBK_UUID_ENCODE_CASE: UuidWireCase = UuidWireCase.UPPERCASE

    /**
     * Pending golden verification (fcbk-v1.md:179,224):
     * Foundation `UUID(uuidString:)` accepts both uppercase and lowercase canonical 8-4-4-4-12 hex.
     */
    const val FCBK_UUID_ACCEPT_CASE_INSENSITIVE_ON_DECODE: Boolean = true

    /**
     * Pending golden verification (fcbk-v1.md:180,224; payload-schema.md:597,616):
     * iOS FCBK decoder configures `JSONDecoder.dateDecodingStrategy = .iso8601` with no app-level lexical guard.
     */
    const val FCBK_DATE_DECODE_ACCEPT_TIMEZONE_OFFSETS: Boolean = true

    /**
     * Pending golden verification (fcbk-v1.md:180,224; payload-schema.md:597,616):
     * Foundation `.iso8601` uses `ISO8601DateFormatter` without `.withFractionalSeconds` by default.
     */
    const val FCBK_DATE_DECODE_ACCEPT_FRACTIONAL_SECONDS: Boolean = false

    /**
     * Pending golden verification (fcbk-v1.md:180):
     * Sub-second precision is not preserved by `.iso8601` encoding; truncation rule for non-whole seconds.
     */
    val FCBK_DATE_SUBSECOND_POLICY: SubSecondTruncation = SubSecondTruncation.FLOOR_TO_SECOND

    /**
     * Pending golden verification (fcpa-v1.md:146,197; payload-schema.md:604,616):
     * Observed iOS golden samples emit 3 fractional digits (`.500Z`, `.250Z`, `.750Z`), and iOS comments
     * state millisecond precision on the wire. Whole-second `.000Z` vs `Z` and sub-millisecond boundaries
     * await golden confirmation.
     */
    const val FCPA_DATE_ALWAYS_INCLUDE_THREE_FRACTIONAL_DIGITS: Boolean = true

    /**
     * Pending golden verification (fcpa-v1.md:146,197; payload-schema.md:604,616):
     * Exact parser acceptance range of Swift `Date.ISO8601FormatStyle(includingFractionalSeconds: true)`.
     */
    const val FCPA_DATE_DECODE_ACCEPT_WHOLE_SECOND_WITHOUT_FRACTION: Boolean = true
    const val FCPA_DATE_DECODE_ACCEPT_TIMEZONE_OFFSETS: Boolean = true

    /**
     * Pending golden verification (payload-schema.md:539,553-563,673):
     * Derived from Swift synthesized Codable for `RecurrenceTermination` associated-value enum;
     * no golden bytes locked yet.
     */
    const val RECURRENCE_END_DATE_CASE_KEY: String = "endDate"
    const val RECURRENCE_REPEAT_COUNT_CASE_KEY: String = "repeatCount"
    const val RECURRENCE_ASSOCIATED_VALUE_KEY: String = "_0"

    /**
     * Pending golden verification (fcpa-v1.md:151,197; payload-schema.md:603,618-619,673):
     * Foundation `JSONEncoder` `[.sortedKeys, .withoutEscapingSlashes]` non-ASCII key order and edge escaping
     * (U+2028/U+2029 and `\uXXXX` hex case) cannot be proven from app code alone.
     * Note: all FCPA schema keys in payload-schema.md §2 are ASCII, where UTF-16 and UTF-8 order match.
     */
    val FCPA_KEY_SORT_ORDER: KeySortOrder = KeySortOrder.UTF16_CODE_UNIT
    const val FCPA_ESCAPE_LINE_SEPARATORS: Boolean = false
    const val FCPA_CONTROL_ESCAPE_UPPERCASE_HEX: Boolean = false
}
