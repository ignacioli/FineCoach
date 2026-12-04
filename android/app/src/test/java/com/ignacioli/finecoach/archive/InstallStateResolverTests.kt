// fictional-data: synthetic snapshots, Room records, and install-state truth-table cases only.
package com.ignacioli.finecoach.archive

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.student.StudentDraft
import com.ignacioli.finecoach.core.interop.fcbk.FcbkCodec
import com.ignacioli.finecoach.core.interop.fcbk.InteropFrame
import com.ignacioli.finecoach.core.interop.fcbk.InteropRandom
import com.ignacioli.finecoach.storage.FineCoachDatabase
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import com.ignacioli.finecoach.storage.StoreMetadata
import com.ignacioli.finecoach.storage.backup.BackupInventoryMapper
import com.ignacioli.finecoach.storage.backup.CandidateDatabaseBuilder
import com.ignacioli.finecoach.storage.backup.FileFlowJanitor
import com.ignacioli.finecoach.storage.backup.GenerationFiles
import com.ignacioli.finecoach.storage.backup.RestoreGenerationSwitcher
import com.ignacioli.finecoach.storage.entity.*
import com.ignacioli.finecoach.storage.repository.ExerciseRepository
import com.ignacioli.finecoach.storage.repository.StudentRepository
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InstallStateResolverTests {
    private val fixedInstant = Instant.parse("2026-09-25T10:30:00Z")

    private fun sampleSnapshot(
        sourceID: UUID = UUID.fromString("11111111-1111-4111-8111-111111111111"),
        studentArchiveID: UUID = UUID.fromString("22222222-2222-4222-8222-222222222222"),
        snapshotAt: Instant = fixedInstant,
    ): ArchiveSnapshot {
        val frames: List<InteropFrame> = ArchiveProjection.frames(
            source = ArchiveSource(
                student = ArchiveStudent("虚构学员", "undisclosed"),
                sessions = listOf(
                    ArchiveSession(
                        completedAtUTC = snapshotAt.minusSeconds(3600),
                        localDate = "2026-09-25",
                        durationMinutes = 45,
                        trainingFocus = listOf("chest"),
                        summary = null,
                        sections = listOf(
                            ArchiveSection(
                                name = null,
                                exercises = listOf(
                                    ArchiveExercise(
                                        identity = null,
                                        kind = "oneOff",
                                        isAssisted = false,
                                        name = "虚构卧推",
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
            selection = ArchiveSelection(setOf(ArchiveModule.displayName, ArchiveModule.trainingRecords)),
            identity = ArchiveIdentity(sourceID, studentArchiveID),
            now = snapshotAt,
        )
        return ArchiveSnapshot.fromFrames(frames)
    }

    private fun tempStoreDir(suffix: String): File {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return File(context.cacheDir, "install-state-test-$suffix-${UUID.randomUUID()}").apply { mkdirs() }
    }

    private fun withFreshDb(block: suspend (Context, FineCoachDatabase) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        val db = FineCoachDatabaseFactory.create(context)
        try {
            runBlocking(Dispatchers.IO) { block(context, db) }
        } finally {
            db.close()
            context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        }
    }

    private class StubProbe(
        private val onboarding: Boolean = false,
        private val workData: Boolean = false,
        private val fail: Boolean = false,
    ) : CoachInstallProbe {
        override suspend fun read(): CoachInstallSnapshot {
            if (fail) throw IllegalStateException("Simulated database read failure")
            return CoachInstallSnapshot(onboardingCompleted = onboarding, hasWorkData = workData)
        }
    }

    @Test fun truthTableCoversAllSnapshotOnboardingWorkDataAndFailureCombinations() = runBlocking {
        // 1. Valid snapshot always resolves to VIEWER regardless of onboarding, workData, or probe failure.
        val validDir = tempStoreDir("valid")
        try {
            val validStore = ArchiveSnapshotStore(validDir).apply { commit(sampleSnapshot()) }
            for ((onboarding, work) in listOf(false to false, true to false, false to true, true to true)) {
                assertEquals(InstallState.VIEWER, InstallStateResolver(validStore, StubProbe(onboarding, work)).resolve())
            }
            assertEquals(InstallState.VIEWER, InstallStateResolver(validStore, StubProbe(fail = true)).resolve())
        } finally {
            validDir.deleteRecursively()
        }

        // 2. Absent snapshot resolves from Coach probe and fails closed on probe read failure.
        val emptyDir = tempStoreDir("empty")
        try {
            val emptyStore = ArchiveSnapshotStore(emptyDir)
            assertEquals(InstallState.UNSELECTED, InstallStateResolver(emptyStore, StubProbe(false, false)).resolve())
            assertEquals(InstallState.COACH, InstallStateResolver(emptyStore, StubProbe(true, false)).resolve())
            assertEquals(InstallState.COACH, InstallStateResolver(emptyStore, StubProbe(false, true)).resolve())
            assertEquals(InstallState.COACH, InstallStateResolver(emptyStore, StubProbe(true, true)).resolve())
            assertThrowsFailure { InstallStateResolver(emptyStore, StubProbe(fail = true)).resolve() }
        } finally {
            emptyDir.deleteRecursively()
        }

        // 3. Corrupted / newer-schema pointer resolves to COACH if coach state exists, otherwise fails closed.
        for (pointerPayload in listOf("{corrupt", """{"generation":"11111111-1111-4111-8111-111111111111","snapshotSchemaVersion":99}""")) {
            val badDir = tempStoreDir("bad")
            try {
                File(badDir, "current.json").writeText(pointerPayload)
                val badStore = ArchiveSnapshotStore(badDir)
                assertThrowsFailure { InstallStateResolver(badStore, StubProbe(false, false)).resolve() }
                assertEquals(InstallState.COACH, InstallStateResolver(badStore, StubProbe(true, false)).resolve())
                assertEquals(InstallState.COACH, InstallStateResolver(badStore, StubProbe(false, true)).resolve())
                assertEquals(InstallState.COACH, InstallStateResolver(badStore, StubProbe(true, true)).resolve())
                assertThrowsFailure { InstallStateResolver(badStore, StubProbe(fail = true)).resolve() }
            } finally {
                badDir.deleteRecursively()
            }
        }
    }

    @Test fun openRouterMapsEachInstallStateToItsExactDestination() {
        assertEquals(ArchiveOpenDestination.IMPORT_PREFILLED, ArchiveOpenRouter.destination(InstallState.UNSELECTED))
        assertEquals(ArchiveOpenDestination.REPLACE_PREFILLED, ArchiveOpenRouter.destination(InstallState.VIEWER))
        assertEquals(ArchiveOpenDestination.BLOCKED, ArchiveOpenRouter.destination(InstallState.COACH))
    }

    @Test fun roomProbeIgnoresBuiltInSeedsMetadataAndBackupSettings() = withFreshDb { context, db ->
        runBlocking {
            val dir = tempStoreDir("probe-empty")
            try {
                ExerciseRepository(db, ExerciseCatalogLoader(context.assets), AppClock { fixedInstant }).prepareCatalog()
                db.storeMetadataDao().insert(StoreMetadata(RoomCoachInstallProbe.ONBOARDING_COMPLETED_KEY, "true"))
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO backup_settings (`key`, typedValue, schemaVersion) VALUES ('archive.sourceID', ?, 1)",
                    arrayOf(UUID(0, 1).toString().uppercase()),
                )
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO backup_settings (`key`, typedValue, schemaVersion) VALUES ('onboarding.completed', 'false', 1)",
                )
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO body_metric_definitions (id, studentID, kind, name, unitRuleKind, currentUnit, lifecycle, createdAtUTC, updatedAtUTC) VALUES (?, NULL, 'weight', '体重', 'mass', 'kg', 'active', ?, ?)",
                    arrayOf(BuiltInBodyMetric.weight.id.toString(), fixedInstant.toString(), fixedInstant.toString()),
                )
                val probe = RoomCoachInstallProbe(db)
                val snapshot = probe.read()
                assertFalse(snapshot.onboardingCompleted)
                assertFalse(snapshot.hasWorkData)
                assertEquals(InstallState.UNSELECTED, InstallStateResolver(ArchiveSnapshotStore(dir), probe).resolve())

                RoomCoachInstallProbe.markOnboardingCompleted(db)
                val afterOnboarding = probe.read()
                assertTrue(afterOnboarding.onboardingCompleted)
                assertFalse(afterOnboarding.hasWorkData)
                assertEquals(InstallState.COACH, InstallStateResolver(ArchiveSnapshotStore(dir), probe).resolve())
                db.openHelper.readableDatabase.query(
                    "SELECT typedValue, schemaVersion FROM backup_settings WHERE `key` = ?",
                    arrayOf(RoomCoachInstallProbe.ONBOARDING_COMPLETED_KEY),
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("true", cursor.getString(0))
                    assertEquals(1L, cursor.getLong(1))
                }
            } finally {
                dir.deleteRecursively()
            }
        }
    }

    @Test fun onboardingCompletedInBackupSettingsSurvivesFcbkBackupAndRestoreToKeepCoachState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dir = tempStoreDir("fcbk-onboarding")
        fun clean() {
            context.databaseList().filter { it == FineCoachDatabaseFactory.DATABASE_NAME || it.startsWith("restore-") }.forEach { context.deleteDatabase(it) }
            File(context.filesDir, "backup-generations").deleteRecursively()
            File(context.cacheDir, "backup-flow").deleteRecursively()
        }
        clean()
        var sourceDb = FineCoachDatabaseFactory.create(context)
        try {
            runBlocking(Dispatchers.IO) {
                RoomCoachInstallProbe.markOnboardingCompleted(sourceDb)
                val backupBytes = FcbkCodec.encode(
                    BackupInventoryMapper.collect(sourceDb),
                    "fictional-backup-pass",
                    InteropRandom { n -> ByteArray(n) { it.toByte() } },
                )
                sourceDb.close()
                clean()

                val targetBefore = FineCoachDatabaseFactory.create(context)
                sourceDb = targetBefore
                GenerationFiles.atomicWrite(GenerationFiles.pointer(context), FineCoachDatabaseFactory.DATABASE_NAME)
                val emptyProbe = RoomCoachInstallProbe(targetBefore)
                assertEquals(InstallState.UNSELECTED, InstallStateResolver(ArchiveSnapshotStore(dir), emptyProbe).resolve())
                val candidate = CandidateDatabaseBuilder(context).build(backupBytes, "fictional-backup-pass", targetBefore, Long.MAX_VALUE)
                val restored = RestoreGenerationSwitcher(context).switch(targetBefore, candidate)
                sourceDb = restored
                val snapshot = RoomCoachInstallProbe(restored).read()
                assertTrue(snapshot.onboardingCompleted)
                assertFalse(snapshot.hasWorkData)
                assertEquals(InstallState.COACH, InstallStateResolver(ArchiveSnapshotStore(dir), RoomCoachInstallProbe(restored)).resolve())
            }
        } finally {
            if (sourceDb.isOpen) sourceDb.close()
            clean()
            dir.deleteRecursively()
        }
    }

    @Test fun roomProbeDetectsEachIndividualWorkDataTableAndArchivedStudents() {
        val cases: List<Pair<String, (FineCoachDatabase) -> Unit>> = listOf(
            "activeStudent" to { db -> insertStudent(db, StudentLifecycle.active) },
            "archivedStudent" to { db -> insertStudent(db, StudentLifecycle.archived) },
            "customExercise" to { db ->
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO exercise_catalog (id, kind, canonicalName, normalizedName, recordMode, metadataVersion, lifecycle, isRetired, provenanceRef, createdAtUTC, updatedAtUTC) VALUES (?, 'custom', '虚构自建动作', '虚构自建动作', 'weightReps', 'v1', 'active', 0, NULL, ?, ?)",
                    arrayOf(UUID.randomUUID().toString(), fixedInstant.toString(), fixedInstant.toString()),
                )
            },
            "session" to { db ->
                val sid = insertStudent(db, StudentLifecycle.active)
                insertSession(db, sid)
                deleteStudentsWithoutFk(db)
            },
            "template" to { db ->
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO training_templates (id, name, revision, createdAtUTC, updatedAtUTC) VALUES (?, '虚构模板', '0', ?, ?)",
                    arrayOf(UUID.randomUUID().toString(), fixedInstant.toString(), fixedInstant.toString()),
                )
            },
            "appointment" to { db ->
                val sid = insertStudent(db, StudentLifecycle.active)
                insertAppointment(db, sid)
                deleteStudentsWithoutFk(db)
            },
            "recurrenceSeries" to { db ->
                val sid = insertStudent(db, StudentLifecycle.active)
                insertSeries(db, sid)
                deleteStudentsWithoutFk(db)
            },
            "coursePackage" to { db ->
                val sid = insertStudent(db, StudentLifecycle.active)
                insertPackage(db, sid)
                deleteStudentsWithoutFk(db)
            },
            "creditAdjustment" to { db ->
                val sid = insertStudent(db, StudentLifecycle.active)
                val pid = insertPackage(db, sid)
                val adjId = UUID.randomUUID()
                db.s1Dao().insert(
                    CreditAdjustmentEntity(
                        id = adjId,
                        packageID = pid,
                        direction = CreditDirection.debit,
                        amount = 1L,
                        reasonKind = CreditReasonKind.manualCorrection,
                        reasonText = "虚构调整",
                        linkedSessionID = null,
                        linkedAppointmentID = null,
                        sourceEventKey = CreditLedgerSourceEventKeyFactory.manualCorrection(CreditAdjustmentID.fromUUID(adjId)).value,
                        createdAtUTC = fixedInstant,
                    ),
                )
                deleteStudentsAndPackagesWithoutFk(db)
            },
            "bodyMeasurement" to { db ->
                val sid = insertStudent(db, StudentLifecycle.active)
                val mid = UUID.randomUUID().toString()
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO body_metric_definitions (id, studentID, kind, name, unitRuleKind, currentUnit, lifecycle, createdAtUTC, updatedAtUTC) VALUES (?, NULL, 'weight', '体重', 'mass', 'kg', 'active', ?, ?)",
                    arrayOf(mid, fixedInstant.toString(), fixedInstant.toString()),
                )
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO body_measurements (id, studentID, metricID, localCalendarDay, value, enteredUnit, createdAtUTC, updatedAtUTC) VALUES (?, ?, ?, '2026-09-25', '65', 'kg', ?, ?)",
                    arrayOf(UUID.randomUUID().toString(), sid.toString(), mid, fixedInstant.toString(), fixedInstant.toString()),
                )
                deleteStudentsWithoutFk(db)
            },
            "customBodyMetric" to { db ->
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO body_metric_definitions (id, studentID, kind, name, unitRuleKind, currentUnit, lifecycle, createdAtUTC, updatedAtUTC) VALUES (?, NULL, 'custom', '虚构围度', 'length', 'cm', 'active', ?, ?)",
                    arrayOf(UUID.randomUUID().toString(), fixedInstant.toString(), fixedInstant.toString()),
                )
            },
        )
        assertEquals(11, cases.size)
        for ((name, populate) in cases) {
            withFreshDb { _, db ->
                populate(db)
                val dir = tempStoreDir("work-$name")
                try {
                    val snapshot = RoomCoachInstallProbe(db).read()
                    assertTrue("$name must set hasWorkData", snapshot.hasWorkData)
                    assertEquals(name, InstallState.COACH,
                        InstallStateResolver(ArchiveSnapshotStore(dir), RoomCoachInstallProbe(db)).resolve(),
                    )
                } finally {
                    dir.deleteRecursively()
                }
            }
        }
    }

    @Test fun roomProbeFailsClosedWhenDatabaseIsClosed() = withFreshDb { _, db ->
        val dir = tempStoreDir("closed-db")
        try {
            db.close()
            assertThrowsFailure {
                InstallStateResolver(ArchiveSnapshotStore(dir), RoomCoachInstallProbe(db)).resolve()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun snapshotStoreCommitPreservesDisplaySettingsRollsBackFailedSwitchAndJanitorCleansStaging() {
        val dir = tempStoreDir("store-atomic")
        try {
            val first = sampleSnapshot(snapshotAt = fixedInstant)
            val store = ArchiveSnapshotStore(dir)
            store.commit(first)
            store.writeDisplaySettings(ArchiveDisplaySettings(weightUnit = "lb", lengthUnit = "in", density = "compact"))
            assertEquals(first, store.load())

            val second = sampleSnapshot(snapshotAt = fixedInstant.plusSeconds(600))
            val failing = ArchiveSnapshotStore(dir, afterGenerationWritten = { error("Simulated crash before pointer rename") })
            assertThrows(IllegalStateException::class.java) { failing.commit(second) }
            // Previous snapshot & pointer & display settings stay intact.
            assertEquals(first, store.load())
            assertEquals("lb", store.readDisplaySettings().weightUnit)
            val genDirsBeforeJanitor = File(dir, "generations").listFiles().orEmpty()
            assertEquals(2, genDirsBeforeJanitor.size)

            File(dir, "staging").apply { mkdirs(); File(this, "leftover.tmp").writeText("fictional-staging") }
            store.runStartupJanitor()
            assertFalse(File(dir, "staging").exists())
            assertEquals(1, File(dir, "generations").listFiles().orEmpty().size)
            assertEquals(first, store.load())

            store.commit(second)
            assertEquals(second, store.load())
            assertEquals("lb", store.readDisplaySettings().weightUnit)

            store.deleteAll()
            assertNull(store.load())
            assertFalse(File(dir, "generations").exists())
            assertFalse(File(dir, "display-settings.json").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun fileFlowJanitorCleansArchiveStagingAndKeepsUnreadablePointerData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = ArchiveSnapshotStore.defaultRootDir(context)
        val store = ArchiveSnapshotStore(root)
        try {
            store.deleteAll()
            val snapshot = sampleSnapshot()
            store.commit(snapshot)
            store.stagingDir.mkdirs()
            File(store.stagingDir, "staging.bin").writeText("fictional-orphan")
            FileFlowJanitor.cleanup(context)
            assertFalse(store.stagingDir.exists())
            assertEquals(snapshot, store.load())

            // Unreadable pointer: FileFlowJanitor cleans staging but preserves generations for newer-build recovery.
            store.stagingDir.mkdirs()
            File(store.stagingDir, "staging2.bin").writeText("fictional-orphan")
            File(root, "current.json").writeText("""{"generation":"11111111-1111-4111-8111-111111111111","snapshotSchemaVersion":99}""")
            FileFlowJanitor.cleanup(context)
            assertFalse(store.stagingDir.exists())
            assertEquals(1, File(root, "generations").listFiles().orEmpty().size)
        } finally {
            store.deleteAll()
            root.deleteRecursively()
        }
    }

    private fun insertStudent(db: FineCoachDatabase, lifecycle: StudentLifecycle): UUID {
        val id = UUID.randomUUID()
        db.s1Dao().insert(
            StudentEntity(
                id = id,
                displayName = "虚构学员",
                sex = StudentSex.undisclosed,
                trainingGoal = null,
                injuryNotes = null,
                privateCoachNote = null,
                phone = null,
                wechatID = null,
                lifecycle = lifecycle,
                createdAtUTC = fixedInstant,
                updatedAtUTC = fixedInstant,
            ),
        )
        return id
    }

    private fun insertSession(db: FineCoachDatabase, studentID: UUID): UUID {
        val id = UUID.randomUUID()
        db.s1Dao().insert(
            SessionEntity(
                id = id,
                studentID = studentID,
                state = SessionState.inProgress,
                startedAtUTC = fixedInstant,
                lastCheckpointUTC = fixedInstant,
                elapsedSeconds = BigDecimal.ZERO,
                interruptionStartedAtUTC = null,
                durationNeedsReview = false,
                coachAdjustedDurationSeconds = null,
                studentFacingSummary = null,
                privateCoachNote = null,
                revision = "0",
                createdAtUTC = fixedInstant,
                updatedAtUTC = fixedInstant,
                completedAtUTC = null,
                appointmentID = null,
                creditSettlementNote = null,
            ),
        )
        return id
    }

    private fun deleteStudentsWithoutFk(db: FineCoachDatabase) {
        val sql = db.openHelper.writableDatabase
        sql.execSQL("PRAGMA foreign_keys = OFF")
        sql.execSQL("DELETE FROM students")
        sql.execSQL("PRAGMA foreign_keys = ON")
    }

    private fun deleteStudentsAndPackagesWithoutFk(db: FineCoachDatabase) {
        val sql = db.openHelper.writableDatabase
        sql.execSQL("PRAGMA foreign_keys = OFF")
        sql.execSQL("DELETE FROM course_packages")
        sql.execSQL("DELETE FROM students")
        sql.execSQL("PRAGMA foreign_keys = ON")
    }

    private fun insertAppointment(db: FineCoachDatabase, studentID: UUID): UUID {
        val id = UUID.randomUUID()
        db.appointmentDao().insert(
            AppointmentEntity(
                id = id.toString(),
                studentID = studentID.toString(),
                seriesID = null,
                date = "2026-09-25",
                startTime = "10:00",
                durationMinutes = 60,
                status = "scheduled",
                absentCreditChoice = null,
                cancellationReason = null,
                isDetachedException = false,
                reminderEnabled = false,
                reminderLeadMinutes = null,
                linkedSessionID = null,
                trainingFocus = "chest",
                createdAtUTC = fixedInstant.toString(),
                updatedAtUTC = fixedInstant.toString(),
            ),
        )
        return id
    }

    private fun insertSeries(db: FineCoachDatabase, studentID: UUID): UUID {
        val id = UUID.randomUUID()
        db.appointmentDao().insert(
            RecurrenceSeriesEntity(
                id = id.toString(),
                studentID = studentID.toString(),
                intervalDays = 7,
                endDate = null,
                repeatCount = 4,
                defaultStartTime = "10:00",
                defaultDurationMinutes = 60,
                defaultReminderEnabled = false,
                defaultReminderLeadMinutes = null,
                status = "active",
                createdAtUTC = fixedInstant.toString(),
                updatedAtUTC = fixedInstant.toString(),
            ),
        )
        return id
    }

    private fun insertPackage(db: FineCoachDatabase, studentID: UUID): UUID {
        val id = UUID.randomUUID()
        db.s1Dao().insert(
            CoursePackageEntity(
                id = id,
                studentID = studentID,
                name = "虚构课包",
                totalCredits = 10,
                remainingCreditsCache = 10,
                startDate = LocalDate.of(2026, 9, 1),
                endDate = null,
                status = CoursePackageStatus.active,
                createdAtUTC = fixedInstant,
                updatedAtUTC = fixedInstant,
            ),
        )
        return id
    }

    private fun assertThrowsFailure(block: suspend () -> Any?) {
        var threw = false
        try {
            runBlocking { block() }
        } catch (_: Throwable) {
            threw = true
        }
        assertTrue("Expected failure (fail closed)", threw)
    }
}
