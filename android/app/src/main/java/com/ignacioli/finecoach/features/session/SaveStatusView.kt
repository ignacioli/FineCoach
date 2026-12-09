package com.ignacioli.finecoach.features.session

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.launch

@Composable
fun SaveStatusView(state: ActiveSessionUiState) {
    // S1-D35: the page renders saving/failure only; the shared catalog keeps all states.
    if (state.saveState == FcSaveState.Saved) return
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().testTag("save-status-content")) {
        FcSaveStatusView(state.saveState, painterResource(if (state.saveState == FcSaveState.Failed) R.drawable.ic_ms_priority_high else R.drawable.ic_ms_check_circle),
            Modifier.testTag("save-status-${state.saveState.name.lowercase()}"))
        if (state.saveState == FcSaveState.Failed) {
            FcListRow(stringResource(R.string.session_save_failed_finish_blocked), Modifier.testTag("save-finish-blocked"))
            FcButton(stringResource(R.string.common_retry), Modifier.testTag("save-retry"), !state.busy) { scope.launch { state.retrySave() } }
        }
    }
}
