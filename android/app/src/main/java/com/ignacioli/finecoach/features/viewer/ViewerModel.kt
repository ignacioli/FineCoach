package com.ignacioli.finecoach.features.viewer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ignacioli.finecoach.core.archive.ArchiveDisplayConverter
import com.ignacioli.finecoach.core.archive.ArchiveDisplaySettings
import com.ignacioli.finecoach.core.archive.ArchiveExerciseEntry
import com.ignacioli.finecoach.core.archive.ArchiveModule
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.archive.ArchiveReadStore
import com.ignacioli.finecoach.core.archive.ArchiveSnapshot
import com.ignacioli.finecoach.core.archive.ArchivedAttribution
import com.ignacioli.finecoach.core.archive.ArchivedBodyMeasurement
import com.ignacioli.finecoach.core.archive.ArchivedBodyMetric
import com.ignacioli.finecoach.core.archive.ArchivedBodyMetricKind
import com.ignacioli.finecoach.core.archive.ArchivedExercise
import com.ignacioli.finecoach.core.archive.ArchivedExerciseKind
import com.ignacioli.finecoach.core.archive.ArchivedSession
import com.ignacioli.finecoach.core.archive.ArchivedSet
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.domain.common.MeasurementUnit
import com.ignacioli.finecoach.core.domain.common.RecordMode
import com.ignacioli.finecoach.core.domain.common.SetRecordingState
import com.ignacioli.finecoach.core.domain.common.SessionExerciseID
import com.ignacioli.finecoach.core.domain.common.TrainingSetID
import com.ignacioli.finecoach.core.domain.progress.Comparison
import com.ignacioli.finecoach.core.domain.training.DecimalValue
import com.ignacioli.finecoach.core.domain.training.DurationTextParser
import com.ignacioli.finecoach.core.domain.training.TrainingSet
import com.ignacioli.finecoach.designsystem.FcBodyParts
import com.ignacioli.finecoach.designsystem.FcEquipmentIcon
import com.ignacioli.finecoach.designsystem.TrainedBodyPartsSummary
import com.ignacioli.finecoach.features.body.BodyDataDisplay
import com.ignacioli.finecoach.features.history.SessionRecordDisplayExercise
import com.ignacioli.finecoach.features.history.SessionRecordDisplayModel
import com.ignacioli.finecoach.features.history.SessionRecordDisplaySet
import com.ignacioli.finecoach.features.trends.TrendBestRow
import com.ignacioli.finecoach.features.trends.TrendChartSample
import com.ignacioli.finecoach.features.trends.TrendExerciseOption
import com.ignacioli.finecoach.features.trends.TrendMetric
import com.ignacioli.finecoach.features.trends.TrendsContent
import com.ignacioli.finecoach.features.trends.TrendsPresentation
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Read-only viewer state: holds an immutable ArchiveReadContent, local display-settings.json
 * preferences, and archive deletion. Never accepts Coach write use cases or repositories.
 */
