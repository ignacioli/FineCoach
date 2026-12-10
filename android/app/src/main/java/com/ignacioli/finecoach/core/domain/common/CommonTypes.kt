package com.ignacioli.finecoach.core.domain.common

import java.text.Normalizer
import java.util.Locale
import java.util.UUID

private const val MAX_UTF8_BYTES = 64 * 1024
private val CANONICAL_UUID_REGEX = Regex("^[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}$")

private fun canonicalUUID(raw: String): String {
    require(CANONICAL_UUID_REGEX.matches(raw)) { "UUID must be canonical 8-4-4-4-12 format" }
    return UUID.fromString(raw).toString()
}

private fun isUnicodeWhitespace(codePoint: Int): Boolean = when (codePoint) {
    0x0009, // TAB
    0x000A, // LF
    0x000B, // VT
    0x000C, // FF
    0x000D, // CR
    0x0020, // SPACE
    0x0085, // NEL
    0x00A0, // NBSP
    0x1680, // OGHAM SPACE MARK
    0x2028, // LINE SEPARATOR
    0x2029, // PARAGRAPH SEPARATOR
    0x202F, // NARROW NBSP
    0x205F, // MEDIUM MATHEMATICAL SPACE
    0x3000, // IDEOGRAPHIC SPACE
    -> true
    in 0x2000..0x200A -> true // EN QUAD .. HAIR SPACE
    else -> false
}

private fun trimUnicodeWhitespace(raw: String): String {
    var start = 0
    var end = raw.length

    while (start < end) {
        val codePoint = raw.codePointAt(start)
        if (!isUnicodeWhitespace(codePoint)) break
        start += Character.charCount(codePoint)
    }
    while (start < end) {
        val codePoint = raw.codePointBefore(end)
        if (!isUnicodeWhitespace(codePoint)) break
        end -= Character.charCount(codePoint)
    }
    return raw.substring(start, end)
}

private fun utf8ByteCount(value: String): Int = value.toByteArray(Charsets.UTF_8).size

private fun canonicalText(raw: String): String {
    return Normalizer.normalize(trimUnicodeWhitespace(raw), Normalizer.Form.NFC)
}

/** Returns true for Simplified Chinese (`zh-Hans`, `zh-CN`, `zh-SG`, `zh`), false for Traditional Chinese (`zh-Hant`/`TW`/`HK`/`MO`) and all other locales. */
fun isSimplifiedChineseLocale(locale: Locale = Locale.getDefault()): Boolean {
    if (!locale.language.equals("zh", ignoreCase = true)) return false
    if (locale.script.equals("Hant", ignoreCase = true)) return false
    if (locale.script.equals("Hans", ignoreCase = true)) return true
    return locale.country.uppercase(Locale.ROOT) !in setOf("TW", "HK", "MO")
}

internal inline fun <reified T : Enum<T>> findEnumByLabel(
    raw: String?,
    crossinline wireValue: (T) -> String,
    crossinline zhLabel: (T) -> String,
    crossinline enLabel: (T) -> String,
): T? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return enumValues<T>().firstOrNull { entry ->
        trimmed == zhLabel(entry) ||
            trimmed.equals(enLabel(entry), ignoreCase = true) ||
            trimmed.equals(wireValue(entry), ignoreCase = true)
    }
}

@JvmInline
value class StudentID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): StudentID = StudentID(canonicalUUID(raw))
        fun fromUUID(value: UUID): StudentID = StudentID(value.toString())
    }
}

@JvmInline
value class CoursePackageID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): CoursePackageID = CoursePackageID(canonicalUUID(raw))
        fun fromUUID(value: UUID): CoursePackageID = CoursePackageID(value.toString())
    }
}

@JvmInline
value class CreditAdjustmentID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): CreditAdjustmentID = CreditAdjustmentID(canonicalUUID(raw))
        fun fromUUID(value: UUID): CreditAdjustmentID = CreditAdjustmentID(value.toString())
    }
}

@JvmInline
value class SessionID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): SessionID = SessionID(canonicalUUID(raw))
        fun fromUUID(value: UUID): SessionID = SessionID(value.toString())
    }
}

@JvmInline
value class AppointmentID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): AppointmentID = AppointmentID(canonicalUUID(raw))
        fun fromUUID(value: UUID): AppointmentID = AppointmentID(value.toString())
    }
}

@JvmInline
value class TemplateID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): TemplateID = TemplateID(canonicalUUID(raw))
        fun fromUUID(value: UUID): TemplateID = TemplateID(value.toString())
    }
}

