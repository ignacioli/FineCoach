// fictional-data: synthetic i18n foundation unit tests for taxonomy, catalog, duration, and formatting.
package com.ignacioli.finecoach

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.ExerciseCatalogLoader
import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.application.ExerciseRecord
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.domain.common.CoursePackageStatus
import com.ignacioli.finecoach.core.domain.common.CreditReasonKind
import com.ignacioli.finecoach.core.domain.common.EquipmentClass
import com.ignacioli.finecoach.core.domain.common.ExerciseKind
import com.ignacioli.finecoach.core.domain.common.ExerciseLifecycle
import com.ignacioli.finecoach.core.domain.common.MeasurementUnit
import com.ignacioli.finecoach.core.domain.common.RecordMode
import com.ignacioli.finecoach.core.domain.common.SessionExerciseID
import com.ignacioli.finecoach.core.domain.common.SetSide
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.common.StudentSex
import com.ignacioli.finecoach.core.domain.common.TrainingSetID
import com.ignacioli.finecoach.core.domain.student.StudentDomainError
import com.ignacioli.finecoach.core.domain.training.DomainError
import com.ignacioli.finecoach.core.domain.training.DurationTextParser
import com.ignacioli.finecoach.core.domain.training.TrainingSet
import com.ignacioli.finecoach.core.domain.training.TrainingSetInput
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import com.ignacioli.finecoach.core.presentation.LocalizedErrorMapper
import com.ignacioli.finecoach.designsystem.FcEquipmentIcon
import com.ignacioli.finecoach.features.exercises.ExerciseBrowse
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class I18nFoundationTests {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val now: Instant = Instant.parse("2026-09-25T10:30:00Z")
    private val zh: Locale = Locale.SIMPLIFIED_CHINESE
    private val en: Locale = Locale.US

    @Test
    fun appLocaleIdentifiesSimplifiedChineseAndFallsBackToEnglish() {
        assertTrue(AppLocale.isSimplifiedChinese(Locale.SIMPLIFIED_CHINESE))
        assertTrue(AppLocale.isSimplifiedChinese(Locale.forLanguageTag("zh-Hans")))
        assertTrue(AppLocale.isSimplifiedChinese(Locale.forLanguageTag("zh-Hans-SG")))
        assertTrue(AppLocale.isSimplifiedChinese(Locale.forLanguageTag("zh-Hans-HK")))
        assertTrue(AppLocale.isSimplifiedChinese(Locale("zh", "SG")))
        assertTrue(AppLocale.isSimplifiedChinese(Locale("zh")))

        assertFalse(AppLocale.isSimplifiedChinese(Locale.TRADITIONAL_CHINESE))
        assertFalse(AppLocale.isSimplifiedChinese(Locale.forLanguageTag("zh-Hant")))
        assertFalse(AppLocale.isSimplifiedChinese(Locale.forLanguageTag("zh-Hant-TW")))
        assertFalse(AppLocale.isSimplifiedChinese(Locale("zh", "HK")))
        assertFalse(AppLocale.isSimplifiedChinese(Locale("zh", "MO")))
        assertFalse(AppLocale.isSimplifiedChinese(Locale.US))
        assertFalse(AppLocale.isSimplifiedChinese(Locale.FRANCE))
        assertFalse(AppLocale.isSimplifiedChinese(Locale.JAPAN))
    }

    @Test
    fun allSevenBuiltInEnumsSupportBilingualDisplayAndBidirectionalParsing() {
        assertEquals(8, BodyPart.entries.size)
        assertEquals(
            listOf("Chest", "Shoulders", "Back", "Thighs", "Calves", "Arms", "Glutes", "Core"),
            BodyPart.entries.map { it.displayName(en) },
        )
        assertEquals(
            listOf("胸", "肩", "背", "大腿", "小腿", "臂", "臀", "核心"),
            BodyPart.entries.map { it.displayName(zh) },
        )
        BodyPart.entries.forEach { part ->
            assertEquals(part, BodyPart.fromLabel(part.zhLabel))
            assertEquals(part, BodyPart.fromLabel(part.enLabel))
            assertEquals(part, BodyPart.fromLabel(part.enLabel.lowercase(Locale.ROOT)))
            assertEquals(part, BodyPart.fromLabel(part.wireValue))
            assertEquals(part.enLabel, part.displayName(Locale.FRANCE))
        }
        assertNull(BodyPart.fromLabel(null))
        assertNull(BodyPart.fromLabel("   "))
        assertNull(BodyPart.fromLabel("unknown"))

        assertEquals(13, EquipmentClass.entries.size)
        assertEquals(
            listOf(
                "Barbell",
                "Dumbbell",
                "Machine",
                "Smith Machine",
                "Cable",
                "Hack Squat",
                "Kettlebell",
                "Bodyweight",
                "Plate-Loaded",
                "Resistance Band",
                "Suspension",
                "Pull-Up Bar",
                "Other",
            ),
            EquipmentClass.entries.map { it.displayName(en) },
        )
        EquipmentClass.entries.forEach { eq ->
            assertEquals(eq, EquipmentClass.fromLabel(eq.zhLabel))
            assertEquals(eq, EquipmentClass.fromLabel(eq.enLabel))
            assertEquals(eq, EquipmentClass.fromLabel(eq.wireValue))
        }
        assertNull(EquipmentClass.fromLabel("nonexistent"))

        assertEquals(8, BuiltInBodyMetric.entries.size)
        assertEquals(
            listOf("Height", "Weight", "Body Fat %", "Chest", "Waist", "Hips", "Upper Arm", "Thigh"),
            BuiltInBodyMetric.entries.map { it.displayName(en) },
        )
        assertEquals(
            listOf("身高", "体重", "体脂率", "胸围", "腰围", "臀围", "上臂围", "大腿围"),
            BuiltInBodyMetric.entries.map { it.displayName(zh) },
        )
        BuiltInBodyMetric.entries.forEach { metric ->
            assertEquals(metric, BuiltInBodyMetric.fromLabel(metric.zhLabel))
            assertEquals(metric, BuiltInBodyMetric.fromLabel(metric.enLabel))
            assertEquals(metric, BuiltInBodyMetric.fromLabel(metric.wireValue))
            assertEquals(metric, BuiltInBodyMetric.fromLabel(metric.id.toString()))
        }

        assertEquals(4, RecordMode.entries.size)
        assertEquals(listOf("Weight × Reps", "Reps", "Duration", "Cardio"), RecordMode.entries.map { it.displayName(en) })
        RecordMode.entries.forEach { mode ->
            assertEquals(mode, RecordMode.fromLabel(mode.zhLabel))
            assertEquals(mode, RecordMode.fromLabel(mode.enLabel))
            assertEquals(mode, RecordMode.fromLabel(mode.wireValue))
        }

        assertEquals(4, StudentSex.entries.size)
        assertEquals(listOf("Male", "Female", "Other", "Not set"), StudentSex.entries.map { it.displayName(en) })
        StudentSex.entries.forEach { sex ->
            assertEquals(sex, StudentSex.fromLabel(sex.zhLabel))
            assertEquals(sex, StudentSex.fromLabel(sex.enLabel))
            assertEquals(sex, StudentSex.fromLabel(sex.wireValue))
        }

        assertEquals(2, CoursePackageStatus.entries.size)
        assertEquals(listOf("Active", "Ended"), CoursePackageStatus.entries.map { it.displayName(en) })
        CoursePackageStatus.entries.forEach { status ->
            assertEquals(status, CoursePackageStatus.fromLabel(status.zhLabel))
            assertEquals(status, CoursePackageStatus.fromLabel(status.enLabel))
            assertEquals(status, CoursePackageStatus.fromLabel(status.wireValue))
        }

        assertEquals(5, CreditReasonKind.entries.size)
        assertEquals(
            listOf("Session completed", "Missed appointment", "Ad-hoc session", "Manual adjustment", "Session reopened"),
            CreditReasonKind.entries.map { it.displayName(en) },
        )
        CreditReasonKind.entries.forEach { kind ->
            assertEquals(kind, CreditReasonKind.fromLabel(kind.zhLabel))
            assertEquals(kind, CreditReasonKind.fromLabel(kind.enLabel))
            assertEquals(kind, CreditReasonKind.fromLabel(kind.wireValue))
        }
    }

    @Test
    fun durationTextParserHandlesBilingualInputsRejectsMixedAndFormatsByLocale() {
        assertEquals("330", DurationTextParser.parseSeconds("5 分 30 秒"))
        assertEquals("330", DurationTextParser.parseSeconds("5m 30s"))
        assertEquals("330", DurationTextParser.parseSeconds("5m30s"))
        assertEquals("300", DurationTextParser.parseSeconds("5 分"))
        assertEquals("300", DurationTextParser.parseSeconds("5m"))
        assertEquals("30", DurationTextParser.parseSeconds("30 秒"))
        assertEquals("30", DurationTextParser.parseSeconds("30s"))
        assertEquals("45", DurationTextParser.parseSeconds("45"))
        assertEquals("12.5", DurationTextParser.parseSeconds("12.5"))

        listOf("5分30s", "5m30秒", "5 分 30 s", "5m 30 秒", "", "   ", "abc").forEach { invalid ->
            assertNull("Expected null for $invalid", DurationTextParser.parseSeconds(invalid))
        }

        assertEquals("4320", DurationTextParser.parseSessionDurationSeconds("1 小时 12 分"))
        assertEquals("4320", DurationTextParser.parseSessionDurationSeconds("1h 12m"))
        assertEquals("4320", DurationTextParser.parseSessionDurationSeconds("1h12m"))
        assertEquals("7200", DurationTextParser.parseSessionDurationSeconds("2 小时"))
        assertEquals("7200", DurationTextParser.parseSessionDurationSeconds("2h"))
        assertEquals("3300", DurationTextParser.parseSessionDurationSeconds("55 分"))
        assertEquals("3300", DurationTextParser.parseSessionDurationSeconds("55 分钟"))
        assertEquals("3300", DurationTextParser.parseSessionDurationSeconds("55m"))
        assertEquals("4500", DurationTextParser.parseSessionDurationSeconds("75"))

        listOf("1小时12m", "1h12分", "1 小时 12 m", "1h 12 分", "", "abc").forEach { invalid ->
            assertNull("Expected null for $invalid", DurationTextParser.parseSessionDurationSeconds(invalid))
        }

        assertEquals("5 分 30 秒", DurationTextParser.formatForEditing("330", zh))
        assertEquals("5 分", DurationTextParser.formatForEditing("300", zh))
        assertEquals("30 秒", DurationTextParser.formatForEditing("30", zh))
        assertEquals("5m 30s", DurationTextParser.formatForEditing("330", en))
        assertEquals("5m", DurationTextParser.formatForEditing("300", en))
        assertEquals("30s", DurationTextParser.formatForEditing("30", en))
        assertEquals("5m 30s", DurationTextParser.formatForEditing("330", Locale.FRANCE))

        assertEquals("12 小时 5 分", DurationTextParser.formatSessionDurationForEditing("43500", zh))
        assertEquals("2 小时", DurationTextParser.formatSessionDurationForEditing("7200", zh))
        assertEquals("55 分", DurationTextParser.formatSessionDurationForEditing("3300", zh))
        assertEquals("12h 5m", DurationTextParser.formatSessionDurationForEditing("43500", en))
        assertEquals("2h", DurationTextParser.formatSessionDurationForEditing("7200", en))
        assertEquals("55m", DurationTextParser.formatSessionDurationForEditing("3300", en))
    }

    @Test
    fun exerciseCatalogLoaderValidatesAndPopulatesEnglishLocalizationsFailClosed() {
        val loaded = ExerciseCatalogLoader(context.assets).load(now)
        assertEquals(542, loaded.records.size)
        assertEquals(542, loaded.metadata.size)

        val activeRecords = loaded.records.filter { !it.isRetired }
        assertEquals(541, activeRecords.size)
        val activeEnglishLower = activeRecords.map { loaded.metadata.getValue(it.exerciseID).englishName.trim().lowercase(Locale.ROOT) }.toSet()
        assertEquals(541, activeEnglishLower.size)

        loaded.records.forEach { record ->
            val meta = loaded.metadata.getValue(record.exerciseID)
            assertTrue(meta.englishName.isNotBlank())
            assertEquals(record.canonicalName, meta.localizedName(record.canonicalName, zh))
            assertEquals(meta.englishName, meta.localizedName(record.canonicalName, en))
        }

        val provText = context.assets.open(ExerciseCatalogLoader.CATALOG_PATH).bufferedReader().use { it.readText() }
        val locText = context.assets.open(ExerciseCatalogLoader.LOCALIZATIONS_PATH).bufferedReader().use { it.readText() }

        val badCases = listOf<(JSONObject) -> Unit>(
            { it.put("metadataVersion", "m1a.wrong.version") },
            { it.getJSONArray("entries").remove(0) },
            {
                val entries = it.getJSONArray("entries")
                entries.getJSONObject(1).put("id", entries.getJSONObject(0).getString("id"))
            },
            { it.getJSONArray("entries").getJSONObject(0).put("en", "   ") },
            { it.getJSONArray("entries").getJSONObject(0).put("en", " Untrimmed") },
            { it.getJSONArray("entries").getJSONObject(0).put("en", "Cafe\u0301") },
            {
                val entries = it.getJSONArray("entries")
                entries.getJSONObject(1).put("en", entries.getJSONObject(0).getString("en").lowercase(Locale.ROOT))
            },
        )
        badCases.forEach { mutate ->
            val badLoc = JSONObject(locText)
            mutate(badLoc)
            assertThrows(IllegalArgumentException::class.java) {
                ExerciseCatalogLoader.decode(provText, now, badLoc.toString())
            }
        }
    }

    @Test
    fun equipmentIconAndExerciseBrowseMatchChineseEnglishAndCanonicalKeys() {
        for (eq in EquipmentClass.entries) {
            for (part in BodyPart.entries) {
                val byEnum = FcEquipmentIcon.iconForKeys(eq, part)
                assertEquals(byEnum, FcEquipmentIcon.icon(eq.zhLabel, part.zhLabel))
                assertEquals(byEnum, FcEquipmentIcon.icon(eq.enLabel, part.enLabel))
                assertEquals(byEnum, FcEquipmentIcon.icon(eq.wireValue, part.wireValue))
            }
        }
        assertEquals(FcEquipmentIcon.plate_loaded, FcEquipmentIcon.icon("Plate-Loaded", "Back"))
        assertEquals(FcEquipmentIcon.pec_deck, FcEquipmentIcon.icon("Machine", "Chest"))
        assertNull(FcEquipmentIcon.icon("Other", "Chest"))

        val squatId = StableExerciseID.parse("00000000-0000-4000-8000-000000000001")
        val benchId = StableExerciseID.parse("00000000-0000-4000-8000-000000000002")
        val squat = ExerciseRecord(
            squatId, ExerciseKind.builtIn, "杠铃深蹲", RecordMode.weightReps, "1", ExerciseLifecycle.active, false, null, now, now
        )
        val bench = ExerciseRecord(
            benchId, ExerciseKind.builtIn, "杠铃卧推", RecordMode.weightReps, "1", ExerciseLifecycle.active, false, null, now, now
        )
        val metadata = mapOf(
            squatId to ExerciseCatalogMetadata("Thighs", "Barbell", listOf("Glutes"), false, "Barbell Squat"),
            benchId to ExerciseCatalogMetadata("胸", "杠铃", listOf("肩"), false, "Barbell Bench Press"),
        )
        val byZh = ExerciseBrowse.sections(listOf(squat, bench), metadata, "胸", "杠铃")
        val byEn = ExerciseBrowse.sections(listOf(squat, bench), metadata, "Chest", "Barbell")
        val byWire = ExerciseBrowse.sections(listOf(squat, bench), metadata, "chest", "barbell")
        val byKeys = ExerciseBrowse.sectionsByKeys(listOf(squat, bench), metadata, BodyPart.chest, EquipmentClass.barbell)
        assertEquals(listOf(bench), byZh.single().entries)
        assertEquals(byZh, byEn)
        assertEquals(byZh, byWire)
        assertEquals(byZh, byKeys)
        assertEquals("Chest", byEn.single().localizedTitle(en))
        assertEquals("胸", byEn.single().localizedTitle(zh))
        assertEquals("Custom", ExerciseBrowse.Section("custom", emptyList()).localizedTitle(en))
        assertEquals("Uncategorized", ExerciseBrowse.Section("uncategorized", emptyList()).localizedTitle(en))
    }

    @Test
    fun trainingSetDisplaySummaryDateFormattingAndErrorMapperSupportBilingualLocales() {
        fun makeSet(input: TrainingSetInput): TrainingSet = TrainingSet.makeDraft(
            TrainingSetID.fromUUID(UUID(0, 1)),
            SessionExerciseID.fromUUID(UUID(0, 2)),
            0u,
            input,
            now,
        )

        val normal = makeSet(TrainingSetInput(RecordMode.weightReps, weightValue = "120", repetitionCount = "8", unit = MeasurementUnit.kilograms))
        assertEquals("120 kg × 8", normal.displaySummary("kg", zh))
        assertEquals("120 kg × 8", normal.displaySummary("kg", en))

        val split = makeSet(TrainingSetInput(RecordMode.weightReps, repetitionCount = "10", unit = MeasurementUnit.kilograms, side = SetSide.bilateral, leftValue = "8", rightValue = "9"))
        assertEquals("左 8 kg / 右 9 kg × 10", split.displaySummary("kg", zh))
        assertEquals("L 8 kg / R 9 kg × 10", split.displaySummary("kg", en))

        val sameEach = makeSet(TrainingSetInput(RecordMode.weightReps, repetitionCount = "10", unit = MeasurementUnit.kilograms, side = SetSide.bilateral, leftValue = "8", rightValue = "8"))
        assertEquals("每侧 8 kg × 10", sameEach.displaySummary("kg", zh))
        assertEquals("8 kg each × 10", sameEach.displaySummary("kg", en))

        val bilateralFallback = makeSet(TrainingSetInput(RecordMode.weightReps, weightValue = "10", repetitionCount = "8", unit = MeasurementUnit.kilograms, side = SetSide.bilateral))
        assertEquals("10 kg（双侧） × 8", bilateralFallback.displaySummary("kg", zh))
        assertEquals("10 kg (bilateral) × 8", bilateralFallback.displaySummary("kg", en))

        val twentyReps = makeSet(TrainingSetInput(RecordMode.reps, repetitionCount = "20", unit = MeasurementUnit.repetitions))
        assertEquals("20 次", twentyReps.displaySummary(locale = zh))
        assertEquals("20 reps", twentyReps.displaySummary(locale = en))

        val oneRep = makeSet(TrainingSetInput(RecordMode.reps, repetitionCount = "1", unit = MeasurementUnit.repetitions))
        assertEquals("1 次", oneRep.displaySummary(locale = zh))
        assertEquals("1 rep", oneRep.displaySummary(locale = en))

        val durationSet = makeSet(TrainingSetInput(RecordMode.duration, durationSeconds = "330", unit = MeasurementUnit.seconds))
        assertEquals("5 分 30 秒", durationSet.displaySummary(locale = zh))
        assertEquals("5m 30s", durationSet.displaySummary(locale = en))

        val cardioSet = makeSet(
            TrainingSetInput(
                RecordMode.cardio,
                durationSeconds = "1200",
                distanceValue = "3.2",
                speedValue = "8.5",
                resistanceValue = "5",
                unit = MeasurementUnit.seconds,
            ),
        )
        assertEquals("20 分 · 3.2 km · 速度 8.5 · 阻力 5", cardioSet.displaySummary(locale = zh))
        assertEquals("20m · 3.2 km · Speed 8.5 · Level 5", cardioSet.displaySummary(locale = en))

        val date = LocalDate.of(2026, 9, 25)
        assertEquals("9月25日 · 周五", LocaleDateFormatting.monthDayWithWeekday(date, zh))
        assertEquals("Sep 25 · Fri", LocaleDateFormatting.monthDayWithWeekday(date, en))
        assertEquals("Sep 25 · Fri", LocaleDateFormatting.monthDayWithWeekday(date, Locale.FRANCE))
        assertEquals("2026年9月25日", LocaleDateFormatting.fullDate(date, zh))
        assertEquals("Sep 25, 2026", LocaleDateFormatting.fullDate(date, en))
        assertEquals("2026年9月", LocaleDateFormatting.yearMonth(YearMonth.of(2026, 9), zh))
        assertEquals("September 2026", LocaleDateFormatting.yearMonth(YearMonth.of(2026, 9), en))
        assertEquals("2026年9月25日 18:30", LocaleDateFormatting.fullDateTime(now, ZoneId.of("Asia/Shanghai"), zh))
        assertEquals("Sep 25, 2026 18:30", LocaleDateFormatting.fullDateTime(now, ZoneId.of("Asia/Shanghai"), en))
        assertEquals(listOf("日", "一", "二", "三", "四", "五", "六"), LocaleDateFormatting.weekdayHeadersSundayFirst(zh))
        assertEquals(listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"), LocaleDateFormatting.weekdayHeadersSundayFirst(en))
        assertEquals("09:05", LocaleDateFormatting.hourMinute(LocalTime.of(9, 5)))

        val cjkRegex = Regex("[\\u4E00-\\u9FFF]")
        DomainError.entries.forEach { error ->
            val zhMsg = LocalizedErrorMapper.message(error, zh)
            val enMsg = LocalizedErrorMapper.message(error, en)
            assertNotNull(zhMsg)
            assertTrue(zhMsg.isNotBlank())
            assertTrue(enMsg.isNotBlank())
            assertFalse("English message for $error contains CJK: $enMsg", cjkRegex.containsMatchIn(enMsg))
        }
        StudentDomainError.entries.forEach { error ->
            val zhMsg = LocalizedErrorMapper.message(error, zh)
            val enMsg = LocalizedErrorMapper.message(error, en)
            assertTrue(zhMsg.isNotBlank())
            assertTrue(enMsg.isNotBlank())
            assertFalse("English message for $error contains CJK: $enMsg", cjkRegex.containsMatchIn(enMsg))
        }
    }
}
