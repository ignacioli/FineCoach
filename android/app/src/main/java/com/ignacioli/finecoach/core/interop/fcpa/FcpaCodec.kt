package com.ignacioli.finecoach.core.interop.fcpa

import com.ignacioli.finecoach.core.crypto.BackupKDF
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.*
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException

enum class FcpaError { NOT_AN_ARCHIVE, WRONG_PASSWORD_OR_CORRUPTED, INCOMPATIBLE_VERSION, INVALID_ARCHIVE }
class FcpaException(val code: FcpaError) : Exception(code.name)

object FcpaCodec {
    const val ITERATIONS = 600_000
    private val ceilings = intArrayOf(0, 1, 1, 5000, 10000, 10000, 64, 20000, 1)
    private fun fail(code: FcpaError): Nothing = throw FcpaException(code)

    fun encode(frames: List<InteropFrame>, password: String, random: InteropRandom = InteropRandom.SECURE): ByteArray =
        encode(frames, password, random.bytes(32), random.bytes(8))

    /** Deterministic overload for fictional golden data. Production uses fresh entropy. */
    fun encode(frames: List<InteropFrame>, password: String, salt: ByteArray, noncePrefix: ByteArray): ByteArray {
        if (salt.size != 32 || noncePrefix.size != 8 || BackupKDF.normalizedPasswordUTF8(password).isEmpty()) fail(FcpaError.INVALID_ARCHIVE)
        val canonical = try { frames.map { InteropFrame(it.section, CanonicalJsonEncoder.encodeToUtf8Bytes(it.value(CanonicalJsonProfile.FCPA), CanonicalJsonProfile.FCPA)) } }
        catch (_: CanonicalJsonException) { fail(FcpaError.INVALID_ARCHIVE) }
        val payload = plaintext(canonical)
        decodePayload(payload, canonical.size.toLong())
        val header = ContainerCrypto.header("FCPA", 1, payload, canonical.size, salt, noncePrefix)
        return try { ContainerCrypto.crypt(payload, header, password, true) }
        catch (_: GeneralSecurityException) { fail(FcpaError.WRONG_PASSWORD_OR_CORRUPTED) }
        finally { payload.fill(0) }
    }
    internal fun inspect(file: ByteArray): ContainerHeader {
        val magic = "FCPA".toByteArray()
        if (file.size < 4) {
            if (file.isNotEmpty() && magic.copyOf(file.size).contentEquals(file)) fail(FcpaError.WRONG_PASSWORD_OR_CORRUPTED)
            fail(FcpaError.NOT_AN_ARCHIVE)
        }
        if (!file.copyOfRange(0, 4).contentEquals(magic)) fail(FcpaError.NOT_AN_ARCHIVE)
        if (file.size < 82) fail(FcpaError.WRONG_PASSWORD_OR_CORRUPTED)
        if (file.size > 82 + 67108864 + 64 * 16) fail(FcpaError.INVALID_ARCHIVE)
        val raw = file.copyOfRange(0, 82)
        val b = ByteBuffer.wrap(raw)
        fun u16(at: Int) = b.getShort(at).toInt() and 65535
        fun u32(at: Int) = b.getInt(at).toLong() and 0xffffffffL
        if (u16(4) != 1 || u16(8) != 1 || u16(80) > 1 || raw[10] != 1.toByte() || raw[11] != 1.toByte() || u32(12) != ITERATIONS.toLong()) fail(FcpaError.INCOMPATIBLE_VERSION)
        val length = b.getLong(60); val records = b.getLong(68); val chunks = u32(76)
        if (u16(80) != 1 || u16(6) != 82 || u32(56) != ContainerCrypto.CHUNK_SIZE.toLong() || length !in 1..67108864 || records < 0 || records > ceilings.sum()) fail(FcpaError.INVALID_ARCHIVE)
        if (chunks != (length + ContainerCrypto.CHUNK_SIZE - 1) / ContainerCrypto.CHUNK_SIZE) fail(FcpaError.INVALID_ARCHIVE)
        if (file.size.toLong() != 82 + length + chunks * 16) fail(FcpaError.WRONG_PASSWORD_OR_CORRUPTED)
        return ContainerHeader(raw, length, records, chunks.toInt())
    }

    fun decode(file: ByteArray, password: String): List<InteropFrame> {
        val header = inspect(file)
        if (BackupKDF.normalizedPasswordUTF8(password).isEmpty()) fail(FcpaError.WRONG_PASSWORD_OR_CORRUPTED)
        val plaintext = try { ContainerCrypto.crypt(file, header, password, false) }
        catch (_: GeneralSecurityException) { fail(FcpaError.WRONG_PASSWORD_OR_CORRUPTED) }
        return try { decodePayload(plaintext, header.recordCount) } finally { plaintext.fill(0) }
    }

    fun decodePayload(plaintext: ByteArray, recordCount: Long): List<InteropFrame> {
        val frames = mutableListOf<InteropFrame>()
        val counts = IntArray(9)
        var offset = 0; var last = 0
        while (offset < plaintext.size) {
            if (plaintext.size - offset < 6) fail(FcpaError.INVALID_ARCHIVE)
            val b = ByteBuffer.wrap(plaintext)
            val section = b.getShort(offset).toInt() and 65535
            val length = b.getInt(offset + 2).toLong() and 0xffffffffL
            offset += 6
            if (section !in 1..8 || section < last || frames.isEmpty() != (section == 1) || length > plaintext.size - offset) fail(FcpaError.INVALID_ARCHIVE)
            if (++counts[section] > ceilings[section]) fail(FcpaError.INVALID_ARCHIVE)
            frames.add(InteropFrame(section, plaintext.copyOfRange(offset, offset + length.toInt())))
            offset += length.toInt(); last = section
        }
        if (frames.isEmpty() || frames.size.toLong() != recordCount) fail(FcpaError.INVALID_ARCHIVE)
        try { FcpaIntegrity.validate(frames) }
        catch (e: FcpaException) { throw e }
        catch (_: IllegalArgumentException) { fail(FcpaError.INVALID_ARCHIVE) }
        catch (_: ClassCastException) { fail(FcpaError.INVALID_ARCHIVE) }
        catch (_: CanonicalJsonException) { fail(FcpaError.INVALID_ARCHIVE) }
        return frames
    }

    fun plaintext(frames: List<InteropFrame>): ByteArray {
        val out = ByteArrayOutputStream()
        for (frame in frames) {
            val json = frame.jsonUTF8
            if (frame.section !in 1..8 || out.size().toLong() + 6 + json.size > 67108864) fail(FcpaError.INVALID_ARCHIVE)
            out.write(ByteBuffer.allocate(6).putShort(frame.section.toShort()).putInt(json.size).array()); out.write(json)
        }
        return out.toByteArray()
    }
}
