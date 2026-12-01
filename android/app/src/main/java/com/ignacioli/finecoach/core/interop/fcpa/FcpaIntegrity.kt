package com.ignacioli.finecoach.core.interop.fcpa

import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcbk.InteropFrame
import com.ignacioli.finecoach.core.interop.fcbk.requireArrayValue

/** FCPA wire DTO checks; deliberately independent from Coach domain models. */
internal object FcpaIntegrity {
    private fun check(ok: Boolean) { if (!ok) throw FcpaException(FcpaError.INVALID_ARCHIVE) }
    private fun JsonObject.text(key: String): String = (this[key] as? JsonString)?.value ?: throw IllegalArgumentException("Required string")
    private fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonBool)?.value ?: throw IllegalArgumentException("Required bool")
    private fun textLimit(text: String) { check(text.toByteArray(Charsets.UTF_8).size <= 65536) }
    private fun JsonObject.textEnum(key: String, values: String) { check(text(key) in values.split(' ')) }
    private fun JsonObject.objects(key: String): List<JsonObject> = requireArrayValue(key).map { it as JsonObject }
    private fun JsonObject.strings(key: String): List<String> = requireArrayValue(key).map { (it as JsonString).value }
    private fun key(raw: String, prefix: String) { check(Regex("$prefix[1-9][0-9]{0,8}").matches(raw)) }
    private fun date(value: JsonValue?) { CanonicalJsonWire.decodeFcpaLocalDate(value ?: JsonNull) }
    private fun instant(value: JsonValue?) { CanonicalJsonWire.decodeFcpaInstant(value ?: JsonNull) }

    fun validate(frames: List<InteropFrame>) {
        val grouped = frames.groupBy { it.section }.mapValues { (_, group) -> group.map { it.value(CanonicalJsonProfile.FCPA) } }
        fun section(id: Int) = grouped[id].orEmpty()
        val m = section(1).single()
        CanonicalJsonWire.decodeFcpaUuid(m["sourceID"] ?: JsonNull)
        CanonicalJsonWire.decodeFcpaUuid(m["studentArchiveID"] ?: JsonNull)
        instant(m["snapshotAtUTC"])
        val modules = m.requireObject("modules")
        val names = listOf("displayName", "sex", "bodyData", "trainingRecords", "trends", "summaries", "exerciseInfo")
        val flags = names.associateWith { modules.bool(it) }
        fun selected(name: String) = flags.getValue(name)
        check(flags.values.any { it })
        check((!selected("trends") && !selected("exerciseInfo")) || selected("trainingRecords"))
        val counts = m.requireObject("counts")
        listOf("student", "exercise", "session", "summary", "bodyMetric", "bodyMeasurement", "attribution").forEachIndexed { i, name ->
            check(counts.requireInt(name) == section(i + 2).size)
        }
        section(2).forEach { s ->
            val name = s.optionalString("displayName"); val sex = s.optionalString("sex")
            check(name != null || sex != null)
            check(name == null || selected("displayName")); check(sex == null || selected("sex"))
            name?.let(::textLimit)
            sex?.let { check(it in listOf("male", "female", "other", "undisclosed")) }
        }
        check((section(3).isEmpty() && section(4).isEmpty()) || selected("trainingRecords"))
        check(section(5).isEmpty() || selected("summaries"))
        check((section(6).isEmpty() && section(7).isEmpty()) || selected("bodyData"))
        check(section(8).isEmpty() || selected("exerciseInfo"))
        val exercises = mutableMapOf<String, String>()
        val placeholders = mutableSetOf<Int>()
        section(3).forEach { e ->
            val k = e.text("key"); key(k, "e")
            e.textEnum("kind", "builtIn custom oneOff"); e.bool("isAssisted")
            check(exercises.put(k, e.text("kind")) == null)
            check(e.requireInt("placeholderNumber") >= 1 && placeholders.add(e.requireInt("placeholderNumber")))
            val infoKeys = listOf("name", "primaryMuscles", "secondaryMuscles", "equipment")
            val present = infoKeys.count { e[it] != null && e[it] != JsonNull }
            check(present == 0 || present == 4)
            if (present == 4) {
                check(selected("exerciseInfo")); textLimit(e.text("name")); textLimit(e.text("equipment"))
                (e.strings("primaryMuscles") + e.strings("secondaryMuscles")).forEach(::textLimit)
            }
        }
        var sets = 0L
        val sessions = mutableSetOf<String>()
        section(4).forEach { s ->
            val k = s.text("key"); key(k, "s"); check(sessions.add(k)); check(s.requireInt("durationMinutes") >= 0)
            date(s["localDate"]); instant(s["completedAtUTC"])
            check(s.strings("trainingFocus").all { it in listOf("chest", "shoulders", "back", "thighs", "calves", "arms", "glutes", "core") })
            s.objects("sections").forEach { group ->
                group.optionalString("name")?.let(::textLimit)
                group.objects("exercises").forEach { e ->
                    check(exercises.containsKey(e.text("exerciseKey")))
                    e.textEnum("recordMode", "weightReps reps duration cardio")
                    e.objects("sets").forEach { set ->
                        sets++
                        set.textEnum("unit", "kilograms pounds repetitions seconds none")
                        set.textEnum("side", "none left right bilateral")
                        listOf("weightValue", "repetitionCount", "durationSeconds", "leftValue", "rightValue", "distanceValue", "speedValue", "resistanceValue").forEach { field ->
                            set[field]?.takeIf { it != JsonNull }?.let(CanonicalJsonWire::decodeDecimal)
                        }
                    }
                }
            }
        }
        check(sets <= 300_000)
        section(5).forEach { s ->
            date(s["localDate"]); textLimit(s.text("text"))
            s.optionalString("sessionKey")?.let { check(selected("trainingRecords") && it in sessions) }
        }
        val metrics = mutableSetOf<String>()
        section(6).forEach { metric ->
            val k = metric.text("key"); key(k, "m"); check(metrics.add(k))
            val kind = metric.text("kind"); val name = metric.optionalString("name"); val unit = metric.optionalString("unit")
            check(kind in listOf("custom", "height", "weight", "bodyFatPercent", "chest", "waist", "hip", "upperArm", "thigh"))
            if (kind == "custom") check(!name.isNullOrEmpty() && !unit.isNullOrEmpty()) else check(name == null && unit == null)
            name?.let(::textLimit); unit?.let(::textLimit)
        }
        section(7).forEach { measurement ->
            check(measurement.text("metricKey") in metrics); date(measurement["localDay"])
            CanonicalJsonWire.decodeDecimal(measurement["value"] ?: JsonNull)
            val unit = measurement.text("enteredUnit"); check(unit.isNotEmpty()); textLimit(unit)
        }
        section(8).forEach { attribution ->
            listOf("sourceName", "licenseName", "licenseText").forEach { textLimit(attribution.text(it)) }
            val keys = attribution.strings("exerciseKeys"); check(keys.isNotEmpty())
            check(keys.all { exercises[it] == "builtIn" })
        }
    }
}
