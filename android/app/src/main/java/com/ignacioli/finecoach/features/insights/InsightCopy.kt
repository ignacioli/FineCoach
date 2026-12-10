package com.ignacioli.finecoach.features.insights

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.domain.insight.Insight
import com.ignacioli.finecoach.core.domain.training.DurationTextParser
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import com.ignacioli.finecoach.features.trends.TrendsPresentation
import java.util.Locale

enum class InsightContext { today, list, studentDetail }

data class InsightRowCopy(val title: String, val subtitle: String?, val accessibilityLabel: String)

/** Same assembly as iOS InsightRowContent. Visible title adds the student name except on the student page. */
@Composable
fun insightCopy(
    insight: Insight,
    studentName: String,
    exerciseName: String,
    context: InsightContext,
    locale: Locale = Locale.getDefault(),
): InsightRowCopy {
    val group: String
    var title: String
    var subtitle: String?
    when (insight.kind) {
        Insight.Kind.packageExhausted -> {
            val balance = insight.balance ?: 0L
            group = stringResource(R.string.insights_group_packages)
            title = stringResource(R.string.insights_package_used_up)
            subtitle = pluralStringResource(R.plurals.insights_package_balance_left_subtitle, balance.toInt(), balance)
        }
        Insight.Kind.packageExpired -> {
            group = stringResource(R.string.insights_group_packages)
            title = stringResource(R.string.insights_package_expired)
            subtitle = insight.packageEndDate?.let {
                stringResource(R.string.insights_package_ended_date, LocaleDateFormatting.monthDay(it, locale))
            }
        }
        Insight.Kind.packageLow -> {
            group = stringResource(R.string.insights_group_packages)
            val balance = insight.balance
            if (balance != null && balance <= 2) {
                title = pluralStringResource(R.plurals.insights_package_remaining_credits, balance.toInt(), balance)
                subtitle = insight.packageEndDate?.let {
                    stringResource(R.string.insights_package_ends_date, LocaleDateFormatting.monthDay(it, locale))
                }
            } else {
                val days = insight.daysUntilExpiry ?: 0L
                val bal = balance ?: 0L
                title = if (days == 0L) {
                    stringResource(R.string.insights_package_expires_today)
                } else {
                    pluralStringResource(R.plurals.insights_package_expires_in_days, days.toInt(), days)
                }
                subtitle = pluralStringResource(R.plurals.insights_package_short_remaining_credits, bal.toInt(), bal)
            }
        }
        Insight.Kind.inactive -> {
            group = stringResource(R.string.insights_group_inactive)
            val days = insight.daysInactive ?: 0L
            title = if (insight.hasNeverTrained) {
                pluralStringResource(R.plurals.insights_inactive_never_trained, days.toInt(), days)
            } else {
                pluralStringResource(R.plurals.insights_inactive_days, days.toInt(), days)
            }
            subtitle = stringResource(R.string.insights_inactive_no_upcoming)
        }
        Insight.Kind.stagnant -> {
            group = stringResource(R.string.insights_group_plateau)
            val unchanged = stringResource(R.string.insights_plateau_unchanged)
            val best = baseline(insight, locale)
            when (context) {
                InsightContext.today -> { title = exerciseName; subtitle = unchanged }
                InsightContext.list -> { title = exerciseName; subtitle = listOfNotNull(unchanged, best).joinToString(" · ") }
                InsightContext.studentDetail -> { title = "$exerciseName · $unchanged"; subtitle = best }
            }
        }
    }
    val separator = stringResource(R.string.insights_label_separator)
    val label = listOf(group, studentName.takeIf { context != InsightContext.studentDetail }, title, subtitle)
        .filter { !it.isNullOrBlank() }.joinToString(separator)
    if (context != InsightContext.studentDetail) title = "$studentName · $title"
    return InsightRowCopy(title, subtitle, label)
}

@Composable
fun insightUndoMessage(studentName: String, context: InsightContext): String {
    val base = stringResource(R.string.insights_snoozed_14_days)
    return if (context == InsightContext.studentDetail) base else "$studentName · $base"
}

@Composable
private fun baseline(insight: Insight, locale: Locale): String? {
    val value = insight.baselineBest ?: return null
    val metric = insight.baselineMetric ?: return null
    return when (metric) {
        Insight.Metric.estimatedOneRepMax ->
            stringResource(R.string.insights_baseline_e1rm, TrendsPresentation.quantity(value, "kg"))
        Insight.Metric.highestWeight ->
            stringResource(R.string.insights_baseline_max, TrendsPresentation.quantity(value, "kg"))
        Insight.Metric.lowestAssistance ->
            stringResource(R.string.insights_baseline_min_assist, TrendsPresentation.quantity(value, "kg"))
        Insight.Metric.mostReps -> {
            val count = value.decimal.toInt()
            pluralStringResource(R.plurals.insights_baseline_most_reps, count, value.canonicalString)
        }
        Insight.Metric.longestDuration ->
            stringResource(R.string.insights_baseline_longest, DurationTextParser.formatForEditing(value.canonicalString, locale))
    }
}
