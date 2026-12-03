package com.ignacioli.finecoach.features.backup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun BackupScreen(state: BackupState, onBack: () -> Unit, operationScope: CoroutineScope = rememberCoroutineScope()) {
    DisposableEffect(state) { onDispose { if(!state.busy) state.leave() } }
    FcPageSecondary("备份与恢复", { if(!state.busy) { state.leave(); onBack() } }, tag = "backup") {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top=FcSpacing.space2).testTag("backup-content"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
            FcText("本地加密备份，完整替换恢复", style=FcTypography.style("callout",400), color=FcColors.textSecondary)
            Column(Modifier.fillMaxWidth(), verticalArrangement=Arrangement.spacedBy(FcSpacing.space2)) {
                FcSectionLabel("导出")
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(FcSpacing.space3)) {
                FcText("包含课程安排、课包、模板、身体数据等全部数据", style=FcTypography.caption,color=FcColors.textSecondary)
                FcTextField("设置口令",state.password,{ state.password=it },Modifier.testTag("backup-password"),secure=true,enabled=!state.busy,visualModifier=Modifier.testTag("conformance:Input"))
                FcTextField("再次输入口令",state.confirmation,{ state.confirmation=it },Modifier.testTag("backup-confirmation"),secure=true,enabled=!state.busy,visualModifier=Modifier.testTag("conformance:Input"))
                FcText("口令不可恢复，也无法找回。自行妥善保存，应用不会记住口令。",style=FcTypography.caption,color=FcColors.textSecondary)
                FcButton("导出完整备份",Modifier.testTag("conformance:Primary button"),enabled=!state.busy) { operationScope.launch { state.export() } }
                state.exportError?.let { FcInlineResult(FcResultVariant.Failure,"备份失败",it,painterResource(R.drawable.ic_ms_priority_high),onRetry={ operationScope.launch { state.export() } }) }
                state.exportResult?.let { FcInlineResult(FcResultVariant.Success,it,"请自行妥善保存备份文件。",painterResource(R.drawable.ic_ms_check_circle)) }
            }
            }
            FcListRowDivider(Modifier.testTag("conformance:Divider"))
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(FcSpacing.space2)) {
                FcSectionLabel("恢复")
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(FcSpacing.space3)) {
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(FcSpacing.space1)) {
                FcText("从备份文件完整替换当前数据",style=FcTypography.caption,color=FcColors.textSecondary)
                FcText("建议先备份当前数据。",style=FcTypography.caption,color=FcColors.textSecondary)
                }
                FcSecondaryButton("选择备份文件",Modifier.testTag("conformance:Secondary button"),enabled=!state.busy) { operationScope.launch { state.pick() } }
                FcTextField("输入备份口令",state.restorePassword,{ state.restorePassword=it },Modifier.testTag("backup-restore-password"),secure=true,enabled=!state.busy,visualModifier=Modifier.testTag("conformance:Input"),textVisualTag="backup-restore-password-text")
                FcButton("恢复",Modifier.testTag("conformance:Primary button"),enabled=!state.busy,onClick=state::requestRestore)
            }
            }
            state.restoreError?.let { FcInlineResult(FcResultVariant.Failure,"恢复失败",it,painterResource(R.drawable.ic_ms_priority_high),Modifier.padding(top=FcSpacing.space4),onRetry=state::requestRestore,tag="backup-result",visualTagPrefix="conformance") }
            state.restoreResult?.let { FcInlineResult(FcResultVariant.Success,it,"本机数据已替换为备份中的版本。到学员、课包、模板等页面检查数据是否正确。",painterResource(R.drawable.ic_ms_check_circle),tag="backup-result",visualTagPrefix="conformance") }
            Spacer(Modifier.height(FcSpacing.space6))
        }
    }
    if(state.confirming) FcConfirmationDialog("用备份替换当前数据？","当前所有学员和训练记录会被备份里的内容替换，无法撤销","替换",{ operationScope.launch { state.confirmRestore() } },state::cancelRestore,tag="backup-confirm")
}