class ArchiveViewerState(
    private val store: ArchiveReadStore,
    initialSnapshot: ArchiveSnapshot? = null,
) {
    var content by mutableStateOf(initialSnapshot?.let(::ArchiveReadContent))
        private set
    var loadFailed by mutableStateOf(false)
        private set
    var settings by mutableStateOf(store.readDisplaySettings())
        private set
    var settingsSaveFailed by mutableStateOf(false)
        private set
    var isDeleting by mutableStateOf(false)
        private set
    var deleteFailed by mutableStateOf(false)
        private set

    val converter: ArchiveDisplayConverter
        get() = ArchiveDisplayConverter(settings)

    suspend fun load() {
        loadFailed = false
        try {
            val loaded = withContext(Dispatchers.IO) { store.loadSnapshot() }
            if (loaded != null) {
                content = ArchiveReadContent(loaded)
                settings = store.readDisplaySettings()
            } else {
                loadFailed = true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            loadFailed = true
        }
    }

    fun updateSettings(transform: (ArchiveDisplaySettings) -> ArchiveDisplaySettings) {
        val updated = transform(settings)
        if (updated == settings) return
        try {
            store.writeDisplaySettings(updated)
            settings = updated
            settingsSaveFailed = false
        } catch (_: Throwable) {
            settingsSaveFailed = true
        }
    }

    suspend fun deleteArchive(): Boolean {
        if (isDeleting) return false
        isDeleting = true
        return try {
            withContext(Dispatchers.IO) { store.deleteAll() }
            deleteFailed = false
            content = null
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            deleteFailed = true
            false
        } finally {
            isDeleting = false
        }
    }
}

object ArchiveViewerPresentation {
    const val LICENSE_LINK_TEXT = "creativecommons.org/licenses/by-sa"
    const val LICENSE_LINK_URL = "https://creativecommons.org/licenses/by-sa/"

    fun homeTitle(content: ArchiveReadContent): String =
        content.studentDisplayName?.takeIf { it.isNotBlank() } ?: "我的训练档案"

    fun monthDay(instant: Instant, zone: ZoneId): String =
        monthDay(instant.atZone(zone).toLocalDate())

    fun monthDay(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"

    fun banner(content: ArchiveReadContent, zone: ZoneId): String =
        "只读档案 · 来源 ${content.sourceLabel} · ${monthDay(content.manifest.snapshotAtUTC, zone)}"

    fun snapshotTime(instant: Instant, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("uuuu年M月d日 HH:mm", Locale.CHINA)
            .withZone(zone)
            .format(instant)

    fun sourceLine(sourceLabel: String): String = "来源 · $sourceLabel"

    fun contentSummary(modules: Set<ArchiveModule>): String = buildList {
        if (ArchiveModule.displayName in modules || ArchiveModule.sex in modules) add("基本资料")
        if (ArchiveModule.trainingRecords in modules) add("训练记录")
        if (ArchiveModule.bodyData in modules) add("身体数据")
        if (ArchiveModule.trends in modules) add("趋势与个人最佳")
        if (ArchiveModule.summaries in modules) add("学员课后总结")
        if (ArchiveModule.exerciseInfo in modules) add("动作资料")
    }.joinToString("、")

    fun day(date: LocalDate): String =
        DateTimeFormatter.ofPattern("M月d日 EEE", Locale.SIMPLIFIED_CHINESE).format(date)

    fun bodyPartLabel(part: BodyPart): String = FcBodyParts[part.ordinal]

    fun joinedBodyParts(parts: Collection<BodyPart>): String? =
        BodyPart.entries.filter { it in parts }.takeIf { it.isNotEmpty() }?.joinToString("、", transform = ::bodyPartLabel)

    fun sessionMeta(session: ArchivedSession): String {
        val parts = mutableListOf<String>()
        joinedBodyParts(session.trainingFocus)?.let(parts::add)
        val setCount = session.sections.sumOf { section -> section.exercises.sumOf { it.sets.size } }
        parts += "$setCount 组"
        parts += "${maxOf(1, session.durationMinutes)} 分钟"
        return parts.joinToString(" · ")
    }

    fun exerciseName(exercise: ArchivedExercise): String =
        exercise.info?.name ?: "动作 ${exercise.placeholderNumber}"

    fun exerciseName(entry: ArchiveExerciseEntry): String =
        entry.info?.name ?: "动作 ${entry.placeholderNumber}"

    fun exerciseMeta(entry: ArchiveExerciseEntry): String? = when (entry.kind) {
        ArchivedExerciseKind.custom -> "自定义动作"
        ArchivedExerciseKind.oneOff -> "仅本次动作"
        ArchivedExerciseKind.builtIn -> entry.info?.let { info ->
            buildList {
                if (info.primaryMuscles.isNotEmpty()) add("主：${info.primaryMuscles.joinToString("、")}")
                if (info.secondaryMuscles.isNotEmpty()) add("次：${info.secondaryMuscles.joinToString("、")}")
                if (info.equipment.isNotEmpty()) add(info.equipment)
            }.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        }
    }

    fun exerciseIcon(entry: ArchiveExerciseEntry): FcEquipmentIcon? {
        if (entry.kind != ArchivedExerciseKind.builtIn) return null
        val info = entry.info ?: return null
        return FcEquipmentIcon.icon(info.equipment, info.primaryMuscles.firstOrNull())
    }

    fun licenseDisplayName(raw: String): String {
        val unique = raw.split(" / ").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return unique.joinToString(" / ") { name ->
            buildString {
                name.forEachIndexed { index, ch ->
                    when {
                        ch == '-' -> {
                            val nextDigit = index + 1 < name.length && name[index + 1].isDigit()
                            append(if (nextDigit) '\u00A0' else '\u2011')
                        }
                        ch == ' ' -> append('\u00A0')
                        else -> append(ch)
                    }
                }
            }
        }
    }

    fun showsLicenseLink(attribution: ArchivedAttribution): Boolean =
        attribution.licenseName.uppercase(Locale.ROOT).contains("BY-SA")

    fun metricName(metric: ArchivedBodyMetric): String = when (val kind = metric.kind) {
        is ArchivedBodyMetricKind.BuiltIn -> kind.metric.displayName
        ArchivedBodyMetricKind.Custom -> metric.name.orEmpty()
    }

    fun metricDisplay(
        measurement: ArchivedBodyMeasurement,
        metric: ArchivedBodyMetric,
        converter: ArchiveDisplayConverter,
    ): Pair<String, String> {
        val quantity = converter.measurement(measurement, metric)
        val isCustom = metric.kind == ArchivedBodyMetricKind.Custom
        return BodyDataDisplay.format(quantity.value.decimal, quantity.unit, custom = isCustom) to quantity.unit
    }

    fun latestMetricDisplay(
        metric: ArchivedBodyMetric,
        content: ArchiveReadContent,
        converter: ArchiveDisplayConverter,
    ): Pair<String, String> {
        val latest = content.measurements(metric.key).lastOrNull()
            ?: return "—" to (metric.unit.orEmpty())
        return metricDisplay(latest, metric, converter)
    }

    fun sessionDisplayModel(
        session: ArchivedSession,
        content: ArchiveReadContent,
        converter: ArchiveDisplayConverter,
    ): SessionRecordDisplayModel {
        val flatExercises = session.sections.flatMap { it.exercises }
        val totalSets = flatExercises.sumOf { it.sets.size }
        val totalReps = flatExercises.flatMap { it.sets }
            .mapNotNull { it.repetitionCount?.decimal }
            .fold(BigDecimal.ZERO, BigDecimal::add)
        val stats = buildList {
            if (flatExercises.isNotEmpty()) {
                add(totalSets.toString() to "总组数")
                if (totalReps > BigDecimal.ZERO) add(groupedNumber(totalReps) to "总次数")
            }
            add(maxOf(1, session.durationMinutes).toString() to "分钟")
        }
        val primaryParts = linkedSetOf<BodyPart>()
        val secondaryParts = linkedSetOf<BodyPart>()
        val displayExercises = flatExercises.mapIndexed { entryIndex, entry ->
            val archived = content.exercise(entry.exerciseKey)
            val info = archived?.info
            if (content.hasExerciseInfo && info != null) {
                val p = info.primaryMuscles.firstOrNull()?.let(::bodyPartFromLabel)
                if (p != null) primaryParts += p
                info.secondaryMuscles.mapNotNullTo(secondaryParts, ::bodyPartFromLabel)
            }
            val icon = if (content.hasExerciseInfo && archived?.kind == ArchivedExerciseKind.builtIn && info != null) {
                FcEquipmentIcon.icon(info.equipment, info.primaryMuscles.firstOrNull())
            } else null
            SessionRecordDisplayExercise(
                id = "${session.key}-$entryIndex-${entry.exerciseKey}",
                name = archived?.let(::exerciseName) ?: "动作 0",
                showEquipmentSlot = false,
                equipmentIcon = icon,
                sets = entry.sets.mapIndexed { setIndex, set ->
                    SessionRecordDisplaySet(
                        id = "${session.key}-$entryIndex-$setIndex",
                        summary = setSummary(set, entry.recordMode, converter),
                    )
                },
            )
        }
        val bodySummary = if (content.hasExerciseInfo && (primaryParts.isNotEmpty() || secondaryParts.isNotEmpty())) {
            TrainedBodyPartsSummary(primaryParts, secondaryParts - primaryParts)
        } else null
        val summaryText = if (content.hasSummaries) {
            content.summaries(session.key).map { it.text }.filter { it.isNotBlank() }.joinToString("\n").takeIf { it.isNotEmpty() }
        } else null
        return SessionRecordDisplayModel(
            dateText = day(session.localDate),
            titleText = joinedBodyParts(session.trainingFocus)?.let { "${it}训练" } ?: "训练报告",
            studentName = "",
            stats = stats,
            bodyParts = bodySummary,
            exercises = displayExercises,
            summaryText = summaryText,
        )
    }

    fun trendsContent(
        content: ArchiveReadContent,
        converter: ArchiveDisplayConverter,
        selectedKey: String?,
        metric: TrendMetric,
        zone: ZoneId,
    ): TrendsContent {
        val entries = content.trendExercises()
        val options = entries.map { entry ->
            val modes = content.recordModes(entry.key)
            TrendExerciseOption(
                id = ArchiveReadContent.exerciseId(entry.key),
                name = exerciseName(entry),
                mode = modes.firstOrNull() ?: RecordMode.weightReps,
                assisted = entry.isAssisted,
            )
        }
        val selectedEntry = entries.firstOrNull { it.key == selectedKey } ?: entries.firstOrNull()
        val selectedOption = selectedEntry?.let { entry ->
            options.firstOrNull { it.id == ArchiveReadContent.exerciseId(entry.key) }
        }
        val mode = selectedOption?.mode ?: RecordMode.weightReps
        val weightMode = mode == RecordMode.weightReps
        val metrics = if (weightMode) listOf(TrendMetric.weight, TrendMetric.reps, TrendMetric.volume) else emptyList()
        val resolvedMetric = if (metric in metrics) metric else metrics.firstOrNull() ?: TrendMetric.weight
        val points = if (selectedEntry == null) emptyList() else content.trend(selectedEntry.key, mode)
        val density = Comparison.TrendSampleDensity.classify(points)
        val weightUnit = converter.settings.weightUnit
        val unitLabel = if (resolvedMetric == TrendMetric.reps) "次" else weightUnit
        val plotted = if (!weightMode) emptyList() else points.mapNotNull { point ->
            val raw = when (resolvedMetric) {
                TrendMetric.weight, TrendMetric.estimatedOneRepMax -> point.maxWeight
                TrendMetric.reps -> point.bestReps
                TrendMetric.volume -> point.volume
            } ?: return@mapNotNull null
            val shown = if (resolvedMetric == TrendMetric.reps) raw else converter.weight(raw, MeasurementUnit.kilograms).value
            point.completedAtUTC to shown
        }
        val bests = buildList {
            entries.forEach { entry ->
                val name = exerciseName(entry)
                content.recordModes(entry.key).forEach { entryMode ->
                    val records = content.personalRecords(entry.key, entryMode)
                    val dayOf: (com.ignacioli.finecoach.core.domain.common.SessionID) -> String? = { sid ->
                        content.sessionKey(sid)?.let(content::session)?.let { monthDay(it.localDate) }
                    }
                    val reps = records.mostRepsAtWeight
                    val weight = records.highestWeight
                    val duration = records.longestDuration
                    val distance = records.longestDistance
                    when {
                        reps != null -> {
                            val converted = converter.weight(reps.weight, MeasurementUnit.kilograms)
                            add(
                                TrendBestRow(
                                    name = name,
                                    kind = "最高重量",
                                    value = formatWeight(converted.value, converted.unit),
                                    day = dayOf(reps.sessionID),
                                    detail = "${converted.value.canonicalString} ${converted.unit} × ${reps.reps.canonicalString}",
                                ),
                            )
                        }
                        weight != null -> {
                            val converted = converter.weight(weight.value, MeasurementUnit.kilograms)
                            add(
                                TrendBestRow(
                                    name = name,
                                    kind = "最高重量",
                                    value = formatWeight(converted.value, converted.unit),
                                    day = dayOf(weight.sessionID),
                                    detail = null,
                                ),
                            )
                        }
                        duration != null -> add(
                            TrendBestRow(
                                name = name,
                                kind = "最长时长",
                                value = DurationTextParser.formatForEditing(duration.value.canonicalString),
                                day = dayOf(duration.sessionID),
                                detail = null,
                            ),
                        )
                        distance != null -> add(
                            TrendBestRow(
                                name = name,
                                kind = "最远距离",
                                value = "${distance.value.canonicalString} km",
                                day = dayOf(distance.sessionID),
                                detail = null,
                            ),
                        )
                    }
                }
            }
        }
        val firstDay = points.firstOrNull()?.let { content.sessionKey(it.sessionID)?.let(content::session)?.let { s -> monthDay(s.localDate) } ?: TrendsPresentation.day(it.completedAtUTC, zone) }
        val lastDay = points.lastOrNull()?.let { content.sessionKey(it.sessionID)?.let(content::session)?.let { s -> monthDay(s.localDate) } ?: TrendsPresentation.day(it.completedAtUTC, zone) }
        return TrendsContent(
            exerciseName = selectedOption?.name.orEmpty(),
            options = options,
            selected = selectedOption,
            metrics = metrics,
            metric = resolvedMetric,
            caption = if (weightMode && resolvedMetric == TrendMetric.volume) TrendsPresentation.VOLUME_CAPTION else null,
            density = density,
            dashed = points.size == 2,
            values = plotted.map { it.second.decimal.toFloat() },
            chartX = dateFractions(plotted.map { it.first }),
            maxLabel = plotted.maxOfOrNull { it.second }?.let { formatQuantity(it, unitLabel) },
            firstDate = firstDay,
            lastDate = lastDay,
            singleValue = if (weightMode) plotted.singleOrNull()?.second?.let { formatQuantity(it, unitLabel) }
            else points.singleOrNull()?.let { nonWeightTrendText(it, converter) },
            singleDate = lastDay,
            emptyText = if (points.isEmpty()) TrendsPresentation.EMPTY else null,
            rows = if (weightMode || points.size < 2) emptyList() else points.map { point ->
                val d = content.sessionKey(point.sessionID)?.let(content::session)?.let { monthDay(it.localDate) }
                    ?: TrendsPresentation.day(point.completedAtUTC, zone)
                d to nonWeightTrendText(point, converter)
            },
            bests = bests,
            assisted = selectedOption?.assisted == true,
            chartSamples = plotted.map { (instant, value) ->
                val d = points.firstOrNull { it.completedAtUTC == instant }?.sessionID?.let(content::sessionKey)
                    ?.let(content::session)?.let { monthDay(it.localDate) } ?: TrendsPresentation.day(instant, zone)
                TrendChartSample(d, value.decimal, unitLabel)
            },
        )
    }

    private fun setSummary(set: ArchivedSet, mode: RecordMode, converter: ArchiveDisplayConverter): String {
        val domainSet = TrainingSet(
            trainingSetID = TrainingSetID.fromUUID(deterministicUuid("set")),
            sessionExerciseID = SessionExerciseID.fromUUID(deterministicUuid("entry")),
            orderIndex = 0u,
            state = SetRecordingState.completed,
            recordMode = mode,
            weightValue = set.weightValue?.let { converter.weight(it, set.unit).value },
            repetitionCount = set.repetitionCount,
            durationSeconds = set.durationSeconds,
            unit = set.unit,
            side = set.side,
            leftValue = set.leftValue?.let { converter.weight(it, set.unit).value },
            rightValue = set.rightValue?.let { converter.weight(it, set.unit).value },
            distanceValue = set.distanceValue,
            speedValue = set.speedValue,
            resistanceValue = set.resistanceValue,
            createdAtUTC = Instant.EPOCH,
            updatedAtUTC = Instant.EPOCH,
            completedAtUTC = Instant.EPOCH,
        )
        return domainSet.displaySummary(weightUnit = converter.settings.weightUnit)
    }

    private fun nonWeightTrendText(point: Comparison.SetTrendPoint, converter: ArchiveDisplayConverter): String = when (point.recordMode) {
        RecordMode.weightReps -> point.maxWeight?.let {
            val c = converter.weight(it, MeasurementUnit.kilograms)
            formatWeight(c.value, c.unit)
        } ?: "-"
        RecordMode.reps -> point.bestReps?.let { "${it.canonicalString} 次" } ?: "-"
        RecordMode.duration -> point.bestDurationSeconds?.let { DurationTextParser.formatForEditing(it.canonicalString) } ?: "-"
        RecordMode.cardio -> buildList {
            point.bestDurationSeconds?.let { add(DurationTextParser.formatForEditing(it.canonicalString)) }
            point.bestDistance?.let { add("${it.canonicalString} km") }
        }.ifEmpty { listOf("-") }.joinToString(" · ")
    }

    private fun formatWeight(value: DecimalValue, unit: String): String =
        "${BodyDataDisplay.format(value.decimal, unit)} $unit"

    private fun formatQuantity(value: DecimalValue, unit: String): String =
        if (unit == "次") "${value.canonicalString} 次" else formatWeight(value, unit)

    private fun bodyPartFromLabel(label: String): BodyPart? =
        FcBodyParts.indexOf(label).takeIf { it >= 0 }?.let { BodyPart.entries[it] }

    private fun groupedNumber(value: BigDecimal): String =
        NumberFormat.getNumberInstance(Locale.SIMPLIFIED_CHINESE).apply { maximumFractionDigits = 1 }.format(value)

    private fun dateFractions(instants: List<Instant>): List<Float> {
        if (instants.size < 2) return emptyList()
        val origin = instants.first().toEpochMilli()
        val span = (instants.last().toEpochMilli() - origin).coerceAtLeast(1L)
        return instants.map { (it.toEpochMilli() - origin).toFloat() / span }
    }

    private fun deterministicUuid(seed: String): UUID {
        val digest = MessageDigest.getInstance("SHA-256").digest("viewer/$seed".toByteArray(Charsets.UTF_8))
        val buf = ByteBuffer.wrap(digest, 0, 16)
        return UUID(buf.getLong(), buf.getLong())
    }
}
