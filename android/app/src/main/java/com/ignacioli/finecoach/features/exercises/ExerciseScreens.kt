package com.ignacioli.finecoach.features.exercises

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.launch

/** State commands live here to keep this refactor within the screen file's ownership. */
internal suspend fun ExerciseUiState.createLibraryExercise(query: String, mode: RecordMode) {
    perform({ useCases.createCustom(query, mode) }) { }
    if (error == null) search(query)
}

internal suspend fun ExerciseUiState.saveCustomExercise(item: ExerciseRecord?, name: String, mode: RecordMode, onSaved: () -> Unit) {
    perform({ item?.let { useCases.updateCustom(it.exerciseID, name, mode) }
        ?: useCases.createCustom(name, mode) }) { onSaved() }
}

internal suspend fun ExerciseUiState.setCustomExerciseArchived(record: ExerciseRecord, active: Boolean, onSaved: (ExerciseRecord) -> Unit) {
    perform({ if (active) useCases.archiveCustom(record.exerciseID)
        else useCases.restoreCustom(record.exerciseID) }, onSaved)
}

@Composable
fun ExercisePicker(state: ExerciseUiState, onSelect: suspend (ExerciseSelection) -> ApplicationResult<Unit>,
    onDismiss: () -> Unit) = ExercisePicker(state, onSelect, null, onDismiss = onDismiss)

/** Used by T013a and templates. No template route or template state is required. */

@Composable
fun ExercisePicker(
    state: ExerciseUiState,
    onSelect: suspend (ExerciseSelection) -> ApplicationResult<Unit>,
    studentID: StudentID?,
    isTemplateContext: Boolean = false,
    onTemplate: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(RecordMode.weightReps) }
    var muscle by remember { mutableStateOf<String?>(null) }
    var equipment by remember { mutableStateOf<String?>(null) }
    var filters by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(query, muscle, equipment, studentID, isTemplateContext) { listState.scrollToItem(0) }
    LaunchedEffect(query, studentID, isTemplateContext) {
        state.reload(query, studentID = studentID, recentEnabled = !isTemplateContext)
    }

    val libraryTabTitle = stringResource(R.string.session_tab_library)
    val templateTabTitle = stringResource(R.string.session_tab_template)
    FcBottomSheet(stringResource(R.string.session_add_exercise_button), onDismiss = { if (!state.busy) onDismiss() }, modifier = Modifier.testTag(if (onTemplate != null) "conformance:Sheet" else "exercise-picker"), skipPartiallyExpanded = true, panelFlow = onTemplate != null) {
Column(Modifier.fillMaxWidth().weight(1f, fill = false).then(if (onTemplate != null) Modifier.testTag("exercise-picker") else Modifier), verticalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
if (onTemplate != null) Row(Modifier.fillMaxWidth().padding(horizontal = FcSpacing.space4).testTag("session-add-tabs"), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
    FcFilterChip(libraryTabTitle, true, Modifier.testTag("session-add-library"), visualModifier = Modifier.testTag("conformance:Tab · $libraryTabTitle")) {}
    FcFilterChip(templateTabTitle, false, Modifier.testTag("session-apply-template"), visualModifier = Modifier.testTag("conformance:Tab · $templateTabTitle"), onClick = onTemplate)
}
LazyColumn(Modifier.fillMaxWidth().imePadding().then(if (onTemplate != null) Modifier.weight(1f, fill = false) else Modifier.heightIn(max = FcComponentMetrics.row * 7))
            .testTag("exercise-picker-content"), state = listState) {
        item("search") {
            Box(Modifier.then(if (onTemplate != null) Modifier.padding(horizontal = FcSpacing.space4) else Modifier)) { ExerciseSearchRow(query, { query = it }, equipment != null, "exercise-search", "exercise-picker", showFilters = !isTemplateContext) { filters = true } }
            Spacer(Modifier.height(FcSpacing.space2))
        }
        if (!isTemplateContext) item("muscles") {
            ExerciseMuscleChips(muscle, { muscle = it }, "exercise-picker")
            Spacer(Modifier.height(FcSpacing.space2))
        }
        exerciseBrowseRows(state, query, muscle, equipment, "exercise-picker",
            { "exercise-select-${it.exerciseID.value}" }, !state.busy, showRecent = !isTemplateContext,
            contentModifier = if (onTemplate != null) Modifier.padding(horizontal = FcSpacing.space4) else Modifier) { item ->
            scope.launch { state.perform({ onSelect(state.selection(item)) }) { onDismiss() } }
        }
        item("mode") {
            Spacer(Modifier.height(FcSpacing.space2))
            ExerciseModePicker(mode, { mode = it }, !state.busy, "quick-mode")
            Spacer(Modifier.height(FcSpacing.space2))
        }
        if (state.catalogUnavailable) item("catalog-error") {
            FcListRow(stringResource(R.string.resources_exercises_unavailable), Modifier.testTag("exercise-catalog-unavailable"))
            Spacer(Modifier.height(FcSpacing.space2))
        }
        state.error?.let { error -> item("error") {
            FcListRow(exerciseErrorTitle(error), Modifier.testTag("exercise-error"))
            Spacer(Modifier.height(FcSpacing.space2))
        } }
        item("session-only") {
            FcButton(stringResource(R.string.exercise_session_only), Modifier.testTag("exercise-session-only"), !state.busy && query.isNotBlank()) {
                scope.launch { state.perform({ onSelect(ExerciseSelection(query.trim(), mode, ExerciseSourceKind.sessionOnly, null)) }) { onDismiss() } }
            }
            Spacer(Modifier.height(FcSpacing.space2))
        }
        item("create-library") {
            FcSecondaryButton(stringResource(R.string.exercise_save_to_library), Modifier.testTag("exercise-create-library"), !state.busy && query.isNotBlank()) {
                scope.launch {
                    // Explicit library creation is durable independently of the consuming feature.
                    state.createLibraryExercise(query, mode)
                }
            }
            Spacer(Modifier.height(FcSpacing.space2))
        }
        item("cancel") {
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("exercise-picker-cancel"), !state.busy, onDismiss)
        }
        }
    }
    }
    if (filters && !isTemplateContext) ExerciseFilterSheet(equipment, { equipment = it }, null, {}, "exercise-picker", { filters = false })
}

