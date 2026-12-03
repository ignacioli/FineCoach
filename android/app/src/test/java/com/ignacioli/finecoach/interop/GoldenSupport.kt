// fictional-data: public interoperability fixtures only.
package com.ignacioli.finecoach.interop

import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.InteropFrame
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*

internal object GoldenSupport {
    val root: File = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
        .map { File(it, "shared/contracts") }.first { File(it, "manifest.json").isFile }
    fun json(file: File): JsonObject = CanonicalJsonDecoder.decode(file.readBytes(), CanonicalJsonProfile.GENERIC) as JsonObject
    fun params(format: String) = json(File(root, "$format/params.json"))
    fun entries(format: String): List<JsonObject> {
        val manifest = json(File(root, "manifest.json"))
        val all = (manifest["vectors"] as JsonArray).elements.map { it as JsonObject }
        assertEquals(manifest.requireInt("count"), all.size)
        return all.filter { it.string("androidAdapter") == "s4.$format" }.also { assertEquals(9, it.size) }
    }
    fun bytes(entry: JsonObject): ByteArray = File(root, entry.string("path")).readBytes().also {
        assertEquals(entry.string("id"), entry.string("sha256"), sha(it))
    }
    fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    fun expected(entry: JsonObject): List<InteropFrame> = (json(File(root, entry.string("expectedPath")))["frames"] as JsonArray)
        .elements.map { val f = it as JsonObject; InteropFrame(f.requireInt("section"), f.string("jsonUTF8").toByteArray(Charsets.UTF_8)) }
    fun assertPlaintext(entry: JsonObject, frames: List<InteropFrame>, plaintext: ByteArray) {
        val expected = expected(entry)
        assertEquals(entry.string("id"), expected.size, frames.size)
        frames.zip(expected).forEach { (actual, target) ->
            assertEquals(target.section, actual.section); assertArrayEquals(target.jsonUTF8, actual.jsonUTF8)
        }
        assertEquals(json(File(root, entry.string("expectedPath"))).string("plaintextSHA256"), sha(plaintext))
    }
}
internal fun JsonObject.string(key: String): String = (this[key] as JsonString).value
