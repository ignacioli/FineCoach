package com.ignacioli.finecoach.features.trends

import android.content.Context
import androidx.annotation.StringRes
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.application.ExercisePreferenceRecord
import com.ignacioli.finecoach.core.domain.common.RecordMode
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.progress.Comparison
import com.ignacioli.finecoach.core.domain.progress.EstimatedOneRepMax
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.core.domain.training.CompletedSession
import com.ignacioli.finecoach.core.domain.training.DecimalValue
import com.ignacioli.finecoach.core.domain.training.DurationTextParser
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

enum class TrendMetric(@StringRes val labelRes: Int) {
    weight(R.string.trends_metric_weight),
    reps(R.string.trends_metric_reps),
    volume(R.string.trends_metric_volume),
    estimatedOneRepMax(R.string.trends_metric_e1rm);

    val label: String
        get() = label(Locale.getDefault())

    fun label(locale: Locale = Locale.getDefault()): String = when (this) {
        weight -> "Weight"
        reps -> "Reps"
        volume -> "Volume"
        estimatedOneRepMax -> "Est. 1RM"
    }

    fun label(context: Context): String = context.getString(labelRes)

    val unit: String
        get() = unit(Locale.getDefault())

    fun unit(locale: Locale = Locale.getDefault()): String =
        if (this == reps) "reps" else "kg"

    fun unit(context: Context): String =
        if (this == reps) context.getString(R.string.trends_unit_reps) else "kg"

    companion object {
        fun options(exerciseID: StableExerciseID?): List<TrendMetric> {
            val base = listOf(weight, reps, volume)
            return if (exerciseID != null && exerciseID in EstimatedOneRepMax.exerciseIDs) base + estimatedOneRepMax else base
        }
    }
}

data class TrendExerciseOption(val id: StableExerciseID, val name: String, val mode: RecordMode, val assisted: Boolean)

data class TrendBestRow(val name: String, val kind: String, val value: String, val day: String?, val detail: String?)

data class TrendsContent(
    val exerciseName: String,
    val options: List<TrendExerciseOption>,
    val selected: TrendExerciseOption?,
    val metrics: List<TrendMetric>,
    val metric: TrendMetric,
    val caption: String?,
    val density: Comparison.TrendSampleDensity,
    val dashed: Boolean,
    val values: List<Float>,
    val chartX: List<Float>,
    val maxLabel: String?,
    val firstDate: String?,
    val lastDate: String?,
    val singleValue: String?,
    val singleDate: String?,
    val emptyText: String?,
    val rows: List<Pair<String, String>>,
    val bests: List<TrendBestRow>,
    val assisted: Boolean,
    val chartSamples: List<TrendChartSample> = emptyList(),
)

object TrendsPresentation {
    const val EMPTY = "Log this exercise to see progress here"
    const val SINGLE = "Log one more session to see a trend"
    const val E1RM_CAPTION = "Est. 1RM = Weight × (1 + Reps ÷ 30) for 1–10 rep sets. Estimated value, not a tested max."
    const val VOLUME_CAPTION = "Volume = Weight × Reps"
    const val INCOMPATIBLE = "Different training focus — shown separately instead of compared."

    fun emptyText(context: Context? = null): String =
        context?.getString(R.string.trends_empty_hint) ?: EMPTY

    fun e1rmCaption(context: Context? = null): String =
        context?.getString(R.string.trends_e1rm_caption) ?: E1RM_CAPTION

    fun volumeCaption(context: Context? = null): String =
        context?.getString(R.string.trends_volume_caption) ?: VOLUME_CAPTION

