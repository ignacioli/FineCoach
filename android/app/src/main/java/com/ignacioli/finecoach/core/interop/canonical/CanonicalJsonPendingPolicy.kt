package com.ignacioli.finecoach.core.interop.canonical

/**
 * Historical name retained for callers. All six policies are verified against the checked-in
 * T010 fcbk-wire/fcpa-wire probes by CanonicalJsonTests. Evidence is sample-bounded, not a
 * claim that every Foundation parser spelling or Unicode collation case was enumerated.
 */
object CanonicalJsonPendingPolicy {
    enum class UuidWireCase { UPPERCASE, LOWERCASE }
    enum class KeySortOrder { UTF16_CODE_UNIT, UTF8_BYTE }
    enum class SubSecondTruncation { FLOOR_TO_SECOND }
    enum class SubMillisecondTruncation { FOUNDATION_REFERENCE_DOUBLE_THEN_TRUNCATE }
    val FCBK_UUID_ENCODE_CASE = UuidWireCase.UPPERCASE
    const val FCBK_UUID_ACCEPT_CASE_INSENSITIVE_ON_DECODE = true
    const val FCBK_DATE_DECODE_ACCEPT_TIMEZONE_OFFSETS = true
    const val FCBK_DATE_DECODE_ACCEPT_FRACTIONAL_SECONDS = true
    val FCBK_DATE_SUBSECOND_POLICY = SubSecondTruncation.FLOOR_TO_SECOND
    const val FCPA_DATE_ALWAYS_INCLUDE_THREE_FRACTIONAL_DIGITS = true
    const val FCPA_DATE_DECODE_ACCEPT_WHOLE_SECOND_WITHOUT_FRACTION = true
    const val FCPA_DATE_DECODE_ACCEPT_TIMEZONE_OFFSETS = true
    val FCPA_DATE_SUBMILLISECOND_POLICY = SubMillisecondTruncation.FOUNDATION_REFERENCE_DOUBLE_THEN_TRUNCATE
    val FCPA_MEMBER_SORT_ORDER = KeySortOrder.UTF8_BYTE
    const val FCPA_ESCAPE_LINE_SEPARATORS = false
    const val FCPA_CONTROL_ESCAPE_UPPERCASE_HEX = false
    const val RECURRENCE_END_DATE_CASE_KEY = "endDate"
    const val RECURRENCE_REPEAT_COUNT_CASE_KEY = "repeatCount"
    const val RECURRENCE_ASSOCIATED_VALUE_KEY = "_0"
}
