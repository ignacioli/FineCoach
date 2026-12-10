// fictional-data: synthetic cross-language FCBK/FCPA round-trip and golden contract tests only.
package com.ignacioli.finecoach

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.backup.backupTest
import com.ignacioli.finecoach.backup.sameFrames
import com.ignacioli.finecoach.core.application.AppClock
import com.ignacioli.finecoach.core.application.ApplicationResult
import com.ignacioli.finecoach.core.application.BodyDataUseCases
import com.ignacioli.finecoach.core.application.CoachInstallProbe
import com.ignacioli.finecoach.core.application.CoachInstallSnapshot
import com.ignacioli.finecoach.core.application.CompleteSessionCommand
import com.ignacioli.finecoach.core.application.ExerciseCatalogLoader
import com.ignacioli.finecoach.core.application.ExercisePreferenceRecord
import com.ignacioli.finecoach.core.application.ExerciseRecord
import com.ignacioli.finecoach.core.application.InstallState
import com.ignacioli.finecoach.core.application.InstallStateResolver
import com.ignacioli.finecoach.core.application.SaveCoursePackageResult
import com.ignacioli.finecoach.core.application.SaveSessionContentCommand
import com.ignacioli.finecoach.core.application.SectionRecord
import com.ignacioli.finecoach.core.application.SessionExerciseRecord
import com.ignacioli.finecoach.core.application.TrainingSetRecord
import com.ignacioli.finecoach.core.application.UpdateExercisePreferenceCommand
import com.ignacioli.finecoach.core.archive.ArchiveCatalog
import com.ignacioli.finecoach.core.archive.ArchiveDisplayConverter
import com.ignacioli.finecoach.core.archive.ArchiveDisplaySettings
import com.ignacioli.finecoach.core.archive.ArchiveExercise
import com.ignacioli.finecoach.core.archive.ArchiveIdentity
import com.ignacioli.finecoach.core.archive.ArchiveImportOutcome
import com.ignacioli.finecoach.core.archive.ArchiveImportUseCases
import com.ignacioli.finecoach.core.archive.ArchiveMeasurement
import com.ignacioli.finecoach.core.archive.ArchiveMetric
import com.ignacioli.finecoach.core.archive.ArchiveModule
import com.ignacioli.finecoach.core.archive.ArchiveProjection
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.archive.ArchiveSection
import com.ignacioli.finecoach.core.archive.ArchiveSelection
import com.ignacioli.finecoach.core.archive.ArchiveSession
import com.ignacioli.finecoach.core.archive.ArchiveSessionFilter
import com.ignacioli.finecoach.core.archive.ArchiveSet
import com.ignacioli.finecoach.core.archive.ArchiveSnapshot
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore
import com.ignacioli.finecoach.core.archive.ArchiveSource
import com.ignacioli.finecoach.core.archive.ArchiveSourceReader
import com.ignacioli.finecoach.core.archive.ArchiveStudent
import com.ignacioli.finecoach.core.archive.TempArchiveLease
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.domain.common.EquipmentClass
import com.ignacioli.finecoach.core.domain.common.ExerciseKind
import com.ignacioli.finecoach.core.domain.common.ExerciseLifecycle
import com.ignacioli.finecoach.core.domain.common.ExerciseSourceKind
import com.ignacioli.finecoach.core.domain.common.MeasurementUnit
import com.ignacioli.finecoach.core.domain.common.RecordMode
import com.ignacioli.finecoach.core.domain.common.SessionSectionOwnerKind
import com.ignacioli.finecoach.core.domain.common.SetRecordingState
import com.ignacioli.finecoach.core.domain.common.SetSide
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.common.StudentSex
import com.ignacioli.finecoach.core.domain.common.ValidatedText
import com.ignacioli.finecoach.core.domain.credit.CoursePackage
import com.ignacioli.finecoach.core.domain.student.StudentDraft
import com.ignacioli.finecoach.core.interop.canonical.CanonicalJsonProfile
import com.ignacioli.finecoach.core.interop.canonical.JsonArray
import com.ignacioli.finecoach.core.interop.canonical.JsonString
import com.ignacioli.finecoach.core.interop.fcbk.FcbkCodec
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver
import com.ignacioli.finecoach.designsystem.FcEquipmentIcon
import com.ignacioli.finecoach.features.trends.TrendMetric
import com.ignacioli.finecoach.features.viewer.ArchiveViewerPresentation
import com.ignacioli.finecoach.interop.GoldenSupport
import com.ignacioli.finecoach.interop.string
import com.ignacioli.finecoach.platform.files.ArchiveFileReader
import com.ignacioli.finecoach.platform.files.SelectedArchiveFile
import com.ignacioli.finecoach.storage.FineCoachDatabase
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import com.ignacioli.finecoach.storage.backup.BackupInventoryMapper
import com.ignacioli.finecoach.storage.backup.RoomBackupOperations
import com.ignacioli.finecoach.storage.repository.BodyDataRepository
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CrossLanguageInteropTests {
    private val zh = Locale.SIMPLIFIED_CHINESE
    private val en = Locale.US
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2026-10-09T08:00:00Z")
    private val cjk = Regex("[\\u4e00-\\u9fff]")

    private fun localizedContext(base: Context, locale: Locale): Context {
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return base.createConfigurationContext(config)
    }

    private fun <T> ok(result: ApplicationResult<T>): T {
        assertTrue("Expected Success, got $result", result is ApplicationResult.Success)
        return (result as ApplicationResult.Success).value
    }

    private fun cleanStorage(context: Context) {
        context.databaseList()
            .filter { it == FineCoachDatabaseFactory.DATABASE_NAME || it.startsWith("restore-") }
            .forEach { context.deleteDatabase(it) }
        File(context.filesDir, "backup-generations").deleteRecursively()
        File(context.cacheDir, "backup-flow").deleteRecursively()
    }

    private fun dbGeneration(db: FineCoachDatabase): UUID =
        UUID.fromString(checkNotNull(db.storeMetadataDao().find(FineCoachDatabaseFactory.GENERATION_KEY)).value)

    @Test
    fun fcbkChineseToEnglishAndEnglishToChineseRoundTripPreservesWireAndAliases() = backupTest { context ->
        cleanStorage(context)
        var current: FineCoachDatabase = FineCoachDatabaseFactory.create(context)
        try {
            runBlocking {
                val generation = dbGeneration(current)
                val ids = SequentialIDGenerator()
                val clock = AppClock { now }
                val graph = S1AppGraph(current, clock, ids, generation, context, zone)
                ok(graph.exerciseRepository.synchronizeCatalog())
                val catalog = ExerciseCatalogLoader(context.assets).load(now)
                val bench = catalog.records.first { it.canonicalName == "杠铃平板卧推" }
                val squat = catalog.records.first { it.canonicalName == "杠铃深蹲" }

                ok(
                    graph.exerciseRepository.updatePreference(
                        UpdateExercisePreferenceCommand(squat.exerciseID, "Coach Squat Alias", false, false, false, null),
                    ),
                )
                val custom = ok(
                    graph.exerciseRepository.saveCustom(
                        ExerciseRecord(
                            ids.newExerciseID(),
                            ExerciseKind.custom,
                            "虚构自定义动作",
                            RecordMode.weightReps,
                            "custom.1",
                            ExerciseLifecycle.active,
                            false,
                            null,
                            now,
                            now,
                        ),
                    ),
                )

                val student = ok(graph.students.create(StudentDraft("王小明", StudentSex.male)))
                val pkgCtx = graph.credits.loadCreationContext(student.studentID, LocalDate.of(2026, 9, 1))
                val pkgSaved = ok(
                    graph.credits.createPackageWithContext(
                        pkgCtx,
                        name = null,
                        totalCredits = 10L,
                        startDate = LocalDate.of(2026, 9, 1),
                        endDate = null,
                        confirmedByCoach = false,
                    ),
                )
                assertTrue(pkgSaved is SaveCoursePackageResult.Saved)

                val started = ok(graph.active.startOrOpen(student.studentID, setOf(BodyPart.chest, BodyPart.thighs)))
                val sectionID = ids.newSectionID()
                val sections = listOf(
                    SectionRecord(sectionID, SessionSectionOwnerKind.session, started.sessionID, null, "主训练", 0u),
                )
                fun setFor(exerciseID: com.ignacioli.finecoach.core.domain.common.SessionExerciseID, weight: String) =
                    TrainingSetRecord(
                        trainingSetID = ids.newTrainingSetID(),
                        sessionExerciseID = exerciseID,
                        orderIndex = 0u,
                        state = SetRecordingState.completed,
                        recordMode = RecordMode.weightReps,
                        weightValue = BigDecimal(weight),
                        repetitionCount = BigDecimal("8"),
                        durationSeconds = null,
                        unit = MeasurementUnit.kilograms,
                        side = SetSide.none,
                        leftValue = null,
                        rightValue = null,
                        distanceValue = null,
                        speedValue = null,
                        resistanceValue = null,
                        createdAtUTC = now,
                        updatedAtUTC = now,
                        completedAtUTC = now,
                    )
                val exBenchId = ids.newSessionExerciseID()
                val exSquatId = ids.newSessionExerciseID()
                val exCustomId = ids.newSessionExerciseID()
                val sessionExercises = listOf(
                    SessionExerciseRecord(
                        exBenchId,
                        started.sessionID,
                        1u,
                        ExerciseSourceKind.builtIn,
                        bench.exerciseID,
                        bench.canonicalName,
                        RecordMode.weightReps,
                        null,
                        sectionID,
                        listOf(setFor(exBenchId, "80")),
                    ),
                    SessionExerciseRecord(
                        exSquatId,
                        started.sessionID,
                        2u,
                        ExerciseSourceKind.builtIn,
                        squat.exerciseID,
                        squat.canonicalName,
                        RecordMode.weightReps,
                        null,
                        sectionID,
                        listOf(setFor(exSquatId, "100")),
                    ),
                    SessionExerciseRecord(
                        exCustomId,
                        started.sessionID,
                        3u,
                        ExerciseSourceKind.custom,
                        custom.exerciseID,
                        custom.canonicalName,
                        RecordMode.weightReps,
                        null,
                        sectionID,
                        listOf(setFor(exCustomId, "40")),
                    ),
                )
                val savedContent = ok(
                    graph.active.saveContent(SaveSessionContentCommand(started.sessionID, started.revision, sections, sessionExercises)),
                )
                ok(graph.active.complete(CompleteSessionCommand(started.sessionID, savedContent.session.revision, now, false)))

                val bodyCases = BodyDataUseCases(BodyDataRepository(current, clock), clock, zone) { UUID.randomUUID() }
                ok(bodyCases.recordMeasurement(student.studentID, BuiltInBodyMetric.weight.id, "68.5", "kg", now))
                ok(bodyCases.recordMeasurement(student.studentID, BuiltInBodyMetric.bodyFatPercent.id, "18.2", "%", now))

                val operations = RoomBackupOperations(context, { current }, { current = it })
                val zhFramesBefore = BackupInventoryMapper.collect(current)
                val fcbkBytes = operations.export("fictional-passphrase")

                // Restore under en-rUS and verify English UI names + preserved alias/custom/package/body metrics.
                val previous = Locale.getDefault()
                try {
                    Locale.setDefault(en)
                    operations.restore(fcbkBytes, "fictional-passphrase")
                    val restoredGraph = S1AppGraph(current, clock, ids, dbGeneration(current), context, zone)
                    val restoredHistory = ok(restoredGraph.historyRepository.list(com.ignacioli.finecoach.core.application.HistoryQuery(studentID = student.studentID)))
                    assertEquals(1, restoredHistory.size)
                    val detail = ok(restoredGraph.sessions.loadContent(restoredHistory.single().sessionID))!!
                    val prefs = ok(restoredGraph.exerciseRepository.searchWithPreferences("", includeHidden = true)).preferences
                    val resolvedEn = detail.exercises.sortedBy { it.orderIndex }.map { ex ->
                        ExerciseDisplayNameResolver.resolve(
                            ex.sourceKind,
                            ex.sourceID,
                            ex.displayNameSnapshot,
                            catalog.metadata,
                            prefs,
                            en,
                        )
                    }
                    assertEquals(listOf("Barbell Bench Press", "Coach Squat Alias", "虚构自定义动作"), resolvedEn)
                    assertEquals("Weight", BuiltInBodyMetric.weight.displayName(en))
                    assertEquals("Body Fat %", BuiltInBodyMetric.bodyFatPercent.displayName(en))
                    val pkg = ok(restoredGraph.packageRepository.active(student.studentID, LocalDate.of(2026, 9, 1)))!!
                    val domainPkg = CoursePackage(
                        coursePackageID = pkg.coursePackageID,
                        studentID = pkg.studentID,
                        name = ValidatedText.optional(pkg.name),
                        totalCredits = pkg.totalCredits,
                        remainingCreditsCache = pkg.remainingCreditsCache,
                        startDate = pkg.startDate,
                        endDate = pkg.endDate,
                        status = pkg.status,
                        createdAtUTC = pkg.createdAtUTC,
                        updatedAtUTC = pkg.updatedAtUTC,
                    )
                    assertEquals("Package · 2026-09-01", domainPkg.displayName(en))

                    // Reverse: export from English environment with an English snapshot, restore in zh-rCN.
                    val enSession = ok(restoredGraph.active.startOrOpen(student.studentID, setOf(BodyPart.chest)))
                    val enExId = ids.newSessionExerciseID()
                    val enSaved = ok(
                        restoredGraph.active.saveContent(
                            SaveSessionContentCommand(
                                enSession.sessionID,
                                enSession.revision,
                                emptyList(),
                                listOf(
                                    SessionExerciseRecord(
                                        enExId,
                                        enSession.sessionID,
                                        0u,
                                        ExerciseSourceKind.builtIn,
                                        bench.exerciseID,
                                        "Barbell Bench Press",
                                        RecordMode.weightReps,
                                        null,
                                        null,
                                        listOf(setFor(enExId, "85")),
                                    ),
                                ),
                            ),
                        ),
                    )
                    ok(restoredGraph.active.complete(CompleteSessionCommand(enSession.sessionID, enSaved.session.revision, now.plusSeconds(60), false)))
                    val enExportBytes = operations.export("fictional-passphrase")
                    val enFramesBefore = FcbkCodec.decode(enExportBytes, "fictional-passphrase")
                    sameFrames(zhFramesBefore.filter { it.section == 11 }, enFramesBefore.filter { it.section == 11 })

                    Locale.setDefault(zh)
                    operations.restore(enExportBytes, "fictional-passphrase")
                    val zhGraph = S1AppGraph(current, clock, ids, dbGeneration(current), context, zone)
                    val zhHistory = ok(zhGraph.historyRepository.list(com.ignacioli.finecoach.core.application.HistoryQuery(studentID = student.studentID)))
                    assertEquals(2, zhHistory.size)
                    val enOriginDetail = ok(zhGraph.sessions.loadContent(enSession.sessionID))!!
                    val zhPrefs = ok(zhGraph.exerciseRepository.searchWithPreferences("", includeHidden = true)).preferences
                    val resolvedZh = enOriginDetail.exercises.single().let { ex ->
                        ExerciseDisplayNameResolver.resolve(
                            ex.sourceKind,
                            ex.sourceID,
                            ex.displayNameSnapshot,
                            catalog.metadata,
                            zhPrefs,
                            zh,
                        )
                    }
                    assertEquals("杠铃平板卧推", resolvedZh)
                    assertEquals("体重", BuiltInBodyMetric.weight.displayName(zh))
                    assertEquals("课包 · 2026-09-01", domainPkg.displayName(zh))
                } finally {
                    Locale.setDefault(previous)
                }
            }
        } finally {
            current.close()
            cleanStorage(context)
        }
    }

    @Test
    fun fcpaFileNameLeaseAndBidirectionalChineseEnglishViewerWorkWithoutWireChanges() = backupTest { context ->
        val zhContext = localizedContext(context, zh)
        val enContext = localizedContext(context, en)
        val catalog = ExerciseCatalogLoader(context.assets).load(now)

        // 1. Filename contract + TempArchiveLease + zero student identity
        val zhFileName = ArchiveProjection.fileName(now, zone, zh)
        val enFileName = ArchiveProjection.fileName(now, zone, en)
        assertEquals("FineCoach-档案-20261009-1600.fcarchive", zhFileName)
        assertEquals("FineCoach-Archive-20261009-1600.fcarchive", enFileName)
        assertFalse(zhFileName.contains("王小明"))
        assertFalse(enFileName.contains("Alex"))

        val leaseDir = Files.createTempDirectory("cross-lang-lease").toFile()
        try {
            TempArchiveLease(leaseDir).use { lease ->
                assertTrue(lease.write(zhFileName, byteArrayOf(1, 2, 3)).isFile)
                assertTrue(lease.write(enFileName, byteArrayOf(4, 5, 6)).isFile)
            }
        } finally {
            leaseDir.deleteRecursively()
        }

        // 2. Chinese Coach DB -> FCPA wire preserves canonical Chinese -> Import & render in en-rUS
        cleanStorage(context)
        val db = FineCoachDatabaseFactory.create(context)
        val viewerDirEn = Files.createTempDirectory("cross-lang-viewer-en").toFile()
        val viewerDirZh = Files.createTempDirectory("cross-lang-viewer-zh").toFile()
        try {
            val bench = catalog.records.first { it.canonicalName == "杠铃平板卧推" }
            val squat = catalog.records.first { it.canonicalName == "杠铃深蹲" }
            val generation = dbGeneration(db)
            val ids = SequentialIDGenerator()
            val clock = AppClock { now }
            val graph = S1AppGraph(db, clock, ids, generation, context, zone)
            val zhExportBytes = runBlocking {
                ok(graph.exerciseRepository.synchronizeCatalog())
                // Alias on squat must be preserved verbatim when viewer cannot match canonical/english name.
                ok(graph.exerciseRepository.updatePreference(UpdateExercisePreferenceCommand(squat.exerciseID, "深蹲别名", false, false, false, null)))
                val student = ok(graph.students.create(StudentDraft("王小明", StudentSex.female)))
                val started = ok(graph.active.startOrOpen(student.studentID, setOf(BodyPart.chest)))
                val exBenchId = ids.newSessionExerciseID()
                val exSquatId = ids.newSessionExerciseID()
                val exCustomId = ids.newSessionExerciseID()
                val custom = ok(
                    graph.exerciseRepository.saveCustom(
                        ExerciseRecord(ids.newExerciseID(), ExerciseKind.custom, "虚构绳索推胸", RecordMode.weightReps, "custom.1", ExerciseLifecycle.active, false, null, now, now),
                    ),
                )
                fun mkSet(eid: com.ignacioli.finecoach.core.domain.common.SessionExerciseID, w: String) = TrainingSetRecord(
                    ids.newTrainingSetID(), eid, 0u, SetRecordingState.completed, RecordMode.weightReps,
                    BigDecimal(w), BigDecimal("8"), null, MeasurementUnit.kilograms, SetSide.none,
                    null, null, null, null, null, now, now, now,
                )
                val saved = ok(
                    graph.active.saveContent(
                        SaveSessionContentCommand(
                            started.sessionID,
                            started.revision,
                            emptyList(),
                            listOf(
                                SessionExerciseRecord(exBenchId, started.sessionID, 0u, ExerciseSourceKind.builtIn, bench.exerciseID, bench.canonicalName, RecordMode.weightReps, null, null, listOf(mkSet(exBenchId, "80"))),
                                SessionExerciseRecord(exSquatId, started.sessionID, 1u, ExerciseSourceKind.builtIn, squat.exerciseID, "深蹲别名", RecordMode.weightReps, null, null, listOf(mkSet(exSquatId, "100"))),
                                SessionExerciseRecord(exCustomId, started.sessionID, 2u, ExerciseSourceKind.custom, custom.exerciseID, custom.canonicalName, RecordMode.weightReps, null, null, listOf(mkSet(exCustomId, "30"))),
                            ),
                        ),
                    ),
                )
                ok(graph.active.complete(CompleteSessionCommand(started.sessionID, saved.session.revision, now, false)))
                val bodyCases = BodyDataUseCases(BodyDataRepository(db, clock), clock, zone) { UUID.randomUUID() }
                ok(bodyCases.recordMeasurement(student.studentID, BuiltInBodyMetric.weight.id, "62.5", "kg", now))
                ok(bodyCases.recordMeasurement(student.studentID, BuiltInBodyMetric.chest.id, "90", "cm", now))

                val reader = ArchiveSourceReader(db, catalog, zone)
                val frames = ArchiveProjection.frames(reader.read(student.studentID.value), ArchiveSelection(), reader.identity(student.studentID.value), now)
                val section3 = frames.filter { it.section == 3 }.map { it.value(CanonicalJsonProfile.FCPA) }
                val benchWire = section3.first { (it["name"] as? JsonString)?.value == "杠铃平板卧推" }
                assertEquals(listOf("胸"), (benchWire["primaryMuscles"] as JsonArray).elements.map { (it as JsonString).value })
                assertEquals("杠铃", (benchWire["equipment"] as JsonString).value)
                FcpaCodec.encode(frames, "fictional-pass")
            }

            // Import with English filename under en-rUS
            val storeEn = ArchiveSnapshotStore(viewerDirEn)
            val probeUnselected = object : CoachInstallProbe {
                override suspend fun read() = CoachInstallSnapshot(onboardingCompleted = false, hasWorkData = false)
            }
            val resolverEn = InstallStateResolver(storeEn, probeUnselected)
            val importEn = ArchiveImportUseCases(
                storeEn,
                resolverEn,
                object : ArchiveFileReader {
                    override suspend fun read(file: SelectedArchiveFile) = zhExportBytes.copyOf()
                },
            )
            val outcomeEn = runBlocking { importEn.importArchive(SelectedArchiveFile("en-uri", enFileName), "fictional-pass") }
            assertTrue(outcomeEn is ArchiveImportOutcome.Imported)
            assertEquals(InstallState.VIEWER, runBlocking { resolverEn.resolve() })

            val contentEn = ArchiveReadContent(checkNotNull(storeEn.load()), catalog)
            val enBanner = ArchiveViewerPresentation.banner(contentEn, zone, en, enContext)
            assertTrue(enBanner.startsWith("Read-Only Archive · Source "))
            assertFalse(cjk.containsMatchIn(enBanner))

            val enMatched = contentEn.exercises("Barbell Bench", catalog.metadata)
            assertEquals(1, enMatched.size)
            val enExercises = contentEn.exercises()
            assertEquals(3, enExercises.size)
            assertEquals("Barbell Bench Press", ArchiveViewerPresentation.exerciseName(enExercises[0], en, enContext, catalog))
            assertEquals("深蹲别名", ArchiveViewerPresentation.exerciseName(enExercises[1], en, enContext, catalog))
            assertEquals("虚构绳索推胸", ArchiveViewerPresentation.exerciseName(enExercises[2], en, enContext, catalog))

            val benchMetaEn = ArchiveViewerPresentation.exerciseMeta(enExercises[0], en, enContext)!!
            assertTrue(benchMetaEn.contains("Primary: Chest"))
            assertTrue(benchMetaEn.contains("Barbell"))
            assertFalse(cjk.containsMatchIn(benchMetaEn))
            assertEquals(FcEquipmentIcon.barbell, ArchiveViewerPresentation.exerciseIcon(enExercises[0]))

            val converter = ArchiveDisplayConverter(ArchiveDisplaySettings.DEFAULTS)
            val sessionEn = ArchiveViewerPresentation.sessionDisplayModel(contentEn.sessions().single(), contentEn, converter, en, enContext, catalog)
            assertTrue(BodyPart.chest in sessionEn.bodyParts!!.primary)
            assertTrue(sessionEn.titleText.contains("Chest"))
            assertEquals("Barbell Bench Press", sessionEn.exercises.first().name)
            assertEquals(FcEquipmentIcon.barbell, sessionEn.exercises.first().equipmentIcon)
            assertEquals("Weight", ArchiveViewerPresentation.metricName(contentEn.bodyMetrics().first { it.key == "m1" }, en))
            assertEquals("Chest", ArchiveViewerPresentation.metricName(contentEn.bodyMetrics().first { it.key == "m2" }, en))
            val trendsEn = ArchiveViewerPresentation.trendsContent(contentEn, converter, enExercises[0].key, TrendMetric.weight, zone, en, enContext, catalog)
            assertEquals("Barbell Bench Press", trendsEn.exerciseName)
            assertEquals("Highest Weight", trendsEn.bests.first().kind)

            // 3. Construct English-labeled FCPA (English name + "Chest" + "Barbell") -> Import & render in zh-rCN
            val englishSource = ArchiveSource(
                student = ArchiveStudent("Alex Learner", "male"),
                sessions = listOf(
                    ArchiveSession(
                        completedAtUTC = now,
                        localDate = "2026-10-09",
                        durationMinutes = 45,
                        trainingFocus = listOf("chest"),
                        summary = null,
                        sections = listOf(
                            ArchiveSection(
                                name = null,
                                exercises = listOf(
                                    ArchiveExercise(
                                        identity = "ex-bench-en",
                                        kind = "builtIn",
                                        isAssisted = false,
                                        name = "  barbell bench press  ",
                                        catalog = ArchiveCatalog(
                                            primaryMuscles = listOf("Chest"),
                                            secondaryMuscles = listOf("Shoulders", "Arms"),
                                            equipment = "Barbell",
                                            sourceName = "wger.de",
                                            licenseName = "CC-BY-SA-3.0",
                                            licenseText = "Creative Commons Attribution-ShareAlike 3.0 Unported.",
                                        ),
                                        recordMode = "weightReps",
                                        sets = listOf(ArchiveSet("kilograms", "none", weightValue = "75", repetitionCount = "10")),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                bodyMetrics = listOf(
                    ArchiveMetric(
                        identity = BuiltInBodyMetric.weight.id.toString(),
                        kind = BuiltInBodyMetric.weight.name,
                        name = null,
                        unit = null,
                        measurements = listOf(ArchiveMeasurement("2026-10-09", "70.0", "kg")),
                    ),
                ),
            )
            val enFrames = ArchiveProjection.frames(
                englishSource,
                ArchiveSelection(),
                ArchiveIdentity(UUID.fromString("11111111-1111-4111-8111-111111111111"), UUID.fromString("22222222-2222-4222-8222-222222222222")),
                now,
            )
            val enArchiveBytes = FcpaCodec.encode(enFrames, "fictional-pass")

            val storeZh = ArchiveSnapshotStore(viewerDirZh)
            val resolverZh = InstallStateResolver(storeZh, probeUnselected)
            val importZh = ArchiveImportUseCases(
                storeZh,
                resolverZh,
                object : ArchiveFileReader {
                    override suspend fun read(file: SelectedArchiveFile) = enArchiveBytes.copyOf()
                },
            )
            val outcomeZh = runBlocking { importZh.importArchive(SelectedArchiveFile("zh-uri", zhFileName), "fictional-pass") }
            assertTrue(outcomeZh is ArchiveImportOutcome.Imported)
            val contentZh = ArchiveReadContent(checkNotNull(storeZh.load()), catalog)
            val zhMatched = contentZh.exercises("杠铃平板卧推", catalog.metadata)
            assertEquals(1, zhMatched.size)
            val zhEntry = zhMatched.single()
            assertEquals("杠铃平板卧推", ArchiveViewerPresentation.exerciseName(zhEntry, zh, zhContext, catalog))
            assertEquals("主：胸 · 次：肩、臂 · 杠铃", ArchiveViewerPresentation.exerciseMeta(zhEntry, zh, zhContext))
            assertEquals(FcEquipmentIcon.barbell, ArchiveViewerPresentation.exerciseIcon(zhEntry))

            val sessionZh = ArchiveViewerPresentation.sessionDisplayModel(contentZh.sessions().single(), contentZh, converter, zh, zhContext, catalog)
            assertEquals(setOf(BodyPart.chest), sessionZh.bodyParts!!.primary)
            assertEquals(setOf(BodyPart.shoulders, BodyPart.arms), sessionZh.bodyParts!!.secondary)
            assertEquals("胸训练", sessionZh.titleText)
            assertEquals("杠铃平板卧推", sessionZh.exercises.single().name)
            assertEquals("体重", ArchiveViewerPresentation.metricName(contentZh.bodyMetrics().single(), zh))
            val trendsZh = ArchiveViewerPresentation.trendsContent(contentZh, converter, zhEntry.key, TrendMetric.weight, zone, zh, zhContext, catalog)
            assertEquals("杠铃平板卧推", trendsZh.exerciseName)

            // 4. Multi-primary-muscle exercise highlights only the first primary muscle on the body diagram (P1 parity).
            fun multiPrimaryModel(primaryMuscles: List<String>, locale: Locale, targetContext: Context) =
                ArchiveReadContent(
                    ArchiveSnapshot.fromFrames(
                        ArchiveProjection.frames(
                            ArchiveSource(
                                student = ArchiveStudent("Alex Learner", "male"),
                                sessions = listOf(
                                    ArchiveSession(
                                        completedAtUTC = now,
                                        localDate = "2026-10-09",
                                        durationMinutes = 30,
                                        trainingFocus = emptyList(),
                                        summary = null,
                                        sections = listOf(
                                            ArchiveSection(
                                                name = null,
                                                exercises = listOf(
                                                    ArchiveExercise(
                                                        identity = "ex-multi-primary",
                                                        kind = "builtIn",
                                                        isAssisted = false,
                                                        name = "杠铃平板卧推",
                                                        catalog = ArchiveCatalog(
                                                            primaryMuscles = primaryMuscles,
                                                            secondaryMuscles = listOf("Arms"),
                                                            equipment = "Barbell",
                                                            sourceName = "wger.de",
                                                            licenseName = "CC-BY-SA-3.0",
                                                            licenseText = "Creative Commons Attribution-ShareAlike 3.0 Unported.",
                                                        ),
                                                        recordMode = "weightReps",
                                                        sets = listOf(ArchiveSet("kilograms", "none", weightValue = "60", repetitionCount = "8")),
                                                    ),
                                                ),
                                            ),
                                        ),
                                    ),
                                ),
                                bodyMetrics = emptyList(),
                            ),
                            ArchiveSelection(),
                            ArchiveIdentity(
                                UUID.fromString("11111111-1111-4111-8111-111111111111"),
                                UUID.fromString("22222222-2222-4222-8222-222222222222"),
                            ),
                            now,
                        ),
                    ),
                    catalog,
                ).let { multiContent ->
                    ArchiveViewerPresentation.sessionDisplayModel(
                        multiContent.sessions().single(),
                        multiContent,
                        converter,
                        locale,
                        targetContext,
                        catalog,
                    )
                }

            val multiZh = multiPrimaryModel(listOf("胸", "肩"), en, enContext)
            assertEquals(setOf(BodyPart.chest), multiZh.bodyParts!!.primary)
            assertEquals(setOf(BodyPart.arms), multiZh.bodyParts!!.secondary)

            val multiEn = multiPrimaryModel(listOf("Chest", "Shoulders"), zh, zhContext)
            assertEquals(setOf(BodyPart.chest), multiEn.bodyParts!!.primary)
            assertEquals(setOf(BodyPart.arms), multiEn.bodyParts!!.secondary)
        } finally {
            db.close()
            cleanStorage(context)
            viewerDirEn.deleteRecursively()
            viewerDirZh.deleteRecursively()
        }
    }

    @Test
    fun sharedContractsFcbkAndFcpaGoldenVectorsDecodeIdenticallyInChineseAndEnglish() = backupTest { context ->
        val zhContext = localizedContext(context, zh)
        val enContext = localizedContext(context, en)
        val catalog = ExerciseCatalogLoader(context.assets).load(now)
        val converter = ArchiveDisplayConverter(ArchiveDisplaySettings.DEFAULTS)

        val fcbkParams = GoldenSupport.params("fcbk")
        val fcbkEntries = GoldenSupport.entries("fcbk").filter { it.containsKey("expectedPath") }
        assertEquals(2, fcbkEntries.size)
        for (entry in fcbkEntries) {
            val bytes = GoldenSupport.bytes(entry)
            val pass = fcbkParams.string(entry.string("passwordKey"))
            val previous = Locale.getDefault()
            val framesByLocale = try {
                listOf(zh, en).map { locale ->
                    Locale.setDefault(locale)
                    val frames = FcbkCodec.decode(bytes, pass)
                    GoldenSupport.assertPlaintext(entry, frames, FcbkCodec.plaintext(frames))
                    cleanStorage(context)
                    val db = FineCoachDatabaseFactory.create(context)
                    try {
                        BackupInventoryMapper.write(db, BackupInventoryMapper.prepare(frames))
                        BackupInventoryMapper.collect(db)
                    } finally {
                        db.close()
                        cleanStorage(context)
                    }
                }
            } finally {
                Locale.setDefault(previous)
            }
            sameFrames(framesByLocale[0], framesByLocale[1])
        }

        val fcpaParams = GoldenSupport.params("fcpa")
        val fcpaEntries = GoldenSupport.entries("fcpa").filter { it.containsKey("expectedPath") }
        assertEquals(2, fcpaEntries.size)
        for (entry in fcpaEntries) {
            val bytes = GoldenSupport.bytes(entry)
            val pass = fcpaParams.string(entry.string("passwordKey"))
            val framesZh = withLocale(zh) { FcpaCodec.decode(bytes, pass) }
            val framesEn = withLocale(en) { FcpaCodec.decode(bytes, pass) }
            GoldenSupport.assertPlaintext(entry, framesZh, FcpaCodec.plaintext(framesZh))
            GoldenSupport.assertPlaintext(entry, framesEn, FcpaCodec.plaintext(framesEn))

            val snapshotZh = ArchiveSnapshot.fromFrames(framesZh)
            val snapshotEn = ArchiveSnapshot.fromFrames(framesEn)
            assertEquals(snapshotZh, snapshotEn)

            val content = ArchiveReadContent(snapshotZh, catalog)
            val zhBanner = ArchiveViewerPresentation.banner(content, zone, zh, zhContext)
            val enBanner = ArchiveViewerPresentation.banner(content, zone, en, enContext)
            assertTrue(zhBanner.startsWith("只读档案 · 来源 "))
            assertTrue(enBanner.startsWith("Read-Only Archive · Source "))
            assertFalse(cjk.containsMatchIn(enBanner))

            content.exercises().forEach { ex ->
                assertTrue(ArchiveViewerPresentation.exerciseName(ex, zh, zhContext, catalog).isNotBlank())
                assertTrue(ArchiveViewerPresentation.exerciseName(ex, en, enContext, catalog).isNotBlank())
                val metaZh = ArchiveViewerPresentation.exerciseMeta(ex, zh, zhContext)
                val metaEn = ArchiveViewerPresentation.exerciseMeta(ex, en, enContext)
                assertEquals(metaZh == null, metaEn == null)
                if (ex.kind == com.ignacioli.finecoach.core.archive.ArchivedExerciseKind.builtIn &&
                    ex.info?.primaryMuscles?.isNotEmpty() == true &&
                    metaZh != null &&
                    metaEn != null
                ) {
                    // Golden FCPA vectors use fictional non-catalog strings like "fictional-data 胸",
                    // so standard catalog translation is verified in fcpaFileNameLeaseAndBidirectionalChineseEnglishViewerWorkWithoutWireChanges
                    // while golden parity verifies localized prefixes and deterministic fallback preservation.
                    assertTrue(metaZh.startsWith("主："))
                    assertTrue(metaEn.startsWith("Primary: "))
                }
            }
            content.sessions().firstOrNull()?.let { firstSession ->
                val detailZh = ArchiveViewerPresentation.sessionDisplayModel(firstSession, content, converter, zh, zhContext, catalog)
                val detailEn = ArchiveViewerPresentation.sessionDisplayModel(firstSession, content, converter, en, enContext, catalog)
                assertEquals(detailZh.exercises.size, detailEn.exercises.size)
            }
            content.bodyMetrics().forEach { metric ->
                assertTrue(ArchiveViewerPresentation.metricName(metric, zh).isNotBlank())
                assertTrue(ArchiveViewerPresentation.metricName(metric, en).isNotBlank())
            }
        }
    }

    private inline fun <T> withLocale(locale: Locale, block: () -> T): T {
        val previous = Locale.getDefault()
        Locale.setDefault(locale)
        return try {
            block()
        } finally {
            Locale.setDefault(previous)
        }
    }
}
