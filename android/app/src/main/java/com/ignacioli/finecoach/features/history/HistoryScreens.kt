package com.ignacioli.finecoach.features.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.designsystem.*
import java.time.ZoneId
import kotlinx.coroutines.launch

@Composable
fun HistoryDetailScreen(state: HistoryUiState, id: SessionID, zone: ZoneId, onBack: () -> Unit, templates: HistoryTemplateState? = null, onShare: (() -> Unit)? = null) {
    var edit by remember { mutableStateOf(false) }
    LaunchedEffect(id) { state.load(id) }
    if (edit) { HistoryFocusEditor(state, { edit = false }) { edit = false }; return }
    FcPlatformShell(onBack) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = FcSpacing.space6).testTag("history-detail-content"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space6)) {
            FcPageHeader(stringResource(R.string.history_detail_title), onBack = onBack, tag = "history-detail", backVisualTag = "history-detail-back-visual", trailingTitle = if (onShare != null) stringResource(R.string.common_share) else null, trailingEnabled = !state.busy && state.detail != null, onTrailing = { onShare?.invoke() })
            state.error?.let { FcListRow(stringResource(R.string.common_load_failed_retry), Modifier.testTag("history-detail-error")) }
            state.detail?.let { detail ->
                val session = detail.content.session
                HistoryRecordCard(detail, zone, state.studentName, state.gains, state.exercisePreferences)
                if (detail.creditNote?.note == SessionCreditSettlementNote.noActivePackage) HistoryCaption(stringResource(R.string.history_no_active_package_note), Modifier.testTag("history-credit-note"))
                Column(Modifier.fillMaxWidth().testTag("history-actions")) {
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                    FcActionRow(stringResource(R.string.history_edit_focus), Modifier.testTag("history-edit-focus-entry"), enabled = !state.busy) {
                        state.focus = session.trainingFocus; edit = true
                    }
                    templates?.let { FcListRowDivider(Modifier.testTag("conformance:Divider")); HistoryTemplateEntry(it, detail.content) }
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                    HistoryCaption(stringResource(R.string.history_readonly_hint), Modifier.padding(top = FcSpacing.space2).testTag("history-readonly"))
                }

            }
        }
    }
}

@Composable
private fun HistoryFocusEditor(state: HistoryUiState, onBack: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    FcPlatformShell({ if (!state.busy) onBack() }) {
        FcPageHeader(stringResource(R.string.history_edit_focus), onBack = { if (!state.busy) onBack() }, tag = "history-edit")
        Column(Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).testTag("history-edit-content")) {
            FcSectionLabel(stringResource(R.string.appointment_field_focus))
            FcBodyPartPicker(state.focus.map { BodyPart.entries.indexOf(it) }.toSet(), { index -> if (!state.busy) {
                val part = BodyPart.entries[index]; state.focus = if (part in state.focus) state.focus - part else state.focus + part
            } }, tag = "history-edit-focus")
            state.error?.let { FcListRow(stringResource(R.string.common_save_failed_retry), Modifier.testTag("history-edit-error")) }
            FcButton(stringResource(R.string.common_save), Modifier.testTag("history-edit-save"), !state.busy) { scope.launch { state.saveFocus(onSaved) } }
        }
    }
}
