// fictional-data: exercise catalog fixtures and synthetic exercise/session records only.
package com.ignacioli.finecoach

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.progress.Comparison
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver
import com.ignacioli.finecoach.core.reporting.ShareReportPolicy
import com.ignacioli.finecoach.core.reporting.ShareReportSelection
import com.ignacioli.finecoach.features.exercises.ExerciseUiState
import com.ignacioli.finecoach.features.trends.TrendMetric
import com.ignacioli.finecoach.features.trends.TrendsPresentation
import com.ignacioli.finecoach.storage.FineCoachDatabase
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import com.ignacioli.finecoach.storage.repository.ExerciseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExerciseLocalizationTests {
    private lateinit var context: Context
    private lateinit var database: FineCoachDatabase
    private lateinit var loader: ExerciseCatalogLoader
    private lateinit var repository: ExerciseRepository
    private val now = Instant.parse("2026-12-08T10:00:00Z")
    private val clock = AppClock { now }
    private val zh = Locale.SIMPLIFIED_CHINESE
    private val en = Locale.US

    @Before
    fun prepare() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        loader = ExerciseCatalogLoader(context.assets)
        database = FineCoachDatabaseFactory.create(context)
        repository = ExerciseRepository(database, loader, clock)
    }

    @After
    fun cleanUp() = runBlocking {
        withContext(Dispatchers.IO) { database.close() }
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        Unit
    }

    private fun <T> ok(result: ApplicationResult<T>): T {
        assertTrue("Expected success, got $result", result is ApplicationResult.Success)
        return (result as ApplicationResult.Success).value
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun catalogLocalizationsMatchProvenanceAndIosAssetByteForByte() {
        val provBytes = context.assets.open(ExerciseCatalogLoader.CATALOG_PATH).use { it.readBytes() }
        val locBytes = context.assets.open(ExerciseCatalogLoader.LOCALIZATIONS_PATH).use { it.readBytes() }
        val provRoot = JSONObject(provBytes.decodeToString())
        val locRoot = JSONObject(locBytes.decodeToString())

        assertEquals(provRoot.getString("metadataVersion"), locRoot.getString("metadataVersion"))

        val loaded = loader.load(now)
        assertEquals(542, loaded.records.size)
        assertEquals(542, loaded.metadata.size)

        val retired = loaded.records.filter { it.isRetired }
        val active = loaded.records.filter { !it.isRetired }
        assertEquals(1, retired.size)
        assertEquals(541, active.size)

        val retiredEnglish = loaded.metadata.getValue(retired.single().exerciseID).englishName
        assertTrue("Retired exercise must have non-empty English name", retiredEnglish.isNotBlank())

        val activeEnglishLower = active.map {
            loaded.metadata.getValue(it.exerciseID).englishName.trim().lowercase(Locale.ROOT)
        }.toSet()
        assertEquals(541, activeEnglishLower.size)

        val entries = locRoot.getJSONArray("entries")
        assertEquals(542, entries.length())
        val jsonIDs = (0 until entries.length()).map { StableExerciseID.parse(entries.getJSONObject(it).getString("id")) }.toSet()
        assertEquals(loaded.records.map { it.exerciseID }.toSet(), jsonIDs)

        val appDir = File(requireNotNull(System.getProperty("finecoach.storageProjectDirectory")))
        val iosLocFile = File(appDir, "../../ios/FineCoachApp/Resources/ExerciseCatalog/exercise-localizations.json")
        assertTrue("iOS exercise-localizations.json must exist at ${iosLocFile.path}", iosLocFile.isFile)
        assertEquals(sha256(iosLocFile.readBytes()), sha256(locBytes))

        val incline = loaded.records.first { it.canonicalName == "杠铃上斜卧推" }
        val inclineMeta = loaded.metadata.getValue(incline.exerciseID)
        assertEquals("Barbell Incline Bench Press", inclineMeta.englishName)
        assertEquals("Incline Bench Press - Barbell", inclineMeta.sourceEnglishName)
    }

    @Test
    fun displayNamePriorityPrefersAliasThenBuiltInLocaleThenSnapshot() = runBlocking {
        ok(repository.synchronizeCatalog())
        val bench = ok(repository.search("杠铃平板卧推")).single()
        val custom = ok(
            repository.saveCustom(
                ExerciseRecord(
                    StableExerciseID.parse("fictional-custom-priority"),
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
        val state = ExerciseUiState(
            ExerciseUseCases(repository, clock, SequentialIDGenerator()),
            repository,
        )
        state.search("")

        assertEquals("杠铃平板卧推", state.displayName(bench, zh))
        assertEquals("Barbell Bench Press", state.displayName(bench, en))
        assertEquals("Barbell Bench Press", state.selection(bench, en).name)
        assertEquals("虚构自定义动作", state.displayName(custom, en))

        ok(repository.updatePreference(UpdateExercisePreferenceCommand(bench.exerciseID, "My Bench Alias", false, false, false, null)))
        ok(repository.updatePreference(UpdateExercisePreferenceCommand(custom.exerciseID, "Custom Alias", false, false, false, null)))
        state.search("")
        assertEquals("My Bench Alias", state.displayName(bench, zh))
        assertEquals("My Bench Alias", state.displayName(bench, en))
        assertEquals("Custom Alias", state.displayName(custom, zh))
        assertEquals("Custom Alias", state.displayName(custom, en))

        val sessionOnlyID = StableExerciseID.parse("fictional-session-only")
        assertEquals(
            "One-Off Squat",
            ExerciseDisplayNameResolver.resolve(
                alias = "Ignored Alias",
                sourceKind = ExerciseSourceKind.sessionOnly,
                sourceID = sessionOnlyID,
                snapshotOrCanonicalName = "One-Off Squat",
                metadata = state.metadata,
                locale = en,
            ),
        )
    }

    @Test
    fun multilingualSearchMatchesEnglishSourceEnglishPinyinPolyphonicFacetsAndNfdDiacritics() = runBlocking {
        ok(repository.synchronizeCatalog())
        val incline = ok(repository.search("杠铃上斜卧推")).single()
        val bench = ok(repository.search("杠铃平板卧推")).single()
        val band = ok(repository.search("弹力带")).first { it.canonicalName.startsWith("弹") }
        val landmine = ok(repository.search("地雷")).first { it.canonicalName.startsWith("地") }

        assertTrue(incline in ok(repository.search("Barbell Incline Bench Press")))
        assertTrue(incline in ok(repository.search("Incline Bench Press - Barbell")))
        assertTrue(bench in ok(repository.search("杠铃平板卧推")))
        assertTrue(bench in ok(repository.search("gang ling ping ban wo tui")))
        assertTrue(bench in ok(repository.search("GLPBWT")))

        assertTrue("弹->tan full pinyin must match", band in ok(repository.search("tan li dai")))
        assertTrue("弹->tan initials must match", band in ok(repository.search("tld")))
        assertTrue("地->di full pinyin must match", landmine in ok(repository.search("di lei")))
        assertTrue("地->di initials must match", landmine in ok(repository.search("dl")))

        assertTrue(bench in ok(repository.search("Chest")))
        assertTrue(bench in ok(repository.search("Barbell")))
        assertTrue(bench in ok(repository.search("胸")))
        assertTrue(bench in ok(repository.search("杠铃")))
        assertTrue(ok(repository.search("Plate-Loaded")).isNotEmpty())
        assertTrue(ok(repository.search("Resistance Band")).isNotEmpty())

        assertTrue("NFD diacritic query must fold to English name", bench in ok(repository.search("Ba\u0301rbell Be\u0302nch")))

        val custom = ok(
            repository.saveCustom(
                ExerciseRecord(
                    StableExerciseID.parse("fictional-nfd-custom"),
                    ExerciseKind.custom,
                    "Café Press",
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
        ok(repository.updatePreference(UpdateExercisePreferenceCommand(bench.exerciseID, "Déjà Press", false, false, false, null)))
        assertTrue(custom in ok(repository.search("cafe")))
        assertTrue(custom in ok(repository.search("Cafe\u0301")))
        assertTrue(bench in ok(repository.search("deja")))
    }

    @Test
    fun englishBuiltInNameConflictsRejectWithoutAddingEnglishClaimsToFcbkTable() = runBlocking {
        ok(repository.synchronizeCatalog())
        val initialClaimsCount = withContext(Dispatchers.IO) { database.t006bExerciseDao().claims().size }
        assertEquals(541, initialClaimsCount)

        val bench = ok(repository.search("杠铃平板卧推")).single()
        val incline = ok(repository.search("杠铃上斜卧推")).single()
        val retired = ok(repository.listCatalog()).single { it.isRetired }
        val retiredEnglish = loader.load(now).metadata.getValue(retired.exerciseID).englishName

        fun assertConflict(result: ApplicationResult<*>) {
            assertTrue("Expected conflict, got $result", result is ApplicationResult.Failure)
            assertEquals(ApplicationErrorCode.conflict, (result as ApplicationResult.Failure).error.code)
        }

        // Custom create colliding with active built-in English name (case, whitespace, NFC variants)
        assertConflict(
            repository.saveCustom(
                ExerciseRecord(
                    StableExerciseID.parse("fictional-conflict-1"),
                    ExerciseKind.custom,
                    "  barbell bench press  ",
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
        assertConflict(
            repository.saveCustom(
                ExerciseRecord(
                    StableExerciseID.parse("fictional-conflict-2"),
                    ExerciseKind.custom,
                    "BARBELL INCLINE BENCH PRESS",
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

        // Custom rename colliding with active built-in English name
        val custom = ok(
            repository.saveCustom(
                ExerciseRecord(
                    StableExerciseID.parse("fictional-custom-rename"),
                    ExerciseKind.custom,
                    "Fictional Unique Move",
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
        assertConflict(repository.saveCustom(custom.copy(canonicalName = "Barbell Bench Press")))

        // Session-only claim colliding with active built-in English name
        assertConflict(
            repository.renameClaim(
                StableExerciseID.parse("fictional-session-conflict"),
                "barbell bench press",
                ExerciseClaimScope.currentSession,
            ),
        )

        // Alias colliding with ANOTHER active built-in English name conflicts; own English name is allowed
        assertConflict(
            repository.updatePreference(
                UpdateExercisePreferenceCommand(bench.exerciseID, "Barbell Incline Bench Press", false, false, false, null),
            ),
        )
        assertConflict(
            repository.updatePreference(
                UpdateExercisePreferenceCommand(custom.exerciseID, "Barbell Bench Press", false, false, false, null),
            ),
        )
        val selfAlias = ok(
            repository.updatePreference(
                UpdateExercisePreferenceCommand(bench.exerciseID, "Barbell Bench Press", false, false, false, null),
            ),
        )
        assertEquals("Barbell Bench Press", selfAlias.alias)

        // Retired built-in English name does not block custom exercise creation
        val usingRetiredEnglish = ok(
            repository.saveCustom(
                ExerciseRecord(
                    StableExerciseID.parse("fictional-retired-english-ok"),
                    ExerciseKind.custom,
                    retiredEnglish,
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
        assertEquals(retiredEnglish, usingRetiredEnglish.canonicalName)

        // Only the 2 active custom exercises were added to ExerciseNameClaim; no English built-in claims written.
        val finalClaimsCount = withContext(Dispatchers.IO) { database.t006bExerciseDao().claims().size }
        assertEquals(initialClaimsCount + 2, finalClaimsCount)
        assertNull(
            withContext(Dispatchers.IO) { database.s1Dao().findExerciseNameClaim("Barbell Bench Press") },
        )
        assertEquals(incline.exerciseID.value, withContext(Dispatchers.IO) {
            database.s1Dao().findExerciseNameClaim(incline.canonicalName)?.ownerID
        })
    }

    @Test
    fun dynamicSourceIdResolutionTranslatesSavedChineseSnapshotsAndRespectsAliasAcrossModules() = runBlocking {
        val loaded = loader.load(now)
        val bench = loaded.records.first { it.canonicalName == "杠铃平板卧推" }
        val squat = loaded.records.first { it.canonicalName == "杠铃深蹲" }
        val studentID = StudentID.parse(UUID.nameUUIDFromBytes("student-loc".toByteArray()).toString())
        val sid1 = SessionID.parse(UUID.nameUUIDFromBytes("session-loc-1".toByteArray()).toString())
        val sid2 = SessionID.parse(UUID.nameUUIDFromBytes("session-loc-2".toByteArray()).toString())
        val eid1 = SessionExerciseID.parse(UUID.nameUUIDFromBytes("se-loc-1".toByteArray()).toString())
        val eid2 = SessionExerciseID.parse(UUID.nameUUIDFromBytes("se-loc-2".toByteArray()).toString())
        val eid3 = SessionExerciseID.parse(UUID.nameUUIDFromBytes("se-loc-3".toByteArray()).toString())

        fun makeSet(eid: SessionExerciseID, weight: String, at: Instant) = TrainingSet.makeDraft(
            TrainingSetID.fromUUID(UUID.nameUUIDFromBytes("${eid.value}-$weight".toByteArray())),
            eid,
            0u,
            TrainingSetInput(RecordMode.weightReps, weightValue = weight, repetitionCount = "8", unit = MeasurementUnit.kilograms),
            at,
        ).confirmed(at)

        val s1Time = now.minusSeconds(86400)
        val s1 = CompletedSession(
            sid1,
            studentID,
            NormalizedName.parse("Alex Coach"),
            s1Time.minusSeconds(1800),
            s1Time,
            setOf(BodyPart.chest),
            SessionNotes(null, null, emptyMap()),
            listOf(
                SessionExercise(
                    eid1,
                    sid1,
                    0u,
                    ExerciseSourceKind.builtIn,
                    bench.exerciseID,
                    NormalizedName.parse("杠铃平板卧推"),
                    RecordMode.weightReps,
                    null,
                    sets = listOf(makeSet(eid1, "80", s1Time)),
                ),
            ),
            SessionStatistics(1, DecimalValue.parse("1800"), DecimalValue.parse("640")),
            1uL,
        )
        val s2 = CompletedSession(
            sid2,
            studentID,
            NormalizedName.parse("Alex Coach"),
            now.minusSeconds(1800),
            now,
            setOf(BodyPart.chest),
            SessionNotes(null, null, emptyMap()),
            listOf(
                SessionExercise(
                    eid2,
                    sid2,
                    0u,
                    ExerciseSourceKind.builtIn,
                    bench.exerciseID,
                    NormalizedName.parse("杠铃平板卧推"),
                    RecordMode.weightReps,
                    null,
                    sets = listOf(makeSet(eid2, "90", now)),
                ),
                SessionExercise(
                    eid3,
                    sid2,
                    1u,
                    ExerciseSourceKind.builtIn,
                    squat.exerciseID,
                    NormalizedName.parse("杠铃深蹲"),
                    RecordMode.weightReps,
                    null,
                    sets = listOf(makeSet(eid3, "100", now)),
                ),
            ),
            SessionStatistics(2, DecimalValue.parse("1800"), DecimalValue.parse("1520")),
            1uL,
        )

        val gains = SessionGains.evaluate(s2, listOf(s1), ZoneOffset.UTC)
        val emptyPrefs = emptyMap<StableExerciseID, ExercisePreferenceRecord>()

        // No alias: Chinese snapshot translates to English in en-rUS and stays Chinese in zh-rCN
        val enDto = ShareReportPolicy.makeDTO(s2, ShareReportSelection(personalBests = true, gains = true), gains, loaded.metadata, en, emptyPrefs)
        assertEquals(listOf("Barbell Bench Press", "Barbell Squat"), enDto.exercises.map { it.displayName })
        assertEquals(listOf("Barbell Bench Press"), enDto.personalBests.map { it.displayName })
        assertEquals(listOf("Barbell Bench Press"), enDto.gainRows.map { it.displayName })

        val zhDto = ShareReportPolicy.makeDTO(s2, ShareReportSelection(personalBests = true, gains = true), gains, loaded.metadata, zh, emptyPrefs)
        assertEquals(listOf("杠铃平板卧推", "杠铃深蹲"), zhDto.exercises.map { it.displayName })

        val enTrends = TrendsPresentation.content(listOf(s1, s2), emptySet(), ZoneOffset.UTC, bench.exerciseID, TrendMetric.weight, en, null, loaded.metadata, emptyPrefs)
        assertEquals("Barbell Bench Press", enTrends.exerciseName)
        assertEquals(listOf("Barbell Bench Press", "Barbell Squat"), enTrends.options.map { it.name })

        // Comparison resolves English names and matches same sourceID even across zh/en snapshots
        val comparedEn = Comparison.compareSessions(s1, s2) { ex ->
            ExerciseDisplayNameResolver.resolve(ex.sourceKind, ex.sourceID, ex.displayNameSnapshot.value, loaded.metadata, emptyPrefs, en)
        } as Comparison.SessionComparisonResult.Compatible
        assertEquals(emptyList<String>(), comparedEn.detail.exercisesOnlyInA)
        assertEquals(listOf("Barbell Squat"), comparedEn.detail.exercisesOnlyInB)

        // Reverse: English snapshot resolves back to Chinese canonicalName under zh-rCN; historical Chinese snapshot is preserved
        val hipAbduction = loaded.records.first { it.canonicalName == "器械髋外展" }
        val hipAbductionEnglish = loaded.metadata.getValue(hipAbduction.exerciseID).englishName
        assertEquals(
            "杠铃平板卧推",
            ExerciseDisplayNameResolver.resolve(
                ExerciseSourceKind.builtIn,
                bench.exerciseID,
                "Barbell Bench Press",
                loaded.metadata,
                emptyPrefs,
                zh,
            ),
        )
        assertEquals(
            "器械髋外展",
            ExerciseDisplayNameResolver.resolve(
                ExerciseSourceKind.builtIn,
                hipAbduction.exerciseID,
                hipAbductionEnglish,
                loaded.metadata,
                emptyPrefs,
                zh,
            ),
        )
        assertEquals(
            "髋外展",
            ExerciseDisplayNameResolver.resolve(
                ExerciseSourceKind.builtIn,
                hipAbduction.exerciseID,
                "髋外展",
                loaded.metadata,
                emptyPrefs,
                zh,
            ),
        )
        assertEquals(
            hipAbductionEnglish,
            ExerciseDisplayNameResolver.resolve(
                ExerciseSourceKind.builtIn,
                hipAbduction.exerciseID,
                "髋外展",
                loaded.metadata,
                emptyPrefs,
                en,
            ),
        )

        // Alias overrides both English and Chinese built-in names
        val prefs = mapOf(
            bench.exerciseID to ExercisePreferenceRecord(bench.exerciseID, "Coach Flat Bench", false, false, false, null),
        )
        val aliasEnDto = ShareReportPolicy.makeDTO(s2, ShareReportSelection(personalBests = true, gains = true), gains, loaded.metadata, en, prefs)
        assertEquals("Coach Flat Bench", aliasEnDto.exercises.first().displayName)
        assertEquals("Coach Flat Bench", aliasEnDto.gainRows.first().displayName)
        val aliasZhDto = ShareReportPolicy.makeDTO(s2, ShareReportSelection(personalBests = true, gains = true), gains, loaded.metadata, zh, prefs)
        assertEquals("Coach Flat Bench", aliasZhDto.exercises.first().displayName)
        val aliasTrends = TrendsPresentation.content(listOf(s1, s2), emptySet(), ZoneOffset.UTC, bench.exerciseID, TrendMetric.weight, en, null, loaded.metadata, prefs)
        assertEquals("Coach Flat Bench", aliasTrends.exerciseName)
    }
}
