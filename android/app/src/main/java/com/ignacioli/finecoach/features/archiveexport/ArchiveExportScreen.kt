package com.ignacioli.finecoach.features.archiveexport

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.core.domain.common.StudentSex
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.designsystem.*
import java.util.Locale
import kotlinx.coroutines.launch

private val archiveDeliveryFactResIds = listOf(
    R.string.archive_export_fact_1,
    R.string.archive_export_fact_2,
    R.string.archive_export_fact_3,
    R.string.archive_export_fact_4,
    R.string.archive_export_fact_5,
    R.string.archive_export_fact_6,
)

@Composable
fun ArchiveExportScreen(state: ArchiveExportState, onBack: () -> Unit, onShare: () -> Unit, onSave: () -> Unit) {
    val scope = rememberCoroutineScope()
    val locale = AppLocale.currentLocale()
    val back = { if (state.back()) onBack() }
    val title = when (state.step) {
        ArchiveExportStep.selection -> stringResource(R.string.archive_export_title_selection)
        ArchiveExportStep.preview -> stringResource(R.string.archive_export_title_preview)
        ArchiveExportStep.warning -> stringResource(R.string.archive_export_title_warning)
        ArchiveExportStep.password -> stringResource(R.string.archive_export_title_password)
        ArchiveExportStep.delivery -> stringResource(R.string.archive_export_title_delivery)
    }
    val subtitle = when (state.step) {
        ArchiveExportStep.selection -> stringResource(R.string.archive_export_subtitle_selection, state.source.student.displayName)
        ArchiveExportStep.preview -> stringResource(R.string.archive_export_subtitle_preview)
        ArchiveExportStep.warning -> stringResource(R.string.archive_export_subtitle_warning)
        ArchiveExportStep.password -> stringResource(R.string.archive_export_subtitle_password)
        ArchiveExportStep.delivery -> stringResource(R.string.archive_export_subtitle_delivery, state.source.student.displayName)
    }
    FcPageSecondary(title, back, tag = "archive-export-header", subtitle = subtitle, bottom = {
        when (state.step) {
            ArchiveExportStep.selection -> FcButton(
                stringResource(R.string.archive_export_action_preview),
                Modifier.testTag("archive-preview"),
                enabled = state.effective.isNotEmpty() && !state.busy,
            ) { scope.launch { state.preview() } }
            ArchiveExportStep.preview -> FcButton(
                stringResource(R.string.archive_export_action_continue),
                Modifier.testTag("archive-continue"),
                enabled = !state.busy,
            ) { state.continueFlow() }
            ArchiveExportStep.warning -> FcButton(
                stringResource(R.string.archive_export_action_confirm_facts),
                Modifier.testTag("archive-confirm-facts"),
                enabled = !state.busy,
            ) { state.continueFlow() }
            ArchiveExportStep.password -> FcButton(
                stringResource(R.string.archive_export_action_generate),
                Modifier.testTag("archive-generate"),
                enabled = !state.busy,
            ) { scope.launch { state.generate(locale) } }
            ArchiveExportStep.delivery -> if (state.outcome == ArchiveExportOutcome.handedToSystem) FcButton(
                stringResource(R.string.common_done),
                Modifier.testTag("archive-done"),
            ) { state.leave(); onBack() }
        }
    }) {
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6).testTag("archive-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            when (state.step) {
                ArchiveExportStep.selection -> ArchiveSelectionContent(state, locale)
                ArchiveExportStep.preview -> {
                    ArchivePreviewContent(state, locale)
                    FcText(
                        stringResource(R.string.archive_export_preview_sensitive_hint),
                        style = FcTypography.caption,
                        color = FcColors.textSecondary,
                    )
                }
                ArchiveExportStep.warning -> Column(Modifier.fillMaxWidth()) {
                    FcListRowDivider()
                    archiveDeliveryFactResIds.forEachIndexed { i, factRes ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = FcSpacing.space3),
                            horizontalArrangement = Arrangement.spacedBy(FcSpacing.space3),
                        ) {
                            FcStatusBadge(
                                if (i < 3) "!" else "i",
                                if (i < 3) FcColors.statusWarning else FcColors.actionPrimary,
                                icon = painterResource(if (i < 3) R.drawable.ic_ms_priority_high else R.drawable.ic_ms_info_i),
                            )
                            FcText(stringResource(factRes), Modifier.weight(1f), style = FcTypography.body, color = FcColors.textPrimary)
                        }
                        FcListRowDivider()
                    }
                }
                ArchiveExportStep.password -> {
                    FcTextField(
                        stringResource(R.string.archive_export_password_label),
                        state.password,
                        { state.password = it },
                        Modifier.testTag("archive-password"),
                        secure = true,
                        enabled = !state.busy,
                    )
                    FcTextField(
                        stringResource(R.string.archive_export_password_confirm),
                        state.confirmation,
                        { state.confirmation = it },
                        Modifier.testTag("archive-confirmation"),
                        secure = true,
                        enabled = !state.busy,
                    )
                    FcText(
                        stringResource(R.string.archive_export_password_hint),
                        style = FcTypography.caption,
                        color = FcColors.textSecondary,
                    )
                    state.passwordIssueRes?.let { issueRes ->
                        FcInlineResult(
                            FcResultVariant.Failure,
                            stringResource(issueRes),
                            stringResource(R.string.archive_export_password_issue_desc),
                            painterResource(R.drawable.ic_ms_priority_high),
                            tag = "archive-password-issue",
                        )
                    }
                }
                ArchiveExportStep.delivery -> {
                    ArchiveDeliveryResult(checkNotNull(state.outcome))
                    if (state.outcome != ArchiveExportOutcome.handedToSystem) {
                        FcButton(stringResource(R.string.archive_export_share_button), Modifier.testTag("archive-share"), enabled = !state.busy, onClick = onShare)
                        FcLinkButton(stringResource(R.string.archive_export_save_button), Modifier.testTag("archive-save"), enabled = !state.busy, onClick = onSave)
                    }
                    FcText(
                        stringResource(R.string.archive_export_delivery_hint),
                        style = FcTypography.caption,
                        color = FcColors.textSecondary,
                    )
                }
            }
            if (state.outcome == ArchiveExportOutcome.failed && state.step != ArchiveExportStep.delivery) {
                FcInlineResult(
                    FcResultVariant.Failure,
                    stringResource(R.string.archive_export_error_title),
                    stringResource(R.string.archive_export_error_desc),
                    painterResource(R.drawable.ic_ms_priority_high),
                    tag = "archive-error",
                )
            }
        }
    }
}

