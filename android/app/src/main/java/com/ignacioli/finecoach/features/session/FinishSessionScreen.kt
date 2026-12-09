package com.ignacioli.finecoach.features.session

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.launch

class FinishSessionUiState(val active: ActiveSessionUiState, val useCases: FinishSessionUseCases,
    private val sessions: SessionRepositoryPort) {
    var gate by mutableStateOf<SessionFinishGate?>(null); private set
    var outcome by mutableStateOf<SessionCreditOutcome?>(null); private set
    var error by mutableStateOf<ApplicationError?>(null); private set
    var completed by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var ready by mutableStateOf(false); private set
    var linked by mutableStateOf(false); private set
    var confirming by mutableStateOf(false); private set
    var confirmationPackage by mutableStateOf<CoursePackageRecord?>(null); private set
    private var discardPending = false
    private var finishAttempted = false
    var adjustmentTarget: CoursePackageID? = null
    suspend fun prepare() {
        val current = active.content ?: return
        when (val found = sessions.linkedAppointmentID(current.session.sessionID)) {
            is ApplicationResult.Failure -> { error = found.error; return }
            is ApplicationResult.Success -> linked = found.value != null
        }
        if (current.session.state == SessionState.completed) { completed = true; settle(); return }
        when (val result = useCases.gate(current.session.sessionID)) {
            is ApplicationResult.Failure -> error = result.error
            is ApplicationResult.Success -> {
                gate = result.value
                error = null
                if (gate == SessionFinishGate.canComplete && !current.session.durationNeedsReview) requestFinish(false)
            }
        }
    }
    suspend fun requestFinish(discard: Boolean) {
        val current = active.content ?: return
        if (busy) return
        discardPending = discard
        busy = true
        when (val result = useCases.availableAdhocPackage(current.session.sessionID)) {
            is ApplicationResult.Failure -> error = result.error
            is ApplicationResult.Success -> {
                error = null; confirmationPackage = result.value
                confirming = !discard || result.value != null
            }
        }
        busy = false
        if (error == null && !confirming) finish(discard)
    }
    fun cancelConfirmation() { if (!busy) { confirming = false; confirmationPackage = null } }
    suspend fun confirm(debit: Boolean? = null) {
        if (!confirming || busy) return
        val observed = confirmationPackage?.coursePackageID
        confirming = false
        finish(discardPending, debit, observed)
    }
    suspend fun finish(discard: Boolean, debitChoice: Boolean? = null, observedPackage: CoursePackageID? = null) {
        val current = active.content ?: return
        if (busy || active.saveState == FcSaveState.Failed) return
        busy = true
        finishAttempted = true
        when (val result = useCases.finish(current.session.sessionID, current.session.revision, discard)) {
            is ApplicationResult.Failure -> {
                error = result.error
                // A prior finish step may already be durable. Reload its revision before explicit retry.
                when (val reload = sessions.loadContent(current.session.sessionID)) {
                    is ApplicationResult.Success -> reload.value?.let(active::accept)
                    is ApplicationResult.Failure -> Unit
                }
            }
            is ApplicationResult.Success -> {
                completed = true; active.rests.clear(current.session.sessionID)
                acceptSettlement(result.value.settlement)
                if (debitChoice != null && error == null) {
                    ready = false
                    acceptSettlement(if (debitChoice) useCases.debitAdhoc(current.session.sessionID, requireNotNull(observedPackage))
                        else useCases.skipDebit(current.session.sessionID))
                }
            }
        }
        busy = false
    }
    private fun acceptSettlement(result: ApplicationResult<SessionCreditOutcome>) {
        when (result) {
            is ApplicationResult.Failure -> error = result.error
            is ApplicationResult.Success -> {
                error = null; outcome = result.value
                ready = result.value is SessionCreditOutcome.NoActivePackage || result.value is SessionCreditOutcome.Debited || result.value is SessionCreditOutcome.Skipped
            }
        }
    }
    suspend fun settle() {
        if (busy) return
        val id = active.content?.session?.sessionID ?: return
        busy = true; acceptSettlement(useCases.settlement(id)); busy = false
    }
    suspend fun retryFinish() {
        if (!finishAttempted) {
            if (gate == SessionFinishGate.unresolvedDrafts) requestFinish(true) else prepare()
            return
        }
        val id = active.content?.session?.sessionID ?: return
        if (active.useCases.saveStatus(id) is SessionSaveStatus.Failed) {
            when (val retried = active.useCases.retry(id)) {
                is ApplicationResult.Failure -> { error = retried.error; return }
                is ApplicationResult.Success -> when (val loaded = sessions.loadContent(id)) {
                    is ApplicationResult.Failure -> { error = loaded.error; return }
                    is ApplicationResult.Success -> loaded.value?.let(active::accept)
                }
            }
        }
        finish(gate == SessionFinishGate.unresolvedDrafts)
    }
    suspend fun debit() {
        val choice = outcome as? SessionCreditOutcome.AdhocChoiceRequired ?: return
        if (busy) return
        val id = active.content?.session?.sessionID ?: return
        busy = true; acceptSettlement(useCases.debitAdhoc(id, choice.coursePackage.coursePackageID)); busy = false
    }
    suspend fun skip() {
        if (busy) return
        val id = active.content?.session?.sessionID ?: return
        busy = true; acceptSettlement(useCases.skipDebit(id)); busy = false
    }
    suspend fun abandon(onDone: () -> Unit) {
        val current = active.content ?: return
        if (busy) return
        busy = true
        when (val result = useCases.abandonEmpty(current.session.sessionID, current.session.revision, true)) {
            is ApplicationResult.Failure -> error = result.error
            is ApplicationResult.Success -> { error = null; active.rests.clear(current.session.sessionID); onDone() }
        }
        busy = false
    }
}

