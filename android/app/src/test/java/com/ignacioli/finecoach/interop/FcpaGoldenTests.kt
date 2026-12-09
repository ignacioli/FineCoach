// fictional-data: synthetic iOS golden only.
package com.ignacioli.finecoach.interop

import com.ignacioli.finecoach.core.application.CoachInstallProbe
import com.ignacioli.finecoach.core.application.CoachInstallSnapshot
import com.ignacioli.finecoach.core.application.InstallState
import com.ignacioli.finecoach.core.application.InstallStateResolver
import com.ignacioli.finecoach.core.archive.ArchiveImportOutcome
import com.ignacioli.finecoach.core.archive.ArchiveImportUseCases
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.InteropFrame
import com.ignacioli.finecoach.core.interop.fcpa.*
import com.ignacioli.finecoach.features.viewer.ArchiveViewerPresentation
import com.ignacioli.finecoach.platform.files.ArchiveFileReader
import com.ignacioli.finecoach.platform.files.SelectedArchiveFile
import java.nio.ByteBuffer
import java.nio.file.Files
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FcpaGoldenTests {
    @Test fun allIosSuccessVectorsMatchRawFramesAndPlaintextDigest() {
        val params = GoldenSupport.params("fcpa")
        val entries = GoldenSupport.entries("fcpa").filter { it.containsKey("expectedPath") }
        assertEquals(2, entries.size)
        for (entry in entries) {
            val bytes = GoldenSupport.bytes(entry)
            assertEquals(600_000, ByteBuffer.wrap(bytes).getInt(12)); assertEquals(600_000, FcpaCodec.ITERATIONS)
            val frames = FcpaCodec.decode(bytes, params.string(entry.string("passwordKey")))
            GoldenSupport.assertPlaintext(entry, frames, FcpaCodec.plaintext(frames))
            for (key in listOf("passwordNFC", "passwordNFD")) {
                assertArrayEquals(FcpaCodec.plaintext(frames), FcpaCodec.plaintext(FcpaCodec.decode(bytes, params.string(key))))
            }
        }
    }
    @Test fun everyIosErrorVectorHasTheContractError() {
        val mapping = mapOf("notAnArchive" to FcpaError.NOT_AN_ARCHIVE, "incompatibleVersion" to FcpaError.INCOMPATIBLE_VERSION,
            "wrongPasswordOrCorrupted" to FcpaError.WRONG_PASSWORD_OR_CORRUPTED, "invalidArchive" to FcpaError.INVALID_ARCHIVE)
        val entries = GoldenSupport.entries("fcpa").filter { it.containsKey("expectedError") }; assertEquals(7, entries.size)
        for (entry in entries) expect(mapping.getValue(entry.string("expectedError"))) {
            FcpaCodec.decode(GoldenSupport.bytes(entry), GoldenSupport.params("fcpa").string(entry.string("passwordKey")))
        }
    }
    @Test fun shortMagicVersionAndLayoutPrecedenceMatchesIos() {
        for (prefix in listOf("F", "FC", "FCP")) expect(FcpaError.WRONG_PASSWORD_OR_CORRUPTED) { FcpaCodec.decode(prefix.toByteArray(), "") }
        for (foreign in listOf("", "X", "FCBK")) expect(FcpaError.NOT_AN_ARCHIVE) { FcpaCodec.decode(foreign.toByteArray(), "") }
        val base = GoldenSupport.bytes(GoldenSupport.entries("fcpa").first())
        expect(FcpaError.WRONG_PASSWORD_OR_CORRUPTED) { FcpaCodec.decode(base, "") }
        val mismatch = base.copyOf(); ByteBuffer.wrap(mismatch).putShort(80, 0)
        expect(FcpaError.INVALID_ARCHIVE) { FcpaCodec.decode(mismatch, "") }
    }
    @Test fun authenticatedCountsOrderingModulesReferencesAndIdentityAreRejected() {
        val frames = GoldenSupport.expected(GoldenSupport.entries("fcpa").first())
        fun reject(changed: List<InteropFrame>) = expect(FcpaError.INVALID_ARCHIVE) { FcpaCodec.decodePayload(FcpaCodec.plaintext(changed), changed.size.toLong()) }
        reject(frames.reversed()); reject(frames + frames.last()); reject(frames.dropLast(1))
        fun mutate(section: Int, before: String, after: String): List<InteropFrame> = frames.map {
            if (it.section != section) it else InteropFrame(section, it.jsonUTF8.toString(Charsets.UTF_8).replace(before, after).toByteArray())
        }
        reject(mutate(1, "\"trainingRecords\":true", "\"trainingRecords\":false"))
        reject(mutate(1, "BCDEFABC-DEFA-BCDE-FABC-000000000064", "fictional-data-invalid-uuid"))
        reject(mutate(4, "\"exerciseKey\":\"e1\"", "\"exerciseKey\":\"e2\""))
        reject(mutate(3, "\"kind\":\"builtIn\"", "\"kind\":\"custom\""))
        expect(FcpaError.INVALID_ARCHIVE) { FcpaCodec.decodePayload(FcpaCodec.plaintext(frames), 0) }
    }
    @Test fun iosGoldenImportsIntoSnapshotStoreAndEntersViewerState() = runBlocking {
        val entry = GoldenSupport.entries("fcpa").first { it.string("id") == "fcpa-all-sections-nfc" }
        val goldenBytes = GoldenSupport.bytes(entry)
        val password = GoldenSupport.params("fcpa").string(entry.string("passwordKey"))
        val dir = Files.createTempDirectory("fcpa-golden-viewer").toFile()
        try {
            val store = ArchiveSnapshotStore(dir)
            val resolver = InstallStateResolver(
                store,
                object : CoachInstallProbe {
                    override suspend fun read() = CoachInstallSnapshot(onboardingCompleted = false, hasWorkData = false)
                },
            )
            val reader = object : ArchiveFileReader {
                override suspend fun read(file: SelectedArchiveFile) = goldenBytes.copyOf()
            }
            val useCases = ArchiveImportUseCases(store, resolver, reader)
            val outcome = useCases.importArchive(SelectedArchiveFile("golden", "FineCoach-档案-20260925-1830.fcarchive"), password)
            assertTrue(outcome is ArchiveImportOutcome.Imported)
            assertEquals(InstallState.VIEWER, resolver.resolve())

            val snapshot = requireNotNull(store.load())
            val content = ArchiveReadContent(snapshot)
            assertTrue(ArchiveViewerPresentation.homeTitle(content).isNotBlank())
            assertTrue(ArchiveViewerPresentation.banner(content, ZoneId.of("Asia/Shanghai")).startsWith("Read-Only Archive · Source "))
            assertTrue(content.hasTrainingRecords)
            assertTrue(content.sessions().isNotEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
    private fun expect(code: FcpaError, block: () -> Unit) {
        try { block(); fail("Expected $code") } catch (e: FcpaException) { assertEquals(code, e.code) }
    }
}
