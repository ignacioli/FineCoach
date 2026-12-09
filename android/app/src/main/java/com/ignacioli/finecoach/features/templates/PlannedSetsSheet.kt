package com.ignacioli.finecoach.features.templates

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
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.features.exercises.exerciseErrorTitle
import kotlinx.coroutines.launch

@Composable
internal fun PlannedSetsSheet(state: TemplateUiState, row: TemplateExerciseRecord, displayName: String? = null, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val locale = AppLocale.currentLocale()
    val resolvedTitle = displayName ?: ExerciseDisplayNameResolver.resolve(
        row.sourceKind, row.sourceID, row.displayNameSnapshot, rememberExerciseCatalogMetadata(), emptyMap(), locale,
    )
    fun initial(record: TemplatePlannedSetRecord) = PlannedInput(record.weightValue?.toPlainString() ?: "",
        record.repetitionCount?.toPlainString() ?: "", record.durationSeconds?.toPlainString() ?: "",
        record.leftValue?.toPlainString() ?: "", record.rightValue?.toPlainString() ?: "", record.distanceValue?.toPlainString() ?: "",
        record.speedValue?.toPlainString() ?: "", record.resistanceValue?.toPlainString() ?: "", record.unit, record.side)
    fun blank() = PlannedInput(unit = when (row.recordModeSnapshot) {
        RecordMode.weightReps -> MeasurementUnit.kilograms
        RecordMode.reps -> MeasurementUnit.repetitions
        RecordMode.duration, RecordMode.cardio -> MeasurementUnit.seconds
    })
    var drafts by remember(row.templateExerciseID) { mutableStateOf(row.plannedSets.map(::initial)) }
    var editing by remember { mutableIntStateOf(-1) }
    var input by remember { mutableStateOf(blank()) }
    FcBottomSheet(stringResource(R.string.planned_sets_title, resolvedTitle), { if (!state.busy) onDismiss() }, skipPartiallyExpanded = true) {
        Column(Modifier.fillMaxWidth().heightIn(max = FcComponentMetrics.row * 8).imePadding()
            .verticalScroll(rememberScrollState()).testTag("planned-content"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
            drafts.forEachIndexed { index, _ ->
                FcListRow(stringResource(R.string.planned_set_item, index + 1), Modifier.testTag("planned-edit-$index"), mode = FcRowMode.Action { editing = index; input = drafts[index] })
                FcActionRow(stringResource(R.string.planned_set_delete), Modifier.testTag("planned-delete-$index"), enabled = !state.busy) {
                    drafts = drafts.filterIndexed { position, _ -> position != index }; editing = -1; input = blank()
                }
            }
            if (row.recordModeSnapshot == RecordMode.weightReps) {
                FcTextField(stringResource(R.string.session_field_weight), input.weight, { input = input.copy(weight = it) }, Modifier.testTag("planned-weight"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    listOf(MeasurementUnit.kilograms to "kg", MeasurementUnit.pounds to "lb").forEach { (unit, title) ->
                        FcFilterChip(title, input.unit == unit, Modifier.testTag("planned-unit-${unit.name}")) { input = input.copy(unit = unit) }
                    }
                    SetSide.entries.forEach { side ->
                        FcFilterChip(stringResource(when (side) {
                            SetSide.none -> R.string.planned_side_none
                            SetSide.left -> R.string.planned_side_left
                            SetSide.right -> R.string.planned_side_right
                            SetSide.bilateral -> R.string.planned_side_bilateral
                        }),
                            input.side == side, Modifier.testTag("planned-side-${side.name}")) { input = input.copy(side = side) }
                    }
                }
                if (input.side != SetSide.none) {
                    FcTextField(stringResource(R.string.session_field_left_weight), input.left, { input = input.copy(left = it) }, Modifier.testTag("planned-left"))
                    FcTextField(stringResource(R.string.session_field_right_weight), input.right, { input = input.copy(right = it) }, Modifier.testTag("planned-right"))
                }
            }
            if (row.recordModeSnapshot == RecordMode.weightReps || row.recordModeSnapshot == RecordMode.reps)
                FcTextField(stringResource(R.string.session_field_reps), input.reps, { input = input.copy(reps = it) }, Modifier.testTag("planned-reps"))
            if (row.recordModeSnapshot == RecordMode.duration || row.recordModeSnapshot == RecordMode.cardio)
                FcTextField(stringResource(R.string.planned_field_duration_seconds), input.duration, { input = input.copy(duration = it) }, Modifier.testTag("planned-duration"))
            if (row.recordModeSnapshot == RecordMode.cardio) {
                FcTextField(stringResource(R.string.planned_field_distance_km), input.distance, { input = input.copy(distance = it) }, Modifier.testTag("planned-distance"))
                FcTextField(stringResource(R.string.session_field_speed), input.speed, { input = input.copy(speed = it) }, Modifier.testTag("planned-speed"))
                FcTextField(stringResource(R.string.session_field_resistance), input.resistance, { input = input.copy(resistance = it) }, Modifier.testTag("planned-resistance"))
            }
            FcSecondaryButton(stringResource(if (editing < 0) R.string.planned_set_add else R.string.planned_set_update), Modifier.testTag("planned-stage"), !state.busy) {
                drafts = if (editing < 0) drafts + input else drafts.mapIndexed { index, previous -> if (index == editing) input else previous }
                editing = -1; input = blank()
            }
            state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("planned-error")) }
            FcButton(stringResource(R.string.planned_sets_save), Modifier.testTag("planned-save"), !state.busy) {
                scope.launch {
                    val result = state.savePlannedSets(row, drafts)
                    if (result is ApplicationResult.Success) onDismiss()
                }
            }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("planned-cancel"), !state.busy, onDismiss)
        }
    }
}