@Composable
private fun ArchiveSelectionContent(state: ArchiveExportState, locale: Locale) {
    val groupTitles = listOf(
        stringResource(R.string.archive_group_basic),
        stringResource(R.string.archive_group_training),
        stringResource(R.string.archive_module_body_data),
    )
    Column(Modifier.fillMaxWidth().testTag("archive-selection")) {
        FcSectionLabel(stringResource(R.string.archive_label_contents), Modifier.padding(bottom = FcSpacing.space2))
        FcListRowDivider()
        state.groups.forEachIndexed { index, modules ->
            FcListGroupRow(
                groupTitles[index],
                if (index == 2) {
                    state.source.bodyMetrics.map {
                        ArchiveModule.bodyData in state.effective && (state.selection.metrics == null || it.identity in state.selection.metrics!!)
                    }
                } else {
                    modules.map { it in state.effective }
                },
                index in state.expanded,
                { state.expand(index) },
                { state.toggleGroup(index) },
                painterResource(R.drawable.ic_ms_expand_more),
                painterResource(R.drawable.ic_ms_remove),
                Modifier.testTag("archive-group-$index"),
                tag = "archive-group-$index",
                trailingNote = archiveGroupNote(state, index),
            )
            FcListRowDivider()
            if (index in state.expanded) {
                if (index == 2) {
                    state.source.bodyMetrics.forEach { metric ->
                        val chosen = ArchiveModule.bodyData in state.effective &&
                            (state.selection.metrics == null || metric.identity in state.selection.metrics!!)
                        FcListRow(
                            metric.name ?: metricTitle(metric.kind, locale),
                            Modifier.testTag("archive-metric-${metric.identity}"),
                            subtitle = pluralStringResource(
                                R.plurals.archive_export_measurement_count,
                                metric.measurements.size,
                                metric.measurements.size,
                            ),
                            indented = true,
                            mode = FcRowMode.Selection(chosen) { state.toggleMetric(metric.identity) },
                        )
                        FcListRowDivider(indented = true)
                    }
                } else {
                    modules.forEach { module ->
                        val available = module in ArchiveSelection().effective(state.source) &&
                            (module !in setOf(ArchiveModule.trends, ArchiveModule.exerciseInfo) || ArchiveModule.trainingRecords in state.effective)
                        FcListRow(
                            stringResource(module.exportTitleRes),
                            Modifier.testTag("archive-module-${module.name}"),
                            indented = true,
                            mode = if (available) {
                                FcRowMode.Selection(module in state.effective) { state.toggle(module) }
                            } else {
                                FcRowMode.Unavailable(
                                    if (module in setOf(ArchiveModule.trends, ArchiveModule.exerciseInfo) && state.source.sessions.isNotEmpty()) {
                                        stringResource(R.string.archive_export_requires_records)
                                    } else {
                                        stringResource(R.string.archive_export_no_data)
                                    },
                                )
                            },
                        )
                        FcListRowDivider(indented = true)
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        FcSymbol(painterResource(R.drawable.ic_ms_lock_filled), Modifier.testTag("archive-exclusion-lock"), tint = FcColors.textSecondary)
        FcText(
            stringResource(R.string.archive_export_exclusions_summary),
            Modifier.weight(1f),
            style = FcTypography.caption,
            color = FcColors.textSecondary,
        )
        FcLinkButton(
            stringResource(if (state.showExclusions) R.string.archive_export_exclusions_hide else R.string.archive_export_exclusions_view_all),
            Modifier.testTag("archive-exclusions"),
        ) { state.showExclusions = !state.showExclusions }
    }
    if (state.showExclusions) {
        FcText(
            stringResource(R.string.archive_export_exclusions_detail),
            Modifier.testTag("archive-exclusion-list"),
            style = FcTypography.caption,
            color = FcColors.textSecondary,
        )
    }
}

@Composable
internal fun archiveGroupNote(state: ArchiveExportState, group: Int): String {
    val available = ArchiveSelection().effective(state.source)
    return when (group) {
        0 -> {
            val separator = stringResource(R.string.common_list_separator)
            state.groups[0].filter { it in available }.map { stringResource(it.exportTitleRes) }.joinToString(separator)
        }
        1 -> {
            val sessionCount = pluralStringResource(R.plurals.archive_export_session_count, state.source.sessions.size, state.source.sessions.size)
            val itemTotal = state.groups[1].count {
                it in available && (it !in setOf(ArchiveModule.trends, ArchiveModule.exerciseInfo) || ArchiveModule.trainingRecords in state.effective)
            }
            val itemCount = pluralStringResource(R.plurals.archive_export_item_count, itemTotal, itemTotal)
            stringResource(R.string.archive_export_group_training_note, sessionCount, itemCount)
        }
        else -> {
            val total = state.source.bodyMetrics.size
            val selected = state.source.bodyMetrics.count {
                ArchiveModule.bodyData in state.effective && (state.selection.metrics == null || it.identity in state.selection.metrics!!)
            }
            if (selected == total) {
                pluralStringResource(R.plurals.archive_export_metric_count_all, total, total)
            } else {
                pluralStringResource(R.plurals.archive_export_metric_count_selected, selected, selected, total)
            }
        }
    }
}

@Composable
private fun metricTitle(kind: String, locale: Locale): String =
    BuiltInBodyMetric.entries.firstOrNull { it.name == kind }?.displayName(locale)
        ?: stringResource(R.string.archive_export_custom_metric)

@Composable
private fun sexLabel(rawSex: String): String = when (StudentSex.fromLabel(rawSex)) {
    StudentSex.male -> stringResource(R.string.student_sex_male)
    StudentSex.female -> stringResource(R.string.student_sex_female)
    StudentSex.other -> stringResource(R.string.student_sex_other)
    StudentSex.undisclosed -> stringResource(R.string.student_sex_undisclosed)
    null -> rawSex
}

@Composable
fun ArchiveDeliveryResult(outcome: ArchiveExportOutcome) {
    val (title, message) = when (outcome) {
        ArchiveExportOutcome.generated -> stringResource(R.string.archive_export_result_generated_title) to stringResource(R.string.archive_export_result_generated_desc)
        ArchiveExportOutcome.handedToSystem -> stringResource(R.string.archive_export_result_handed_title) to stringResource(R.string.archive_export_result_handed_desc)
        ArchiveExportOutcome.cancelled -> stringResource(R.string.archive_export_result_cancelled_title) to stringResource(R.string.archive_export_result_cancelled_desc)
        ArchiveExportOutcome.failed -> stringResource(R.string.archive_export_result_failed_title) to stringResource(R.string.archive_export_result_failed_desc)
    }
    FcInlineResult(
        if (outcome == ArchiveExportOutcome.failed) FcResultVariant.Failure else if (outcome == ArchiveExportOutcome.cancelled) FcResultVariant.Info else FcResultVariant.Success,
        title,
        message,
        painterResource(if (outcome == ArchiveExportOutcome.failed) R.drawable.ic_ms_priority_high else R.drawable.ic_ms_info_i),
        modifier = Modifier.testTag("archive-result-${outcome.name}"),
        tag = "archive-result-${outcome.name}",
    )
}

@Composable
private fun ArchivePreviewContent(state: ArchiveExportState, locale: Locale) {
    val frames = state.previewFrames
    fun values(section: Int) = frames.filter { it.section == section }.map { it.value(CanonicalJsonProfile.FCPA) }
    fun JsonObject.string(key: String) = (this[key] as? JsonString)?.value
    @Composable
    fun section(title: String, content: @Composable () -> Unit) {
        Column(Modifier.fillMaxWidth()) { FcSectionLabel(title, Modifier.padding(bottom = FcSpacing.space2)); FcListRowDivider(); content() }
    }
    values(2).firstOrNull()?.let { student ->
        section(stringResource(R.string.archive_group_basic)) {
            student.string("displayName")?.let { FcLabelValueText(stringResource(R.string.archive_export_module_display_name), it); FcListRowDivider() }
            student.string("sex")?.let { FcLabelValueText(stringResource(R.string.archive_module_sex), sexLabel(it)); FcListRowDivider() }
        }
    }
    val sessions = values(4)
    if (sessions.isNotEmpty()) {
        section(stringResource(R.string.archive_module_training_records)) {
            FcLabelValueText(stringResource(R.string.archive_export_preview_range), "${sessions.first().string("localDate")} – ${sessions.last().string("localDate")}")
            FcListRowDivider()
            FcLabelValueText(
                stringResource(R.string.archive_export_preview_count),
                pluralStringResource(R.plurals.archive_export_session_count, sessions.size, sessions.size),
            )
            FcListRowDivider()
            val names = sessions.flatMap { session -> ((session["sections"] as JsonArray).elements).mapNotNull { (it as JsonObject).string("name") } }.distinct()
            if (names.isNotEmpty()) {
                FcSectionLabel(stringResource(R.string.archive_export_preview_sections), Modifier.padding(top = FcSpacing.space2))
                names.forEach { FcListRow(it); FcListRowDivider() }
            }
            if (ArchiveModule.exerciseInfo !in state.effective) {
                FcText(
                    stringResource(R.string.archive_export_preview_placeholder_hint),
                    style = FcTypography.caption,
                    color = FcColors.textSecondary,
                )
            }
        }
    }
    val exercises = values(3)
    if (ArchiveModule.exerciseInfo in state.effective) {
        section(pluralStringResource(R.plurals.archive_export_exercise_header, exercises.size, exercises.size)) {
            val builtInCount = exercises.count { it.string("kind") == "builtIn" }
            FcLabelValueText(
                stringResource(R.string.archive_export_preview_builtin_label),
                pluralStringResource(R.plurals.archive_export_builtin_count, builtInCount, builtInCount),
            )
            FcListRowDivider()
            val custom = exercises.filter { it.string("kind") != "builtIn" }
            if (custom.isNotEmpty()) FcSectionLabel(stringResource(R.string.archive_export_preview_coach_exercises), Modifier.padding(top = FcSpacing.space2))
            custom.forEach {
                FcListRow(
                    it.string("name").orEmpty(),
                    subtitle = stringResource(
                        if (it.string("kind") == "custom") R.string.archive_export_preview_custom_exercise
                        else R.string.archive_export_preview_oneoff_exercise,
                    ),
                )
                FcListRowDivider()
            }
        }
    }
    if (ArchiveModule.trends in state.effective) {
        section(stringResource(R.string.archive_module_trends)) {
            FcLabelValueText(
                stringResource(R.string.archive_export_preview_trends_scope_label),
                stringResource(R.string.archive_export_preview_trends_scope_value),
            )
            FcListRowDivider()
        }
    }
    val summaries = values(5)
    if (summaries.isNotEmpty()) {
        section(pluralStringResource(R.plurals.archive_export_summaries_header, summaries.size, summaries.size)) {
            summaries.asReversed().forEach { FcListRow(it.string("text").orEmpty(), subtitle = it.string("localDate")); FcListRowDivider() }
        }
    }
    val metrics = values(6)
    if (metrics.isNotEmpty()) {
        section(stringResource(R.string.archive_module_body_data)) {
            metrics.forEach { metric ->
                val count = values(7).count { it.string("metricKey") == metric.string("key") }
                val unit = metric.string("unit") ?: values(7).firstOrNull { it.string("metricKey") == metric.string("key") }?.string("enteredUnit").orEmpty()
                FcLabelValueText(
                    metric.string("name") ?: metricTitle(metric.string("kind").orEmpty(), locale),
                    pluralStringResource(R.plurals.archive_export_metric_preview_detail, count, count, unit),
                )
                FcListRowDivider()
            }
        }
    }
}
