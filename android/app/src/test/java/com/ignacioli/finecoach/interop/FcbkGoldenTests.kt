// fictional-data: all data comes from the checked-in synthetic iOS fixtures.
package com.ignacioli.finecoach.interop

import com.ignacioli.finecoach.core.crypto.BackupKDF
import com.ignacioli.finecoach.core.interop.fcbk.*
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class FcbkGoldenTests {
    @Test fun allIosSuccessVectorsMatchRawFramesAndPlaintextDigest() {
        val params = GoldenSupport.params("fcbk")
        val entries = GoldenSupport.entries("fcbk").filter { it.containsKey("expectedPath") }
        assertEquals(2, entries.size)
        for (entry in entries) {
            val bytes = GoldenSupport.bytes(entry)
            assertEquals(600_000, ByteBuffer.wrap(bytes).getInt(12))
            val frames = FcbkCodec.decode(bytes, params.string(entry.string("passwordKey")))
            GoldenSupport.assertPlaintext(entry, frames, FcbkCodec.plaintext(frames))
            for (key in listOf("passwordNFC", "passwordNFD")) {
                assertArrayEquals(FcbkCodec.plaintext(frames), FcbkCodec.plaintext(FcbkCodec.decode(bytes, params.string(key))))
            }
        }
    }
    @Test fun everyIosErrorVectorHasTheContractError() {
        val mapping = mapOf("invalidHeader" to FcbkError.INVALID_HEADER, "unsupportedVersion" to FcbkError.UNSUPPORTED_VERSION,
            "authenticationFailed" to FcbkError.AUTHENTICATION_FAILED, "incompatiblePayloadVersion" to FcbkError.INCOMPATIBLE_PAYLOAD_VERSION,
            "limitExceeded" to FcbkError.LIMIT_EXCEEDED)
        val entries = GoldenSupport.entries("fcbk").filter { it.containsKey("expectedError") }
        assertEquals(7, entries.size)
        for (entry in entries) {
            expect(mapping.getValue(entry.string("expectedError"))) {
                FcbkCodec.decode(GoldenSupport.bytes(entry), GoldenSupport.params("fcbk").string(entry.string("passwordKey")))
            }
        }
    }
    @Test fun headerPrecedenceAndEmptyPasswordMatchIos() {
        assertEquals(600_000, BackupKDF.ITERATIONS); assertEquals(600_000, FcbkCodec.ITERATIONS)
        val base = GoldenSupport.bytes(GoldenSupport.entries("fcbk").first())
        val old = base.copyOf(); ByteBuffer.wrap(old).putShort(8, 2).putShort(4, 9)
        expect(FcbkError.INCOMPATIBLE_PAYLOAD_VERSION) { FcbkCodec.decode(old, "") }
        expect(FcbkError.INVALID_STATE) { FcbkCodec.decode(base, "") }
        expect(FcbkError.AUTHENTICATION_FAILED) { FcbkCodec.decode(base + byteArrayOf(0), "fictional-data") }
    }
    @Test fun frameAndManifestFailuresAreRejected() {
        expect(FcbkError.INVALID_STATE) { FcbkCodec.decodePayload(byteArrayOf(1, 0)) }
        expect(FcbkError.INVALID_STATE) { FcbkCodec.decodePayload(byteArrayOf(17, 0, 0, 0, 0)) }
        expect(FcbkError.LIMIT_EXCEEDED) { FcbkCodec.decodePayload(byteArrayOf(1, 0, 0, 0, 4)) }
        val entry = GoldenSupport.entries("fcbk").first()
        val frames = GoldenSupport.expected(entry)
        expect(FcbkError.INVALID_STATE) { FcbkCodec.decodePayload(FcbkCodec.plaintext(frames + frames.first())) }
        expect(FcbkError.INVALID_STATE) { FcbkCodec.decodePayload(FcbkCodec.plaintext(frames.dropLast(1))) }
        val oldManifest = InteropFrame(1, frames.first().jsonUTF8.toString(Charsets.UTF_8)
            .replace("\"payloadSchemaVersion\":3", "\"payloadSchemaVersion\":2").toByteArray())
        expect(FcbkError.INCOMPATIBLE_PAYLOAD_VERSION) {
            FcbkCodec.decodePayload(FcbkCodec.plaintext(listOf(oldManifest) + frames.drop(1) + frames.first()))
        }
    }
    @Test fun codableRequiredFieldsEnumsAndProvenanceAreValidatedWithoutConstructorGuards() {
        val frames = GoldenSupport.expected(GoldenSupport.entries("fcbk").first())
        fun change(section: Int, before: String, after: String) = frames.map {
            if (it.section == section) InteropFrame(section, it.jsonUTF8.toString(Charsets.UTF_8).replace(before, after).toByteArray()) else it
        }
        for (changed in listOf(
            frames.map { if (it.section == 2) InteropFrame(2, "{}".toByteArray()) else it },
            change(2, "\"lifecycle\":\"active\"", "\"lifecycle\":\"fictional-data-invalid\""),
            change(3, "\"kind\":\"custom\"", "\"kind\":\"builtIn\""),
            change(6, "\"orderIndex\":0", "\"orderIndex\":4294967296"),
        )) expect(FcbkError.INVALID_STATE) { FcbkCodec.decodePayload(FcbkCodec.plaintext(changed)) }
        // These fields use synthesized Codable: decoding does not call duration>0 constructors.
        val allowed = change(9, "\"durationMinutes\":60", "\"durationMinutes\":0")
        assertEquals(frames.size, FcbkCodec.decodePayload(FcbkCodec.plaintext(allowed)).size)
    }
    private fun expect(code: FcbkError, block: () -> Unit) {
        try { block(); fail("Expected $code") } catch (e: FcbkException) { assertEquals(code, e.code) }
    }
}