/** Feature composition of existing DS components; both surfaces share the same browse anatomy. */
@Composable
private fun ExerciseSearchRow(query: String, onQuery: (String) -> Unit, active: Boolean,
    searchTag: String, prefix: String, showFilters: Boolean = true, onFilters: () -> Unit) {
    val filteredDescription = if (active) stringResource(R.string.exercise_filtered) else ""
    Row(Modifier.fillMaxWidth().testTag("$prefix-search-row"), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        FcSearchField(stringResource(R.string.exercise_search_placeholder), query, onQuery, Modifier.weight(1f).testTag(searchTag),
            visualModifier = if (prefix == "exercise-library" || prefix == "exercise-picker") Modifier.testTag("conformance:Search") else Modifier)
        if (showFilters) FcTitleIconButton(stringResource(R.string.exercise_filter), painterResource(if (active) R.drawable.ic_ms_filter_alt_filled else R.drawable.ic_ms_filter_alt),
            Modifier.testTag("$prefix-filter").semantics { stateDescription = filteredDescription },
            visualModifier = if (prefix == "exercise-library" || prefix == "exercise-picker") Modifier.testTag("conformance:icon / filter") else Modifier, onClick = onFilters)
    }
}

@Composable
private fun ExerciseMuscleChips(muscle: String?, onMuscle: (String?) -> Unit, prefix: String) {
    val locale = AppLocale.currentLocale()
    Row(Modifier.fillMaxWidth().testTag("$prefix-muscles").horizontalScroll(rememberScrollState())
        .then(if (prefix == "exercise-library" || prefix == "exercise-picker") Modifier.padding(horizontal = FcSpacing.space4) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        FcFilterChip(stringResource(R.string.common_all), muscle == null, Modifier.testTag("$prefix-muscle-all"),
            visualModifier = if (prefix == "exercise-library" || prefix == "exercise-picker") Modifier.testTag("conformance:Chip") else Modifier) { onMuscle(null) }
        ExerciseBrowse.muscles.forEach { value ->
            val label = BodyPart.fromCatalogLabel(value)?.localizedLabel(locale) ?: value
            FcFilterChip(label, muscle == value, Modifier.testTag("$prefix-muscle-$value"),
                visualModifier = if (prefix == "exercise-library" || prefix == "exercise-picker") Modifier.testTag("conformance:Chip") else Modifier) { onMuscle(value) }
        }
    }
}

@Composable
private fun ExerciseFilterSheet(equipment: String?, onEquipment: (String?) -> Unit, hidden: Boolean?,
    onHidden: (Boolean) -> Unit, prefix: String, onDismiss: () -> Unit) {
    val locale = AppLocale.currentLocale()
    FcBottomSheet(stringResource(R.string.exercise_filter), onDismiss, Modifier.testTag("$prefix-filter-sheet"), skipPartiallyExpanded = true) {
        Column(Modifier.fillMaxWidth().heightIn(max = FcComponentMetrics.row * 7)
            .verticalScroll(rememberScrollState()).testTag("$prefix-filter-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
            FcSectionLabel(stringResource(R.string.exercise_equipment))
            FlowRow(Modifier.fillMaxWidth().testTag("$prefix-equipment"), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                FcFilterChip(stringResource(R.string.common_all), equipment == null, Modifier.testTag("$prefix-equipment-all")) { onEquipment(null) }
                ExerciseBrowse.equipment.forEach { value ->
                    val label = EquipmentClass.fromCatalogLabel(value)?.localizedLabel(locale) ?: value
                    FcFilterChip(label, equipment == value, Modifier.testTag("$prefix-equipment-$value")) { onEquipment(value) }
                }
            }
            if (hidden != null) {
                val showHiddenLabel = stringResource(R.string.exercise_show_hidden)
                FcListRowDivider()
                FcLabelValueRow(showHiddenLabel, trailingControl = true) {
                    FcToggle(showHiddenLabel, hidden, onHidden, Modifier.testTag("exercise-show-hidden"))
                }

            }
            FcLinkButton(stringResource(R.string.common_done), Modifier.fillMaxWidth().testTag("$prefix-filter-done"), onClick = onDismiss)
        }
    }
}

private fun LazyListScope.exerciseBrowseRows(state: ExerciseUiState, query: String, muscle: String?, equipment: String?,
    prefix: String, rowTag: (ExerciseRecord) -> String, enabled: Boolean = true, showRecent: Boolean = true,
    contentModifier: Modifier = Modifier,
    onClick: (ExerciseRecord) -> Unit) {
    val recent = state.recentEntries
    val library = prefix == "exercise-library" || (prefix == "exercise-picker" && showRecent)
    val divider = if (library) Modifier.testTag("conformance:Divider") else Modifier
    state.historyError?.let { error -> item("$prefix-history-error") {
        Column(contentModifier) { FcListRow(exerciseErrorTitle(error), Modifier.testTag("$prefix-history-error")) }
    } }
    fun addSection(key: String, titleProvider: @Composable () -> String, tag: String, entries: List<ExerciseRecord>, tagForRow: (ExerciseRecord) -> String) {
        item("$prefix-$key-header") {
            Column(Modifier.fillMaxWidth().then(contentModifier)) {
                FcSectionLabel(titleProvider(), Modifier.testTag(tag))
                Spacer(Modifier.height(FcSpacing.space2))
                FcListRowDivider(divider)
            }
        }
        // Recent and catalog sections intentionally contain the same exercise IDs.
        items(entries, key = { "$prefix-$key-${it.exerciseID.value}" }) { exercise ->
            Column(Modifier.fillMaxWidth().then(contentModifier)) {
                ExerciseBrowseRow(state, exercise, tagForRow(exercise), enabled, library, onClick)
                FcListRowDivider(divider)
            }
        }
        item("$prefix-$key-footer") { Spacer(Modifier.height(FcSpacing.space4)) }
    }
    if (showRecent && ExerciseBrowse.showsRecent(query, muscle, equipment, recent)) {
        addSection("recent", { stringResource(R.string.exercise_recent) }, "$prefix-recent", recent) { "$prefix-recent-${it.exerciseID.value}" }
    }
    state.sections(muscle, equipment).forEach { section ->
        addSection("section-${section.id}", {
            val locale = AppLocale.currentLocale()
            val title = when (section.id) {
                "custom" -> stringResource(R.string.exercise_section_custom)
                "uncategorized" -> stringResource(R.string.exercise_section_uncategorized)
                else -> BodyPart.fromCatalogLabel(section.id)?.localizedLabel(locale) ?: section.id
            }
            "$title · ${section.entries.size}"
        }, "$prefix-section-${section.id}", section.entries, rowTag)
    }
}

@Composable
private fun ExerciseBrowseRow(state: ExerciseUiState, item: ExerciseRecord, tag: String, enabled: Boolean,
    library: Boolean, onClick: (ExerciseRecord) -> Unit) {
    val locale = AppLocale.currentLocale()
    val icon = state.metadata[item.exerciseID].takeIf { item.kind == ExerciseKind.builtIn }?.let {
        FcEquipmentIcon.icon(it.equipmentClass, it.primaryMuscleGroup)
    }
    FcListRow(state.selection(item, locale).name, Modifier.testTag(tag), subtitle = state.subtitle(item),
        leading = state.metadata[item.exerciseID].takeIf { item.kind == ExerciseKind.builtIn }?.let { facet ->
            FcEquipmentIcon.icon(facet.equipmentClass, facet.primaryMuscleGroup)?.let { painterResource(it.drawable) }
        }, reservesLeading = true, favorite = state.preference(item.exerciseID).isFavorite,
        exerciseLibrary = library,
        leadingModifier = if (library && icon != null) Modifier.testTag("conformance:icon / ${icon.name.replace('_', '-')}") else Modifier,
        disclosureVisualTag = if (library) "conformance:›" else null,
        mode = if (enabled) FcRowMode.Action { onClick(item) } else FcRowMode.Unavailable(stringResource(R.string.ds_save_saving)))
}

@Composable
internal fun ExerciseModePicker(mode: RecordMode, onChange: (RecordMode) -> Unit, enabled: Boolean, tag: String) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        RecordMode.entries.forEach { item ->
            FcFilterChip(exerciseModeTitle(item), mode == item, Modifier.testTag("$tag-${item.name}")) { if (enabled) onChange(item) }
        }
    }
}

