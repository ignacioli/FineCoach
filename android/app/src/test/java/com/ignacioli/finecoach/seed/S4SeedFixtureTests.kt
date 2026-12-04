// fictional-data: synthetic multi seed, local encrypted walkthrough archive and fixture password only.
package com.ignacioli.finecoach.seed

import android.content.Context
import com.ignacioli.finecoach.S1AppGraph
import com.ignacioli.finecoach.backup.backupTest
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.core.domain.student.StudentDraft
import com.ignacioli.finecoach.core.interop.fcbk.FcbkCodec
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.platform.files.*
import com.ignacioli.finecoach.storage.*
import com.ignacioli.finecoach.storage.backup.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class S4SeedFixtureTests {
    private fun scenario(action: suspend (Context, FineCoachDatabase, S1AppGraph, S1SeedFixture) -> Unit) = backupTest { context ->
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        val generations = File(context.filesDir, "backup-generations")
        generations.deleteRecursively()
        runBlocking {
            S1DebugSeed.load(context, "multi")
            val db = FineCoachDatabaseFactory.create(context)
            try { action(context, db, S1DebugSeed.graph(db, context), S1SeedFixture.read(context)) }
            finally {
                db.close()
                context.databaseList().filter { it == FineCoachDatabaseFactory.DATABASE_NAME || it.startsWith("restore-") }
                    .forEach { context.deleteDatabase(it) }
                generations.deleteRecursively()
            }
        }
    }

    private fun <T> value(result: ApplicationResult<T>): T = when (result) {
        is ApplicationResult.Success -> result.value
        is ApplicationResult.Failure -> error("Seed domain operation failed")
    }

    @Test fun backupExportsAndRestoresDurableMultiHistory() = scenario { context, db, graph, fixture ->
        var current = db
        val student = S3SeedFixture.studentID(fixture, S4SeedFixture.archiveRole).value
        val catalog = ExerciseCatalogLoader(context.assets).load(fixture.now)
        val before = ArchiveSourceReader(db, catalog, graph.zone).read(student)
        val operations = RoomBackupOperations(context, { current }, { current = it })
        try {
            val exported = operations.export(PASSWORD)
            check(FcbkCodec.decode(exported, PASSWORD).isNotEmpty()) { "Backup payload missing" }
            // A real, reversible domain mutation makes restoration observable.
            value(graph.students.create(StudentDraft("虚构恢复对照", com.ignacioli.finecoach.core.domain.common.StudentSex.other)))
            val mutated = S1DebugSeed.businessRowCounts(current)
            operations.restore(exported, PASSWORD)
            check(current !== db) { "Restore did not reopen database" }
            val restored = ArchiveSourceReader(current, catalog, graph.zone).read(student)
            check(restored == before && restored.sessions.isNotEmpty()) { "Restored archive source mismatch" }
            check(S1DebugSeed.businessRowCounts(current).getValue("students") < mutated.getValue("students")) { "Restore did not replace candidate data" }
        } finally { if (current !== db) current.close() }
    }

    @Test fun shareGainsAndDiagramComeFromDomainWithNoBodyFields() = scenario { _, _, graph, fixture ->
        val student = S3SeedFixture.studentID(fixture, S4SeedFixture.shareRole)
        val history = value(ProgressUseCases(graph.historyRepository, graph.sessions).load(student)).completed
        val latest = history.last()
        val gains = SessionGains.evaluate(latest, history, graph.zone)
        val catalog = ExerciseCatalogLoader(graph.context.assets).load(fixture.now)
        val dto = ShareReportPolicy.makeDTO(latest, ShareReportSelection(gains = true), gains, catalog.metadata)
        check(dto.gainRows.isNotEmpty() && dto.milestoneSessionNumber != null && dto.attendanceStreakWeeks != null) { "Share gains missing" }
        check(!dto.studentFacingSummary.isNullOrBlank()) { "Share summary missing" }
        check(dto.exercises.any { it.primaryBodyPart != null }) { "Share body diagram input missing" }
        val types = listOf(ShareReportDTO::class.java, ShareReportExerciseDTO::class.java, ShareReportSetDTO::class.java,
            ShareReportBestDTO::class.java, ShareReportGainDTO::class.java)
        check(types.flatMap { it.declaredFields.toList() }.none {
            Regex("bodyMetric|bodyMeasurement|bodyFat|waist|injury|privateCoach|phone|wechat", RegexOption.IGNORE_CASE).containsMatchIn(it.name)
        }) { "Share boundary has sensitive fields" }
    }

    private fun archive(db: FineCoachDatabase, graph: S1AppGraph, fixture: S1SeedFixture): ByteArray {
        val reader = ArchiveSourceReader(db, ExerciseCatalogLoader(graph.context.assets).load(fixture.now), graph.zone)
        val student = S3SeedFixture.studentID(fixture, S4SeedFixture.archiveRole).value
        val frames = ArchiveProjection.frames(reader.read(student), ArchiveSelection(), reader.identity(student), fixture.now)
        return FcpaCodec.encode(frames, PASSWORD)
    }

    @Test fun exportsWalkthroughArchiveWithEveryModuleAndReadback() = scenario { _, db, graph, fixture ->
        val bytes = archive(db, graph, fixture)
        val snapshot = ArchiveSnapshot.fromFrames(FcpaCodec.decode(bytes, PASSWORD))
        check(snapshot.manifest.modules == ArchiveModule.entries.toSet()) { "Walkthrough module missing" }
        check(snapshot.summaries.isNotEmpty() && snapshot.bodyMeasurements.isNotEmpty() && snapshot.attribution != null) { "Walkthrough content missing" }
        val output = File(System.getProperty("finecoach.storageProjectDirectory"), "build/outputs/walkthrough/s4-viewer.fcarchive")
        check(output.parentFile.mkdirs() || output.parentFile.isDirectory) { "Walkthrough output unavailable" }
        output.outputStream().use { it.write(bytes); it.fd.sync() }
        check(output.readBytes().contentEquals(bytes)) { "Walkthrough file readback failed" }
    }

    @Test fun freshInstallImportsIntoDurableSnapshotAndComputesEveryViewerPage() = scenario { context, db, graph, fixture ->
        val bytes = archive(db, graph, fixture)
        val root = File(context.cacheDir, "s4-viewer-${UUID.randomUUID()}")
        val probe = object : CoachInstallProbe {
            override suspend fun read() = CoachInstallSnapshot(false, false)
        }
        try {
            val store = ArchiveSnapshotStore(root)
            val resolver = InstallStateResolver(store, probe)
            check(resolver.resolve() == InstallState.UNSELECTED) { "Fresh install state mismatch" }
            val reader = object : ArchiveFileReader {
                override suspend fun read(file: SelectedArchiveFile) = bytes.copyOf()
            }
            val outcome = ArchiveImportUseCases(store, resolver, reader)
                .importArchive(SelectedArchiveFile("fixture", "s4-viewer.fcarchive"), PASSWORD)
            check(outcome is ArchiveImportOutcome.Imported) { "Walkthrough import failed" }
            val reopened = ArchiveSnapshotStore(root)
            check(InstallStateResolver(reopened, probe).resolve() == InstallState.VIEWER) { "Viewer state not durable" }
            val content = ArchiveReadContent(checkNotNull(reopened.load()) { "Snapshot missing" })
            val sessions = content.sessions()
            check(sessions.isNotEmpty() && sessions.all { content.session(it.key)?.sections?.isNotEmpty() == true }) { "Viewer record detail missing" }
            check(content.summaries(sessions.first().key).isNotEmpty()) { "Viewer summary missing" }
            check(content.bodyMetrics().isNotEmpty() && content.bodyMetrics().all { content.measurements(it.key).isNotEmpty() }) { "Viewer body history missing" }
            val exercises = content.trendExercises()
            check(exercises.isNotEmpty() && exercises.all { exercise ->
                content.recordModes(exercise.key).all { content.trend(exercise.key, it).isNotEmpty() }
            }) { "Viewer trend missing" }
            check(content.exercises().any { it.info != null } && content.snapshot.attribution != null) { "Viewer exercise information missing" }
        } finally { root.deleteRecursively() }
    }

    companion object {
        // Host reads this test fixture directly; never print or copy into documentation.
        internal const val PASSWORD = "fictional-s4-walkthrough"
    }
}