@JvmInline
value class SectionID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): SectionID = SectionID(canonicalUUID(raw))
        fun fromUUID(value: UUID): SectionID = SectionID(value.toString())
    }
}

@JvmInline
value class SessionExerciseID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): SessionExerciseID = SessionExerciseID(canonicalUUID(raw))
        fun fromUUID(value: UUID): SessionExerciseID = SessionExerciseID(value.toString())
    }
}

@JvmInline
value class TemplateExerciseID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): TemplateExerciseID = TemplateExerciseID(canonicalUUID(raw))
        fun fromUUID(value: UUID): TemplateExerciseID = TemplateExerciseID(value.toString())
    }
}

@JvmInline
value class TrainingSetID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): TrainingSetID = TrainingSetID(canonicalUUID(raw))
        fun fromUUID(value: UUID): TrainingSetID = TrainingSetID(value.toString())
    }
}

@JvmInline
value class StableExerciseID private constructor(val value: String) {
    companion object {
        fun parse(raw: String): StableExerciseID {
            val canonical = canonicalText(raw)
            require(canonical.isNotBlank()) { "StableExerciseID must be non-blank" }
            require(utf8ByteCount(canonical) <= MAX_UTF8_BYTES) {
                "StableExerciseID exceeds max UTF-8 length"
            }
            return StableExerciseID(canonical)
        }
    }
}

@JvmInline
value class ValidatedText private constructor(val value: String) {
    companion object {
        const val maximumUTF8Bytes: Int = MAX_UTF8_BYTES

        fun parse(raw: String, allowEmpty: Boolean = false): ValidatedText {
            val canonical = canonicalText(raw)
            require(allowEmpty || canonical.isNotEmpty()) { "ValidatedText must not be empty" }
            require(utf8ByteCount(canonical) <= maximumUTF8Bytes) {
                "ValidatedText exceeds max UTF-8 length"
            }
            return ValidatedText(canonical)
        }

        fun required(raw: String): ValidatedText = parse(raw = raw, allowEmpty = false)

        fun optional(raw: String?): ValidatedText? {
            if (raw == null) return null
            val canonical = canonicalText(raw)
            if (canonical.isEmpty()) return null
            require(utf8ByteCount(canonical) <= maximumUTF8Bytes) {
                "ValidatedText exceeds max UTF-8 length"
            }
            return ValidatedText(canonical)
        }
    }

    val isEmpty: Boolean get() = value.isEmpty()
}

@JvmInline
value class NormalizedName private constructor(val value: String) {
    companion object {
        fun parse(raw: String): NormalizedName = NormalizedName(ValidatedText.required(raw).value)
        fun optional(raw: String?): NormalizedName? = ValidatedText.optional(raw)?.let { NormalizedName(it.value) }
    }
}

@JvmInline
value class Revision(val value: ULong) {
    init { require(value > 0uL) { "Revision must be positive" } }

    companion object {
        fun parse(raw: String): Revision = Revision(raw.toULong())
    }
}

@JvmInline
value class SourceEventKey private constructor(val value: String) {
    companion object {
        fun parse(raw: String): SourceEventKey {
            val canonical = raw.trim()
            require(canonical.isNotBlank()) { "SourceEventKey must be non-blank" }
            return SourceEventKey(canonical)
        }
    }
}

enum class StudentSex(
    val wireValue: String,
    val zhLabel: String,
    val enLabel: String,
) {
    male("male", "男", "Male"),
    female("female", "女", "Female"),
    other("other", "其他", "Other"),
    undisclosed("undisclosed", "不填", "Not set");

    fun displayName(locale: Locale = Locale.getDefault()): String =
        if (isSimplifiedChineseLocale(locale)) zhLabel else enLabel

    companion object {
        fun parse(raw: String): StudentSex =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown StudentSex: $raw")

        fun fromLabel(raw: String?): StudentSex? =
            findEnumByLabel(raw, { it.wireValue }, { it.zhLabel }, { it.enLabel })
    }
}

enum class StudentLifecycle(val wireValue: String) {
    active("active"),
    archived("archived");

    companion object {
        fun parse(raw: String): StudentLifecycle =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown StudentLifecycle: $raw")
    }
}

enum class CoursePackageStatus(
    val wireValue: String,
    val zhLabel: String,
    val enLabel: String,
) {
    active("active", "有效", "Active"),
    ended("ended", "已结束", "Ended");

    fun displayName(locale: Locale = Locale.getDefault()): String =
        if (isSimplifiedChineseLocale(locale)) zhLabel else enLabel

    companion object {
        fun parse(raw: String): CoursePackageStatus =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown CoursePackageStatus: $raw")

        fun fromLabel(raw: String?): CoursePackageStatus? =
            findEnumByLabel(raw, { it.wireValue }, { it.zhLabel }, { it.enLabel })
    }
}