    fun content(sessions: List<CompletedSession>, assisted: Set<StableExerciseID>, zone: ZoneId,
        selectedID: StableExerciseID?, metric: TrendMetric, locale: Locale = Locale.getDefault(), context: Context? = null,
        catalog: Map<StableExerciseID, ExerciseCatalogMetadata> = emptyMap(),
        preferences: Map<StableExerciseID, ExercisePreferenceRecord> = emptyMap()): TrendsContent {
        val ordered = sessions.sortedWith(SessionGains.completedOrder)
        val options = options(ordered, assisted, catalog, preferences, locale)
        val selected = options.firstOrNull { it.id == selectedID && (metric != TrendMetric.estimatedOneRepMax || it.mode == RecordMode.weightReps) }
            ?: options.firstOrNull { it.id == selectedID } ?: options.firstOrNull()
        val weightMode = selected?.mode == RecordMode.weightReps
        val metrics = selected?.takeIf { it.mode == RecordMode.weightReps }?.let { TrendMetric.options(it.id) }.orEmpty()
        val resolved = if (metric in metrics) metric else metrics.firstOrNull() ?: TrendMetric.weight
        val points = if (selected == null) emptyList() else if (resolved == TrendMetric.estimatedOneRepMax) estimatedPoints(selected.id, ordered)
            else Comparison.exerciseTrend(selected.id, selected.mode, ordered, direction(selected.assisted))
        val density = Comparison.TrendSampleDensity.classify(points)
        val plotted = if (!weightMode) emptyList() else points.mapNotNull { point -> value(resolved, point)?.let { point.completedAtUTC to it } }
        val caption = when (resolved) {
            TrendMetric.estimatedOneRepMax -> e1rmCaption(context)
            TrendMetric.volume -> volumeCaption(context)
            else -> null
        }
        val unitText = context?.let { resolved.unit(it) } ?: resolved.unit(locale)
        return TrendsContent(
            exerciseName = selected?.name ?: "",
            options = options,
            selected = selected,
            metrics = metrics,
            metric = resolved,
            caption = if (selected?.mode == RecordMode.weightReps) caption else null,
            density = density,
            dashed = points.size == 2,
            chartSamples = plotted.map { TrendChartSample(day(it.first, zone, locale), it.second.decimal, unitText) },
            values = plotted.map { it.second.decimal.toFloat() },
            chartX = dateFractions(plotted.map { it.first }),
            maxLabel = plotted.maxOfOrNull { it.second }?.let { quantity(it, unitText) },
            firstDate = points.firstOrNull()?.let { day(it.completedAtUTC, zone, locale) },
            lastDate = points.lastOrNull()?.let { day(it.completedAtUTC, zone, locale) },
            singleValue = if (weightMode) plotted.singleOrNull()?.second?.let { quantity(it, unitText) } else points.singleOrNull()?.let { trendText(it, locale, context) },
            singleDate = points.singleOrNull()?.let { day(it.completedAtUTC, zone, locale) },
            emptyText = if (points.isEmpty()) emptyText(context) else null,
            rows = if (weightMode || points.size < 2) emptyList() else points.map { point -> day(point.completedAtUTC, zone, locale) to trendText(point, locale, context) },
            bests = bests(options, ordered, zone, locale, context),
            assisted = selected?.assisted == true,
        )
    }

    fun options(sessions: List<CompletedSession>, assisted: Set<StableExerciseID>,
        catalog: Map<StableExerciseID, ExerciseCatalogMetadata> = emptyMap(),
        preferences: Map<StableExerciseID, ExercisePreferenceRecord> = emptyMap(),
        locale: Locale = Locale.getDefault()): List<TrendExerciseOption> {
        val seen = linkedSetOf<Pair<StableExerciseID, RecordMode>>()
        val rows = mutableListOf<TrendExerciseOption>()
        for (session in sessions) for (exercise in session.exercises) {
            val id = exercise.sourceID ?: continue
            if (seen.add(id to exercise.recordModeSnapshot)) {
                val resolvedName = ExerciseDisplayNameResolver.resolve(
                    exercise.sourceKind, exercise.sourceID, exercise.displayNameSnapshot.value,
                    catalog, preferences, locale,
                )
                rows += TrendExerciseOption(id, resolvedName, exercise.recordModeSnapshot, id in assisted)
            }
        }
        return rows
    }

    fun estimatedPoints(exerciseID: StableExerciseID, sessions: List<CompletedSession>): List<Comparison.SetTrendPoint> {
        if (exerciseID !in EstimatedOneRepMax.exerciseIDs) return emptyList()
        return sessions.sortedWith(SessionGains.completedOrder).mapNotNull { session ->
            val best = session.exercises.filter { it.sourceID == exerciseID && it.recordModeSnapshot == RecordMode.weightReps }
                .flatMap { it.sets }.filter { it.contributesToStatistics }.mapNotNull { set ->
                    val weight = set.weightValue ?: return@mapNotNull null
                    val reps = set.repetitionCount ?: return@mapNotNull null
                    EstimatedOneRepMax.value(weight, reps, exerciseID)
                }.maxOrNull() ?: return@mapNotNull null
            Comparison.SetTrendPoint(session.sessionID, session.completedAtUTC, RecordMode.weightReps, best, null, null, null, null, null, null)
        }
    }