@Composable
fun FinishSessionScreen(state: FinishSessionUiState, onContinue: () -> Unit, onAbandoned: () -> Unit,
    onSummary: (SessionID) -> Unit, onAdjust: (CoursePackageID) -> Unit,
    trainingBackground: (@Composable () -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(state) { state.prepare() }
    LaunchedEffect(state.ready) { if (state.ready) {
        state.adjustmentTarget?.let(onAdjust) ?: state.active.content?.session?.sessionID?.let(onSummary)
    } }
    val current = state.active.content
    val back = { if (!state.busy) { if (state.completed) scope.launch { if (state.linked) state.settle() else state.skip() } else onContinue() }; Unit }
    if (!state.completed && current?.session?.durationNeedsReview == true) {
        DurationReviewScreen(state.active, onContinue) { scope.launch { state.prepare() } }
        return
    }
    if (!state.completed && (state.gate == null || state.gate == SessionFinishGate.canComplete) && state.error == null && trainingBackground != null) {
        trainingBackground()
    } else FcPlatformShell(back) {
        FcPageHeader(stringResource(if (state.completed) R.string.finish_title_completed else R.string.session_finish), onBack = back, tag = "finish")
        Column(Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).testTag("finish-content")) {
            state.error?.let {
                val errorRes = when {
                    !state.completed -> R.string.finish_error_generic
                    state.linked -> R.string.finish_error_settlement_linked
                    else -> R.string.finish_error_settlement_adhoc
                }
                FcListRow(stringResource(errorRes), Modifier.testTag("finish-error"))
                FcButton(stringResource(R.string.common_retry), Modifier.testTag("finish-retry"), !state.busy) {
                    scope.launch { if (state.completed) state.settle() else state.retryFinish() }
                }
            }
            if (!state.completed) when (state.gate) {
                SessionFinishGate.abandonEmpty -> {
                    FcListRow(stringResource(R.string.finish_abandon_empty_hint))
                    FcButton(stringResource(R.string.finish_abandon_empty_button), Modifier.testTag("finish-abandon"), !state.busy) { scope.launch { state.abandon(onAbandoned) } }
                }
                SessionFinishGate.unresolvedDrafts -> {
                    FcListRow(stringResource(R.string.finish_unresolved_drafts_hint))
                    FcButton(stringResource(R.string.finish_discard_drafts_button), Modifier.testTag("finish-discard"), !state.busy) { scope.launch { state.requestFinish(true) } }
                }
                else -> Unit
            }
            if (!state.completed) FcSecondaryButton(stringResource(R.string.finish_return_button), Modifier.testTag("finish-return"), !state.busy, onContinue)
            else if (state.error != null || state.outcome is SessionCreditOutcome.PackageUnusable) {
                (state.outcome as? SessionCreditOutcome.PackageUnusable)?.let { notice ->
                    FcListRow(stringResource(if (notice.reason == SessionCreditUnusableReason.expired) R.string.finish_package_expired else R.string.finish_package_depleted))
                    FcButton(stringResource(R.string.finish_manual_adjust), Modifier.testTag("finish-adjust"), !state.busy) {
                        state.adjustmentTarget = notice.coursePackage.coursePackageID
                        scope.launch { state.skip() }
                    }
                }
                if (state.outcome is SessionCreditOutcome.PackageUnusable || !state.linked) FcSecondaryButton(stringResource(R.string.finish_skip_deduction), Modifier.testTag("finish-skip"), !state.busy) { scope.launch { state.skip() } }
            }
        }
    }
    if (state.confirming) {
        val coursePackage = state.confirmationPackage
        val dismiss = { if (!state.busy) {
            state.cancelConfirmation()
            if (state.gate == SessionFinishGate.canComplete) onContinue()
        }; Unit }
        if (coursePackage != null) {
            val remaining = coursePackage.remainingCreditsCache.toInt()
            FcConfirmationDialog(stringResource(R.string.finish_credit_dialog_title),
                pluralStringResource(R.plurals.finish_credit_dialog_message_with_summary, remaining, remaining),
                stringResource(R.string.finish_deduct_and_finish), { scope.launch { state.confirm(true) } }, dismiss,
                cancelTitle = stringResource(R.string.common_resume_session), tag = "session-finish-credit", secondaryTitle = stringResource(R.string.finish_skip_and_finish),
                onSecondary = { scope.launch { state.confirm(false) } })
        } else {
            val completedSets = current?.exercises?.sumOf { row -> row.sets.count { it.state == SetRecordingState.completed } } ?: 0
            FcConfirmationDialog(stringResource(R.string.finish_confirm_title),
                pluralStringResource(R.plurals.finish_confirm_message, completedSets, completedSets),
                stringResource(R.string.session_finish), { scope.launch { state.confirm() } }, dismiss, cancelTitle = stringResource(R.string.common_resume_session), tag = "session-finish-confirm")
        }
    }
    val choice = state.outcome as? SessionCreditOutcome.AdhocChoiceRequired
    if (choice != null && !state.ready && state.error == null) {
        val remaining = choice.coursePackage.remainingCreditsCache.toInt()
        FcConfirmationDialog(stringResource(R.string.finish_credit_dialog_title),
            pluralStringResource(R.plurals.finish_adhoc_credit_message, remaining, remaining),
            stringResource(R.string.course_absent_deduct_credit),
            { scope.launch { state.debit() } }, { if (!state.busy) scope.launch { state.skip() } },
            cancelTitle = stringResource(R.string.finish_skip_deduction), tag = "finish-credit")
    }
}
