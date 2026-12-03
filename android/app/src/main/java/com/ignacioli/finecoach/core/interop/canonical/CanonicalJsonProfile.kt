package com.ignacioli.finecoach.core.interop.canonical

/**
 * Encoding/decoding profile separating FCBK canonicalizer rules from FCPA Foundation JSONEncoder rules.
 *
 * Contract references:
 * - fcbk-v1.md §6 (lines 164-182): UTF-16 key order, U+0000-001F + U+2028/U+2029 lowercase \uXXXX escapes,
 *   string UTF-8 <= 64 KiB, depth <= 16, no JSON floats in v1 payload.
 * - fcpa-v1.md §6 (lines 142-154) & §10 (line 197): do NOT apply FCBK's depth-16 / 64 KiB string /
 *   1 MiB single-frame canonicalizer limits to FCPA JSON encoding/decoding.
 */
data class CanonicalJsonProfile(
    val keySortOrder: CanonicalJsonPendingPolicy.KeySortOrder,
    val escapeLineSeparators: Boolean,
    val uppercaseControlHex: Boolean,
    val maxDepth: Int?,
    val maxStringUtf8Bytes: Int?,
    val maxInputBytes: Int?,
    val rejectNonIntegerNumbers: Boolean,
) {
    companion object {
        /** FCBK string UTF-8 ceiling: 64 KiB (fcbk-v1.md:171; FineCoachBackupV1.swift:230). */
        const val FCBK_MAX_STRING_UTF8_BYTES: Int = 64 * 1024

        /** FCBK JSON nesting depth ceiling: 16, root = depth 0 (fcbk-v1.md:172; FineCoachBackupV1.swift:231,276,281). */
        const val FCBK_MAX_DEPTH: Int = 16

        /**
         * FCBK v1 canonical JSON profile (fcbk-v1.md §6, lines 164-182).
         * Matches `BackupJSONCanonicalization.canonicalUTF8` byte-for-byte.
         */
        val FCBK: CanonicalJsonProfile = CanonicalJsonProfile(
            keySortOrder = CanonicalJsonPendingPolicy.KeySortOrder.UTF16_CODE_UNIT,
            escapeLineSeparators = true,
            uppercaseControlHex = false,
            maxDepth = FCBK_MAX_DEPTH,
            maxStringUtf8Bytes = FCBK_MAX_STRING_UTF8_BYTES,
            maxInputBytes = null,
            rejectNonIntegerNumbers = true,
        )

        /**
         * FCPA v1 compact sorted-keys JSON profile (fcpa-v1.md §6, lines 142-154 & §10, line 197).
         * Intentionally omits FCBK canonicalizer depth-16 and 64 KiB JSON-layer limits.
         */
        val FCPA: CanonicalJsonProfile = CanonicalJsonProfile(
            keySortOrder = CanonicalJsonPendingPolicy.FCPA_MEMBER_SORT_ORDER,
            escapeLineSeparators = CanonicalJsonPendingPolicy.FCPA_ESCAPE_LINE_SEPARATORS,
            uppercaseControlHex = CanonicalJsonPendingPolicy.FCPA_CONTROL_ESCAPE_UPPERCASE_HEX,
            maxDepth = null,
            maxStringUtf8Bytes = null,
            maxInputBytes = null,
            rejectNonIntegerNumbers = true,
        )

        /**
         * Generic canonical JSON profile allowing finite non-integer numbers and unbounded depth/strings,
         * used for general canonical JSON formatting and round-trip tests.
         */
        val GENERIC: CanonicalJsonProfile = CanonicalJsonProfile(
            keySortOrder = CanonicalJsonPendingPolicy.KeySortOrder.UTF16_CODE_UNIT,
            escapeLineSeparators = true,
            uppercaseControlHex = false,
            maxDepth = null,
            maxStringUtf8Bytes = null,
            maxInputBytes = null,
            rejectNonIntegerNumbers = false,
        )
    }
}
