package com.ignacioli.finecoach.features.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcListRow
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcRowMode
import com.ignacioli.finecoach.designsystem.FcSearchField
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography
import com.ignacioli.finecoach.designsystem.LocalFcCompactRows
import com.ignacioli.finecoach.designsystem.rememberExerciseCatalogMetadata

/**
 * M2-16 exercise info (text only, no images, non-clickable rows).
 * Built-in exercises carry an equipment icon; custom and session-only exercises leave the leading slot empty.
 */
@Composable
fun ViewerExercisesScreen(
    content: ArchiveReadContent,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = LocalFcCompactRows.current,
) {
    val context = LocalContext.current
    val locale = AppLocale.currentLocale()
    val catalogMetadata = rememberExerciseCatalogMetadata()
    var query by remember { mutableStateOf("") }
    val total = remember(content) { runCatching { content.exercises().size }.getOrDefault(0) }
    val entries = remember(content, query, catalogMetadata) {
        runCatching { content.exercises(nameQuery = query, catalogMetadata = catalogMetadata) }.getOrDefault(emptyList())
    }

    FcPageSecondary(
        title = stringResource(R.string.archive_module_exercise_info),
        onBack = onBack,
        modifier = modifier.testTag("viewer-exercises-root"),
        subtitle = pluralStringResource(R.plurals.viewer_exercises_subtitle, total, total),
        tag = "viewer-exercises",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("viewer-exercises-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            FcSearchField(
                title = stringResource(R.string.viewer_records_search_placeholder),
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.testTag("viewer-exercises-search"),
            )
            if (entries.isEmpty()) {
                FcText(
                    stringResource(R.string.viewer_exercises_empty),
                    Modifier.fillMaxWidth().padding(vertical = FcSpacing.space2).testTag("viewer-exercises-empty"),
                    style = FcTypography.caption,
                    color = FcColors.textSecondary,
                )
            } else {
                CompositionLocalProvider(LocalFcCompactRows provides compact) {
                    Column(Modifier.fillMaxWidth()) {
                        FcListRowDivider()
                        entries.forEachIndexed { index, entry ->
                            val icon = ArchiveViewerPresentation.exerciseIcon(entry)
                            FcListRow(
                                title = ArchiveViewerPresentation.exerciseName(
                                    entry = entry,
                                    locale = locale,
                                    context = context,
                                    catalogMetadata = catalogMetadata,
                                ),
                                modifier = Modifier.testTag("viewer-exercises-row-$index"),
                                subtitle = ArchiveViewerPresentation.exerciseMeta(entry, locale, context),
                                mode = FcRowMode.Informational,
                                leading = icon?.let { painterResource(it.drawable) },
                                reservesLeading = true,
                                exerciseLibrary = true,
                            )
                            FcListRowDivider()
                        }
                    }
                }
            }
        }
    }
}
