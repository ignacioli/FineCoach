package com.ignacioli.finecoach.features.share
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.selection.toggleable
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.designsystem.*
import java.time.ZoneId
import java.util.Locale

@Composable
fun ShareReportPreviewScreen(dto: ShareReportDTO, zone: ZoneId, onBack: () -> Unit, onShare: () -> Unit,
    onDone: () -> Unit, busy: Boolean = false, outcome: String? = null, outcomeRes: Int? = null) {
    val resolvedOutcome = outcomeRes?.let { stringResource(it) } ?: outcome
    val handedOffText = stringResource(R.string.share_outcome_handed_off)
    FcPlatformShell(onBack, Modifier.testTag("share-preview-root")) {
        FcPageHeader("", Modifier.padding(bottom = FcSpacing.space4), onBack = onBack, tag = "share-preview", backVisualTag = "share-preview-back-visual",
            trailingTitle = stringResource(R.string.common_share), trailingEnabled = !busy, onTrailing = onShare)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("share-preview-content")) {
            ShareReportCard(dto,zone)
            resolvedOutcome?.let {
                val isHandedOff = outcomeRes == R.string.share_outcome_handed_off || it == handedOffText
                FcInlineResult(
                    if (isHandedOff) FcResultVariant.Success else FcResultVariant.Failure,
                    it,
                    stringResource(if (isHandedOff) R.string.share_outcome_handed_off_detail else R.string.share_outcome_not_sent_detail),
                    painterResource(R.drawable.ic_ms_priority_high),
                    onRetry = if (isHandedOff) null else onShare,
                    tag = "share-result"
                )
            }
            Spacer(Modifier.height(FcSpacing.space6))
        }
        Box(Modifier.fillMaxWidth().padding(top = FcSpacing.space4, bottom = FcSpacing.space8).testTag("share-done-container")) {
            FcSecondaryButton(stringResource(R.string.common_done), Modifier.testTag("share-done"), !busy, onDone)
        }
    }
}