@Composable
fun ExerciseLibraryScreen(state: ExerciseUiState, onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var hidden by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<ExerciseRecord?>(null) }
    var creating by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf<ExerciseRecord?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var muscle by remember { mutableStateOf<String?>(null) }
    var equipment by remember { mutableStateOf<String?>(null) }
    var filters by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    LaunchedEffect(query, hidden, refresh) { state.reload(query, hidden) }
    if (creating || edit != null) {
        CustomExerciseEditor(state, edit, { creating = false; edit = null; refresh++ })
        return
    }
    val listState = rememberLazyListState()
    LaunchedEffect(query, muscle, equipment, hidden) { listState.scrollToItem(0) }
    FcPlatformShell(onBack) {
        FcPageHeader(stringResource(R.string.resources_exercises_title), onBack = onBack, tag = "exercise-library", backVisualTag = "conformance:Back", trailingTitle = stringResource(R.string.exercise_add_custom), onTrailing = { creating = true })
        Spacer(Modifier.height(FcSpacing.space4))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(Modifier.requiredWidth(maxWidth + FcSpacing.space8).imePadding().testTag("exercise-library-content"), state = listState) {
                item("search") {
                    Box(Modifier.padding(horizontal = FcSpacing.space4)) {
                        ExerciseSearchRow(query, { query = it }, equipment != null || hidden, "exercise-library-search", "exercise-library") { filters = true }
                    }
                    Spacer(Modifier.height(FcSpacing.space4))
                }
                item("muscles") {
                    ExerciseMuscleChips(muscle, { muscle = it }, "exercise-library")
                    Spacer(Modifier.height(FcSpacing.space4))
                }
                if (state.catalogUnavailable) item("catalog-error") {
                    Column(Modifier.padding(horizontal = FcSpacing.space4)) { FcListRow(stringResource(R.string.resources_exercises_unavailable), Modifier.testTag("exercise-catalog-unavailable")) }
                }
                state.error?.let { error -> item("error") {
                    Column(Modifier.padding(horizontal = FcSpacing.space4)) { FcListRow(exerciseErrorTitle(error), Modifier.testTag("exercise-error")) }
                } }
                exerciseBrowseRows(state, query, muscle, equipment, "exercise-library",
                    { "exercise-options-${it.exerciseID.value}" }, contentModifier = Modifier.padding(horizontal = FcSpacing.space4)) { options = it }
            }
        }
    }
    if (filters) ExerciseFilterSheet(equipment, { equipment = it }, hidden, { hidden = it }, "exercise-library", { filters = false })
    options?.let { item ->
        DisposableEffect(state, item.exerciseID) {
            state.openPreferenceID = item.exerciseID
            onDispose { state.openPreferenceID = null }
        }
        val locale = AppLocale.currentLocale()
        val p = state.preference(item.exerciseID)
        val unilateral = p.isUnilateral ?: (state.metadata[item.exerciseID]?.isUnilateralByDefault ?: false)
        fun update(command: UpdateExercisePreferenceCommand) {
            scope.launch {
                state.updateLibraryPreference(command) {
                    refresh++
                }
            }
        }
        fun command(favorite: Boolean = p.isFavorite, isHidden: Boolean = p.isHidden,
            assisted: Boolean = p.isAssisted, unilateral: Boolean? = p.isUnilateral) =
            UpdateExercisePreferenceCommand(item.exerciseID, p.alias, favorite, isHidden, assisted, unilateral)
        val favoriteLabel = stringResource(R.string.exercise_favorite)
        val hideLabel = stringResource(R.string.exercise_hide)
        val assistedLabel = stringResource(R.string.exercise_assisted)
        val unilateralLabel = stringResource(R.string.exercise_unilateral)
        FcBottomSheet(state.displayName(item, locale), { options = null },
            subtitle = state.subtitle(item), skipPartiallyExpanded = true) {
            Column(Modifier.fillMaxWidth().imePadding().heightIn(max = FcComponentMetrics.row * 7)
                .verticalScroll(rememberScrollState()).testTag("exercise-options-content")) {
                FcListRowDivider()
                FcLabelValueRow(favoriteLabel, Modifier.testTag("exercise-favorite-row"), trailingControl = true) {
                    FcToggle(favoriteLabel, p.isFavorite, { update(command(favorite = it)) }, Modifier.testTag("exercise-favorite"), !state.busy)
                }
                FcListRowDivider()
                FcLabelValueRow(hideLabel, Modifier.testTag("exercise-hide-row"), trailingControl = true) {
                    FcToggle(hideLabel, p.isHidden, { update(command(isHidden = it)) }, Modifier.testTag("exercise-hide"), !state.busy)
                }
                FcListRowDivider()
                FcLabelValueRow(assistedLabel, Modifier.testTag("exercise-assisted-row"), trailingControl = true) {
                    FcToggle(assistedLabel, p.isAssisted, { update(command(assisted = it)) }, Modifier.testTag("exercise-assisted"), !state.busy)
                }
                FcListRowDivider()
                FcLabelValueRow(unilateralLabel, Modifier.testTag("exercise-unilateral-row"), trailingControl = true) {
                    FcToggle(unilateralLabel, unilateral, { update(command(unilateral = it)) }, Modifier.testTag("exercise-unilateral"), !state.busy)
                }
                FcListRowDivider()
                if (item.kind == ExerciseKind.custom) {
                    FcActionRow(stringResource(R.string.exercise_edit), Modifier.testTag("exercise-edit"), enabled = !state.busy) { options = null; edit = item }
                    FcListRowDivider()
                }
                state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("exercise-options-error")) }
            }
        }
    }
}

