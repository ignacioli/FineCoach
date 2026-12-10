package com.ignacioli.finecoach.features.backup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun BackupScreen(state: BackupState, onBack: () -> Unit, operationScope: CoroutineScope = rememberCoroutineScope()) {
    DisposableEffect(state) { onDispose { if(!state.busy) state.leave() } }
    FcPageSecondary(stringResource(R.string.settings_backup_restore), { if(!state.busy) { state.leave(); onBack() } }, tag = "backup") {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top=FcSpacing.space2).testTag("backup-content"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
            FcText(stringResource(R.string.backup_subtitle), style=FcTypography.style("callout",400), color=FcColors.textSecondary)
            Column(Modifier.fillMaxWidth(), verticalArrangement=Arrangement.spacedBy(FcSpacing.space2)) {
                FcSectionLabel(stringResource(R.string.backup_section_export))
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(FcSpacing.space3)) {
                FcText(stringResource(R.string.backup_export_hint), style=FcTypography.caption,color=FcColors.textSecondary)
                FcTextField(stringResource(R.string.backup_passphrase_label),state.password,{ state.password=it },Modifier.testTag("backup-password"),secure=true,enabled=!state.busy,visualModifier=Modifier.testTag("conformance:Input"))
                FcTextField(stringResource(R.string.backup_passphrase_confirm_label),state.confirmation,{ state.confirmation=it },Modifier.testTag("backup-confirmation"),secure=true,enabled=!state.busy,visualModifier=Modifier.testTag("conformance:Input"))
                FcText(stringResource(R.string.backup_passphrase_warning),style=FcTypography.caption,color=FcColors.textSecondary)
                FcButton(stringResource(R.string.backup_export_button),Modifier.testTag("conformance:Primary button"),enabled=!state.busy) { operationScope.launch { state.export() } }
                state.exportErrorRes?.let { FcInlineResult(FcResultVariant.Failure,stringResource(R.string.backup_export_failed_title),stringResource(it),painterResource(R.drawable.ic_ms_priority_high),onRetry={ operationScope.launch { state.export() } }) }
                state.exportResultRes?.let { FcInlineResult(FcResultVariant.Success,stringResource(it),stringResource(R.string.backup_export_success_detail),painterResource(R.drawable.ic_ms_check_circle)) }
            }
            }
            FcListRowDivider(Modifier.testTag("conformance:Divider"))
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(FcSpacing.space2)) {
                FcSectionLabel(stringResource(R.string.backup_section_restore))
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(FcSpacing.space3)) {
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(FcSpacing.space1)) {
                FcText(stringResource(R.string.backup_restore_hint),style=FcTypography.caption,color=FcColors.textSecondary)
                FcText(stringResource(R.string.backup_restore_advice),style=FcTypography.caption,color=FcColors.textSecondary)
                }
                FcSecondaryButton(stringResource(R.string.backup_pick_file),Modifier.testTag("conformance:Secondary button"),enabled=!state.busy) { operationScope.launch { state.pick() } }
                FcTextField(stringResource(R.string.backup_enter_passphrase),state.restorePassword,{ state.restorePassword=it },Modifier.testTag("backup-restore-password"),secure=true,enabled=!state.busy,visualModifier=Modifier.testTag("conformance:Input"),textVisualTag="backup-restore-password-text")
                FcButton(stringResource(R.string.backup_restore_action),Modifier.testTag("conformance:Primary button"),enabled=!state.busy,onClick=state::requestRestore)
            }
            }
            state.restoreErrorRes?.let { FcInlineResult(FcResultVariant.Failure,stringResource(R.string.backup_restore_failed_title),stringResource(it),painterResource(R.drawable.ic_ms_priority_high),Modifier.padding(top=FcSpacing.space4),onRetry=state::requestRestore,tag="backup-result",visualTagPrefix="conformance") }
            state.restoreResultRes?.let { FcInlineResult(FcResultVariant.Success,stringResource(it),stringResource(R.string.backup_restore_success_detail),painterResource(R.drawable.ic_ms_check_circle),tag="backup-result",visualTagPrefix="conformance") }
            Spacer(Modifier.height(FcSpacing.space6))
        }
    }
    if(state.confirming) FcConfirmationDialog(stringResource(R.string.backup_confirm_title),stringResource(R.string.backup_confirm_message),stringResource(R.string.backup_confirm_button),{ operationScope.launch { state.confirmRestore() } },state::cancelRestore,cancelTitle=stringResource(R.string.common_cancel),tag="backup-confirm")
}
