package com.ignacioli.finecoach.features.share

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.selection.toggleable
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.designsystem.*
import java.time.ZoneId

@Composable
fun ShareReportPreviewScreen(dto: ShareReportDTO, zone: ZoneId, onBack: () -> Unit, onShare: () -> Unit,
    onDone: () -> Unit, busy: Boolean = false, outcome: String? = null) {
    FcPlatformShell(onBack, Modifier.testTag("share-preview-root")) {
        FcPageHeader("", Modifier.padding(bottom = FcSpacing.space4), onBack = onBack, tag = "share-preview", backVisualTag = "share-preview-back-visual",
            trailingTitle = "分享", trailingEnabled = !busy, onTrailing = onShare)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("share-preview-content")) {
            ShareReportCard(dto,zone)
            outcome?.let { FcInlineResult(if (it == "已交给系统分享") FcResultVariant.Success else FcResultVariant.Failure, it, if (it == "已交给系统分享") "系统已接手，无法确认是否送达。" else "可以重新选择分享目标。", painterResource(R.drawable.ic_ms_priority_high), onRetry = if (it == "已交给系统分享") null else onShare, tag = "share-result") }
            Spacer(Modifier.height(FcSpacing.space6))
        }
        Box(Modifier.fillMaxWidth().padding(top = FcSpacing.space4, bottom = FcSpacing.space8).testTag("share-done-container")) {
            FcSecondaryButton("完成", Modifier.testTag("share-done"), !busy, onDone)
        }
    }
}

@Composable
fun ShareReportSettingsScreen(state: ShareReportState, zone: ZoneId, onBack: () -> Unit, onGenerate: () -> Unit) {
    val dto = state.dto
    FcPlatformShell(onBack) {
        FcPageHeader("分享报告", Modifier.padding(bottom = FcSpacing.space4), subtitle = "${dto.studentDisplayName.orEmpty()} · ${reportDay(dto,zone).substringBefore(' ')} 训练", onBack = onBack, tag = "share-settings")
        FcScrollBody(Modifier.testTag("share-settings-content"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space6)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(FcShapes.lg)).background(FcColors.surfaceCanvas)
                .clickable(role=Role.Button, onClick=onGenerate).padding(FcSpacing.space4).testTag("share-thumbnail"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    FcText(reportDay(dto,zone), style = FcTypography.caption, color = FcColors.textSecondary)
                    FcText("查看完整报告 ›", style = FcTypography.style("caption",600), color = FcColors.actionPrimary)
                }
                FcText(reportTitle(dto), style = FcTypography.title, color = FcColors.textPrimary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
                    reportStats(dto).forEach { (value,label) -> Column(Modifier.weight(1f)) {
                        FcText(value, style = FcTypography.numeralLarge, color = FcColors.textPrimary)
                        FcText(label, style = FcTypography.caption, color = FcColors.textSecondary)
                    } }
                    if (!reportParts(dto).isEmpty) Column(Modifier.background(FcColors.surfacePage,RoundedCornerShape(FcShapes.md)).padding(FcSpacing.space3)) {
                        FcText("训练部位", style = FcTypography.sectionLabel, color = FcColors.textSecondary)
                        FcText(ShareReportPolicy.names(reportParts(dto).primary), style = FcTypography.caption, color = FcColors.textPrimary)
                    }
                }
            }
            Column(Modifier.fillMaxWidth()) {
                FcSectionLabel("包含内容",Modifier.padding(bottom=FcSpacing.space2))
                FcListRowDivider()
                ReportCheckRow("训练记录", "日期、时长与部位", state.selection.trainingRecord, "share-record") { state.selection=state.selection.copy(trainingRecord=it) }
                FcListRowDivider()
                ReportCheckRow("动作与组数", "含训练部位图", state.selection.exercisesAndSets, "share-exercises") { state.selection=state.selection.copy(exercisesAndSets=it) }
                FcListRowDivider()
                ReportCheckRow("课程总结", null, state.selection.summary, "share-summary") { state.selection=state.selection.copy(summary=it) }
                FcListRowDivider()
                ReportToggleRow("个人最佳", if (state.gains.records.isEmpty()) "本次未刷新" else "本次刷新 ${state.gains.records.size} 项", state.selection.personalBests, "share-bests", state.gains.records.isNotEmpty()) { state.selection=state.selection.copy(personalBests=it) }
                FcListRowDivider()
                ReportToggleRow("训练容量", "默认关闭", state.selection.trainingVolume, "share-volume") { state.selection=state.selection.copy(trainingVolume=it) }
                ShareReportPolicy.gainsHint(state.gains)?.let { hint ->
                    FcListRowDivider()
                    ReportToggleRow("本节收获", hint, state.selection.gains, "share-gains") { state.selection=state.selection.copy(gains=it) }
                }
                FcListRowDivider()
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(FcSpacing.space2),verticalAlignment=Alignment.CenterVertically) {
                Image(painterResource(R.drawable.mascot_avatar),null,Modifier.size(FcComponentMetrics.touch).clip(RoundedCornerShape(FcShapes.md)))
                // Approved lock silhouette, not an interactive unlock affordance.
                PrivacyLock()
                FcText("身体数据、伤病与联系方式\n不会出现在报告里",style=FcTypography.caption,color=FcColors.textSecondary)
            }
        }
        FcPinnedAction { FcButton("生成报告卡", Modifier.testTag("share-generate"), onClick=onGenerate) }
    }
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
