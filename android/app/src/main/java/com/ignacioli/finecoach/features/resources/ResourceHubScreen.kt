// fictional-data: generic resource labels only; no personal data or seed records.
package com.ignacioli.finecoach.features.resources

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.navigation.S1Routes
import com.ignacioli.finecoach.storage.repository.ExerciseRepository

internal class ResourceHubState {
    internal sealed interface ExerciseSummaryState {
        data object LoadError : ExerciseSummaryState
        data object Unavailable : ExerciseSummaryState
        data class Counts(val builtIn: Int, val custom: Int) : ExerciseSummaryState
    }

    internal sealed interface TemplateSummaryState {
        data object LoadError : TemplateSummaryState
        data class Count(val total: Int) : TemplateSummaryState
    }

    var exerciseSummaryState by mutableStateOf<ExerciseSummaryState?>(null)
        private set
    var templateSummaryState by mutableStateOf<TemplateSummaryState?>(null)
        private set

    fun exerciseSummary(context: Context): String? = exerciseSummaryState?.let {
        when (it) {
            ExerciseSummaryState.LoadError -> context.getString(R.string.resources_exercises_load_error)
            ExerciseSummaryState.Unavailable -> context.getString(R.string.resources_exercises_unavailable)
            is ExerciseSummaryState.Counts -> context.getString(R.string.resources_exercises_summary, it.builtIn, it.custom)
        }
    }

    fun templateSummary(context: Context): String? = templateSummaryState?.let {
        when (it) {
            TemplateSummaryState.LoadError -> context.getString(R.string.resources_templates_load_error)
            is TemplateSummaryState.Count -> context.resources.getQuantityString(R.plurals.resources_templates_summary, it.total, it.total)
        }
    }

    suspend fun load(exercises: ExerciseRepository, templates: TemplateUseCases) {
        exerciseSummaryState = when (val result = exercises.listCatalog()) {
            is ApplicationResult.Failure -> ExerciseSummaryState.LoadError
            is ApplicationResult.Success -> if (exercises.catalogUnavailable) ExerciseSummaryState.Unavailable else {
                val active = result.value.filter { it.lifecycle == ExerciseLifecycle.active && !it.isRetired }
                ExerciseSummaryState.Counts(
                    active.count { it.kind == ExerciseKind.builtIn },
                    active.count { it.kind == ExerciseKind.custom },
                )
            }
        }
        templateSummaryState = when (val result = templates.list()) {
            is ApplicationResult.Failure -> TemplateSummaryState.LoadError
            is ApplicationResult.Success -> TemplateSummaryState.Count(result.value.size)
        }
    }
}

/** Coach-owned resources; neither row mutates student or training data. */
@Composable
fun ResourceHubScreen(exercises: ExerciseRepository, templates: TemplateUseCases,
    onNavigate: (String) -> Unit, onBack: () -> Unit) {
    val state = remember { ResourceHubState() }
    LaunchedEffect(exercises, templates) { state.load(exercises, templates) }
    val exerciseSubtitle = when (val s = state.exerciseSummaryState) {
        null -> null
        ResourceHubState.ExerciseSummaryState.LoadError -> stringResource(R.string.resources_exercises_load_error)
        ResourceHubState.ExerciseSummaryState.Unavailable -> stringResource(R.string.resources_exercises_unavailable)
        is ResourceHubState.ExerciseSummaryState.Counts -> stringResource(R.string.resources_exercises_summary, s.builtIn, s.custom)
    }
    val templateSubtitle = when (val s = state.templateSummaryState) {
        null -> null
        ResourceHubState.TemplateSummaryState.LoadError -> stringResource(R.string.resources_templates_load_error)
        is ResourceHubState.TemplateSummaryState.Count -> pluralStringResource(R.plurals.resources_templates_summary, s.total, s.total)
    }
    FcPageSecondary(stringResource(R.string.nav_resources), onBack, tag = "resource-hub") {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).testTag("resource-hub-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcHubRow(stringResource(R.string.resources_exercises_title), painterResource(R.drawable.ic_ms_grid_view), Modifier.testTag("resource-hub-exercises"), subtitle = exerciseSubtitle,
                    mode = FcRowMode.Action { onNavigate(S1Routes.EXERCISES) })
                FcListRowDivider()
                FcHubRow(stringResource(R.string.templates_title), painterResource(R.drawable.ic_ms_list_alt), Modifier.testTag("resource-hub-templates"), subtitle = templateSubtitle,
                    mode = FcRowMode.Action { onNavigate(S1Routes.TEMPLATES) })
                FcListRowDivider()
            }
            FcText(stringResource(R.string.resources_footer_hint), style = FcTypography.caption, color = FcColors.textSecondary)
        }
    }
}
