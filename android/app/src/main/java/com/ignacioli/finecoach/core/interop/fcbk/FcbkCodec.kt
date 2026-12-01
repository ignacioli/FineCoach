package com.ignacioli.finecoach.core.interop.fcbk

import com.ignacioli.finecoach.core.crypto.BackupKDF
import com.ignacioli.finecoach.core.interop.canonical.*
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class FcbkError { INVALID_HEADER, UNSUPPORTED_VERSION, INCOMPATIBLE_PAYLOAD_VERSION, AUTHENTICATION_FAILED, LIMIT_EXCEEDED, INVALID_PASSWORD, INVALID_STATE }
class FcbkException(val code: FcbkError) : Exception(code.name)

/** Raw JSON bytes survive reading; callers must not confuse this with a restored database. */
class InteropFrame(val section: Int, json: ByteArray) {
    private val bytes = json.copyOf()
    val jsonUTF8: ByteArray get() = bytes.copyOf()
    fun value(profile: CanonicalJsonProfile): JsonObject = CanonicalJsonDecoder.decode(bytes, profile) as? JsonObject
        ?: throw IllegalArgumentException("Frame must contain an object")
}

internal data class ContainerHeader(
    val raw: ByteArray, val plaintextLength: Long, val recordCount: Long, val chunkCount: Int,
) {
    val salt: ByteArray get() = raw.copyOfRange(16, 48)
    val nonce: ByteArray get() = raw.copyOfRange(48, 56)
}

/** Shared wire mechanics only. Format-specific error precedence stays in each codec. */
internal object ContainerCrypto {
    const val ITERATIONS = 600_000
    const val CHUNK_SIZE = 1_048_576
    fun crypt(fileOrPlaintext: ByteArray, header: ContainerHeader, password: String, encrypt: Boolean): ByteArray {
        val key = BackupKDF.deriveKey(password, header.salt, ITERATIONS)
        try {
            val out = ByteArrayOutputStream()
            if (encrypt) out.write(header.raw)
            var offset = if (encrypt) 0 else 82
            var remaining = header.plaintextLength
            repeat(header.chunkCount) { index ->
                val length = minOf(remaining, CHUNK_SIZE.toLong()).toInt()
                val nonce = header.nonce + ByteBuffer.allocate(4).putInt(index).array()
                val aad = header.raw + ByteBuffer.allocate(9).putInt(index).putInt(length)
                    .put(if (index == header.chunkCount - 1) 1.toByte() else 0.toByte()).array()
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
                cipher.updateAAD(aad)
                val inputLength = length + if (encrypt) 0 else 16
                out.write(cipher.doFinal(fileOrPlaintext, offset, inputLength))
                offset += inputLength
                remaining -= length
            }
            return out.toByteArray()
        } finally { key.fill(0) }
    }
    fun header(magic: String, schema: Int, plaintext: ByteArray, records: Int, salt: ByteArray, nonce: ByteArray): ContainerHeader {
        require(salt.size == 32 && nonce.size == 8)
        val chunks = (plaintext.size + CHUNK_SIZE - 1) / CHUNK_SIZE
        val raw = ByteBuffer.allocate(82).put(magic.toByteArray(Charsets.US_ASCII)).putShort(1).putShort(82)
            .putShort(schema.toShort()).put(1).put(1).putInt(ITERATIONS).put(salt).put(nonce).putInt(CHUNK_SIZE)
            .putLong(plaintext.size.toLong()).putLong(records.toLong()).putInt(chunks).putShort(schema.toShort()).array()
        return ContainerHeader(raw, plaintext.size.toLong(), records.toLong(), chunks)
    }
}

object FcbkCodec {
    const val ITERATIONS = 600_000
    private fun fail(code: FcbkError): Nothing = throw FcbkException(code)

    fun encode(frames: List<InteropFrame>, password: String, random: InteropRandom = InteropRandom.SECURE): ByteArray =
        encode(frames, password, random.bytes(32), random.bytes(8))