enum class CreditDirection(val wireValue: String) {
    debit("debit"),
    credit("credit");

    companion object {
        fun parse(raw: String): CreditDirection =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown CreditDirection: $raw")
    }
}

enum class CreditReasonKind(
    val wireValue: String,
    val zhLabel: String,
    val enLabel: String,
) {
    sessionComplete("sessionComplete", "完成训练", "Session completed"),
    appointmentAbsent("appointmentAbsent", "学员缺席", "Missed appointment"),
    adhocSession("adhocSession", "临时加课", "Ad-hoc session"),
    manualCorrection("manualCorrection", "人工调整", "Manual adjustment"),
    sessionReopen("sessionReopen", "重新打开训练", "Session reopened");

    fun displayName(locale: Locale = Locale.getDefault()): String =
        if (isSimplifiedChineseLocale(locale)) zhLabel else enLabel

    companion object {
        fun parse(raw: String): CreditReasonKind =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown CreditReasonKind: $raw")

        fun fromLabel(raw: String?): CreditReasonKind? =
            findEnumByLabel(raw, { it.wireValue }, { it.zhLabel }, { it.enLabel })
    }
}

enum class SessionState(val wireValue: String) {
    inProgress("inProgress"),
    completed("completed"),
    abandonedEmpty("abandonedEmpty");

    companion object {
        fun parse(raw: String): SessionState =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown SessionState: $raw")
    }
}

enum class ExerciseKind(val wireValue: String) {
    builtIn("builtIn"),
    custom("custom");

    companion object {
        fun parse(raw: String): ExerciseKind =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown ExerciseKind: $raw")
    }
}

enum class ExerciseLifecycle(val wireValue: String) {
    active("active"),
    archived("archived");

    companion object {
        fun parse(raw: String): ExerciseLifecycle =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown ExerciseLifecycle: $raw")
    }
}

enum class ExerciseSourceKind(val wireValue: String) {
    builtIn("builtIn"),
    custom("custom"),
    sessionOnly("sessionOnly");

    companion object {
        fun parse(raw: String): ExerciseSourceKind =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown ExerciseSourceKind: $raw")
    }
}

enum class ExerciseClaimScope(val wireValue: String) {
    activeCatalog("activeCatalog"),
    currentSession("currentSession");

    companion object {
        fun parse(raw: String): ExerciseClaimScope =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown ExerciseClaimScope: $raw")
    }
}

enum class RecordMode(
    val wireValue: String,
    val zhLabel: String,
    val enLabel: String,
) {
    weightReps("weightReps", "重量 × 次数", "Weight × Reps"),
    reps("reps", "次数", "Reps"),
    duration("duration", "时长", "Duration"),
    cardio("cardio", "有氧", "Cardio");

    fun displayName(locale: Locale = Locale.getDefault()): String =
        if (isSimplifiedChineseLocale(locale)) zhLabel else enLabel

    companion object {
        fun parse(raw: String): RecordMode =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown RecordMode: $raw")

        fun fromLabel(raw: String?): RecordMode? =
            findEnumByLabel(raw, { it.wireValue }, { it.zhLabel }, { it.enLabel })
    }
}

enum class MeasurementUnit(val wireValue: String) {
    kilograms("kilograms"),
    pounds("pounds"),
    repetitions("repetitions"),
    seconds("seconds"),
    none("none");

    companion object {
        fun parse(raw: String): MeasurementUnit =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown MeasurementUnit: $raw")
    }
}

enum class SetSide(val wireValue: String) {
    none("none"),
    left("left"),
    right("right"),
    bilateral("bilateral");

    companion object {
        fun parse(raw: String): SetSide =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown SetSide: $raw")
    }
}

enum class SetRecordingState(val wireValue: String) {
    draft("draft"),
    pending("pending"),
    completed("completed");

    companion object {
        fun parse(raw: String): SetRecordingState =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown SetRecordingState: $raw")
    }
}

enum class SessionSectionOwnerKind(val wireValue: String) {
    session("session"),
    template("template");

    companion object {
        fun parse(raw: String): SessionSectionOwnerKind =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown SessionSectionOwnerKind: $raw")
    }
}

