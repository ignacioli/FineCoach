package com.ignacioli.finecoach.core.interop.canonical

import com.ignacioli.finecoach.core.domain.appointment.RecurrenceTermination
import com.ignacioli.finecoach.core.domain.training.DecimalValue
import com.ignacioli.finecoach.core.domain.training.DomainError
import com.ignacioli.finecoach.core.domain.training.DomainException
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

/**
 * Typed wire-value encoders and strict decoders for FineCoach domain primitives.
 *
 * Reuses existing Android domain types (`DecimalValue`, `RecurrenceTermination`,
 * `java.time.*`, `java.util.UUID`) without altering their behavior.
 *
 * Contract references:
 * - DecimalValue: fcbk-v1.md:176; fcpa-v1.md:149; payload-schema.md:596,622-632
 * - UUID: fcbk-v1.md:179,224; fcpa-v1.md:148; payload-schema.md:47-48,568,573,615
 * - Instant / Date: fcbk-v1.md:180,224; fcpa-v1.md:146,197; payload-schema.md:49,133,597,604,616
 * - LocalDate / LocalTime: fcbk-v1.md:181; fcpa-v1.md:147; payload-schema.md:509-517,605,650
 * - RecurrenceTermination: payload-schema.md:386,539,553-563,673
 */
object CanonicalJsonWire {
    // Swift Date stores binary64 seconds relative to 2001-01-01, not Unix nanoseconds.
    // Quantize before formatting so near-boundary inputs match both wire probes.
    private const val REFERENCE_EPOCH_SECONDS = 978_307_200L
    internal fun foundationSeconds(instant: Instant): Double =
        (instant.epochSecond - REFERENCE_EPOCH_SECONDS).toDouble() + instant.nano / 1_000_000_000.0

    internal fun foundationInstant(seconds: Double): Instant {
        val whole = kotlin.math.floor(seconds).toLong()
        val nanos = kotlin.math.round((seconds - whole) * 1_000_000_000.0).toLong()
        return Instant.ofEpochSecond(whole + REFERENCE_EPOCH_SECONDS, nanos)
    }
    private val CANONICAL_UUID_ANY_CASE =
        Regex("^[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}$")
    private val CANONICAL_UUID_UPPER =
        Regex("^[0-9A-F]{8}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{12}$")
    private val CANONICAL_UUID_LOWER =
        Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

    private val ISO8601_INSTANT_REGEX =
        Regex("^(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2}):(\\d{2})(?:\\.(\\d{1,9}))?(Z|[+-]\\d{2}:\\d{2})$")

    private val FCPA_LOCAL_DATE_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")

    // MARK: DecimalValue (fcbk-v1.md:176; fcpa-v1.md:149; payload-schema.md:622-632)

    fun encodeDecimal(value: DecimalValue): JsonString = JsonString(value.canonicalString)