    /** Fixed entropy is only for public golden generation. Never reuse it for real exports. */
    fun encode(frames: List<InteropFrame>, password: String, salt: ByteArray, noncePrefix: ByteArray): ByteArray {
        if (BackupKDF.normalizedPasswordUTF8(password).isEmpty()) fail(FcbkError.INVALID_STATE)
        if (salt.size != 32 || noncePrefix.size != 8) fail(FcbkError.INVALID_STATE)
        val canonical = try { frames.map { InteropFrame(it.section, CanonicalJsonEncoder.encodeToUtf8Bytes(it.value(CanonicalJsonProfile.FCBK), CanonicalJsonProfile.FCBK)) } }
        catch (e: CanonicalJsonException) { fail(if (e.code == CanonicalJsonErrorCode.LIMIT_EXCEEDED) FcbkError.LIMIT_EXCEEDED else FcbkError.INVALID_STATE) }
        val payload = plaintext(canonical)
        if (payload.isEmpty() || payload.size > 536870912) fail(FcbkError.LIMIT_EXCEEDED)
        decodePayload(payload)
        val header = ContainerCrypto.header("FCBK", 3, payload, canonical.size, salt, noncePrefix)
        return try { ContainerCrypto.crypt(payload, header, password, true) }
        catch (_: GeneralSecurityException) { fail(FcbkError.AUTHENTICATION_FAILED) }
        finally { payload.fill(0) }
    }

    internal fun inspect(file: ByteArray): ContainerHeader {
        if (file.size < 82 || !file.copyOfRange(0, 4).contentEquals("FCBK".toByteArray())) fail(FcbkError.INVALID_HEADER)
        val raw = file.copyOfRange(0, 82)
        val b = ByteBuffer.wrap(raw)
        fun u16(at: Int) = b.getShort(at).toInt() and 65535
        fun u32(at: Int) = b.getInt(at).toLong() and 0xffffffffL
        if (u16(6) != 82) fail(FcbkError.INVALID_HEADER)
        if (u16(8) < 3) fail(FcbkError.INCOMPATIBLE_PAYLOAD_VERSION)
        if (u16(4) != 1 || u16(8) > 3 || u16(80) > 3 || raw[10] != 1.toByte() || raw[11] != 1.toByte() || u32(12) != ITERATIONS.toLong()) fail(FcbkError.UNSUPPORTED_VERSION)
        val length = b.getLong(60)
        val records = b.getLong(68)
        val chunks = u32(76)
        if (u32(56) != ContainerCrypto.CHUNK_SIZE.toLong()) fail(FcbkError.INVALID_HEADER)
        if (chunks !in 1..512 || length !in 1..536870912 || records < 0 || records > 2_000_000) fail(FcbkError.LIMIT_EXCEEDED)
        if (length <= (chunks - 1) * ContainerCrypto.CHUNK_SIZE || length > chunks * ContainerCrypto.CHUNK_SIZE) fail(FcbkError.INVALID_HEADER)
        if (file.size.toLong() != 82 + length + chunks * 16) fail(FcbkError.AUTHENTICATION_FAILED)
        return ContainerHeader(raw, length, records, chunks.toInt())
    }

    fun decode(file: ByteArray, password: String): List<InteropFrame> {
        val header = inspect(file)
        if (BackupKDF.normalizedPasswordUTF8(password).isEmpty()) fail(FcbkError.INVALID_STATE)
        val plaintext = try { ContainerCrypto.crypt(file, header, password, false) }
        catch (_: GeneralSecurityException) { fail(FcbkError.AUTHENTICATION_FAILED) }
        return try { decodePayload(plaintext) } finally { plaintext.fill(0) }
    }

