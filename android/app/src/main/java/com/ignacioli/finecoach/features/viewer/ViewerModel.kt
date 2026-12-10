package com.ignacioli.finecoach.features.viewer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.application.LoadedExerciseCatalog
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
import com.ignacioli.finecoach.core.domain.common.EquipmentClass
import com.ignacioli.finecoach.core.domain.common.MeasurementUnit
import com.ignacioli.finecoach.core.domain.common.RecordMode
import com.ignacioli.finecoach.core.domain.common.SessionExerciseID
import com.ignacioli.finecoach.core.domain.common.SetRecordingState
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.common.TrainingSetID
import com.ignacioli.finecoach.core.domain.progress.Comparison
import com.ignacioli.finecoach.core.domain.training.DecimalValue
import com.ignacioli.finecoach.core.domain.training.DurationTextParser
import com.ignacioli.finecoach.core.domain.training.TrainingSet
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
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

    fun homeTitle(content: ArchiveReadContent, context: Context? = null): String =
        content.studentDisplayName?.takeIf { it.isNotBlank() }
            ?: context?.getString(R.string.viewer_home_default_title)
            ?: "My Training Archive"

    fun monthDay(instant: Instant, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
        monthDay(instant.atZone(zone).toLocalDate(), locale)

    fun monthDay(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        LocaleDateFormatting.monthDay(date, locale)

    fun banner(
        content: ArchiveReadContent,
        zone: ZoneId,
        locale: Locale = Locale.getDefault(),
        context: Context? = null,
    ): String {
        val day = monthDay(content.manifest.snapshotAtUTC, zone, locale)
        return context?.getString(R.string.viewer_home_banner, content.sourceLabel, day)
            ?: "Read-Only Archive · Source ${content.sourceLabel} · $day"
    }

    fun snapshotTime(instant: Instant, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
        LocaleDateFormatting.fullDateTime(instant, zone, locale)

    fun sourceLine(sourceLabel: String, context: Context? = null): String =
        context?.getString(R.string.archive_source_value, sourceLabel) ?: "Source · $sourceLabel"

    fun contentSummary(modules: Set<ArchiveModule>, context: Context? = null): String {
        val items = buildList {
            if (ArchiveModule.displayName in modules || ArchiveModule.sex in modules) {
                add(context?.getString(R.string.archive_group_basic) ?: "Basic Info")
            }
            if (ArchiveModule.trainingRecords in modules) {
                add(context?.getString(R.string.archive_module_training_records) ?: "Training Records")
            }
            if (ArchiveModule.bodyData in modules) {
                add(context?.getString(R.string.archive_module_body_data) ?: "Body Data")
            }
            if (ArchiveModule.trends in modules) {
                add(context?.getString(R.string.archive_module_trends) ?: "Trends & PRs")
            }
            if (ArchiveModule.summaries in modules) {
                add(context?.getString(R.string.archive_module_summaries) ?: "Session Summaries")
            }
            if (ArchiveModule.exerciseInfo in modules) {
                add(context?.getString(R.string.archive_module_exercise_info) ?: "Exercise Info")
            }
        }
        val separator = context?.getString(R.string.common_list_separator) ?: ", "
        return items.joinToString(separator)
    }

    fun day(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        LocaleDateFormatting.monthDayWithWeekday(date, locale, bullet = false)

    fun bodyPartLabel(part: BodyPart, locale: Locale = Locale.getDefault()): String =
        part.displayName(locale)

    fun joinedBodyParts(
        parts: Collection<BodyPart>,
        locale: Locale = Locale.getDefault(),
        context: Context? = null,
    ): String? {
        val separator = context?.getString(R.string.common_list_separator)
            ?: if (AppLocale.isSimplifiedChinese(locale)) "、" else ", "
        return BodyPart.entries
            .filter { it in parts }
            .takeIf { it.isNotEmpty() }
            ?.joinToString(separator) { bodyPartLabel(it, locale) }
    }

    fun sessionMeta(
        session: ArchivedSession,
        locale: Locale = Locale.getDefault(),
        context: Context? = null,
    ): String {
        val parts = mutableListOf<String>()
        joinedBodyParts(session.trainingFocus, locale, context)?.let(parts::add)
        val setCount = session.sections.sumOf { section -> section.exercises.sumOf { it.sets.size } }
        parts += context?.resources?.getQuantityString(R.plurals.student_recent_completed_sets, setCount, setCount)
            ?: if (setCount == 1) "1 set" else "$setCount sets"
        val minutes = maxOf(1, session.durationMinutes)
        parts += context?.getString(R.string.common_duration_minutes, minutes) ?: "$minutes min"
        return parts.joinToString(" · ")
    }

    private fun placeholderExerciseName(placeholderNumber: Int, context: Context?): String =
        context?.getString(R.string.viewer_exercise_placeholder, placeholderNumber)
            ?: "Exercise $placeholderNumber"

    private fun resolveExerciseTitle(
        kind: ArchivedExerciseKind,
        placeholderNumber: Int,
        rawName: String?,
        locale: Locale,
        context: Context?,
        catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata>,
    ): String {
        if (rawName == null) return placeholderExerciseName(placeholderNumber, context)
        if (kind != ArchivedExerciseKind.builtIn) return rawName
        return ArchiveReadContent.resolveBuiltInExerciseName(rawName, catalogMetadata, locale)
    }

    fun exerciseName(
        exercise: ArchivedExercise,
        locale: Locale = Locale.getDefault(),
        context: Context? = null,
        catalog: LoadedExerciseCatalog? = null,
        catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata> = catalog?.metadata.orEmpty(),
    ): String = resolveExerciseTitle(
        kind = exercise.kind,
        placeholderNumber = exercise.placeholderNumber,
        rawName = exercise.info?.name,
        locale = locale,
        context = context,
        catalogMetadata = catalogMetadata,
    )

    fun exerciseName(
        entry: ArchiveExerciseEntry,
        locale: Locale = Locale.getDefault(),
        context: Context? = null,
        catalog: LoadedExerciseCatalog? = null,
        catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata> = catalog?.metadata.orEmpty(),
    ): String = resolveExerciseTitle(
        kind = entry.kind,
        placeholderNumber = entry.placeholderNumber,
        rawName = entry.info?.name,
        locale = locale,
        context = context,
        catalogMetadata = catalogMetadata,
    )

    fun exerciseMeta(
        entry: ArchiveExerciseEntry,
        locale: Locale = Locale.getDefault(),
        context: Context? = null,
    ): String? = when (entry.kind) {
        ArchivedExerciseKind.custom ->
            context?.getString(R.string.archive_export_preview_custom_exercise) ?: "Custom Exercise"
        ArchivedExerciseKind.oneOff ->
            context?.getString(R.string.archive_export_preview_oneoff_exercise) ?: "Session-Only"
        ArchivedExerciseKind.builtIn -> entry.info?.let { info ->
            val separator = context?.getString(R.string.common_list_separator)
                ?: if (AppLocale.isSimplifiedChinese(locale)) "、" else ", "
            buildList {
                if (info.primaryMuscles.isNotEmpty()) {
                    val primary = info.primaryMuscles
                        .map { raw -> BodyPart.fromLabel(raw)?.displayName(locale) ?: raw }
                        .joinToString(separator)
                    add(context?.getString(R.string.viewer_exercise_primary_muscles, primary) ?: "Primary: $primary")
                }
                if (info.secondaryMuscles.isNotEmpty()) {
                    val secondary = info.secondaryMuscles
                        .map { raw -> BodyPart.fromLabel(raw)?.displayName(locale) ?: raw }
                        .joinToString(separator)
                    add(context?.getString(R.string.viewer_exercise_secondary_muscles, secondary) ?: "Secondary: $secondary")
                }
                if (info.equipment.isNotEmpty()) {
                    add(EquipmentClass.fromLabel(info.equipment)?.displayName(locale) ?: info.equipment)
                }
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

    fun metricName(metric: ArchivedBodyMetric, locale: Locale = Locale.getDefault()): String =
        when (val kind = metric.kind) {
            is ArchivedBodyMetricKind.BuiltIn -> kind.metric.displayName(locale)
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
        locale: Locale = Locale.getDefault(),
        context: Context? = null,
        catalog: LoadedExerciseCatalog? = null,
        catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata> = catalog?.metadata.orEmpty(),
    ): SessionRecordDisplayModel {
        val flatExercises = session.sections.flatMap { it.exercises }
        val totalSets = flatExercises.sumOf { it.sets.size }
        val totalReps = flatExercises.flatMap { it.sets }
            .mapNotNull { it.repetitionCount?.decimal }
            .fold(BigDecimal.ZERO, BigDecimal::add)
        val stats = buildList {
            if (flatExercises.isNotEmpty()) {
                add(totalSets.toString() to (context?.getString(R.string.history_stat_total_sets) ?: "Total Sets"))
                if (totalReps > BigDecimal.ZERO) {
                    add(groupedNumber(totalReps, locale) to (context?.getString(R.string.history_stat_total_reps) ?: "Total Reps"))
                }
            }
            add(
                maxOf(1, session.durationMinutes).toString() to
                    (context?.getString(R.string.history_stat_minutes) ?: "Minutes"),
            )
        }
        val primaryParts = linkedSetOf<BodyPart>()
        val secondaryParts = linkedSetOf<BodyPart>()
        val displayExercises = flatExercises.mapIndexed { entryIndex, entry ->
            val archived = content.exercise(entry.exerciseKey)
            val info = archived?.info
            if (content.hasExerciseInfo && info != null) {
                info.primaryMuscles.firstOrNull()?.let(BodyPart::fromLabel)?.let(primaryParts::add)
                info.secondaryMuscles.mapNotNullTo(secondaryParts, BodyPart::fromLabel)
            }
            val icon = if (content.hasExerciseInfo && archived?.kind == ArchivedExerciseKind.builtIn && info != null) {
                FcEquipmentIcon.icon(info.equipment, info.primaryMuscles.firstOrNull())
            } else null
            SessionRecordDisplayExercise(
                id = "${session.key}-$entryIndex-${entry.exerciseKey}",
                name = archived?.let { exerciseName(it, locale, context, catalog, catalogMetadata) }
                    ?: placeholderExerciseName(0, context),
                showEquipmentSlot = false,
                equipmentIcon = icon,
                sets = entry.sets.mapIndexed { setIndex, set ->
                    SessionRecordDisplaySet(
                        id = "${session.key}-$entryIndex-$setIndex",
                        summary = setSummary(set, entry.recordMode, converter, locale),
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
        val titleText = joinedBodyParts(session.trainingFocus, locale, context)?.let { focus ->
            context?.getString(R.string.history_report_focus_title, focus) ?: "$focus Session"
        } ?: (context?.getString(R.string.history_report_default_title) ?: "Workout Report")
        return SessionRecordDisplayModel(
            dateText = day(session.localDate, locale),
            titleText = titleText,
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
        locale: Locale = Locale.getDefault(),
        context: Context? = null,
        catalog: LoadedExerciseCatalog? = null,
        catalogMetadata: Map<StableExerciseID, ExerciseCatalogMetadata> = catalog?.metadata.orEmpty(),
    ): TrendsContent {
        val entries = content.trendExercises()
        val options = entries.map { entry ->
            val modes = content.recordModes(entry.key)
            TrendExerciseOption(
                id = ArchiveReadContent.exerciseId(entry.key),
                name = exerciseName(entry, locale, context, catalog, catalogMetadata),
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
        val repsUnitLabel = context?.getString(R.string.trends_unit_reps) ?: "reps"
        val unitLabel = if (resolvedMetric == TrendMetric.reps) repsUnitLabel else weightUnit
        val plotted = if (!weightMode) emptyList() else points.mapNotNull { point ->
            val raw = when (resolvedMetric) {
                TrendMetric.weight, TrendMetric.estimatedOneRepMax -> point.maxWeight
                TrendMetric.reps -> point.bestReps
                TrendMetric.volume -> point.volume
            } ?: return@mapNotNull null
            val shown = if (resolvedMetric == TrendMetric.reps) raw else converter.weight(raw, MeasurementUnit.kilograms).value
            point.completedAtUTC to shown
        }
        val highestWeightLabel = context?.getString(R.string.trends_best_highest_weight) ?: "Highest Weight"
        val longestDurationLabel = context?.getString(R.string.trends_best_longest_duration) ?: "Longest Duration"
        val longestDistanceLabel = context?.getString(R.string.trends_best_longest_distance) ?: "Longest Distance"
        val bests = buildList {
            entries.forEach { entry ->
                val name = exerciseName(entry, locale, context, catalog, catalogMetadata)
                content.recordModes(entry.key).forEach { entryMode ->
                    val records = content.personalRecords(entry.key, entryMode)
                    val dayOf: (com.ignacioli.finecoach.core.domain.common.SessionID) -> String? = { sid ->
                        content.sessionKey(sid)?.let(content::session)?.let { monthDay(it.localDate, locale) }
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
                                    kind = highestWeightLabel,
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
                                    kind = highestWeightLabel,
                                    value = formatWeight(converted.value, converted.unit),
                                    day = dayOf(weight.sessionID),
                                    detail = null,
                                ),
                            )
                        }
                        duration != null -> add(
                            TrendBestRow(
                                name = name,
                                kind = longestDurationLabel,
                                value = DurationTextParser.formatForEditing(duration.value.canonicalString, locale),
                                day = dayOf(duration.sessionID),
                                detail = null,
                            ),
                        )
                        distance != null -> add(
                            TrendBestRow(
                                name = name,
                                kind = longestDistanceLabel,
                                value = "${distance.value.canonicalString} km",
                                day = dayOf(distance.sessionID),
                                detail = null,
                            ),
                        )
                    }
                }
            }
        }
        val firstDay = points.firstOrNull()?.let {
            content.sessionKey(it.sessionID)?.let(content::session)?.let { s -> monthDay(s.localDate, locale) }
                ?: TrendsPresentation.day(it.completedAtUTC, zone, locale)
        }
        val lastDay = points.lastOrNull()?.let {
            content.sessionKey(it.sessionID)?.let(content::session)?.let { s -> monthDay(s.localDate, locale) }
                ?: TrendsPresentation.day(it.completedAtUTC, zone, locale)
        }
        return TrendsContent(
            exerciseName = selectedOption?.name.orEmpty(),
            options = options,
            selected = selectedOption,
            metrics = metrics,
            metric = resolvedMetric,
            caption = if (weightMode && resolvedMetric == TrendMetric.volume) {
                context?.getString(R.string.trends_volume_caption) ?: TrendsPresentation.VOLUME_CAPTION
            } else null,
            density = density,
            dashed = points.size == 2,
            values = plotted.map { it.second.decimal.toFloat() },
            chartX = dateFractions(plotted.map { it.first }),
            maxLabel = plotted.maxOfOrNull { it.second }?.let { formatQuantity(it, unitLabel, resolvedMetric == TrendMetric.reps, context) },
            firstDate = firstDay,
            lastDate = lastDay,
            singleValue = if (weightMode) plotted.singleOrNull()?.second?.let {
                formatQuantity(it, unitLabel, resolvedMetric == TrendMetric.reps, context)
            } else points.singleOrNull()?.let { nonWeightTrendText(it, converter, locale, context) },
            singleDate = lastDay,
            emptyText = if (points.isEmpty()) {
                context?.getString(R.string.trends_empty_hint) ?: TrendsPresentation.EMPTY
            } else null,
            rows = if (weightMode || points.size < 2) emptyList() else points.map { point ->
                val d = content.sessionKey(point.sessionID)?.let(content::session)?.let { monthDay(it.localDate, locale) }
                    ?: TrendsPresentation.day(point.completedAtUTC, zone, locale)
                d to nonWeightTrendText(point, converter, locale, context)
            },
            bests = bests,
            assisted = selectedOption?.assisted == true,
            chartSamples = plotted.map { (instant, value) ->
                val d = points.firstOrNull { it.completedAtUTC == instant }?.sessionID?.let(content::sessionKey)
                    ?.let(content::session)?.let { monthDay(it.localDate, locale) }
                    ?: TrendsPresentation.day(instant, zone, locale)
                TrendChartSample(d, value.decimal, unitLabel)
            },
        )
    }

    private fun setSummary(
        set: ArchivedSet,
        mode: RecordMode,
        converter: ArchiveDisplayConverter,
        locale: Locale,
    ): String {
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
        return domainSet.displaySummary(weightUnit = converter.settings.weightUnit, locale = locale)
    }

    private fun nonWeightTrendText(
        point: Comparison.SetTrendPoint,
        converter: ArchiveDisplayConverter,
        locale: Locale,
        context: Context?,
    ): String = when (point.recordMode) {
        RecordMode.weightReps -> point.maxWeight?.let {
            val c = converter.weight(it, MeasurementUnit.kilograms)
            formatWeight(c.value, c.unit)
        } ?: "-"
        RecordMode.reps -> point.bestReps?.let { repsValue(it, context) } ?: "-"
        RecordMode.duration -> point.bestDurationSeconds?.let { DurationTextParser.formatForEditing(it.canonicalString, locale) } ?: "-"
        RecordMode.cardio -> buildList {
            point.bestDurationSeconds?.let { add(DurationTextParser.formatForEditing(it.canonicalString, locale)) }
            point.bestDistance?.let { add("${it.canonicalString} km") }
        }.ifEmpty { listOf("-") }.joinToString(" · ")
    }

    private fun repsValue(value: DecimalValue, context: Context?): String =
        context?.resources?.getQuantityString(R.plurals.trends_reps_value, value.decimal.toInt(), value.canonicalString)
            ?: if (value.canonicalString == "1") "1 rep" else "${value.canonicalString} reps"

    private fun formatWeight(value: DecimalValue, unit: String): String =
        "${BodyDataDisplay.format(value.decimal, unit)} $unit"

    private fun formatQuantity(
        value: DecimalValue,
        unit: String,
        isReps: Boolean,
        context: Context?,
    ): String = if (isReps) repsValue(value, context) else formatWeight(value, unit)

    private fun groupedNumber(value: BigDecimal, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(value)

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