@Composable
fun ShareReportSettingsScreen(state: ShareReportState, zone: ZoneId, onBack: () -> Unit, onGenerate: () -> Unit) {
    val locale = AppLocale.currentLocale()
    val dto = state.dto(locale)
    val subtitleDate = dto.sessionDateUTC?.let { LocaleDateFormatting.monthDay(it.atZone(zone).toLocalDate(), locale) }.orEmpty()
    FcPlatformShell(onBack) {
        FcPageHeader(stringResource(R.string.share_settings_title), Modifier.padding(bottom = FcSpacing.space4), subtitle = stringResource(R.string.share_settings_subtitle, dto.studentDisplayName.orEmpty(), subtitleDate), onBack = onBack, tag = "share-settings")
        FcScrollBody(Modifier.testTag("share-settings-content"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space6)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(FcShapes.lg)).background(FcColors.surfaceCanvas)
                .clickable(role=Role.Button, onClick=onGenerate).padding(FcSpacing.space4).testTag("share-thumbnail"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    FcText(reportDay(dto, zone, locale), style = FcTypography.caption, color = FcColors.textSecondary)
                    FcText(stringResource(R.string.share_view_full_report), style = FcTypography.style("caption",600), color = FcColors.actionPrimary)
                }
                FcText(reportTitle(dto), style = FcTypography.title, color = FcColors.textPrimary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
                    reportStats(dto).forEach { (value,label) -> Column(Modifier.weight(1f)) {
                        FcText(value, style = FcTypography.numeralLarge, color = FcColors.textPrimary)
                        FcText(label, style = FcTypography.caption, color = FcColors.textSecondary)
                    } }
                    if (!reportParts(dto).isEmpty) Column(Modifier.background(FcColors.surfacePage,RoundedCornerShape(FcShapes.md)).padding(FcSpacing.space3)) {
                        FcText(stringResource(R.string.history_section_body_parts), style = FcTypography.sectionLabel, color = FcColors.textSecondary)
                        FcText(ShareReportPolicy.names(reportParts(dto).primary, locale), style = FcTypography.caption, color = FcColors.textPrimary)
                    }
                }
            }
            Column(Modifier.fillMaxWidth()) {
                FcSectionLabel(stringResource(R.string.share_include_section),Modifier.padding(bottom=FcSpacing.space2))
                FcListRowDivider()
                ReportCheckRow(stringResource(R.string.share_option_record), stringResource(R.string.share_option_record_note), state.selection.trainingRecord, "share-record") { state.selection=state.selection.copy(trainingRecord=it) }
                FcListRowDivider()
                ReportCheckRow(stringResource(R.string.share_option_exercises), stringResource(R.string.share_option_exercises_note), state.selection.exercisesAndSets, "share-exercises") { state.selection=state.selection.copy(exercisesAndSets=it) }
                FcListRowDivider()
                ReportCheckRow(stringResource(R.string.share_section_summary), null, state.selection.summary, "share-summary") { state.selection=state.selection.copy(summary=it) }
                FcListRowDivider()
                val bestsNote = if (state.gains.records.isEmpty()) stringResource(R.string.share_bests_none) else pluralStringResource(R.plurals.share_bests_count, state.gains.records.size, state.gains.records.size)
                ReportToggleRow(stringResource(R.string.trends_personal_bests), bestsNote, state.selection.personalBests, "share-bests", state.gains.records.isNotEmpty()) { state.selection=state.selection.copy(personalBests=it) }
                FcListRowDivider()
                ReportToggleRow(stringResource(R.string.share_option_volume), stringResource(R.string.share_option_volume_note), state.selection.trainingVolume, "share-volume") { state.selection=state.selection.copy(trainingVolume=it) }
                shareGainsHint(state.gains)?.let { hint ->
                    FcListRowDivider()
                    ReportToggleRow(stringResource(R.string.session_gains_title), hint, state.selection.gains, "share-gains") { state.selection=state.selection.copy(gains=it) }
                }
                FcListRowDivider()
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(FcSpacing.space2),verticalAlignment=Alignment.CenterVertically) {
                Image(painterResource(R.drawable.mascot_avatar),null,Modifier.size(FcComponentMetrics.touch).clip(RoundedCornerShape(FcShapes.md)))
                // Approved lock silhouette, not an interactive unlock affordance.
                PrivacyLock()
                FcText(stringResource(R.string.share_privacy_notice),style=FcTypography.caption,color=FcColors.textSecondary)
            }
        }
        FcPinnedAction { FcButton(stringResource(R.string.share_generate_button), Modifier.testTag("share-generate"), onClick=onGenerate) }
    }
}
@Composable
private fun shareGainsHint(gains: com.ignacioli.finecoach.core.domain.progress.SessionGains): String? {
    val parts = buildList {
        if (gains.records.isNotEmpty()) {
            val n = gains.records.size
            add(pluralStringResource(R.plurals.share_gains_new_records, n, n))
        }
        gains.milestoneSessionNumber?.let { add(stringResource(R.string.share_gains_milestone, it)) }
        gains.attendanceStreakWeeks?.let { add(pluralStringResource(R.plurals.share_gains_streak, it, it)) }
        if (gains.progress.isNotEmpty()) {
            val n = gains.progress.size
            add(pluralStringResource(R.plurals.share_gains_progress, n, n))
        }
    }.take(2)
    return parts.joinToString(" · ").ifEmpty { null }
}

@Composable
private fun ReportCheckRow(title: String, note: String?, checked: Boolean, tag: String, onChange: (Boolean)->Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    FcListRow(title, Modifier.testTag(tag), detail = note, mode = FcRowMode.Selection(checked) {
        onChange(!checked); view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    })
}
@Composable
private fun ReportToggleRow(title: String, note: String, checked: Boolean, tag: String, enabled: Boolean=true, onChange: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=FcComponentMetrics.row),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(FcSpacing.space3)) {
        FcText(title,Modifier.weight(1f),style=FcTypography.body,color=FcColors.textPrimary)
        FcText(note,style=FcTypography.caption,color=FcColors.textSecondary)
        FcToggle(title,checked,onChange,Modifier.testTag(tag),enabled)
    }
}
@Composable
private fun PrivacyLock() {
    androidx.compose.foundation.Canvas(Modifier.size(FcSpacing.space4)) {
        val color=FcColors.textSecondary
        drawRoundRect(color,topLeft=androidx.compose.ui.geometry.Offset(size.width*0.1f,size.height*0.4f),size=androidx.compose.ui.geometry.Size(size.width*0.8f,size.height*0.6f),cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.width*0.1f))
        drawArc(color,180f,180f,false,topLeft=androidx.compose.ui.geometry.Offset(size.width*0.28f,0f),size=androidx.compose.ui.geometry.Size(size.width*0.44f,size.height*0.7f),style=androidx.compose.ui.graphics.drawscope.Stroke(size.width*0.13f))
    }
}
