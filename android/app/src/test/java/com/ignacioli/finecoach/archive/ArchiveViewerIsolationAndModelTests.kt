// fictional-data: synthetic viewer-mode fixtures and reflection isolation proofs only.
package com.ignacioli.finecoach.archive

import com.ignacioli.finecoach.core.application.CoachInstallProbe
import com.ignacioli.finecoach.core.application.CoachInstallSnapshot
import com.ignacioli.finecoach.core.application.InstallState
import com.ignacioli.finecoach.core.application.InstallStateResolver
import com.ignacioli.finecoach.core.archive.ArchiveCatalog
import com.ignacioli.finecoach.core.archive.ArchiveDisplayConverter
import com.ignacioli.finecoach.core.archive.ArchiveDisplaySettings
import com.ignacioli.finecoach.core.archive.ArchiveExercise
import com.ignacioli.finecoach.core.archive.ArchiveIdentity
import com.ignacioli.finecoach.core.archive.ArchiveMeasurement
import com.ignacioli.finecoach.core.archive.ArchiveMetric
import com.ignacioli.finecoach.core.archive.ArchiveModule
import com.ignacioli.finecoach.core.archive.ArchiveModuleError
import com.ignacioli.finecoach.core.archive.ArchiveModuleException
import com.ignacioli.finecoach.core.archive.ArchiveProjection
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.archive.ArchiveReadStore
import com.ignacioli.finecoach.core.archive.ArchiveSection
import com.ignacioli.finecoach.core.archive.ArchiveSelection
import com.ignacioli.finecoach.core.archive.ArchiveSession
import com.ignacioli.finecoach.core.archive.ArchiveSessionFilter
import com.ignacioli.finecoach.core.archive.ArchiveSet
import com.ignacioli.finecoach.core.archive.ArchiveSnapshot
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStoreError
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStoreException
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStoreReadAdapter
import com.ignacioli.finecoach.core.archive.ArchiveSource
import com.ignacioli.finecoach.core.archive.ArchiveStudent
import com.ignacioli.finecoach.core.archive.ViewerDateRangePreset
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.domain.common.MeasurementUnit
import com.ignacioli.finecoach.core.domain.common.RecordMode
import com.ignacioli.finecoach.core.domain.progress.Comparison
import com.ignacioli.finecoach.core.domain.training.DecimalValue
import com.ignacioli.finecoach.features.trends.TrendMetric
import com.ignacioli.finecoach.features.viewer.ArchiveViewerPresentation
import com.ignacioli.finecoach.features.viewer.ArchiveViewerState
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveViewerIsolationAndModelTests {

    @Test
    fun viewerPackageTypesAndComposablesNeverAcceptCoachWriteUseCasesOrDaos() {
        val forbiddenTokens = listOf(
            "UseCases",
            "Repository",
            "Dao",
            "FineCoachDatabase",
            "S1AppGraph",
            "Backup",
            "ShareReport",
            "ArchiveExport",
            "ArchiveImport",
        )
        val viewerClasses = listOf(
            "com.ignacioli.finecoach.features.viewer.ArchiveViewerState",
            "com.ignacioli.finecoach.features.viewer.ViewerRootKt",
            "com.ignacioli.finecoach.features.viewer.ViewerHomeScreenKt",
            "com.ignacioli.finecoach.features.viewer.ViewerRecordsScreenKt",
            "com.ignacioli.finecoach.features.viewer.ViewerSessionDetailScreenKt",
            "com.ignacioli.finecoach.features.viewer.ViewerBodyDataScreenKt",
            "com.ignacioli.finecoach.features.viewer.ViewerTrendsScreenKt",
            "com.ignacioli.finecoach.features.viewer.ViewerExercisesScreenKt",
            "com.ignacioli.finecoach.features.viewer.ViewerAboutScreenKt",
            "com.ignacioli.finecoach.features.viewer.ViewerSettingsScreenKt",
        )
        for (className in viewerClasses) {
            val clazz = Class.forName(className)
            clazz.declaredConstructors.forEach { ctor ->
                ctor.parameterTypes.forEach { param ->
                    assertTrue(
                        "$className constructor parameter ${param.name} violates viewer isolation",
                        forbiddenTokens.none { param.name.contains(it, ignoreCase = false) },
                    )
                }
            }
            clazz.declaredMethods.forEach { method ->
                method.parameterTypes.forEach { param ->
                    assertTrue(
                        "$className.${method.name} parameter ${param.name} violates viewer isolation",
                        forbiddenTokens.none { param.name.contains(it, ignoreCase = false) },
                    )
                }
            }
        }
    }

    @Test
    fun displaySettingsRoundTripAndSanitizesInvalidValues() {
        val dir = Files.createTempDirectory("viewer-settings").toFile()
        try {
            val store = ArchiveSnapshotStore(dir)
            // Writing display settings without an installed archive is rejected.
            val error = assertThrows(ArchiveSnapshotStoreException::class.java) {
                store.writeDisplaySettings(ArchiveDisplaySettings("lb", "in", "compact"))
            }
            assertEquals(ArchiveSnapshotStoreError.NO_ARCHIVE, error.error)

            store.commit(sampleSnapshot())
            assertEquals(ArchiveDisplaySettings.DEFAULTS, store.readDisplaySettings())

            val state = ArchiveViewerState(ArchiveSnapshotStoreReadAdapter(store), store.load())
            state.updateSettings { it.copy(weightUnit = "lb", lengthUnit = "in", density = "compact") }
            assertFalse(state.settingsSaveFailed)
            assertEquals(ArchiveDisplaySettings("lb", "in", "compact"), store.readDisplaySettings())

            File(dir, "display-settings.json").writeText("""{"weightUnit":"stone","lengthUnit":"m","density":"huge"}""")
            assertEquals(ArchiveDisplaySettings.DEFAULTS, store.readDisplaySettings())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun displayConverterConvertsBuiltInMetricsAndRetainsCustomUnits() {
        val kgConverter = ArchiveDisplayConverter(ArchiveDisplaySettings("kg", "cm", "standard"))
        val lbConverter = ArchiveDisplayConverter(ArchiveDisplaySettings("lb", "in", "standard"))
        val snapshot = sampleSnapshot(includeExerciseInfo = true)
        val content = ArchiveReadContent(snapshot)

        val weightMetric = content.bodyMetrics().first { it.key == "m1" }
        val customMetric = content.bodyMetrics().first { it.key == "m3" }
        val weightMeasurement = content.measurements("m1").last()
        val customMeasurement = content.measurements("m3").last()

        val wKg = ArchiveViewerPresentation.metricDisplay(weightMeasurement, weightMetric, kgConverter)
        assertEquals("68.5", wKg.first)
        assertEquals("kg", wKg.second)

        val wLb = ArchiveViewerPresentation.metricDisplay(weightMeasurement, weightMetric, lbConverter)
        assertEquals("lb", wLb.second)
        assertTrue(wLb.first.toDouble() > 150.0)

        val cLb = ArchiveViewerPresentation.metricDisplay(customMeasurement, customMetric, lbConverter)
        assertEquals("42.5", cLb.first)
        assertEquals("厘米", cLb.second)

        val lbsConvertedToKg = kgConverter.weight(DecimalValue.parse("220"), MeasurementUnit.pounds)
        assertEquals("kg", lbsConvertedToKg.unit)
    }

    @Test
    fun deleteArchiveClearsSnapshotAndDisplaySettingsAndReturnsUnselected() = runBlocking {
        val dir = Files.createTempDirectory("viewer-delete").toFile()
        try {
            val store = ArchiveSnapshotStore(dir)
            store.commit(sampleSnapshot())
            store.writeDisplaySettings(ArchiveDisplaySettings("lb", "in", "compact"))
            val resolver = InstallStateResolver(
                store,
                object : CoachInstallProbe {
                    override suspend fun read() = CoachInstallSnapshot(onboardingCompleted = false, hasWorkData = false)
                },
            )
            assertEquals(InstallState.VIEWER, resolver.resolve())

            val state = ArchiveViewerState(ArchiveSnapshotStoreReadAdapter(store), store.load())
            assertTrue(state.deleteArchive())
            assertFalse(state.deleteFailed)
            assertNull(state.content)
            assertNull(store.load())
            assertFalse(File(dir, "display-settings.json").exists())
            assertEquals(ArchiveDisplaySettings.DEFAULTS, store.readDisplaySettings())
            assertEquals(InstallState.UNSELECTED, resolver.resolve())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun failedDeleteLeavesArchiveIntactAndSetsDeleteFailed() = runBlocking {
        val snapshot = sampleSnapshot()
        val failingStore = object : ArchiveReadStore {
            override fun loadSnapshot(): ArchiveSnapshot? = snapshot
            override fun readDisplaySettings(): ArchiveDisplaySettings = ArchiveDisplaySettings.DEFAULTS
            override fun writeDisplaySettings(settings: ArchiveDisplaySettings) = Unit
            override fun deleteAll() = error("Simulated I/O failure")
        }
        val state = ArchiveViewerState(failingStore, snapshot)
        assertFalse(state.deleteArchive())
        assertTrue(state.deleteFailed)
        assertNotNull(state.content)
    }

    @Test
    fun recordFilteringAndModuleNotIncludedRulesMatchIosContract() {
        val zone = ZoneId.of("Asia/Shanghai")
        val contentWithoutInfo = ArchiveReadContent(sampleSnapshot(includeExerciseInfo = false))
        assertFalse(contentWithoutInfo.hasExerciseInfo)
        assertFalse(contentWithoutInfo.isNameSearchAvailable)
        assertTrue(contentWithoutInfo.hasTrainingRecords)
        assertTrue(contentWithoutInfo.isTrendsAvailable)

        val allSessions = contentWithoutInfo.sessions()
        assertEquals(3, allSessions.size)
        // Newest first
        assertEquals(LocalDate.of(2026, 9, 25), allSessions.first().localDate)

        // Date preset anchored to snapshot day (2026-09-25), NOT wall-clock today
        val refDay = contentWithoutInfo.referenceDay(zone)
        assertEquals(LocalDate.of(2026, 9, 25), refDay)
        val last7 = contentWithoutInfo.sessions(ArchiveSessionFilter(dateRange = ViewerDateRangePreset.LAST_7.range(refDay)))
        assertEquals(2, last7.size)

        // Focus filter is any-match
        val chestOrGlutes = contentWithoutInfo.sessions(ArchiveSessionFilter(trainingFocus = setOf(BodyPart.chest, BodyPart.glutes)))
        assertEquals(2, chestOrGlutes.size)

        // Empty result
        val empty = contentWithoutInfo.sessions(ArchiveSessionFilter(trainingFocus = setOf(BodyPart.calves)))
        assertTrue(empty.isEmpty())

        // Name search rejected when exerciseInfo is absent
        val searchErr = assertThrows(ArchiveModuleException::class.java) {
            contentWithoutInfo.sessions(ArchiveSessionFilter(exerciseNameQuery = "深蹲"))
        }
        assertEquals(ArchiveModuleError.MODULE_NOT_INCLUDED, searchErr.error)

        // With exerciseInfo included, name search matches and excludes non-matching sessions
        val contentWithInfo = ArchiveReadContent(sampleSnapshot(includeExerciseInfo = true))
        assertTrue(contentWithInfo.isNameSearchAvailable)
        val squatMatches = contentWithInfo.sessions(ArchiveSessionFilter(exerciseNameQuery = "深蹲"))
        assertEquals(2, squatMatches.size)

        // Trends over archive-only sessions, including assisted direction (e1 = ex-assist, e2 = ex-squat)
        assertEquals(Comparison.LoadDirection.decreaseIsImprovement, contentWithInfo.loadDirection("e1"))
        assertEquals(Comparison.LoadDirection.increaseIsImprovement, contentWithInfo.loadDirection("e2"))
        val trends = ArchiveViewerPresentation.trendsContent(
            contentWithInfo,
            ArchiveDisplayConverter(ArchiveDisplaySettings.DEFAULTS),
            selectedKey = "e2",
            metric = TrendMetric.weight,
            zone = zone,
        )
        assertEquals("杠铃深蹲", trends.exerciseName)
        assertEquals(listOf(TrendMetric.weight, TrendMetric.reps, TrendMetric.volume), trends.metrics)
        assertTrue(trends.bests.isNotEmpty())

        // Minimal archive with only displayName excludes trainingRecords, bodyData, trends, summaries, exerciseInfo
        val minimal = ArchiveReadContent(sampleSnapshot(onlyDisplayName = true))
        assertFalse(minimal.hasTrainingRecords)
        assertFalse(minimal.hasBodyData)
        assertFalse(minimal.isTrendsAvailable)
        assertFalse(minimal.hasExerciseInfo)
        assertEquals(
            ArchiveModuleError.MODULE_NOT_INCLUDED,
            assertThrows(ArchiveModuleException::class.java) { minimal.sessions() }.error,
        )
        assertEquals(
            ArchiveModuleError.MODULE_NOT_INCLUDED,
            assertThrows(ArchiveModuleException::class.java) { minimal.bodyMetrics() }.error,
        )
        assertEquals(
            ArchiveModuleError.MODULE_NOT_INCLUDED,
            assertThrows(ArchiveModuleException::class.java) { minimal.trendExercises() }.error,
        )
    }

    @Test
    fun licenseDisplayNameKeepsVersionWithNonBreakingCharacters() {
        val formatted = ArchiveViewerPresentation.licenseDisplayName("CC-BY-SA-3.0 / CC-BY-SA-4.0 / CC-BY-SA-3.0")
        assertEquals("CC\u2011BY\u2011SA\u00A03.0 / CC\u2011BY\u2011SA\u00A04.0", formatted)
    }

    private fun sampleSnapshot(
        includeExerciseInfo: Boolean = true,
        onlyDisplayName: Boolean = false,
    ): ArchiveSnapshot {
        val snapshotAt = Instant.parse("2026-09-25T10:30:00Z")
        val source = ArchiveSource(
            student = ArchiveStudent("虚构学员", "male"),
            sessions = listOf(
                ArchiveSession(
                    completedAtUTC = Instant.parse("2026-08-20T09:00:00Z"),
                    localDate = "2026-08-20",
                    durationMinutes = 40,
                    trainingFocus = listOf("chest"),
                    summary = "虚构早先总结",
                    sections = listOf(
                        ArchiveSection(
                            name = null,
                            exercises = listOf(
                                ArchiveExercise(
                                    identity = "ex-assist",
                                    kind = "custom",
                                    isAssisted = true,
                                    name = "虚构辅助引体",
                                    catalog = null,
                                    recordMode = "weightReps",
                                    sets = listOf(ArchiveSet("kilograms", "none", weightValue = "30", repetitionCount = "10")),
                                ),
                            ),
                        ),
                    ),
                ),
                ArchiveSession(
                    completedAtUTC = Instant.parse("2026-09-20T09:00:00Z"),
                    localDate = "2026-09-20",
                    durationMinutes = 50,
                    trainingFocus = listOf("thighs"),
                    summary = null,
                    sections = listOf(
                        ArchiveSection(
                            name = null,
                            exercises = listOf(
                                ArchiveExercise(
                                    identity = "ex-squat",
                                    kind = "builtIn",
                                    isAssisted = false,
                                    name = "杠铃深蹲",
                                    catalog = ArchiveCatalog(
                                        primaryMuscles = listOf("大腿"),
                                        secondaryMuscles = listOf("臀", "核心"),
                                        equipment = "杠铃",
                                        sourceName = "wger.de",
                                        licenseName = "CC-BY-SA-3.0",
                                        licenseText = "Creative Commons Attribution-ShareAlike 3.0 Unported.",
                                    ),
                                    recordMode = "weightReps",
                                    sets = listOf(ArchiveSet("kilograms", "none", weightValue = "80", repetitionCount = "8")),
                                ),
                            ),
                        ),
                    ),
                ),
                ArchiveSession(
                    completedAtUTC = Instant.parse("2026-09-25T09:00:00Z"),
                    localDate = "2026-09-25",
                    durationMinutes = 58,
                    trainingFocus = listOf("thighs", "glutes"),
                    summary = "虚构课后总结",
                    sections = listOf(
                        ArchiveSection(
                            name = null,
                            exercises = listOf(
                                ArchiveExercise(
                                    identity = "ex-squat",
                                    kind = "builtIn",
                                    isAssisted = false,
                                    name = "杠铃深蹲",
                                    catalog = ArchiveCatalog(
                                        primaryMuscles = listOf("大腿"),
                                        secondaryMuscles = listOf("臀", "核心"),
                                        equipment = "杠铃",
                                        sourceName = "wger.de",
                                        licenseName = "CC-BY-SA-3.0",
                                        licenseText = "Creative Commons Attribution-ShareAlike 3.0 Unported.",
                                    ),
                                    recordMode = "weightReps",
                                    sets = listOf(ArchiveSet("kilograms", "none", weightValue = "90", repetitionCount = "8")),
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
                    measurements = listOf(
                        ArchiveMeasurement("2026-09-18", "69.0", "kg"),
                        ArchiveMeasurement("2026-09-25", "68.5", "kg"),
                    ),
                ),
                ArchiveMetric(
                    identity = BuiltInBodyMetric.bodyFatPercent.id.toString(),
                    kind = BuiltInBodyMetric.bodyFatPercent.name,
                    name = null,
                    unit = null,
                    measurements = listOf(ArchiveMeasurement("2026-09-25", "18.2", "%")),
                ),
                ArchiveMetric(
                    identity = "custom-shoulder",
                    kind = "custom",
                    name = "肩宽",
                    unit = "厘米",
                    measurements = listOf(ArchiveMeasurement("2026-09-25", "42.5", "厘米")),
                ),
            ),
        )
        val modules = if (onlyDisplayName) {
            setOf(ArchiveModule.displayName)
        } else {
            buildSet {
                add(ArchiveModule.displayName)
                add(ArchiveModule.trainingRecords)
                add(ArchiveModule.trends)
                add(ArchiveModule.summaries)
                add(ArchiveModule.bodyData)
                if (includeExerciseInfo) add(ArchiveModule.exerciseInfo)
            }
        }
        val frames = ArchiveProjection.frames(
            source = source,
            selection = ArchiveSelection(selected = modules),
            identity = ArchiveIdentity(
                UUID.fromString("11111111-1111-4111-8111-111111111111"),
                UUID.fromString("22222222-2222-4222-8222-222222222222"),
            ),
            now = snapshotAt,
        )
        return ArchiveSnapshot.fromFrames(frames)
    }
}
