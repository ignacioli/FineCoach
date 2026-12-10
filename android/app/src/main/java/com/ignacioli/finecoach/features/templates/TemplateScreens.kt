package com.ignacioli.finecoach.features.templates
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.core.presentation.ExerciseDisplayNameResolver

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.features.exercises.*
import com.ignacioli.finecoach.navigation.S1Routes
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun TemplateListScreen(state: TemplateUiState, onNavigate: (String) -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val locale = AppLocale.currentLocale()
    val context = LocalContext.current
    var create by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(state) { state.list() }
    FcPlatformShell(onBack) {
        FcPageHeader(stringResource(R.string.templates_title), onBack = onBack, tag = "templates")
        FcScrollBody(Modifier.testTag("template-list-content")) {
            FcListRow(stringResource(R.string.templates_hint))
            state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("template-error")) }
            state.templates.forEach { item ->
                FcListRow(item.name, Modifier.testTag("template-open-${item.templateID.value}"),
                    subtitle = templateListMeta(context, item.trainingFocus, state.exerciseCounts[item.templateID], locale),
                    mode = FcRowMode.Action { onNavigate(S1Routes.templateDetail(item.templateID)) })
                FcListRowDivider()
            }
        }
        FcPinnedAction {
            FcButton(stringResource(R.string.templates_new), Modifier.testTag("template-new")) { name = ""; create = true }
        }
    }
    if (create) FcBottomSheet(stringResource(R.string.templates_new), { if (!state.busy) create = false }) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).testTag("template-create-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
            FcTextField(stringResource(R.string.template_field_name), name, { name = it }, Modifier.testTag("template-create-name"), enabled = !state.busy)
            state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("template-create-error")) }
            FcButton(stringResource(R.string.common_create), Modifier.testTag("template-create-save"), !state.busy) {
                scope.launch { state.create(name) {
                    create = false; onNavigate(S1Routes.templateDetail(it.templateID))
                } }
            }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("template-create-cancel"), !state.busy) { create = false }
        }
    }
}

/** T013a supplies a session snapshot; no write happens until an explicit 应用 tap. */
@Composable
fun ApplyTemplateSheet(state: TemplateUiState, target: SessionRecord, onApplied: (SessionContentRecord) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var applying by remember(target.sessionID) { mutableStateOf(false) }
    LaunchedEffect(state, target.sessionID) { state.list() }
    FcBottomSheet(stringResource(R.string.templates_apply_title), { if (!applying) onDismiss() }) {
        Column(Modifier.fillMaxWidth().heightIn(max = FcComponentMetrics.row * 7).verticalScroll(rememberScrollState())
            .testTag("template-apply-content")) {
            state.templates.forEach { template ->
                FcActionRow(stringResource(R.string.templates_apply_item, template.name), Modifier.testTag("template-apply-${template.templateID.value}"), enabled = !state.busy) {
                    applying = true
                    scope.launch {
                        try {
                            state.apply(template, target) { onApplied(it); onDismiss() }
                        } finally { applying = false }
                    }
                }
            }
            state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("template-apply-error")) }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("template-apply-cancel"), !applying, onDismiss)
        }
    }
}

