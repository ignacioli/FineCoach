package com.ignacioli.finecoach.core.domain.body

import com.ignacioli.finecoach.core.domain.common.*
import java.time.Instant
import java.util.Locale
import java.util.UUID

enum class BodyMetricUnitRuleKind { weight, length, percent, customUnit }
enum class BodyMetricKind { builtIn, custom }
enum class BodyMetricLifecycle { active, archived }
enum class BuiltInBodyMetric(
    val suffix: String,
    val displayName: String,
    val enLabel: String,
    val rule: BodyMetricUnitRuleKind,
) {
    height("b001", "身高", "Height", BodyMetricUnitRuleKind.length),
    weight("b002", "体重", "Weight", BodyMetricUnitRuleKind.weight),
    bodyFatPercent("b003", "体脂率", "Body Fat %", BodyMetricUnitRuleKind.percent),
    chest("b004", "胸围", "Chest", BodyMetricUnitRuleKind.length),
    waist("b005", "腰围", "Waist", BodyMetricUnitRuleKind.length),
    hip("b006", "臀围", "Hips", BodyMetricUnitRuleKind.length),
    upperArm("b007", "上臂围", "Upper Arm", BodyMetricUnitRuleKind.length),
    thigh("b008", "大腿围", "Thigh", BodyMetricUnitRuleKind.length);

    val id: UUID get() = UUID.fromString("00000000-0000-0000-0000-00000000$suffix")
    val wireValue: String get() = name
    val zhLabel: String get() = displayName
    val canonicalUnit get() = when(rule) { BodyMetricUnitRuleKind.weight -> "kg"; BodyMetricUnitRuleKind.percent -> "%"; else -> "cm" }

    fun displayName(locale: Locale = Locale.getDefault()): String =
        if (isSimplifiedChineseLocale(locale)) zhLabel else enLabel

    fun definition(now: Instant) = BodyMetricDefinition(id, null, BodyMetricKind.builtIn, NormalizedName.parse(displayName), rule, canonicalUnit, BodyMetricLifecycle.active, now, now)

    companion object {
        fun fromID(id: UUID): BuiltInBodyMetric? = entries.firstOrNull { it.id == id }

        fun fromID(rawID: String?): BuiltInBodyMetric? =
            rawID?.trim()?.takeIf { it.isNotEmpty() }?.let { trimmed ->
                entries.firstOrNull { it.id.toString().equals(trimmed, ignoreCase = true) }
            }

        fun fromLabel(raw: String?): BuiltInBodyMetric? =
            findEnumByLabel<BuiltInBodyMetric>(raw, { it.wireValue }, { it.zhLabel }, { it.enLabel })
                ?: fromID(raw)
    }
}

/** Sensitive content must never be included in diagnostic strings. */
class BodyMetricDefinition(
    val id: UUID, val studentID: StudentID?, val kind: BodyMetricKind, val name: NormalizedName,
    val unitRuleKind: BodyMetricUnitRuleKind, currentUnit: String, val lifecycle: BodyMetricLifecycle,
    val createdAtUTC: Instant, val updatedAtUTC: Instant,
) {
    val currentUnit = currentUnit.trim()
    init {
        require(if (kind == BodyMetricKind.builtIn) studentID == null && unitRuleKind != BodyMetricUnitRuleKind.customUnit
            else studentID != null && unitRuleKind == BodyMetricUnitRuleKind.customUnit && this.currentUnit.isNotEmpty()) { "Invalid body metric" }
    }
    private fun changed(name: NormalizedName = this.name, unit: String = currentUnit, lifecycle: BodyMetricLifecycle = this.lifecycle, now: Instant): BodyMetricDefinition =
        BodyMetricDefinition(id, studentID, kind, name, unitRuleKind, unit, lifecycle, createdAtUTC, now)
    fun changingCurrentUnit(unit: String, now: Instant): BodyMetricDefinition { requireCustomActive(); return changed(unit = unit, now = now) }
    fun renamed(name: String, now: Instant): BodyMetricDefinition { requireCustomActive(); return changed(name = NormalizedName.parse(name), now = now) }
    fun archived(now: Instant): BodyMetricDefinition { requireCustomActive(); return changed(lifecycle = BodyMetricLifecycle.archived, now = now) }
    fun restored(now: Instant): BodyMetricDefinition {
        require(kind == BodyMetricKind.custom && lifecycle == BodyMetricLifecycle.archived) { "Invalid body metric state" }
        return changed(lifecycle = BodyMetricLifecycle.active, now = now)
    }
    private fun requireCustomActive() { require(kind == BodyMetricKind.custom && lifecycle == BodyMetricLifecycle.active) { "Invalid body metric state" } }
    override fun toString() = "BodyMetricDefinition(redacted)"
}
