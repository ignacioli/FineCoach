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
import com.ignacioli.finecoach.core.domain.template.TrainingTemplate
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.launch

/** The same created ID and content command survive explicit retries; success requires readback. */
class HistoryTemplateState(private val templates: TemplateUseCases, private val clock: AppClock, private val ids: StableIDGenerator) {
    var name by mutableStateOf("")
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<ApplicationError?>(null); private set
    var created by mutableStateOf<TemplateRecord?>(null); private set
    var saved by mutableStateOf<TemplateContentRecord?>(null); private set
    private var command: SaveTemplateContentCommand? = null
    fun begin() { if (saved != null && error == null) { created = null; saved = null; command = null } }
    suspend fun save(source: SessionContentRecord, onSaved: () -> Unit) {
        if (busy) return
        busy = true
        try {
            if (created == null) when (val result = templates.save(SaveTemplateCommand(null, name, emptySet(), null))) {
                is ApplicationResult.Failure -> { error = result.error; return }
                is ApplicationResult.Success -> created = result.value
            }
            val record = created!!
            if (command == null) {
                val snapshot = TrainingTemplate.snapshotFromSession(source.toDomain(), record.templateID, record.name,
                    newExerciseID = ids::newTemplateExerciseID, newSectionID = ids::newSectionID, nowUTC = clock.now())
                command = SaveTemplateContentCommand(record.templateID, record.revision,
                    snapshot.sections.map { it.toRecord() }, snapshot.exercises.map { it.toRecord() })
            }
            if (saved == null) when (val result = templates.retry(command!!)) {
                is ApplicationResult.Failure -> { error = result.error; return }
                is ApplicationResult.Success -> saved = result.value
            }
            when (val result = templates.load(record.templateID)) {
                is ApplicationResult.Failure -> error = result.error
                is ApplicationResult.Success -> if (result.value != saved) error = ApplicationError(ApplicationErrorCode.staleRevision)
                    else { error = null; onSaved() }
            }
        } catch (error: com.ignacioli.finecoach.core.domain.training.DomainException) {
            this.error = ApplicationError(ApplicationErrorCode.valueOf(error.error.name))
        } finally { busy = false }
    }
}

@Composable
fun HistoryTemplateEntry(state: HistoryTemplateState, source: SessionContentRecord) {
    var open by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val saveAsTemplate = stringResource(R.string.history_save_as_template)
    FcActionRow(saveAsTemplate, Modifier.testTag("history-save-template"), detail = if (state.saved != null) stringResource(R.string.history_saved_as_template) else null) { state.begin(); open = true }
    if (open) FcBottomSheet(saveAsTemplate, { if (!state.busy) open = false }, subtitle = stringResource(R.string.history_save_template_subtitle), skipPartiallyExpanded = true) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).testTag("history-template-content")) {
            FcTextField(stringResource(R.string.template_field_name), state.name, { state.name = it }, Modifier.testTag("history-template-name"), enabled = !state.busy && state.created == null)
            state.error?.let { FcListRow(stringResource(R.string.history_save_template_error), Modifier.testTag("history-template-error")) }
            FcButton(stringResource(R.string.history_save_template_button), Modifier.testTag("history-template-save"), !state.busy && state.name.isNotBlank()) { scope.launch { state.save(source) { open = false } } }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("history-template-cancel"), !state.busy) { open = false }
        }
    }
}
