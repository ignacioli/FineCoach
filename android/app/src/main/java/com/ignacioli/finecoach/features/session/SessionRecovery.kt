package com.ignacioli.finecoach.features.session
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.training.DurationTextParser
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun SessionRecoveryReview(state: ActiveSessionUiState, onCancel: () -> Unit, onSaved: () -> Unit) {
    val locale = AppLocale.currentLocale()
    val session = state.content?.session ?: return
    var text by remember(session.sessionID, locale) { mutableStateOf(DurationTextParser.formatSessionDurationForEditing(session.elapsedSeconds.toPlainString(), locale)) }
    var invalid by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    FcPlatformShell({ if (!state.busy) onCancel() }) {
        FcPageHeader(stringResource(R.string.session_review_duration), onBack = { if (!state.busy) onCancel() }, tag = "duration-review")
        Column(Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).testTag("duration-review-content")) {
            FcListRow(stringResource(R.string.session_duration_review_message))
            FcTextField(stringResource(R.string.session_duration_review_field), text, { text = it }, Modifier.testTag("duration-review-input"), enabled = !state.busy)
            FcListRow(stringResource(R.string.session_duration_review_hint))
            if (invalid || state.error != null) FcListRow(stringResource(R.string.session_duration_review_error), Modifier.testTag("duration-review-error"))
            FcButton(stringResource(R.string.session_duration_review_confirm), Modifier.testTag("duration-review-confirm"), !state.busy) {
                val seconds = DurationTextParser.parseSessionDurationSeconds(text)
                if (seconds == null) invalid = true else scope.launch {
                    invalid = false
                    if (state.reviewDuration(seconds) is ApplicationResult.Success) onSaved()
                }
            }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("duration-review-cancel"), !state.busy, onCancel)
        }
    }
}

class SessionRecoveryState(private val coordinator: RecoveryCoordinator) {
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<ApplicationError?>(null); private set
    var sessions by mutableStateOf<List<SessionContentRecord>>(emptyList()); private set
    suspend fun recover() {
        loading = true
        when (val result = coordinator.reconcileOnLaunch()) {
            is ApplicationResult.Failure -> error = result.error
            is ApplicationResult.Success -> { sessions = result.value; error = null }
        }
        loading = false
    }
}

@Composable
fun SessionRecoveryEntry(state: SessionRecoveryState, onOpen: (com.ignacioli.finecoach.core.domain.common.SessionID) -> Unit) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(state) { state.recover() }
    Column(Modifier.fillMaxWidth().testTag("recovery-content")) {
        when {
            state.loading -> FcListRow(stringResource(R.string.session_recovery_loading), Modifier.testTag("recovery-loading"))
            state.error != null -> {
                FcListRow(stringResource(R.string.session_recovery_error), Modifier.testTag("recovery-error"))
                FcButton(stringResource(R.string.common_retry), Modifier.testTag("recovery-retry")) { scope.launch { state.recover() } }
            }
            else -> state.sessions.forEachIndexed { index, row ->
                FcButton(stringResource(R.string.session_recovery_open, index + 1), Modifier.testTag("recovery-open-${row.session.sessionID.value}")) { onOpen(row.session.sessionID) }
            }
        }
    }
}
