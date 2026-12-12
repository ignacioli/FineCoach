// fictional-data: deterministic entropy and passwords are public fixtures, never production data.
package com.ignacioli.finecoach.interop

import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.*
import com.ignacioli.finecoach.core.interop.fcpa.*
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.junit.Assert.*
import org.junit.Test

class InteropAndroidGoldenWriterTests {
    @Test fun deterministicAndroidWritersRoundTripAndOptionallyPublishFourVectors() {
        val files = linkedMapOf<String, ByteArray>()
        val vectors = mutableListOf<JsonValue>()
        for (format in listOf("fcbk", "fcpa")) {
            val params = GoldenSupport.params(format)
            val profile = if (format == "fcbk") CanonicalJsonProfile.FCBK else CanonicalJsonProfile.FCPA
            fun hex(key: String) = params.string(key).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            files["$format/android/fictional-data.txt"] = "fictional-data\n".toByteArray()
            for (entry in GoldenSupport.entries(format).filter { it.containsKey("expectedPath") }) {
                // Rebuild every JSON frame through the Android encoder, never copy an iOS container.
                val source = GoldenSupport.expected(entry).map {
                    InteropFrame(it.section, CanonicalJsonEncoder.encodeToUtf8Bytes(it.value(profile), profile))
                }
                val password = params.string(entry.string("passwordKey"))
                fun encode(): ByteArray = if (format == "fcbk") FcbkCodec.encode(source, password, hex("saltHex"), hex("noncePrefixHex"))
                    else FcpaCodec.encode(source, password, hex("saltHex"), hex("noncePrefixHex"))
                val bytes = encode()
                assertArrayEquals("Deterministic $format", bytes, encode())
                val decoded = if (format == "fcbk") FcbkCodec.decode(bytes, password) else FcpaCodec.decode(bytes, password)
                val plaintext = if (format == "fcbk") FcbkCodec.plaintext(decoded) else FcpaCodec.plaintext(decoded)
                GoldenSupport.assertPlaintext(entry, decoded, plaintext)
                assertArrayEquals("Same parameters yield iOS bytes", GoldenSupport.bytes(entry), bytes)
                val id = entry.string("id").replace("-all-", "-android-all-")
                val path = "$format/android/$id.$format"
                files[path] = bytes
                vectors.add(JsonObject.build {
                    put("id", id); put("path", path); put("sha256", GoldenSupport.sha(bytes))
                    put("androidAdapter", "s4.$format"); put("iosAdapter", "s4.$format")
                    put("kind", "container"); put("passwordKey", entry.string("passwordKey")); put("expectedPath", entry.string("expectedPath"))
                })
            }
        }
        // Android-only vector: a measurement references a built-in metric while section 15 holds custom metrics only.
        run {
            val params = GoldenSupport.params("fcbk")
            fun hex(key: String) = params.string(key).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            val profile = CanonicalJsonProfile.FCBK
            val base = GoldenSupport.expected(GoldenSupport.entries("fcbk").first { it.string("id") == "fcbk-all-sections-nfc" })
            val studentID = base.first { it.section == 16 }.value(profile).string("studentID")
            val measurement = JsonObject.build {
                put("createdAtUTC", "2026-10-09T08:00:00Z"); put("enteredUnit", "kg")
                put("id", "ABCDEFAB-CDEF-ABCD-EFAB-000000000020")
                put("localCalendarDay", JsonObject.build { put("day", 9); put("month", 10); put("year", 2026) })
                put("metricID", "00000000-0000-0000-0000-00000000B002"); put("studentID", studentID)
                put("updatedAtUTC", "2026-10-09T08:00:00Z"); put("value", "70.5")
            }
            val manifest = base.first().value(profile)
            val updated = JsonObject.fromMap(manifest.entries + mapOf("bodyMeasurementCount" to JsonNumber.of(2), "recordCount" to JsonNumber.of(base.size + 1)))
            val frames = listOf(InteropFrame(1, CanonicalJsonEncoder.encodeToUtf8Bytes(updated, profile))) + base.drop(1) +
                InteropFrame(16, CanonicalJsonEncoder.encodeToUtf8Bytes(measurement, profile))
            assertTrue("Section 15 carries custom metrics only", frames.filter { it.section == 15 }.all { it.value(profile).string("kind") == "custom" })
            assertEquals(frames.count { it.section == 15 }, frames.first().value(profile).requireInt("bodyMetricCount"))
            assertEquals(frames.size, frames.first().value(profile).requireInt("recordCount"))
            val password = params.string("passwordNFC")
            val bytes = FcbkCodec.encode(frames, password, hex("saltHex"), hex("noncePrefixHex"))
            assertArrayEquals(bytes, FcbkCodec.encode(frames, password, hex("saltHex"), hex("noncePrefixHex")))
            val plaintext = FcbkCodec.plaintext(FcbkCodec.decode(bytes, password))
            val id = "fcbk-android-builtin-metric-ref-nfc"
            files["fcbk/expected/fcbk-builtin-metric-ref-nfc.json"] = CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.build {
                put("meta", JsonObject.build { put("tags", JsonArray.of(JsonString("fictional-data"))) })
                put("plaintextSHA256", GoldenSupport.sha(plaintext))
                put("frames", JsonArray(frames.map { frame -> JsonObject.build {
                    put("section", frame.section); put("jsonUTF8", frame.jsonUTF8.toString(Charsets.UTF_8)); put("value", frame.value(profile))
                } }))
            }, CanonicalJsonProfile.GENERIC)
            files["fcbk/android/$id.fcbk"] = bytes
            vectors.add(JsonObject.build {
                put("id", id); put("path", "fcbk/android/$id.fcbk"); put("sha256", GoldenSupport.sha(bytes))
                put("androidAdapter", "s4.fcbk.builtin-ref"); put("iosAdapter", "s4.fcbk.builtin-ref")
                put("kind", "container"); put("passwordKey", "passwordNFC"); put("expectedPath", "fcbk/expected/fcbk-builtin-metric-ref-nfc.json")
            })
        }
        assertEquals(5, vectors.size)
        files["manifest-android.json"] = CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.build {
            put("version", 1); put("count", vectors.size)
            put("meta", JsonObject.build { put("tags", JsonArray.of(JsonString("fictional-data"))) })
            put("vectors", JsonArray(vectors))
        }, CanonicalJsonProfile.GENERIC)
        val raw = System.getenv("FC_GOLDEN_OUT") ?: return // Memory verification always runs; no skip.
        val root = File(raw)
        assertTrue("Absolute output path required", root.isAbsolute)
        assertEquals("Only this repository's shared/contracts is writable", GoldenSupport.root.canonicalFile, root.canonicalFile)
        assertEquals("No symlink output root", root.absoluteFile.toPath().normalize().toFile(), root.canonicalFile)
        // Validate every path before any publication; manifest is written last.
        for (path in files.keys) {
            val target = File(root, path)
            assertTrue(target.canonicalFile.toPath().startsWith(root.canonicalFile.toPath()))
            assertFalse(Files.isSymbolicLink(target.toPath()))
        }
        for ((path, bytes) in files) {
            val target = File(root, path)
            assertTrue(target.parentFile.isDirectory || target.parentFile.mkdirs())
            val temp = Files.createTempFile(target.parentFile.toPath(), "fictional-data-", ".tmp")
            try {
                Files.write(temp, bytes)
                Files.move(temp, target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                assertArrayEquals(bytes, target.readBytes())
            } finally { Files.deleteIfExists(temp) }
        }
    }

    @Test fun multiChunkRoundTripsAndReorderingAreAuthenticated() {
        for (format in listOf("fcbk", "fcpa")) {
            val frames = GoldenSupport.expected(GoldenSupport.entries(format).first()).toMutableList()
            // Unknown keys are Codable-compatible. Many bounded strings cross a chunk boundary.
            val targetSection = if (format == "fcbk") 8 else 3
            val index = frames.indexOfFirst { it.section == targetSection }
            val profile = if (format == "fcbk") CanonicalJsonProfile.FCBK else CanonicalJsonProfile.FCPA
            val original = frames[index].value(profile)
            val value = JsonObject.of(*(original.entries.toList() + (0..22).map { "fictional-data-$it" to JsonString("x".repeat(50_000)) }).toTypedArray())
            if (format == "fcbk") {
                // FCBK has a 1 MiB per-frame cap; split padding across two setting records.
                val half = JsonObject.of(*(original.entries.toList() + (0..11).map { "fictional-data-$it" to JsonString("x".repeat(50_000)) }).toTypedArray())
                frames[index] = InteropFrame(targetSection, CanonicalJsonEncoder.encodeToUtf8Bytes(half, profile))
                frames.add(InteropFrame(targetSection, CanonicalJsonEncoder.encodeToUtf8Bytes(half, profile)))
                val m = frames[0].value(profile)
                frames[0] = InteropFrame(1, CanonicalJsonEncoder.encodeToUtf8Bytes(JsonObject.of(*m.entries.map { (key, v) ->
                    key to when (key) { "settingCount" -> JsonNumber.of(2); "recordCount" -> JsonNumber.of(frames.size); else -> v }
                }.toTypedArray()), profile))
            } else frames[index] = InteropFrame(targetSection, CanonicalJsonEncoder.encodeToUtf8Bytes(value, profile))
            val params = GoldenSupport.params(format); val password = params.string("passwordNFC")
            val salt = ByteArray(32) { 0x33 }; val nonce = ByteArray(8) { 0x66 }
            val encoded = if (format == "fcbk") FcbkCodec.encode(frames, password, salt, nonce) else FcpaCodec.encode(frames, password, salt, nonce)
            assertEquals(2, java.nio.ByteBuffer.wrap(encoded).getInt(76))
            val decoded = if (format == "fcbk") FcbkCodec.decode(encoded, password) else FcpaCodec.decode(encoded, password)
            frames.zip(decoded).forEach { (a, b) -> assertArrayEquals(a.jsonUTF8, b.jsonUTF8) }
            val tampered = encoded.copyOf(); tampered[82] = (tampered[82].toInt() xor 1).toByte()
            if (format == "fcbk") {
                try { FcbkCodec.decode(tampered, password); fail("Authentication required") } catch (e: FcbkException) { assertEquals(FcbkError.AUTHENTICATION_FAILED, e.code) }
            } else {
                try { FcpaCodec.decode(tampered, password); fail("Authentication required") } catch (e: FcpaException) { assertEquals(FcpaError.WRONG_PASSWORD_OR_CORRUPTED, e.code) }
            }
            val split = 82 + 1_048_576 + 16
            val reordered = encoded.copyOfRange(0, 82) + encoded.copyOfRange(split, encoded.size) + encoded.copyOfRange(82, split)
            if (format == "fcbk") {
                try { FcbkCodec.decode(reordered, password); fail("Chunk order must be authenticated") } catch (e: FcbkException) { assertEquals(FcbkError.AUTHENTICATION_FAILED, e.code) }
            } else {
                try { FcpaCodec.decode(reordered, password); fail("Chunk order must be authenticated") } catch (e: FcpaException) { assertEquals(FcpaError.WRONG_PASSWORD_OR_CORRUPTED, e.code) }
            }
        }
    }
}