@Composable
fun CustomExerciseEditor(state: ExerciseUiState, existing: ExerciseRecord?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var item by remember(existing) { mutableStateOf(existing) }
    var name by remember(existing) { mutableStateOf(existing?.canonicalName ?: "") }
    var mode by remember(existing) { mutableStateOf(existing?.recordMode ?: RecordMode.weightReps) }
    val active = item?.lifecycle != ExerciseLifecycle.archived
    val back = { if (!state.busy) onBack() }
    BackHandler(onBack = back)
    FcPlatformShell(back) {
        FcPageHeader(stringResource(if (existing == null) R.string.exercise_new else R.string.exercise_edit), onBack = back, tag = "exercise-editor")
        Column(Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).testTag("exercise-editor-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
            FcTextField(stringResource(R.string.exercise_name), name, { name = it }, Modifier.testTag("exercise-name"), enabled = active && !state.busy)
            ExerciseModePicker(mode, { mode = it }, active && !state.busy, "exercise-mode")
            state.error?.let { FcListRow(exerciseErrorTitle(it), Modifier.testTag("exercise-error")) }
            FcButton(stringResource(R.string.common_save), Modifier.testTag("exercise-save"), active && !state.busy) {
                scope.launch { state.saveCustomExercise(item, name, mode) { onBack() } }
            }
            item?.let { record ->
                FcSecondaryButton(stringResource(if (active) R.string.exercise_archive_custom else R.string.exercise_restore_custom), Modifier.testTag("exercise-archive"), !state.busy) {
                    scope.launch { state.setCustomExerciseArchived(record, active) { item = it } }
                }
            }
            FcSecondaryButton(stringResource(R.string.common_cancel), Modifier.testTag("exercise-editor-cancel"), !state.busy, back)
        }
    }
}