    fun decodePayload(plaintext: ByteArray): List<InteropFrame> {
        val frames = mutableListOf<InteropFrame>()
        var offset = 0
        while (offset < plaintext.size) {
            if (plaintext.size - offset < 5) fail(FcbkError.INVALID_STATE)
            val section = plaintext[offset].toInt() and 255
            if (section !in 1..16) fail(FcbkError.INVALID_STATE)
            val length = ByteBuffer.wrap(plaintext, offset + 1, 4).int.toLong() and 0xffffffffL
            offset += 5
            if (length > 1_048_576 || length > plaintext.size - offset) fail(FcbkError.LIMIT_EXCEEDED)
            frames.add(InteropFrame(section, plaintext.copyOfRange(offset, offset + length.toInt())))
            offset += length.toInt()
        }
        if (frames.isEmpty() || frames[0].section != 1) fail(FcbkError.INVALID_STATE)
        try {
            val manifest = frames[0].value(CanonicalJsonProfile.FCBK)
            FcbkWireSchema.validate(1, manifest)
            val schema = manifest.requireInt("payloadSchemaVersion")
            if (schema < 3) fail(FcbkError.INCOMPATIBLE_PAYLOAD_VERSION)
            if (schema > 3) fail(FcbkError.UNSUPPORTED_VERSION)
            if (manifest.requireNumber("recordCount").toULongOrNull() != frames.size.toULong()) fail(FcbkError.INVALID_STATE)
            val values = listOf(manifest) + frames.drop(1).map { frame ->
                if (frame.section == 1) fail(FcbkError.INVALID_STATE)
                frame.value(CanonicalJsonProfile.FCBK).also { FcbkWireSchema.validate(frame.section, it) }
            }
            val counts = linkedMapOf<String, Pair<Int, Int>>()
            fun count(name: String, section: Int, max: Int) { counts[name] = frames.count { it.section == section } to max }
            count("studentCount", 2, 50_000); count("exerciseCount", 3, 100_000)
            count("sessionCount", 6, 250_000); count("reportCount", 7, Int.MAX_VALUE)
            count("settingCount", 8, 10_000); count("appointmentCount", 9, 200_000)
            count("recurrenceSeriesCount", 10, 50_000); count("coursePackageCount", 11, 100_000)
            count("creditAdjustmentCount", 12, 500_000); count("trainingTemplateCount", 13, 20_000)
            count("sessionSectionCount", 14, 200_000); count("bodyMetricCount", 15, 50_000)
            count("bodyMeasurementCount", 16, 1_000_000)
            val sessions = frames.indices.filter { frames[it].section == 6 }.map { values[it].requireObject("session") }
            val exercises = sessions.flatMap { it.requireArrayValue("exercises") }
            counts["sessionExerciseCount"] = exercises.size to 500_000
            counts["setCount"] = exercises.sumOf { (it as JsonObject).requireArrayValue("sets").size } to 1_000_000
            counts["templateExerciseCount"] = frames.indices.filter { frames[it].section == 13 }.sumOf { values[it].requireArrayValue("exercises").size } to 200_000
            if (counts.values.any { it.first > it.second }) fail(FcbkError.LIMIT_EXCEEDED)
            val optional = setOf("appointmentCount", "recurrenceSeriesCount", "coursePackageCount", "creditAdjustmentCount", "trainingTemplateCount", "templateExerciseCount", "sessionSectionCount", "bodyMetricCount", "bodyMeasurementCount")
            for ((name, pair) in counts) {
                val expected = if (name in optional) manifest.optionalInt(name) ?: 0 else manifest.requireInt(name)
                if (expected != pair.first) fail(FcbkError.INVALID_STATE)
            }
        } catch (e: FcbkException) { throw e }
        catch (_: CanonicalJsonException) { fail(FcbkError.INVALID_STATE) }
        catch (_: IllegalArgumentException) { fail(FcbkError.INVALID_STATE) }
        catch (_: ClassCastException) { fail(FcbkError.INVALID_STATE) }
        return frames
    }

    fun plaintext(frames: List<InteropFrame>): ByteArray {
        val out = ByteArrayOutputStream()
        for (frame in frames) {
            val json = frame.jsonUTF8
            if (frame.section !in 1..16) fail(FcbkError.INVALID_STATE)
            if (json.size > 1_048_576) fail(FcbkError.LIMIT_EXCEEDED)
            out.write(frame.section)
            out.write(ByteBuffer.allocate(4).putInt(json.size).array()); out.write(json)
        }
        return out.toByteArray()
    }
}

internal fun JsonObject.requireArrayValue(key: String): List<JsonValue> = (this[key] as? JsonArray)?.elements
    ?: throw IllegalArgumentException("Required array: $key")

fun interface InteropRandom {
    fun bytes(count: Int): ByteArray
    companion object {
        val SECURE = InteropRandom { count -> ByteArray(count).also { java.security.SecureRandom().nextBytes(it) } }
    }
}