    fun decodeDecimal(value: JsonValue): DecimalValue {
        val raw = (value as? JsonString)?.value
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "DecimalValue must be a JSON string")
        return try {
            DecimalValue.parse(raw)
        } catch (e: DomainException) {
            val code = if (e.error == DomainError.textTooLong) {
                CanonicalJsonErrorCode.LIMIT_EXCEEDED
            } else {
                CanonicalJsonErrorCode.INVALID_WIRE_VALUE
            }
            throw CanonicalJsonException(code, "Invalid DecimalValue string", e)
        }
    }

    // MARK: UUID (fcbk-v1.md:179,224; fcpa-v1.md:148; payload-schema.md:47-48,568,573,615)

    /** Encodes a UUID for FCBK using [CanonicalJsonPendingPolicy.FCBK_UUID_ENCODE_CASE]. */
    fun encodeFcbkUuid(uuid: UUID): JsonString = JsonString(
        formatUuid(uuid, CanonicalJsonPendingPolicy.FCBK_UUID_ENCODE_CASE),
    )

    /** Decodes a FCBK UUID string under [CanonicalJsonPendingPolicy]. */
    fun decodeFcbkUuid(value: JsonValue): UUID {
        val raw = (value as? JsonString)?.value
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "UUID must be a JSON string")
        return parseStrictUuid(raw, caseInsensitive = CanonicalJsonPendingPolicy.FCBK_UUID_ACCEPT_CASE_INSENSITIVE_ON_DECODE)
    }

    /**
     * Encodes a UUID for FCPA manifest fields.
     * Confirmed UPPERCASE by iOS `ArchiveManifest.encode(to:)` (`UUID.uuidString`, fcpa-v1.md:148).
     */
    fun encodeFcpaUuid(uuid: UUID): JsonString = JsonString(
        formatUuid(uuid, CanonicalJsonPendingPolicy.UuidWireCase.UPPERCASE),
    )

    /** Decodes a FCPA manifest UUID string (canonical 8-4-4-4-12, case-insensitive like Swift `UUID(uuidString:)`). */
    fun decodeFcpaUuid(value: JsonValue): UUID {
        val raw = (value as? JsonString)?.value
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "UUID must be a JSON string")
        return parseStrictUuid(raw, caseInsensitive = true)
    }

    private fun formatUuid(uuid: UUID, wireCase: CanonicalJsonPendingPolicy.UuidWireCase): String = when (wireCase) {
        CanonicalJsonPendingPolicy.UuidWireCase.UPPERCASE -> uuid.toString().uppercase(Locale.ROOT)
        CanonicalJsonPendingPolicy.UuidWireCase.LOWERCASE -> uuid.toString().lowercase(Locale.ROOT)
    }

    private fun parseStrictUuid(raw: String, caseInsensitive: Boolean): UUID {
        val regex = when {
            caseInsensitive -> CANONICAL_UUID_ANY_CASE
            CanonicalJsonPendingPolicy.FCBK_UUID_ENCODE_CASE == CanonicalJsonPendingPolicy.UuidWireCase.UPPERCASE ->
                CANONICAL_UUID_UPPER
            else -> CANONICAL_UUID_LOWER
        }
        if (!regex.matches(raw)) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Malformed canonical UUID string")
        }
        return UUID.fromString(raw)
    }

    // MARK: Instant / Date (fcbk-v1.md:180,224; fcpa-v1.md:146,197; payload-schema.md:597,604,616)

    /**
     * Encodes a UTC `Instant` for FCBK: ISO-8601 UTC `Z` without fractional seconds
     * (fcbk-v1.md:180; `JSONEncoder.dateEncodingStrategy = .iso8601`).
     */
    fun encodeFcbkInstant(instant: Instant): JsonString {
        val normalized = when (CanonicalJsonPendingPolicy.FCBK_DATE_SUBSECOND_POLICY) {
            CanonicalJsonPendingPolicy.SubSecondTruncation.FLOOR_TO_SECOND -> instant.truncatedTo(ChronoUnit.SECONDS)
        }
        val utc = normalized.atOffset(ZoneOffset.UTC)
        if (utc.year !in 0..9999) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "ISO-8601 year out of 4-digit range: ${utc.year}")
        }
        val formatted = String.format(
            Locale.ROOT,
            "%04d-%02d-%02dT%02d:%02d:%02dZ",
            utc.year,
            utc.monthValue,
            utc.dayOfMonth,
            utc.hour,
            utc.minute,
            utc.second,
        )
        return JsonString(formatted)
    }

    /**
     * Decodes a FCBK ISO-8601 date string under [CanonicalJsonPendingPolicy] (fcbk-v1.md:180,224).
     */
    fun decodeFcbkInstant(value: JsonValue): Instant {
        val raw = (value as? JsonString)?.value
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "ISO-8601 Date must be a JSON string")
        return foundationInstant(foundationSeconds(parseIso8601Instant(
            raw = raw,
            allowFractionalSeconds = CanonicalJsonPendingPolicy.FCBK_DATE_DECODE_ACCEPT_FRACTIONAL_SECONDS,
            requireFractionalSeconds = false,
            allowTimezoneOffsets = CanonicalJsonPendingPolicy.FCBK_DATE_DECODE_ACCEPT_TIMEZONE_OFFSETS,
        )))
    }

    /**
     * Encodes a UTC `Instant` for FCPA: ISO-8601 UTC `Z` with millisecond fractional seconds
     * (fcpa-v1.md:146; payload-schema.md:604,616; `ArchiveSnapshot.swift:42-45,177`).
     */
    fun encodeFcpaInstant(instant: Instant): JsonString {
        val reference = foundationSeconds(instant)
        val whole = kotlin.math.floor(reference).toLong()
        val utc = Instant.ofEpochSecond(whole + REFERENCE_EPOCH_SECONDS).atOffset(ZoneOffset.UTC)
        if (utc.year !in 0..9999) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "ISO-8601 year out of 4-digit range: ${utc.year}")
        }
        val millis = when (CanonicalJsonPendingPolicy.FCPA_DATE_SUBMILLISECOND_POLICY) {
            CanonicalJsonPendingPolicy.SubMillisecondTruncation.FOUNDATION_REFERENCE_DOUBLE_THEN_TRUNCATE ->
                ((reference - whole) * 1000).toInt()
        }
        val formatted = if (CanonicalJsonPendingPolicy.FCPA_DATE_ALWAYS_INCLUDE_THREE_FRACTIONAL_DIGITS || millis != 0) {
            String.format(
                Locale.ROOT,
                "%04d-%02d-%02dT%02d:%02d:%02d.%03dZ",
                utc.year,
                utc.monthValue,
                utc.dayOfMonth,
                utc.hour,
                utc.minute,
                utc.second,
                millis,
            )
        } else {
            String.format(
                Locale.ROOT,
                "%04d-%02d-%02dT%02d:%02d:%02dZ",
                utc.year,
                utc.monthValue,
                utc.dayOfMonth,
                utc.hour,
                utc.minute,
                utc.second,
            )
        }
        return JsonString(formatted)
    }

    /**
     * Decodes an FCPA ISO-8601 date string under [CanonicalJsonPendingPolicy] (fcpa-v1.md:146,197).
     */
    fun decodeFcpaInstant(value: JsonValue): Instant {
        val raw = (value as? JsonString)?.value
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "ISO-8601 Date must be a JSON string")
        return foundationInstant(foundationSeconds(parseIso8601Instant(
            raw = raw,
            allowFractionalSeconds = true,
            requireFractionalSeconds = !CanonicalJsonPendingPolicy.FCPA_DATE_DECODE_ACCEPT_WHOLE_SECOND_WITHOUT_FRACTION,
            allowTimezoneOffsets = CanonicalJsonPendingPolicy.FCPA_DATE_DECODE_ACCEPT_TIMEZONE_OFFSETS,
        )))
    }

    private fun parseIso8601Instant(
        raw: String,
        allowFractionalSeconds: Boolean,
        requireFractionalSeconds: Boolean,
        allowTimezoneOffsets: Boolean,
    ): Instant {
        val match = ISO8601_INSTANT_REGEX.matchEntire(raw)
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Malformed ISO-8601 instant")

        val year = match.groupValues[1].toInt()
        val month = match.groupValues[2].toInt()
        val day = match.groupValues[3].toInt()
        val hour = match.groupValues[4].toInt()
        val minute = match.groupValues[5].toInt()
        val second = match.groupValues[6].toInt()
        val fraction = match.groupValues[7]
        val zoneToken = match.groupValues[8]

        if (fraction.isNotEmpty() && !allowFractionalSeconds) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Fractional seconds are not allowed by date policy")
        }
        if (fraction.isEmpty() && requireFractionalSeconds) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Fractional seconds are required by date policy")
        }

        val zoneOffset = if (zoneToken == "Z") {
            ZoneOffset.UTC
        } else {
            if (!allowTimezoneOffsets) {
                throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Non-UTC timezone offset is not allowed by date policy")
            }
            val sign = if (zoneToken[0] == '-') -1 else 1
            val offsetHour = zoneToken.substring(1, 3).toInt()
            val offsetMinute = zoneToken.substring(4, 6).toInt()
            if (offsetHour > 18 || offsetMinute > 59 || (offsetHour == 18 && offsetMinute != 0)) {
                throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Invalid timezone offset in ISO-8601 instant")
            }
            ZoneOffset.ofHoursMinutes(sign * offsetHour, sign * offsetMinute)
        }

        val nanos = if (fraction.isEmpty()) 0 else fraction.padEnd(9, '0').toInt()
        return try {
            val localDate = LocalDate.of(year, month, day)
            val localTime = LocalTime.of(hour, minute, second, nanos)
            OffsetDateTime.of(localDate, localTime, zoneOffset).toInstant()
        } catch (e: DateTimeException) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Invalid calendar date or time in ISO-8601 instant", e)
        }
    }

    // MARK: LocalDate / LocalTime (fcbk-v1.md:181; fcpa-v1.md:147; payload-schema.md:509-517,650)

    /** Encodes FCBK `LocalDate` as integer keyed object `{year, month, day}` (fcbk-v1.md:181; payload-schema.md:509-515). */
    fun encodeFcbkLocalDate(date: LocalDate): JsonObject = JsonObject.build {
        put("year", date.year)
        put("month", date.monthValue)
        put("day", date.dayOfMonth)
    }

    fun decodeFcbkLocalDate(value: JsonValue): LocalDate {
        val obj = value as? JsonObject
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "FCBK LocalDate must be a JSON object")
        val year = obj.requireInt("year")
        val month = obj.requireInt("month")
        val day = obj.requireInt("day")
        if (year <= 0) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "FCBK LocalDate year must be positive")
        }
        return try {
            LocalDate.of(year, month, day)
        } catch (e: DateTimeException) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Invalid FCBK LocalDate", e)
        }
    }

    /** Encodes FCBK `LocalTime` as integer keyed object `{hour, minute}` (fcbk-v1.md:181; payload-schema.md:516-517). */
    fun encodeFcbkLocalTime(time: LocalTime): JsonObject = JsonObject.build {
        put("hour", time.hour)
        put("minute", time.minute)
    }

    fun decodeFcbkLocalTime(value: JsonValue): LocalTime {
        val obj = value as? JsonObject
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "FCBK LocalTime must be a JSON object")
        val hour = obj.requireInt("hour")
        val minute = obj.requireInt("minute")
        return try {
            LocalTime.of(hour, minute)
        } catch (e: DateTimeException) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Invalid FCBK LocalTime", e)
        }
    }

    /** Encodes FCPA `LocalDate` as canonical `"yyyy-MM-dd"` string (fcpa-v1.md:147; payload-schema.md:605,650). */
    fun encodeFcpaLocalDate(date: LocalDate): JsonString {
        if (date.year !in 1..9999) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "FCPA LocalDate year out of range: ${date.year}")
        }
        return JsonString(String.format(Locale.ROOT, "%04d-%02d-%02d", date.year, date.monthValue, date.dayOfMonth))
    }

    /** Decodes FCPA `LocalDate` requiring valid Gregorian date and exact canonical round-trip (fcpa-v1.md:147). */
    fun decodeFcpaLocalDate(value: JsonValue): LocalDate {
        val raw = (value as? JsonString)?.value
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "FCPA LocalDate must be a JSON string")
        val match = FCPA_LOCAL_DATE_REGEX.matchEntire(raw)
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Malformed FCPA LocalDate string")
        val year = match.groupValues[1].toInt()
        val month = match.groupValues[2].toInt()
        val day = match.groupValues[3].toInt()
        if (year <= 0) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "FCPA LocalDate year must be positive")
        }
        val parsed = try {
            LocalDate.of(year, month, day)
        } catch (e: DateTimeException) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Invalid Gregorian FCPA LocalDate", e)
        }
        if (encodeFcpaLocalDate(parsed).value != raw) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Non-canonical FCPA LocalDate string")
        }
        return parsed
    }

    // MARK: RecurrenceTermination (payload-schema.md:386,539,553-563,673)

    /**
     * Encodes `RecurrenceTermination` using Swift synthesized Codable tagged-enum keys from
     * [CanonicalJsonPendingPolicy] (verified by both recurrenceTerminationJSON wire probes).
     */
    fun encodeRecurrenceTermination(termination: RecurrenceTermination): JsonObject = when (termination) {
        is RecurrenceTermination.EndDate -> JsonObject.build {
            put(
                CanonicalJsonPendingPolicy.RECURRENCE_END_DATE_CASE_KEY,
                JsonObject.build {
                    put(
                        CanonicalJsonPendingPolicy.RECURRENCE_ASSOCIATED_VALUE_KEY,
                        encodeFcbkLocalDate(termination.date),
                    )
                },
            )
        }
        is RecurrenceTermination.RepeatCount -> JsonObject.build {
            put(
                CanonicalJsonPendingPolicy.RECURRENCE_REPEAT_COUNT_CASE_KEY,
                JsonObject.build {
                    put(
                        CanonicalJsonPendingPolicy.RECURRENCE_ASSOCIATED_VALUE_KEY,
                        termination.count,
                    )
                },
            )
        }
    }

    fun decodeRecurrenceTermination(value: JsonValue): RecurrenceTermination {
        val obj = value as? JsonObject
            ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "RecurrenceTermination must be a JSON object")
        if (obj.size != 1) {
            throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "RecurrenceTermination must contain exactly one case key")
        }
        val assocKey = CanonicalJsonPendingPolicy.RECURRENCE_ASSOCIATED_VALUE_KEY
        return when {
            obj.containsKey(CanonicalJsonPendingPolicy.RECURRENCE_END_DATE_CASE_KEY) -> {
                val inner = obj.requireObject(CanonicalJsonPendingPolicy.RECURRENCE_END_DATE_CASE_KEY)
                val rawDate = inner[assocKey]
                    ?: throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Missing '$assocKey' in endDate")
                RecurrenceTermination.EndDate(decodeFcbkLocalDate(rawDate))
            }
            obj.containsKey(CanonicalJsonPendingPolicy.RECURRENCE_REPEAT_COUNT_CASE_KEY) -> {
                val inner = obj.requireObject(CanonicalJsonPendingPolicy.RECURRENCE_REPEAT_COUNT_CASE_KEY)
                RecurrenceTermination.RepeatCount(inner.requireInt(assocKey))
            }
            else -> throw CanonicalJsonException(CanonicalJsonErrorCode.INVALID_WIRE_VALUE, "Unknown RecurrenceTermination case key")
        }
    }
}
