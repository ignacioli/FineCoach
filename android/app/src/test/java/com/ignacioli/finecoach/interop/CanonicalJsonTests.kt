// fictional-data: all payloads, identifiers, dates, and strings in this test file are synthetic.
package com.ignacioli.finecoach.interop

import com.ignacioli.finecoach.core.domain.appointment.RecurrenceTermination
import com.ignacioli.finecoach.core.domain.training.DecimalValue
import com.ignacioli.finecoach.core.interop.canonical.CanonicalJsonDecoder
import com.ignacioli.finecoach.core.interop.canonical.CanonicalJsonEncoder
import com.ignacioli.finecoach.core.interop.canonical.CanonicalJsonErrorCode
import com.ignacioli.finecoach.core.interop.canonical.CanonicalJsonException
import com.ignacioli.finecoach.core.interop.canonical.CanonicalJsonProfile
import com.ignacioli.finecoach.core.interop.canonical.CanonicalJsonWire
import com.ignacioli.finecoach.core.interop.canonical.FcbkJsonError
import com.ignacioli.finecoach.core.interop.canonical.FcpaJsonError
import com.ignacioli.finecoach.core.interop.canonical.JsonArray
import com.ignacioli.finecoach.core.interop.canonical.JsonBool
import com.ignacioli.finecoach.core.interop.canonical.JsonNull
import com.ignacioli.finecoach.core.interop.canonical.JsonNumber
import com.ignacioli.finecoach.core.interop.canonical.JsonObject
import com.ignacioli.finecoach.core.interop.canonical.JsonString
import com.ignacioli.finecoach.core.interop.canonical.JsonValue
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanonicalJsonTests {

    private fun assertCanonicalError(
        expected: CanonicalJsonErrorCode,
        block: () -> Unit,
    ): CanonicalJsonException {
        try {
            block()
        } catch (e: CanonicalJsonException) {
            assertEquals("Expected $expected but got ${e.code} (${e.message})", expected, e.code)
            return e
        }
        throw AssertionError("Expected CanonicalJsonException($expected), but no exception was thrown")
    }

    // MARK: - Encoding rules (byte-for-byte)

    @Test
    fun encodesPrimitivesAndProducesNoExtraWhitespace() {
        assertArrayEquals("null".toByteArray(Charsets.UTF_8), CanonicalJsonEncoder.encodeToUtf8Bytes(JsonNull))
        assertArrayEquals("true".toByteArray(Charsets.UTF_8), CanonicalJsonEncoder.encodeToUtf8Bytes(JsonBool(true)))
        assertArrayEquals("false".toByteArray(Charsets.UTF_8), CanonicalJsonEncoder.encodeToUtf8Bytes(JsonBool(false)))
        assertArrayEquals("[]".toByteArray(Charsets.UTF_8), CanonicalJsonEncoder.encodeToUtf8Bytes(JsonArray.EMPTY))
        assertArrayEquals("{}".toByteArray(Charsets.UTF_8), CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.EMPTY))

        val obj = JsonObject.build {
            put("b", true)
            put("a", JsonArray.of(JsonNull, JsonBool(false), JsonNumber.of(1)))
        }
        val bytes = CanonicalJsonEncoder.encodeToUtf8Bytes(obj)
        assertArrayEquals("""{"a":[null,false,1],"b":true}""".toByteArray(Charsets.UTF_8), bytes)
        assertFalse(bytes.any { it == 0x20.toByte() || it == 0x09.toByte() || it == 0x0A.toByte() || it == 0x0D.toByte() })
    }

    @Test
    fun sortsObjectKeysByUtf16CodeUnitOrderIncludingNonAsciiAndSurrogates() {
        // Matches iOS BackupGoldenVectorTests.testRFC8785CanonicalUTF8SortsKeysAndPreservesDecimalStrings.
        val nested = JsonObject.of("zeta" to JsonString("丙"), "alpha" to JsonString("甲"))
        val obj = JsonObject.of(
            "量" to JsonString("12.50"),
            "项" to JsonArray.of(JsonString("乙"), JsonString("甲")),
            "元" to nested,
            "版" to JsonNumber.of(1),
        )
        val expected = """{"元":{"alpha":"甲","zeta":"丙"},"版":1,"量":"12.50","项":["乙","甲"]}""".toByteArray(Charsets.UTF_8)
        assertArrayEquals(expected, CanonicalJsonEncoder.encodeToUtf8Bytes(obj))

        // Reordered input keys yield identical bytes.
        val reordered = JsonObject.of(
            "版" to JsonNumber.of(1),
            "元" to JsonObject.of("alpha" to JsonString("甲"), "zeta" to JsonString("丙")),
            "量" to JsonString("12.50"),
            "项" to JsonArray.of(JsonString("乙"), JsonString("甲")),
        )
        assertArrayEquals(expected, CanonicalJsonEncoder.encodeToUtf8Bytes(reordered))

        // Supplementary emoji U+1F600 (UTF-16: D83D DE00) MUST precede BMP U+FF01 (UTF-16: FF01)
        // under UTF-16 code-unit order (fcbk-v1.md:169), opposite to UTF-8 / Unicode code-point order.
        val emoji = "\uD83D\uDE00"
        val fullwidthBang = "\uFF01"
        val surrogateVsHighBmp = JsonObject.of(
            fullwidthBang to JsonNumber.of(2),
            emoji to JsonNumber.of(1),
        )
        val expectedUtf16Order = "{\"$emoji\":1,\"$fullwidthBang\":2}".toByteArray(Charsets.UTF_8)
        assertArrayEquals(expectedUtf16Order, CanonicalJsonEncoder.encodeToUtf8Bytes(surrogateVsHighBmp, CanonicalJsonProfile.FCBK))
    }

    @Test
    fun escapesControlCharsQuotesBackslashLineSeparatorsAndKeepsSlashAndNonAsciiRaw() {
        val value = JsonObject.build {
            put("quoteBackslash", "\"\\")
            put("shortEscapes", "\b\u000C\n\r\t")
            put("otherControls", "\u0000\u0001\u000B\u001F")
            put("lineSeparators", "\u2028\u2029")
            put("slashUrl", "https://example.invalid/license")
            put("nonAscii", "杠铃卧推 / café \uD83D\uDCAA")
        }
        val expected = (
            "{" +
                "\"lineSeparators\":\"\\u2028\\u2029\"," +
                "\"nonAscii\":\"杠铃卧推 / café \uD83D\uDCAA\"," +
                "\"otherControls\":\"\\u0000\\u0001\\u000b\\u001f\"," +
                "\"quoteBackslash\":\"\\\"\\\\\"," +
                "\"shortEscapes\":\"\\b\\f\\n\\r\\t\"," +
                "\"slashUrl\":\"https://example.invalid/license\"" +
            "}"
        ).toByteArray(Charsets.UTF_8)

        assertArrayEquals(expected, CanonicalJsonEncoder.encodeToUtf8Bytes(value, CanonicalJsonProfile.FCBK))
    }

    @Test
    fun encodesIntegersDecimalsNegativeZeroAndRejectsFloatsInContractProfiles() {
        val integers = JsonObject.build {
            put("zero", 0)
            put("negZeroLong", -0L)
            put("negOne", -1)
            put("minInt", Int.MIN_VALUE)
            put("maxLong", Long.MAX_VALUE)
            put("minLong", Long.MIN_VALUE)
            put("maxULong", ULong.MAX_VALUE)
        }
        val expectedIntegers = (
            "{\"maxLong\":9223372036854775807," +
                "\"maxULong\":18446744073709551615," +
                "\"minInt\":-2147483648," +
                "\"minLong\":-9223372036854775808," +
                "\"negOne\":-1," +
                "\"negZeroLong\":0," +
                "\"zero\":0}"
        ).toByteArray(Charsets.UTF_8)
        assertArrayEquals(expectedIntegers, CanonicalJsonEncoder.encodeToUtf8Bytes(integers, CanonicalJsonProfile.FCBK))

        // Negative zero normalizes to 0 across BigDecimal and Double.
        assertArrayEquals("0".toByteArray(Charsets.UTF_8), CanonicalJsonEncoder.encodeToUtf8Bytes(JsonNumber.ofDouble(-0.0), CanonicalJsonProfile.FCBK))
        assertArrayEquals("0".toByteArray(Charsets.UTF_8), CanonicalJsonEncoder.encodeToUtf8Bytes(JsonNumber.ofDecimal(BigDecimal("-0.00")), CanonicalJsonProfile.FCBK))

        // Generic profile encodes finite decimals deterministically without trailing zeros.
        val genericDecimals = JsonObject.of(
            "a" to JsonNumber.ofDecimal(BigDecimal("62.50")),
            "b" to JsonNumber.ofDecimal(BigDecimal("100.00")),
            "c" to JsonNumber.ofDouble(-0.25),
        )
        assertArrayEquals(
            """{"a":62.5,"b":100,"c":-0.25}""".toByteArray(Charsets.UTF_8),
            CanonicalJsonEncoder.encodeToUtf8Bytes(genericDecimals, CanonicalJsonProfile.GENERIC),
        )

        // Contract profiles (FCBK & FCPA) forbid JSON floating-point numbers (fcbk-v1.md:175; payload-schema.md:598,617).
        val floatObj = JsonObject.of("w" to JsonNumber.ofDecimal(BigDecimal("62.5")))
        val fcbkErr = assertCanonicalError(CanonicalJsonErrorCode.FLOATING_POINT_FORBIDDEN) {
            CanonicalJsonEncoder.encodeToUtf8Bytes(floatObj, CanonicalJsonProfile.FCBK)
        }
        assertEquals(FcbkJsonError.INVALID_STATE, fcbkErr.toFcbkError())

        val fcpaErr = assertCanonicalError(CanonicalJsonErrorCode.FLOATING_POINT_FORBIDDEN) {
            CanonicalJsonEncoder.encodeToUtf8Bytes(floatObj, CanonicalJsonProfile.FCPA)
        }
        assertEquals(FcpaJsonError.INVALID_ARCHIVE, fcpaErr.toFcpaError())

        // Non-finite doubles fail on construction.
        assertCanonicalError(CanonicalJsonErrorCode.NON_FINITE_NUMBER) { JsonNumber.ofDouble(Double.NaN) }
        assertCanonicalError(CanonicalJsonErrorCode.NON_FINITE_NUMBER) { JsonNumber.ofDouble(Double.POSITIVE_INFINITY) }
        assertCanonicalError(CanonicalJsonErrorCode.NON_FINITE_NUMBER) { JsonNumber.ofDouble(Double.NEGATIVE_INFINITY) }
    }

    @Test
    fun encodesAndDecodesDecimalValueAsCanonicalString() {
        val values = JsonObject.build {
            put("intVal", CanonicalJsonWire.encodeDecimal(DecimalValue.parse("60")))
            put("fracVal", CanonicalJsonWire.encodeDecimal(DecimalValue.parse("62.50")))
            put("negZero", CanonicalJsonWire.encodeDecimal(DecimalValue.parse("-0.00")))
            put("negFrac", CanonicalJsonWire.encodeDecimal(DecimalValue.parse("-12.30")))
        }
        val expected = """{"fracVal":"62.5","intVal":"60","negFrac":"-12.3","negZero":"0"}""".toByteArray(Charsets.UTF_8)
        assertArrayEquals(expected, CanonicalJsonEncoder.encodeToUtf8Bytes(values, CanonicalJsonProfile.FCBK))

        val decoded = CanonicalJsonDecoder.decode(expected, CanonicalJsonProfile.FCBK) as JsonObject
        assertEquals(DecimalValue.parse("62.5"), CanonicalJsonWire.decodeDecimal(decoded["fracVal"]!!))
        assertEquals(DecimalValue.ZERO, CanonicalJsonWire.decodeDecimal(decoded["negZero"]!!))

        // Rejects JSON number (must be JSON string) and invalid decimal text.
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_WIRE_VALUE) {
            CanonicalJsonWire.decodeDecimal(JsonNumber.of(60))
        }
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_WIRE_VALUE) {
            CanonicalJsonWire.decodeDecimal(JsonString("1e5"))
        }
    }

    @Test
    fun omitsOptionalNullFieldsOnEncodeAndTreatsMissingOrNullAsNullOnDecode() {
        val obj = JsonObject.build {
            put("required", "ok")
            putIfPresent("absentStr", null as String?)
            putIfPresent("absentInt", null as Int?)
            putIfPresent("presentStr", "kept")
        }
        val bytes = CanonicalJsonEncoder.encodeToUtf8Bytes(obj)
        assertArrayEquals("""{"presentStr":"kept","required":"ok"}""".toByteArray(Charsets.UTF_8), bytes)

        val withExplicitNull = CanonicalJsonDecoder.decode("""{"absentStr":null,"required":"ok"}""") as JsonObject
        assertNull(withExplicitNull.optionalString("absentStr"))
        assertNull(withExplicitNull.optionalString("notPresent"))
        assertNull(withExplicitNull.optionalInt("notPresent"))
        assertNull(withExplicitNull.optionalBool("notPresent"))
        assertNull(withExplicitNull.optionalObject("notPresent"))
        assertNull(withExplicitNull.optionalArray("notPresent"))
    }

    @Test
    fun preservesArrayElementOrderWithoutSorting() {
        val arr = JsonArray.of(JsonString("core"), JsonString("chest"), JsonString("back"))
        assertArrayEquals(
            """["core","chest","back"]""".toByteArray(Charsets.UTF_8),
            CanonicalJsonEncoder.encodeToUtf8Bytes(arr),
        )
    }

    @Test
    fun encodesAndDecodesFcbkAndFcpaDatesAndLocalCalendarTypes() {
        // FCBK Instant: ISO-8601 UTC Z, no fractional seconds for a whole-second input.
        val fcbkInstant = Instant.parse("2026-10-09T08:00:00Z")
        val encodedFcbkInstant = CanonicalJsonWire.encodeFcbkInstant(fcbkInstant)
        assertEquals(JsonString("2026-10-09T08:00:00Z"), encodedFcbkInstant)
        assertEquals(Instant.parse("2026-10-09T08:00:00Z"), CanonicalJsonWire.decodeFcbkInstant(encodedFcbkInstant))

        // FCPA Instant: ISO-8601 UTC Z with 3 millisecond digits (matches iOS golden samples).
        val fcpaInstant = Instant.parse("2026-10-09T08:00:00.500Z")
        val encodedFcpaInstant = CanonicalJsonWire.encodeFcpaInstant(fcpaInstant)
        assertEquals(JsonString("2026-10-09T08:00:00.500Z"), encodedFcpaInstant)
        assertEquals(fcpaInstant, CanonicalJsonWire.decodeFcpaInstant(encodedFcpaInstant))

        // FCBK LocalDate & LocalTime are keyed integer objects.
        val localDate = LocalDate.of(2026, 9, 1)
        val localTime = LocalTime.of(9, 30)
        assertArrayEquals(
            """{"day":1,"month":9,"year":2026}""".toByteArray(Charsets.UTF_8),
            CanonicalJsonEncoder.encodeToUtf8Bytes(CanonicalJsonWire.encodeFcbkLocalDate(localDate)),
        )
        assertEquals(localDate, CanonicalJsonWire.decodeFcbkLocalDate(CanonicalJsonWire.encodeFcbkLocalDate(localDate)))
        assertArrayEquals(
            """{"hour":9,"minute":30}""".toByteArray(Charsets.UTF_8),
            CanonicalJsonEncoder.encodeToUtf8Bytes(CanonicalJsonWire.encodeFcbkLocalTime(localTime)),
        )
        assertEquals(localTime, CanonicalJsonWire.decodeFcbkLocalTime(CanonicalJsonWire.encodeFcbkLocalTime(localTime)))

        // FCPA LocalDate is canonical yyyy-MM-dd string.
        assertEquals(JsonString("2026-09-01"), CanonicalJsonWire.encodeFcpaLocalDate(localDate))
        assertEquals(localDate, CanonicalJsonWire.decodeFcpaLocalDate(JsonString("2026-09-01")))
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_WIRE_VALUE) {
            CanonicalJsonWire.decodeFcpaLocalDate(JsonString("2026-9-1"))
        }
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_WIRE_VALUE) {
            CanonicalJsonWire.decodeFcpaLocalDate(JsonString("2026-02-29"))
        }
    }

    @Test
    fun encodesAndDecodesFcpaUuidUppercaseAndMatchesIosArchiveGoldenFrames() {
        // Matches iOS ArchiveFileCodecTests.swift:842,850,856 byte-for-byte.
        val manifest = JsonObject.build {
            put("sourceID", CanonicalJsonWire.encodeFcpaUuid(UUID.fromString("11111111-2222-3333-4444-555555555555")))
            put("studentArchiveID", CanonicalJsonWire.encodeFcpaUuid(UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")))
            put("snapshotAtUTC", CanonicalJsonWire.encodeFcpaInstant(Instant.parse("2026-10-09T08:00:00.500Z")))
            put(
                "modules",
                JsonObject.build {
                    put("displayName", true)
                    put("sex", true)
                    put("bodyData", true)
                    put("trainingRecords", true)
                    put("trends", true)
                    put("summaries", true)
                    put("exerciseInfo", true)
                },
            )
            put(
                "counts",
                JsonObject.build {
                    put("student", 1)
                    put("exercise", 3)
                    put("session", 2)
                    put("summary", 2)
                    put("bodyMetric", 2)
                    put("bodyMeasurement", 3)
                    put("attribution", 1)
                },
            )
        }
        val expectedManifest = (
            """{"counts":{"attribution":1,"bodyMeasurement":3,"bodyMetric":2,"exercise":3,"session":2,"student":1,"summary":2},""" +
                """"modules":{"bodyData":true,"displayName":true,"exerciseInfo":true,"sex":true,"summaries":true,"trainingRecords":true,"trends":true},""" +
                """"snapshotAtUTC":"2026-10-09T08:00:00.500Z",""" +
                """"sourceID":"11111111-2222-3333-4444-555555555555",""" +
                """"studentArchiveID":"AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEEE"}"""
        ).toByteArray(Charsets.UTF_8)
        assertArrayEquals(expectedManifest, CanonicalJsonEncoder.encodeToUtf8Bytes(manifest, CanonicalJsonProfile.FCPA))

        val attribution = JsonObject.build {
            put("sourceName", "示例动作库")
            put("licenseName", "示例许可证 1.0")
            put("licenseText", "https://example.invalid/license")
            put("exerciseKeys", JsonArray.of(JsonString("e1")))
        }
        val expectedAttribution =
            """{"exerciseKeys":["e1"],"licenseName":"示例许可证 1.0","licenseText":"https://example.invalid/license","sourceName":"示例动作库"}"""
                .toByteArray(Charsets.UTF_8)
        assertArrayEquals(expectedAttribution, CanonicalJsonEncoder.encodeToUtf8Bytes(attribution, CanonicalJsonProfile.FCPA))

        // UUID decode rejects non-canonical short-group strings that java.util.UUID.fromString would accept.
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_WIRE_VALUE) {
            CanonicalJsonWire.decodeFcpaUuid(JsonString("1-2-3-4-5"))
        }
    }

    @Test
    fun enforcesFcbkDepthSixteenAndStringSixtyFourKiBLimitsAndDoesNotApplyThemToFcpa() {
        // Exact depth 16 (16 array wraps around scalar 0) passes in FCBK (matches iOS BackupHostileInputTests:273-282).
        var depth16: JsonValue = JsonNumber.of(0)
        repeat(CanonicalJsonProfile.FCBK_MAX_DEPTH) {
            depth16 = JsonArray.of(depth16)
        }
        val encoded16 = CanonicalJsonEncoder.encodeToUtf8Bytes(depth16, CanonicalJsonProfile.FCBK)
        assertEquals(depth16, CanonicalJsonDecoder.decode(encoded16, CanonicalJsonProfile.FCBK))

        // Depth 17 fails in FCBK on both encode and decode with LIMIT_EXCEEDED.
        val depth17 = JsonArray.of(depth16)
        val encDepthErr = assertCanonicalError(CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
            CanonicalJsonEncoder.encodeToUtf8Bytes(depth17, CanonicalJsonProfile.FCBK)
        }
        assertEquals(FcbkJsonError.LIMIT_EXCEEDED, encDepthErr.toFcbkError())

        val encoded17ViaFcpa = CanonicalJsonEncoder.encodeToUtf8Bytes(depth17, CanonicalJsonProfile.FCPA)
        assertEquals(depth17, CanonicalJsonDecoder.decode(encoded17ViaFcpa, CanonicalJsonProfile.FCPA))
        val decDepthErr = assertCanonicalError(CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
            CanonicalJsonDecoder.decode(encoded17ViaFcpa, CanonicalJsonProfile.FCBK)
        }
        assertEquals(FcbkJsonError.LIMIT_EXCEEDED, decDepthErr.toFcbkError())

        // Exact 64 KiB string passes (both value and key); 64 KiB + 1 byte fails in FCBK.
        val maxStr = "A".repeat(CanonicalJsonProfile.FCBK_MAX_STRING_UTF8_BYTES)
        val overStr = maxStr + "A"
        val atLimitBytes = CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.of("note" to JsonString(maxStr)), CanonicalJsonProfile.FCBK)
        assertEquals(JsonObject.of("note" to JsonString(maxStr)), CanonicalJsonDecoder.decode(atLimitBytes, CanonicalJsonProfile.FCBK))

        assertCanonicalError(CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
            CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.of("note" to JsonString(overStr)), CanonicalJsonProfile.FCBK)
        }
        assertCanonicalError(CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
            CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.of(overStr to JsonNumber.of(1)), CanonicalJsonProfile.FCBK)
        }

        // FCPA profile does NOT apply FCBK's 64 KiB canonicalizer limit (fcpa-v1.md:197).
        val overStrFcpaBytes = CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.of("note" to JsonString(overStr)), CanonicalJsonProfile.FCPA)
        assertEquals(JsonObject.of("note" to JsonString(overStr)), CanonicalJsonDecoder.decode(overStrFcpaBytes, CanonicalJsonProfile.FCPA))
        assertCanonicalError(CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
            CanonicalJsonDecoder.decode(overStrFcpaBytes, CanonicalJsonProfile.FCBK)
        }

        // Multi-byte UTF-8 string length counts UTF-8 bytes, not UTF-16 chars ("中" = 3 UTF-8 bytes).
        val overMultiByte = "中".repeat((CanonicalJsonProfile.FCBK_MAX_STRING_UTF8_BYTES / 3) + 1)
        assertTrue(overMultiByte.toByteArray(Charsets.UTF_8).size > CanonicalJsonProfile.FCBK_MAX_STRING_UTF8_BYTES)
        assertCanonicalError(CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
            CanonicalJsonEncoder.encodeToUtf8Bytes(JsonString(overMultiByte), CanonicalJsonProfile.FCBK)
        }
    }

    // MARK: - Verified iOS golden policies

    @Test
    fun verifiedGolden_fcbkUuidCaseAndDecodeBoundary() {
        // Verified by checked-in wire probes (fcbk-v1.md:179,224; payload-schema.md:615,666):
        // iOS wire probes confirm Foundation UUID Codable writes uppercase and decodes case-insensitively.
        val uuid = UUID.fromString("a1b2c3d4-e5f6-4789-abcd-0123456789ef")
        val encoded = CanonicalJsonWire.encodeFcbkUuid(uuid)
        assertEquals(JsonString("A1B2C3D4-E5F6-4789-ABCD-0123456789EF"), encoded)
        assertEquals(uuid, CanonicalJsonWire.decodeFcbkUuid(JsonString("A1B2C3D4-E5F6-4789-ABCD-0123456789EF")))
        assertEquals(uuid, CanonicalJsonWire.decodeFcbkUuid(JsonString("a1b2c3d4-e5f6-4789-abcd-0123456789ef")))
    }

    @Test
    fun verifiedGolden_fcbkAndFcpaDateBoundaryAcceptance() {
        // Verified by checked-in wire probes (fcbk-v1.md:180,224; fcpa-v1.md:146,197; payload-schema.md:597,604,616):
        // FCBK decode with timezone offset (+08:00) vs fractional seconds; FCPA whole-second `.000Z` & parse boundary.
        assertEquals(
            Instant.parse("2026-10-09T00:00:00Z"),
            CanonicalJsonWire.decodeFcbkInstant(JsonString("2026-10-09T08:00:00+08:00")),
        )
        assertEquals(Instant.parse("2026-10-09T08:00:00.500Z"), CanonicalJsonWire.decodeFcbkInstant(JsonString("2026-10-09T08:00:00.500Z")))

        assertEquals(
            JsonString("2026-10-09T08:00:00Z"),
            CanonicalJsonWire.encodeFcbkInstant(Instant.parse("2026-10-09T08:00:00.789Z")),
        )

        val wholeSecond = Instant.parse("2026-10-09T08:00:00Z")
        assertEquals(JsonString("2026-10-09T08:00:00.000Z"), CanonicalJsonWire.encodeFcpaInstant(wholeSecond))
        assertEquals(wholeSecond, CanonicalJsonWire.decodeFcpaInstant(JsonString("2026-10-09T08:00:00Z")))
        assertEquals(wholeSecond, CanonicalJsonWire.decodeFcpaInstant(JsonString("2026-10-09T08:00:00.000Z")))
    }

    @Test
    fun verifiedGolden_fcpaSubMillisecondTruncation() {
        // Foundation reference-date binary64 precision is applied before millisecond truncation.
        for ((input, expected) in listOf(
            "2026-10-09T08:00:00.789999999Z" to "2026-10-09T08:00:00.789Z",
            "2026-10-09T08:00:00.000999999Z" to "2026-10-09T08:00:00.001Z",
            "1969-12-31T23:59:59.999999999Z" to "1970-01-01T00:00:00.000Z",
        )) {
            assertEquals(JsonString(expected), CanonicalJsonWire.encodeFcpaInstant(Instant.parse(input)))
        }
    }

    @Test
    fun verifiedGolden_recurrenceTerminationTaggedEnumShape() {
        // Verified by checked-in wire probes (payload-schema.md:539,553-563,673):
        // Swift synthesized Codable tagged enum shape using `_0` associated value key.
        val byDate = RecurrenceTermination.EndDate(LocalDate.of(2026, 12, 31))
        val byDateBytes = CanonicalJsonEncoder.encodeToUtf8Bytes(CanonicalJsonWire.encodeRecurrenceTermination(byDate))
        assertArrayEquals(
            """{"endDate":{"_0":{"day":31,"month":12,"year":2026}}}""".toByteArray(Charsets.UTF_8),
            byDateBytes,
        )
        assertEquals(byDate, CanonicalJsonWire.decodeRecurrenceTermination(CanonicalJsonDecoder.decode(byDateBytes)))

        val byCount = RecurrenceTermination.RepeatCount(12)
        val byCountBytes = CanonicalJsonEncoder.encodeToUtf8Bytes(CanonicalJsonWire.encodeRecurrenceTermination(byCount))
        assertArrayEquals("""{"repeatCount":{"_0":12}}""".toByteArray(Charsets.UTF_8), byCountBytes)
        assertEquals(byCount, CanonicalJsonWire.decodeRecurrenceTermination(CanonicalJsonDecoder.decode(byCountBytes)))

        // Reject invalid tagged shapes (empty, both cases, unknown case).
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_WIRE_VALUE) {
            CanonicalJsonWire.decodeRecurrenceTermination(JsonObject.EMPTY)
        }
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_WIRE_VALUE) {
            CanonicalJsonWire.decodeRecurrenceTermination(
                CanonicalJsonDecoder.decode("""{"endDate":{"_0":{"day":1,"month":1,"year":2026}},"repeatCount":{"_0":3}}"""),
            )
        }
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_WIRE_VALUE) {
            CanonicalJsonWire.decodeRecurrenceTermination(CanonicalJsonDecoder.decode("""{"never":{}}"""))
        }
    }

    @Test
    fun verifiedGolden_fcpaNonAsciiKeyOrderAndLineSeparatorEscaping() {
        // Verified by checked-in wire probes (fcpa-v1.md:151,197; payload-schema.md:603,618-619,673):
        // FCPA Foundation JSONEncoder edge behavior for non-ASCII keys and U+2028/U+2029.
        val sample = JsonObject.of(
            "sep" to JsonString("\u2028\u2029"),
            "甲" to JsonNumber.of(1),
            "乙" to JsonNumber.of(2),
        )
        val bytes = CanonicalJsonEncoder.encodeToUtf8Bytes(sample, CanonicalJsonProfile.FCPA)
        val expectedSep = "\u2028\u2029"
        val expected = """{"sep":"$expectedSep","乙":2,"甲":1}""".toByteArray(Charsets.UTF_8)
        assertArrayEquals(expected, bytes)
        // UTF-16: D83D DE00 precedes FF01; UTF-8: EF BC 81 precedes F0 9F 98 80.
        val distinguishingKeys = JsonObject.of(
            "\uFF01" to JsonNumber.of(1),
            "\uD83D\uDE00" to JsonNumber.of(2),
        )
        assertArrayEquals(
            """{"！":1,"😀":2}""".toByteArray(Charsets.UTF_8),
            CanonicalJsonEncoder.encodeToUtf8Bytes(distinguishingKeys, CanonicalJsonProfile.FCPA),
        )
    }

    @Test
    fun replaysAllIosWireProbeInputsAndComparesObservedBytes() {
        for (format in listOf("fcbk", "fcpa")) {
            val probeFile = java.io.File(GoldenSupport.root, "$format/ios/$format-wire.json")
            val manifest = GoldenSupport.json(java.io.File(GoldenSupport.root, "manifest.json"))
            val entry = (manifest["vectors"] as JsonArray).elements.map { it as JsonObject }.single { it.string("id") == "$format-wire" }
            assertEquals(entry.string("sha256"), GoldenSupport.sha(probeFile.readBytes()))
            val probe = GoldenSupport.json(probeFile)
            val params = GoldenSupport.params(format)
            val profile = if (format == "fcbk") CanonicalJsonProfile.FCBK else CanonicalJsonProfile.FCPA
            fun dateEncode(date: Instant): String = if (format == "fcbk") {
                CanonicalJsonEncoder.encodeToUtf8Bytes(CanonicalJsonWire.encodeFcbkInstant(date)).toString(Charsets.UTF_8)
            } else CanonicalJsonWire.encodeFcpaInstant(date).value
            for (item in (probe["dateDecode"] as JsonArray).elements) {
                val row = item as JsonObject
                val result = runCatching {
                    val raw = JsonString(row.string("input"))
                    dateEncode(if (format == "fcbk") CanonicalJsonWire.decodeFcbkInstant(raw) else CanonicalJsonWire.decodeFcpaInstant(raw))
                }
                assertEquals(row.string("input"), (row["accepted"] as JsonBool).value, result.isSuccess)
                if (result.isSuccess) assertEquals(row.string("encoded"), result.getOrThrow())
            }
            for (item in (probe["dateEncode"] as JsonArray).elements) {
                val row = item as JsonObject
                val seconds = params.requireNumber("epochSeconds").toLongOrNull()!! - 978307200L
                val offset = row.requireNumber("offset").toBigDecimal().toDouble()
                assertEquals(row.string("encoded"), dateEncode(CanonicalJsonWire.foundationInstant(seconds.toDouble() + offset)))
            }
            for (item in (probe["uuidDecode"] as JsonArray).elements) {
                val row = item as JsonObject
                val result = runCatching {
                    val value = JsonString(row.string("input"))
                    if (format == "fcbk") CanonicalJsonEncoder.encodeToUtf8Bytes(CanonicalJsonWire.encodeFcbkUuid(CanonicalJsonWire.decodeFcbkUuid(value))).toString(Charsets.UTF_8)
                    else CanonicalJsonWire.encodeFcpaUuid(CanonicalJsonWire.decodeFcpaUuid(value)).value
                }
                assertEquals((row["accepted"] as JsonBool).value, result.isSuccess)
                if (result.isSuccess) assertEquals(row.string("encoded"), result.getOrThrow())
            }
            val unicode = JsonObject.of(*(params["unicodeKeys"] as JsonArray).elements.mapIndexed { index, value ->
                "${(value as JsonString).value}-$index" to JsonString("fictional-data-$index ${params.string("text")}")
            }.toTypedArray())
            assertEquals(probe.string("unicodeJSON"), CanonicalJsonEncoder.encodeToUtf8Bytes(unicode, profile).toString(Charsets.UTF_8))
            val local = params.requireObject("localDate")
            val terminations = listOf(
                RecurrenceTermination.EndDate(LocalDate.of(local.requireInt("year"), local.requireInt("month"), local.requireInt("day"))),
                RecurrenceTermination.RepeatCount(params.requireInt("recurrenceRepeatCount")),
            )
            val observed = (probe["recurrenceTerminationJSON"] as JsonArray).elements
            terminations.forEachIndexed { index, value ->
                val encoded = CanonicalJsonEncoder.encodeToUtf8Bytes(CanonicalJsonWire.encodeRecurrenceTermination(value), profile)
                assertEquals((observed[index] as JsonString).value, encoded.toString(Charsets.UTF_8))
                assertEquals(value, CanonicalJsonWire.decodeRecurrenceTermination(CanonicalJsonDecoder.decode(encoded, profile)))
            }
        }
    }

    // MARK: - Round-trip stability
    // (encode -> decode -> encode)

    @Test
    fun encodeDecodeEncodeRoundTripIsByteIdenticalAcrossComplexFictionalPayloads() {
        val original = JsonObject.build {
            put("id", CanonicalJsonWire.encodeFcbkUuid(UUID.fromString("00000000-1111-2222-3333-444444444444")))
            put("title", "虚构课程记录 / \"引体\" \\ \n\t\u0007\u2028\u2029 \uD83C\uDFCB\uFE0F")
            put("revision", 42uL)
            put("active", true)
            put("note", JsonNull)
            put("weight", CanonicalJsonWire.encodeDecimal(DecimalValue.parse("75.25")))
            put("createdAtUTC", CanonicalJsonWire.encodeFcbkInstant(Instant.parse("2026-10-01T12:34:56Z")))
            put("localDate", CanonicalJsonWire.encodeFcbkLocalDate(LocalDate.of(2026, 10, 1)))
            put("termination", CanonicalJsonWire.encodeRecurrenceTermination(RecurrenceTermination.RepeatCount(8)))
            put(
                "sets",
                JsonArray.of(
                    JsonObject.build {
                        put("orderIndex", 0)
                        put("reps", CanonicalJsonWire.encodeDecimal(DecimalValue.parse("10")))
                    },
                    JsonObject.build {
                        put("orderIndex", 1)
                        put("reps", CanonicalJsonWire.encodeDecimal(DecimalValue.parse("8")))
                    },
                ),
            )
        }

        val firstBytes = CanonicalJsonEncoder.encodeToUtf8Bytes(original, CanonicalJsonProfile.FCBK)
        val decoded = CanonicalJsonDecoder.decode(firstBytes, CanonicalJsonProfile.FCBK)
        assertEquals(original, decoded)
        val secondBytes = CanonicalJsonEncoder.encodeToUtf8Bytes(decoded, CanonicalJsonProfile.FCBK)
        assertArrayEquals(firstBytes, secondBytes)

        // Non-canonical valid JSON (whitespace, escaped slash, \uXXXX surrogate pair, -0) stabilizes after first canonicalize.
        val nonCanonicalInput = """ { "z" : -0 , "a" : "\u0068ttp:\/\/example.invalid\/\uD83D\uDE00" } """
        val parsed = CanonicalJsonDecoder.decode(nonCanonicalInput, CanonicalJsonProfile.FCBK)
        val canon1 = CanonicalJsonEncoder.encodeToUtf8Bytes(parsed, CanonicalJsonProfile.FCBK)
        val expectedCanon = "{\"a\":\"http://example.invalid/\uD83D\uDE00\",\"z\":0}".toByteArray(Charsets.UTF_8)
        assertArrayEquals(expectedCanon, canon1)
        val canon2 = CanonicalJsonEncoder.encodeToUtf8Bytes(CanonicalJsonDecoder.decode(canon1, CanonicalJsonProfile.FCBK), CanonicalJsonProfile.FCBK)
        assertArrayEquals(canon1, canon2)
    }

    // MARK: - Strict decoder rejection tests

    @Test
    fun rejectsDuplicateKeysLiteralAndEscapeNormalized() {
        listOf(
            """{"a":1,"a":2}""",
            """{"\u0061":1,"a":2}""",
            """{"outer":{"k":true,"k":false}}""",
        ).forEach { bad ->
            val err = assertCanonicalError(CanonicalJsonErrorCode.DUPLICATE_KEY) {
                CanonicalJsonDecoder.decode(bad)
            }
            assertEquals(FcbkJsonError.INVALID_STATE, err.toFcbkError())
            assertEquals(FcpaJsonError.INVALID_ARCHIVE, err.toFcpaError())
        }
    }

    @Test
    fun rejectsTrailingContentAfterRootValue() {
        listOf(
            "{} {}",
            "123abc",
            """{"a":1},""",
            """"ok" null""",
            "true false",
            """{"a":1}/*comment*/""",
        ).forEach { bad ->
            assertCanonicalError(CanonicalJsonErrorCode.TRAILING_CONTENT) {
                CanonicalJsonDecoder.decode(bad)
            }
        }
    }

    @Test
    fun rejectsIllegalEscapesAndUnpairedSurrogates() {
        listOf(
            """"\a"""",
            """"\x41"""",
            """"\'"""",
            """"\u12"""",
            """"\u123G"""",
            """"\uD83D"""",
            """"\uDE00"""",
            """"\uD83D\u0041"""",
            """"\uD83Da"""",
            """"abc\""",
        ).forEach { bad ->
            assertCanonicalError(CanonicalJsonErrorCode.INVALID_ESCAPE) {
                CanonicalJsonDecoder.decode(bad)
            }
        }
    }

    @Test
    fun rejectsUnescapedControlCharactersInStrings() {
        listOf(
            "\"\u0000\"",
            "\"line1\nline2\"",
            "\"col1\tcol2\"",
            "\"\u001F\"",
        ).forEach { bad ->
            assertCanonicalError(CanonicalJsonErrorCode.INVALID_STRING_CHARACTER) {
                CanonicalJsonDecoder.decode(bad)
            }
        }
    }

    @Test
    fun rejectsNonFiniteNumbers() {
        listOf(
            "NaN",
            "-NaN",
            "+NaN",
            "Infinity",
            "-Infinity",
            "+Infinity",
            """{"v":NaN}""",
            """[Infinity]""",
            """[-Infinity]""",
        ).forEach { bad ->
            assertCanonicalError(CanonicalJsonErrorCode.NON_FINITE_NUMBER) {
                CanonicalJsonDecoder.decode(bad)
            }
        }
    }

    @Test
    fun rejectsMalformedJsonNumbers() {
        listOf(
            "+1",
            "01",
            "-01",
            "00",
            ".5",
            "-.5",
            "1.",
            "1e",
            "1e+",
            "1E-",
            "-",
        ).forEach { bad ->
            assertCanonicalError(CanonicalJsonErrorCode.INVALID_NUMBER) {
                CanonicalJsonDecoder.decode(bad)
            }
        }
    }

    @Test
    fun rejectsInvalidUtf8AndUtf8BomAndUnpairedInMemorySurrogates() {
        // UTF-8 BOM
        val withBom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), '{'.code.toByte(), '}'.code.toByte())
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_UTF8) {
            CanonicalJsonDecoder.decode(withBom)
        }
        // Invalid UTF-8 continuation / truncated sequence
        val truncatedUtf8 = byteArrayOf('"'.code.toByte(), 0xE4.toByte(), 0xB8.toByte(), '"'.code.toByte())
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_UTF8) {
            CanonicalJsonDecoder.decode(truncatedUtf8)
        }
        // Lone surrogate in Kotlin String rejected on both encode and decode
        val loneHigh = "\uD83D"
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_UNICODE) {
            CanonicalJsonEncoder.encodeToUtf8Bytes(JsonString(loneHigh))
        }
        assertCanonicalError(CanonicalJsonErrorCode.INVALID_UNICODE) {
            CanonicalJsonDecoder.decode("\"$loneHigh\"")
        }
    }

    @Test
    fun rejectsMalformedSyntaxEmptyInputAndTrailingCommas() {
        listOf(
            "",
            "   \t\r\n  ",
            "[1,]",
            """{"a":1,}""",
            """{"a"}""",
            "[1 2]",
            "'single'",
            """{"a":/*comment*/1}""",
            "// comment\n{}",
            "{a:1}",
            "True",
            "NULL",
            "undefined",
            """{"a":1""",
            "[1,2",
            """"unterminated""",
        ).forEach { bad ->
            assertCanonicalError(CanonicalJsonErrorCode.MALFORMED_JSON) {
                CanonicalJsonDecoder.decode(bad)
            }
        }
    }

    @Test
    fun rejectsExceededInputLengthAndExtremeNumberExponent() {
        val boundedProfile = CanonicalJsonProfile.FCBK.copy(maxInputBytes = 16)
        assertCanonicalError(CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
            CanonicalJsonDecoder.decode("""{"key":"aaaaaaaaaaaaaaaa"}""".toByteArray(Charsets.UTF_8), boundedProfile)
        }
        assertCanonicalError(CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
            CanonicalJsonDecoder.decode("1e999999999", CanonicalJsonProfile.GENERIC)
        }
        assertCanonicalError(CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
            CanonicalJsonDecoder.decode("1" + "0".repeat(1_025), CanonicalJsonProfile.GENERIC)
        }
    }

    @Test
    fun mapsAllCanonicalErrorsToFcbkAndFcpaContractSection8Errors() {
        for (code in CanonicalJsonErrorCode.entries) {
            val expectedFcbk = if (code == CanonicalJsonErrorCode.LIMIT_EXCEEDED) {
                FcbkJsonError.LIMIT_EXCEEDED
            } else {
                FcbkJsonError.INVALID_STATE
            }
            assertEquals("FCBK §8 mapping mismatch for $code", expectedFcbk, code.toFcbkError())
            assertEquals("FCPA §8 mapping mismatch for $code", FcpaJsonError.INVALID_ARCHIVE, code.toFcpaError())
        }
    }
}