enum class BodyPart(
    val wireValue: String,
    val zhLabel: String,
    val enLabel: String,
) {
    chest("chest", "胸", "Chest"),
    shoulders("shoulders", "肩", "Shoulders"),
    back("back", "背", "Back"),
    thighs("thighs", "大腿", "Thighs"),
    calves("calves", "小腿", "Calves"),
    arms("arms", "臂", "Arms"),
    glutes("glutes", "臀", "Glutes"),
    core("core", "核心", "Core");

    fun displayName(locale: Locale = Locale.getDefault()): String =
        if (isSimplifiedChineseLocale(locale)) zhLabel else enLabel

    fun localizedLabel(locale: Locale = Locale.getDefault()): String = displayName(locale)

    companion object {
        fun parse(raw: String): BodyPart =
            entries.firstOrNull { it.wireValue == raw } ?: throw IllegalArgumentException("Unknown BodyPart: $raw")

        fun fromLabel(raw: String?): BodyPart? =
            findEnumByLabel(raw, { it.wireValue }, { it.zhLabel }, { it.enLabel })

        fun fromCatalogLabel(raw: String?): BodyPart? = fromLabel(raw)
    }
}

enum class EquipmentClass(
    val wireValue: String,
    val zhLabel: String,
    val enLabel: String,
) {
    barbell("barbell", "杠铃", "Barbell"),
    dumbbell("dumbbell", "哑铃", "Dumbbell"),
    machine("machine", "固定器械", "Machine"),
    smithMachine("smithMachine", "史密斯机", "Smith Machine"),
    cable("cable", "绳索", "Cable"),
    hackSquat("hackSquat", "哈克机", "Hack Squat"),
    kettlebell("kettlebell", "壶铃", "Kettlebell"),
    bodyweight("bodyweight", "徒手", "Bodyweight"),
    plateLoaded("plateLoaded", "悍马机", "Plate-Loaded"),
    resistanceBand("resistanceBand", "弹力带", "Resistance Band"),
    suspension("suspension", "悬挂带", "Suspension"),
    pullUpBar("pullUpBar", "单杠", "Pull-Up Bar"),
    other("other", "其他", "Other");

    fun displayName(locale: Locale = Locale.getDefault()): String =
        if (isSimplifiedChineseLocale(locale)) zhLabel else enLabel

    fun localizedLabel(locale: Locale = Locale.getDefault()): String = displayName(locale)

    companion object {
        fun parse(raw: String): EquipmentClass =
            entries.firstOrNull { it.wireValue == raw }
                ?: throw IllegalArgumentException("Unknown EquipmentClass: $raw")

        fun fromLabel(raw: String?): EquipmentClass? =
            findEnumByLabel(raw, { it.wireValue }, { it.zhLabel }, { it.enLabel })

        fun fromCatalogLabel(raw: String?): EquipmentClass? = fromLabel(raw)
    }
}

enum class ExerciseSectionLabel(
    val id: String,
    val zhLabel: String,
    val enLabel: String,
) {
    custom("custom", "自定义", "Custom"),
    uncategorized("uncategorized", "未分类", "Uncategorized");

    fun displayName(locale: Locale = Locale.getDefault()): String =
        if (isSimplifiedChineseLocale(locale)) zhLabel else enLabel

    companion object {
        fun localizedTitle(id: String, locale: Locale = Locale.getDefault()): String =
            entries.firstOrNull { it.id == id }?.displayName(locale)
                ?: BodyPart.fromCatalogLabel(id)?.localizedLabel(locale)
                ?: id
    }
}

object CreditLedgerSourceEventKeyFactory {
    private fun keyUUID(raw: String): String = raw.uppercase(Locale.ROOT)

    fun sessionComplete(sessionID: SessionID): SourceEventKey =
        SourceEventKey.parse("session-complete:${keyUUID(sessionID.value)}")

    fun sessionReopen(sessionID: SessionID): SourceEventKey =
        SourceEventKey.parse("session-reopen:${keyUUID(sessionID.value)}")

    fun appointmentAbsent(appointmentID: AppointmentID): SourceEventKey =
        SourceEventKey.parse("appointment-absent:${keyUUID(appointmentID.value)}")

    fun appointmentAbsent(appointmentID: String): SourceEventKey =
        SourceEventKey.parse("appointment-absent:${keyUUID(canonicalUUID(appointmentID))}")

    fun adhocSession(sessionID: SessionID): SourceEventKey =
        SourceEventKey.parse("adhoc-session:${keyUUID(sessionID.value)}")

    fun manualCorrection(adjustmentID: CreditAdjustmentID): SourceEventKey =
        SourceEventKey.parse("manual-correction:${keyUUID(adjustmentID.value)}")
}
