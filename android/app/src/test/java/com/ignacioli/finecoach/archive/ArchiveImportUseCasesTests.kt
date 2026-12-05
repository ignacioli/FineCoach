// fictional-data: synthetic FCPA containers, golden vectors, and install-state stubs only.
package com.ignacioli.finecoach.archive

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.FcbkCodec
import com.ignacioli.finecoach.core.interop.fcbk.InteropFrame
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.interop.GoldenSupport
import com.ignacioli.finecoach.interop.string
import com.ignacioli.finecoach.platform.files.ArchiveFileReader
import com.ignacioli.finecoach.platform.files.SelectedArchiveFile
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArchiveImportUseCasesTests {
    private val sourceA = UUID.fromString("11111111-1111-4111-8111-111111111111")
    private val sourceB = UUID.fromString("33333333-3333-4333-8333-333333333333")
    private val studentA = UUID.fromString("22222222-2222-4222-8222-222222222222")
    private val studentB = UUID.fromString("44444444-4444-4444-8444-444444444444")
    private val baseTime = Instant.parse("2026-09-25T10:30:00Z")

    private class RecordingReader(private val bytesProvider: (SelectedArchiveFile) -> ByteArray) : ArchiveFileReader {
        var readCount = 0
            private set

        override suspend fun read(file: SelectedArchiveFile): ByteArray {
            readCount++
            return bytesProvider(file).copyOf()
        }
    }

    private class StubProbe(
        private val onboarding: Boolean = false,
        private val workData: Boolean = false,
        private val fail: Boolean = false,
    ) : CoachInstallProbe {
        override suspend fun read(): CoachInstallSnapshot {
            if (fail) throw IllegalStateException("Simulated probe failure")
            return CoachInstallSnapshot(onboarding, workData)
        }
    }

    private fun tempDir(name: String): File {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return File(context.cacheDir, "archive-import-test-$name-${UUID.randomUUID()}").apply { mkdirs() }
    }

    private fun encodeArchive(
        sourceID: UUID = sourceA,
        studentArchiveID: UUID = studentA,
        snapshotAt: Instant = baseTime,
        displayName: String = "王小明",
        password: String = "fictional-pass",
    ): ByteArray {
        val frames = ArchiveProjection.frames(
            source = ArchiveSource(
                student = ArchiveStudent(displayName, "male"),
                sessions = listOf(
                    ArchiveSession(
                        completedAtUTC = snapshotAt.minusSeconds(3600),
                        localDate = "2026-09-25",
                        durationMinutes = 50,
                        trainingFocus = listOf("chest"),
                        summary = "虚构总结",
                        sections = listOf(
                            ArchiveSection(
                                name = null,
                                exercises = listOf(
                                    ArchiveExercise(
                                        identity = null,
                                        kind = "oneOff",
                                        isAssisted = false,
                                        name = "虚构深蹲",
                                        catalog = null,
                                        recordMode = "reps",
                                        sets = listOf(ArchiveSet("repetitions", "none", repetitionCount = "8")),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                bodyMetrics = emptyList(),
            ),
            selection = ArchiveSelection(setOf(ArchiveModule.displayName, ArchiveModule.trainingRecords, ArchiveModule.summaries)),
            identity = ArchiveIdentity(sourceID, studentArchiveID),
            now = snapshotAt,
        )
        return FcpaCodec.encode(frames, password)
    }

    @Test fun committedImportAndReplacementRefreshButRejectedReplacementDoesNot() = runBlocking {
        val store = ArchiveSnapshotStore(tempDir("widget-refresh"))
        var refreshes = 0
        val reader = RecordingReader { file -> encodeArchive(snapshotAt = if (file.id == "newer") baseTime.plusSeconds(1) else baseTime) }
        val cases = ArchiveImportUseCases(store, InstallStateResolver(store, StubProbe()), reader, WidgetRefreshPort { assertNotNull(store.load()); refreshes++ })
        assertTrue(cases.importArchive(SelectedArchiveFile("initial", "a.fcarchive"), "fictional-pass") is ArchiveImportOutcome.Imported)
        assertEquals(1, refreshes)
        assertTrue(cases.prepareReplacement(SelectedArchiveFile("initial", "a.fcarchive"), "fictional-pass") is ArchiveReplacePrepareOutcome.Rejected)
        assertEquals(1, refreshes)
        assertTrue(cases.prepareReplacement(SelectedArchiveFile("newer", "a.fcarchive"), "fictional-pass") is ArchiveReplacePrepareOutcome.Ready)
        assertTrue(cases.confirmReplacement() is ArchiveReplaceCommitOutcome.Replaced)
        assertEquals(2, refreshes)
    }
    @Test fun coachInstallBlocksImportAndNeverReadsFileContent() = runBlocking {
        val dir = tempDir("coach-block")
        try {
            val store = ArchiveSnapshotStore(dir)
            val reader = RecordingReader { error("Coach install must never read archive bytes") }
            val useCases = ArchiveImportUseCases(store, InstallStateResolver(store, StubProbe(workData = true)), reader)
            assertEquals(ArchiveOpenDestination.BLOCKED, useCases.openDestination())
            val outcome = useCases.importArchive(SelectedArchiveFile("fictional://1", "FineCoach-档案-20260925-1830.fcarchive"), "fictional-pass")
            assertEquals(ArchiveImportOutcome.Blocked, outcome)
            val nonArchiveOutcome = useCases.importArchive(SelectedArchiveFile("content://provider/opaque-doc", "opaque-doc"), "fictional-pass")
            assertEquals(ArchiveImportOutcome.Blocked, nonArchiveOutcome)
            assertEquals(0, reader.readCount)
            assertNull(store.load())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun firstImportDistinguishesWrongPasswordIncompatibleAndNonArchiveErrors() = runBlocking {
        val dir = tempDir("import-errors")
        try {
            val store = ArchiveSnapshotStore(dir)
            val validBytes = encodeArchive()
            val badVersion = validBytes.copyOf().also { it[5] = 99 } // containerVersion = 99 -> INCOMPATIBLE_VERSION
            val fcbkBytes = FcbkCodec.encode(
                listOf(
                    InteropFrame(1, """{"appointmentCount":0,"bodyMeasurementCount":0,"bodyMetricCount":0,"coursePackageCount":0,"creditAdjustmentCount":0,"exerciseCount":0,"payloadSchemaVersion":3,"recordCount":1,"recurrenceSeriesCount":0,"reportCount":0,"sessionCount":0,"sessionExerciseCount":0,"sessionSectionCount":0,"setCount":0,"settingCount":0,"studentCount":0,"trainingTemplateCount":0,"templateExerciseCount":0}""".toByteArray()),
                ),
                "fictional-pass",
            )
            val files = mapOf(
                "valid" to validBytes,
                "badVersion" to badVersion,
                "fcbk" to fcbkBytes,
                "notArchive" to "plain-text-not-archive".toByteArray(),
            )
            val useCases = ArchiveImportUseCases(store, InstallStateResolver(store, StubProbe()), RecordingReader { files.getValue(it.id) })

            val wrongPass = useCases.importArchive(SelectedArchiveFile("valid", "a.fcarchive"), "wrong-pass")
            assertEquals(ArchiveImportOutcome.Failed(ArchiveImportFailure.WRONG_PASSWORD_OR_CORRUPTED), wrongPass)

            val versionFail = useCases.importArchive(SelectedArchiveFile("badVersion", "b.fcarchive"), "fictional-pass")
            assertEquals(ArchiveImportOutcome.Failed(ArchiveImportFailure.INCOMPATIBLE_VERSION), versionFail)

            val fcbkFail = useCases.importArchive(SelectedArchiveFile("fcbk", "c.fcbackup"), "fictional-pass")
            assertEquals(ArchiveImportOutcome.Failed(ArchiveImportFailure.INVALID_ARCHIVE), fcbkFail)

            val plainFail = useCases.importArchive(SelectedArchiveFile("notArchive", "d.txt"), "fictional-pass")
            assertEquals(ArchiveImportOutcome.Failed(ArchiveImportFailure.INVALID_ARCHIVE), plainFail)

            assertNull(store.load())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun iosGoldenFcpaArchiveImportsIntoStoreAndEntersViewerState() = runBlocking {
        val dir = tempDir("ios-golden")
        try {
            val params = GoldenSupport.params("fcpa")
            val entry = GoldenSupport.entries("fcpa").first { it.containsKey("expectedPath") }
            val goldenBytes = GoldenSupport.bytes(entry)
            val password = params.string(entry.string("passwordKey"))
            val store = ArchiveSnapshotStore(dir)
            val resolver = InstallStateResolver(store, StubProbe())
            val useCases = ArchiveImportUseCases(store, resolver, RecordingReader { goldenBytes })

            assertEquals(InstallState.UNSELECTED, resolver.resolve())
            val outcome = useCases.importArchive(SelectedArchiveFile("golden", "FineCoach-档案-20260925-1830.fcarchive"), password)
            assertTrue(outcome is ArchiveImportOutcome.Imported)
            assertEquals(InstallState.VIEWER, resolver.resolve())
            assertNotNull(store.load())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun replacementRejectsAllThreePolicyViolationsAcceptsNewerAndKeepsOldOnCommitFailure() = runBlocking {
        val dir = tempDir("replace")
        try {
            val store = ArchiveSnapshotStore(dir)
            val initial = encodeArchive(sourceID = sourceA, studentArchiveID = studentA, snapshotAt = baseTime, displayName = "旧学员")
            val resolver = InstallStateResolver(store, StubProbe())
            val files = mutableMapOf("initial" to initial)
            val reader = RecordingReader { files.getValue(it.id) }
            val useCases = ArchiveImportUseCases(store, resolver, reader)
            assertTrue(useCases.importArchive(SelectedArchiveFile("initial", "a.fcarchive"), "fictional-pass") is ArchiveImportOutcome.Imported)

            // 1. Different sourceID -> DIFFERENT_SOURCE
            files["diffSource"] = encodeArchive(sourceID = sourceB, studentArchiveID = studentA, snapshotAt = baseTime.plusSeconds(60))
            assertEquals(
                ArchiveReplacePrepareOutcome.Rejected(ArchiveReplaceFailure.DIFFERENT_SOURCE),
                useCases.prepareReplacement(SelectedArchiveFile("diffSource", "s.fcarchive"), "fictional-pass"),
            )

            // 2. Different studentArchiveID -> DIFFERENT_STUDENT
            files["diffStudent"] = encodeArchive(sourceID = sourceA, studentArchiveID = studentB, snapshotAt = baseTime.plusSeconds(60))
            assertEquals(
                ArchiveReplacePrepareOutcome.Rejected(ArchiveReplaceFailure.DIFFERENT_STUDENT),
                useCases.prepareReplacement(SelectedArchiveFile("diffStudent", "st.fcarchive"), "fictional-pass"),
            )

            // 3. Same or older timestamp -> NOT_NEWER
            files["sameTime"] = encodeArchive(sourceID = sourceA, studentArchiveID = studentA, snapshotAt = baseTime)
            assertEquals(
                ArchiveReplacePrepareOutcome.Rejected(ArchiveReplaceFailure.NOT_NEWER),
                useCases.prepareReplacement(SelectedArchiveFile("sameTime", "eq.fcarchive"), "fictional-pass"),
            )
            files["olderTime"] = encodeArchive(sourceID = sourceA, studentArchiveID = studentA, snapshotAt = baseTime.minusSeconds(1))
            assertEquals(
                ArchiveReplacePrepareOutcome.Rejected(ArchiveReplaceFailure.NOT_NEWER),
                useCases.prepareReplacement(SelectedArchiveFile("olderTime", "old.fcarchive"), "fictional-pass"),
            )
            files["notArchive"] = "plain-text-not-archive".toByteArray()
            assertEquals(
                ArchiveReplacePrepareOutcome.Rejected(ArchiveReplaceFailure.INVALID_ARCHIVE),
                useCases.prepareReplacement(SelectedArchiveFile("notArchive", "opaque-doc"), "fictional-pass"),
            )
            files["fcbk"] = FcbkCodec.encode(
                listOf(
                    InteropFrame(1, """{"appointmentCount":0,"bodyMeasurementCount":0,"bodyMetricCount":0,"coursePackageCount":0,"creditAdjustmentCount":0,"exerciseCount":0,"payloadSchemaVersion":3,"recordCount":1,"recurrenceSeriesCount":0,"reportCount":0,"sessionCount":0,"sessionExerciseCount":0,"sessionSectionCount":0,"setCount":0,"settingCount":0,"studentCount":0,"trainingTemplateCount":0,"templateExerciseCount":0}""".toByteArray()),
                ),
                "fictional-pass",
            )
            assertEquals(
                ArchiveReplacePrepareOutcome.Rejected(ArchiveReplaceFailure.INVALID_ARCHIVE),
                useCases.prepareReplacement(SelectedArchiveFile("fcbk", "backup.fcbackup"), "fictional-pass"),
            )
            assertEquals("旧学员", store.load()?.student?.displayName)

            // 4. Failed atomic switch keeps old snapshot readable.
            files["newer"] = encodeArchive(sourceID = sourceA, studentArchiveID = studentA, snapshotAt = baseTime.plusSeconds(3600), displayName = "新学员")
            val failingStore = ArchiveSnapshotStore(dir, afterGenerationWritten = { error("Simulated mid-switch failure") })
            val failingUseCases = ArchiveImportUseCases(failingStore, InstallStateResolver(failingStore, StubProbe()), reader)
            val prepared = failingUseCases.prepareReplacement(SelectedArchiveFile("newer", "new.fcarchive"), "fictional-pass")
            assertTrue(prepared is ArchiveReplacePrepareOutcome.Ready)
            assertEquals("旧学员", store.load()?.student?.displayName) // not switched before confirm!
            assertEquals(
                ArchiveReplaceCommitOutcome.Rejected(ArchiveReplaceFailure.INTERRUPTED),
                failingUseCases.confirmReplacement(),
            )
            assertEquals("旧学员", store.load()?.student?.displayName)

            // 5. Successful replacement updates snapshot atomically.
            val ready = useCases.prepareReplacement(SelectedArchiveFile("newer", "new.fcarchive"), "fictional-pass")
            assertTrue(ready is ArchiveReplacePrepareOutcome.Ready)
            val replaced = useCases.confirmReplacement()
            assertTrue(replaced is ArchiveReplaceCommitOutcome.Replaced)
            assertEquals("新学员", store.load()?.student?.displayName)
        } finally {
            dir.deleteRecursively()
        }
    }
}