    fun bests(options: List<TrendExerciseOption>, sessions: List<CompletedSession>, zone: ZoneId, locale: Locale = Locale.getDefault(), context: Context? = null): List<TrendBestRow> {
        val highestWeightLabel = context?.getString(R.string.trends_best_highest_weight) ?: "Highest Weight"
        val longestDurationLabel = context?.getString(R.string.trends_best_longest_duration) ?: "Longest Duration"
        val longestDistanceLabel = context?.getString(R.string.trends_best_longest_distance) ?: "Longest Distance"
        return options.mapNotNull { option ->
            val records = Comparison.personalRecords(option.id, option.mode, sessions, direction(option.assisted))
            val reps = records.mostRepsAtWeight
            val weight = records.highestWeight
            val duration = records.longestDuration
            val distance = records.longestDistance
            when {
                reps != null -> TrendBestRow(option.name, highestWeightLabel, quantity(reps.weight, "kg"), dayOf(sessions, reps.sessionID, zone, locale),
                    "${reps.weight.canonicalString} kg × ${reps.reps.canonicalString}")
                weight != null -> TrendBestRow(option.name, highestWeightLabel, quantity(weight.value, "kg"), dayOf(sessions, weight.sessionID, zone, locale), null)
                duration != null -> TrendBestRow(option.name, longestDurationLabel, DurationTextParser.formatForEditing(duration.value.canonicalString, locale),
                    dayOf(sessions, duration.sessionID, zone, locale), null)
                distance != null -> TrendBestRow(option.name, longestDistanceLabel, quantity(distance.value, "km"), dayOf(sessions, distance.sessionID, zone, locale), null)
                else -> null
            }
        }
    }

    fun quantity(value: DecimalValue, unit: String): String {
        val shown = com.ignacioli.finecoach.features.body.BodyDataDisplay.format(value.decimal, unit)
        return "$shown $unit"
    }

    fun day(instant: Instant, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
        LocaleDateFormatting.monthDay(instant.atZone(zone).toLocalDate(), locale)

    private fun dayOf(sessions: List<CompletedSession>, id: com.ignacioli.finecoach.core.domain.common.SessionID, zone: ZoneId, locale: Locale) =
        sessions.firstOrNull { it.sessionID == id }?.let { day(it.completedAtUTC, zone, locale) }

    private fun trendText(point: Comparison.SetTrendPoint, locale: Locale = Locale.getDefault(), context: Context? = null): String = when (point.recordMode) {
        RecordMode.weightReps -> point.maxWeight?.let { quantity(it, "kg") } ?: "-"
        RecordMode.reps -> point.bestReps?.let {
            context?.resources?.getQuantityString(R.plurals.trends_reps_value, it.decimal.toInt(), it.canonicalString)
                ?: if (it.canonicalString == "1") "1 rep" else "${it.canonicalString} reps"
        } ?: "-"
        RecordMode.duration -> point.bestDurationSeconds?.let { DurationTextParser.formatForEditing(it.canonicalString, locale) } ?: "-"
        RecordMode.cardio -> {
            val parts = buildList {
                point.bestDurationSeconds?.let { add(DurationTextParser.formatForEditing(it.canonicalString, locale)) }
                point.bestDistance?.let { add("${it.canonicalString} km") }
            }
            if (parts.isEmpty()) "-" else parts.joinToString(" · ")
        }
    }

    private fun value(metric: TrendMetric, point: Comparison.SetTrendPoint): DecimalValue? = when (metric) {
        TrendMetric.weight, TrendMetric.estimatedOneRepMax -> point.maxWeight
        TrendMetric.reps -> point.bestReps
        TrendMetric.volume -> point.volume
    }

    private fun direction(assisted: Boolean) = if (assisted) Comparison.LoadDirection.decreaseIsImprovement else Comparison.LoadDirection.increaseIsImprovement

    private fun dateFractions(instants: List<Instant>): List<Float> {
        if (instants.size < 2) return emptyList()
        val origin = instants.first().toEpochMilli()
        val span = (instants.last().toEpochMilli() - origin).coerceAtLeast(1L)
        return instants.map { (it.toEpochMilli() - origin).toFloat() / span }
    }
}