@Composable
fun TemplateEditorScreen(state: TemplateUiState, id: TemplateID, exercises: ExerciseUiState, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var picker by remember { mutableStateOf(false) }
    var metadata by remember { mutableStateOf(false) }
    var sectionForm by remember { mutableStateOf(false) }
    var renameSection by remember { mutableStateOf<SectionRecord?>(null) }
    var sectionOptions by remember { mutableStateOf<SectionRecord?>(null) }
    var exerciseOptions by remember { mutableStateOf<TemplateExerciseRecord?>(null) }
    var moving by remember { mutableStateOf<TemplateExerciseID?>(null) }
    var confirmSection by remember { mutableStateOf<SectionRecord?>(null) }
    var deleteTemplate by remember { mutableStateOf(false) }
    var removeExercise by remember { mutableStateOf<TemplateExerciseID?>(null) }
    var planned by remember { mutableStateOf<TemplateExerciseRecord?>(null) }
    val back = { if (!state.busy) onBack() }
    val locale = AppLocale.currentLocale()
    val catalogMetadata = exercises.metadata.ifEmpty { rememberExerciseCatalogMetadata() }
    fun resolvedExerciseName(row: TemplateExerciseRecord): String =
        ExerciseDisplayNameResolver.resolve(row.sourceKind, row.sourceID, row.displayNameSnapshot, catalogMetadata, exercises.preferences, locale)
    LaunchedEffect(id) { state.load(id); exercises.search("") }
    val content = state.content?.takeIf { it.template.templateID == id }
    fun change(action: suspend () -> ApplicationResult<Unit>, done: () -> Unit = {}) {
        scope.launch { if (action() is ApplicationResult.Success) done() }
    }
    FcPlatformShell(back) {
        FcPageHeader(content?.template?.name ?: stringResource(R.string.templates_title), onBack = back, tag = "template-editor",
            trailingTitle = stringResource(R.string.common_edit), trailingEnabled = content != null && !state.busy, onTrailing = { metadata = true })
        Column(Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).testTag("template-editor-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
            state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("template-error")) }
            if (content != null) {
                // Shared order axis: section headers contain their members; unsectioned rows retain their position.
                val axis = (content.sections.map { it.orderIndex to it } +
                    content.exercises.filter { it.sectionID == null }.map { it.orderIndex to it }).sortedBy { it.first }
                axis.forEach { (_, value) ->
                    if (value is SectionRecord) {
                        FcGroupEntryRow(value.name, content.exercises.count { it.sectionID == value.sectionID },
                            Modifier.testTag("template-section-${value.sectionID.value}")) { sectionOptions = value }
                        content.exercises.filter { it.sectionID == value.sectionID }.sortedBy { it.orderIndex }.forEach { row ->
                            FcListRow(resolvedExerciseName(row), Modifier.testTag("template-exercise-${row.templateExerciseID.value}"),
                                subtitle = pluralStringResource(R.plurals.template_planned_set_count, row.plannedSets.size, row.plannedSets.size), indented = true, mode = FcRowMode.Action { exerciseOptions = row })
                        }
                    } else if (value is TemplateExerciseRecord) FcListRow(resolvedExerciseName(value),
                        Modifier.testTag("template-exercise-${value.templateExerciseID.value}"),
                        subtitle = pluralStringResource(R.plurals.template_planned_set_count, value.plannedSets.size, value.plannedSets.size),
                        mode = FcRowMode.Action { exerciseOptions = value })
                }
                FcButton(stringResource(R.string.session_add_exercise_button), Modifier.testTag("template-add-exercise"), !state.busy) { picker = true }
                FcSecondaryButton(stringResource(R.string.templates_new_section), Modifier.testTag("template-add-section"), !state.busy) { renameSection = null; sectionForm = true }
                FcActionRow(stringResource(R.string.templates_delete), Modifier.testTag("template-delete"), destructive = true, enabled = !state.busy) { deleteTemplate = true }
            }
        }
    }
    if (picker) ExercisePicker(exercises, state::addExercise, studentID = null, isTemplateContext = true) { picker = false }
    if (metadata && content != null) {
        var name by remember { mutableStateOf(content.template.name) }
        var focus by remember { mutableStateOf(content.template.trainingFocus) }
        FcBottomSheet(stringResource(R.string.templates_edit), { if (!state.busy) metadata = false }) {
            Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).testTag("template-metadata-content")) {
                FcTextField(stringResource(R.string.template_field_name), name, { name = it }, Modifier.testTag("template-name"), enabled = !state.busy)
                FcBodyPartPicker(focus.map { BodyPart.entries.indexOf(it) }.toSet(), { index ->
                    if (!state.busy) { val part = BodyPart.entries[index]; focus = if (part in focus) focus - part else focus + part }
                }, tag = "template-focus")
                state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("template-metadata-error")) }
                FcButton(stringResource(R.string.common_save), Modifier.testTag("template-save"), !state.busy) { scope.launch { state.saveMetadata(name, focus) { metadata = false } } }
                FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("template-metadata-cancel"), !state.busy) { metadata = false }
            }
        }
    }
    if (sectionForm) {
        var name by remember(renameSection) { mutableStateOf(renameSection?.name ?: "") }
        FcBottomSheet(stringResource(if (renameSection == null) R.string.templates_new_section else R.string.templates_rename_section), { if (!state.busy) sectionForm = false }) {
            Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).testTag("template-section-form-content")) {
                FcTextField(stringResource(R.string.templates_section_name), name, { name = it }, Modifier.testTag("template-section-name"), enabled = !state.busy)
                state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("template-section-error")) }
                FcButton(stringResource(R.string.templates_save_section), Modifier.testTag("template-section-save"), !state.busy) {
                    change({ state.saveSection(renameSection?.sectionID, name) }) { sectionForm = false }
                }
                FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("template-section-cancel"), !state.busy) { sectionForm = false }
            }
        }
    }
    sectionOptions?.let { section ->
        FcBottomSheet(stringResource(R.string.templates_section_actions), { sectionOptions = null }) {
            FcActionRow(stringResource(R.string.common_rename), Modifier.testTag("template-section-rename"), enabled = !state.busy) { renameSection = section; sectionOptions = null; sectionForm = true }
            FcActionRow(stringResource(R.string.common_move_up), Modifier.testTag("template-section-up"), enabled = !state.busy) {
                change({ state.reorder(content!!, section.sectionID.value, -1) }) { sectionOptions = null }
            }
            FcActionRow(stringResource(R.string.common_move_down), Modifier.testTag("template-section-down"), enabled = !state.busy) {
                change({ state.reorder(content!!, section.sectionID.value, 1) }) { sectionOptions = null }
            }
            FcActionRow(stringResource(R.string.templates_delete_section), Modifier.testTag("template-section-delete"), destructive = true, enabled = !state.busy) {
                sectionOptions = null
                if (content!!.exercises.none { it.sectionID == section.sectionID }) {
                    change({ state.deleteSection(section.sectionID, SessionSectionDeletionDisposition.DeleteWithExercises) })
                } else confirmSection = section
            }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("template-section-options-cancel")) { sectionOptions = null }
        }
    }
    exerciseOptions?.let { row ->
        FcBottomSheet(stringResource(R.string.templates_exercise_actions), { exerciseOptions = null }, skipPartiallyExpanded = true) {
            FcActionRow(stringResource(R.string.templates_planned_sets), Modifier.testTag("template-planned-sets"), enabled = !state.busy) { planned = row; exerciseOptions = null }
            FcActionRow(stringResource(R.string.templates_move_to_section), Modifier.testTag("template-exercise-move"), enabled = !state.busy) { moving = row.templateExerciseID; exerciseOptions = null }
            FcActionRow(stringResource(R.string.common_move_up), Modifier.testTag("template-exercise-up"), enabled = !state.busy) {
                change({ state.reorder(content!!, row.templateExerciseID.value, -1) }) { exerciseOptions = null }
            }
            FcActionRow(stringResource(R.string.common_move_down), Modifier.testTag("template-exercise-down"), enabled = !state.busy) {
                change({ state.reorder(content!!, row.templateExerciseID.value, 1) }) { exerciseOptions = null }
            }
            FcActionRow(stringResource(R.string.templates_remove_exercise), Modifier.testTag("template-exercise-remove"), destructive = true, enabled = !state.busy) { removeExercise = row.templateExerciseID; exerciseOptions = null }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("template-exercise-options-cancel")) { exerciseOptions = null }
        }
    }
    if (moving != null && content != null) SectionTargetSheet(content.sections, state.busy, "template-move", { moving = null }) { target ->
        change({ state.moveExercise(moving!!, target) }) { moving = null }
    }
    confirmSection?.let { section ->
        FcConfirmationDialog(stringResource(R.string.templates_delete_section_title, section.name), stringResource(R.string.templates_delete_section_message), stringResource(R.string.templates_delete_section),
            { change({ state.deleteSection(section.sectionID, SessionSectionDeletionDisposition.MoveExercisesTo(null)) }) { confirmSection = null } },
            { if (!state.busy) confirmSection = null }, cancelTitle = stringResource(R.string.common_cancel), tag = "template-delete-section-confirm")
    }
    removeExercise?.let { exercise -> FcConfirmationDialog(stringResource(R.string.templates_remove_exercise), stringResource(R.string.templates_remove_exercise_message), stringResource(R.string.templates_remove_confirm),
        { change({ state.removeExercise(exercise) }) { removeExercise = null } }, { if (!state.busy) removeExercise = null }, cancelTitle = stringResource(R.string.common_cancel), tag = "template-remove-confirm") }
    if (deleteTemplate) FcConfirmationDialog(stringResource(R.string.templates_delete), stringResource(R.string.templates_delete_message), stringResource(R.string.common_delete), {
        scope.launch { state.delete(id) { deleteTemplate = false; onBack() } }
    }, { if (!state.busy) deleteTemplate = false }, cancelTitle = stringResource(R.string.common_cancel), tag = "template-delete-confirm")
    planned?.let { row -> PlannedSetsSheet(state, row, displayName = resolvedExerciseName(row)) { planned = null } }
}

@Composable
private fun SectionTargetSheet(sections: List<SectionRecord>, busy: Boolean, tag: String, onDismiss: () -> Unit, onSelect: (SectionID?) -> Unit) {
    FcBottomSheet(stringResource(R.string.templates_move_to_section), { if (!busy) onDismiss() }) {
        Column(Modifier.fillMaxWidth().heightIn(max = FcComponentMetrics.row * 6).verticalScroll(rememberScrollState()).testTag("$tag-content")) {
            FcActionRow(stringResource(R.string.templates_unsectioned), Modifier.testTag("$tag-unsectioned"), enabled = !busy) { onSelect(null) }
            sections.forEach { target -> FcActionRow(target.name, Modifier.testTag("$tag-${target.sectionID.value}"), enabled = !busy) { onSelect(target.sectionID) } }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("$tag-cancel"), !busy, onDismiss)
        }
    }
}
