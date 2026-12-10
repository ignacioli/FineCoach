package com.ignacioli.finecoach.features.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.archive.ArchiveSessionFilter
import com.ignacioli.finecoach.core.archive.ViewerDateRangePreset
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.designsystem.FcBodyPartPicker
import com.ignacioli.finecoach.designsystem.FcBottomSheet
import com.ignacioli.finecoach.designsystem.FcButton
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcFilterChip
import com.ignacioli.finecoach.designsystem.FcLinkButton
import com.ignacioli.finecoach.designsystem.FcListRow
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcRowMode
import com.ignacioli.finecoach.designsystem.FcSearchField
import com.ignacioli.finecoach.designsystem.FcSectionLabel
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography
import com.ignacioli.finecoach.designsystem.LocalFcCompactRows
import com.ignacioli.finecoach.designsystem.rememberExerciseCatalogMetadata
import java.time.ZoneId

private enum class ViewerFilterSheet { DATE, FOCUS }

/** M2-12 training records list & filters (in-memory only). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ViewerRecordsScreen(
    content: ArchiveReadContent,
    zone: ZoneId,
    onOpenSession: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialDatePreset: ViewerDateRangePreset? = null,
    initialFocus: Set<BodyPart> = emptySet(),
    compact: Boolean = LocalFcCompactRows.current,
) {
    val context = LocalContext.current
    val locale = AppLocale.currentLocale()
    val catalogMetadata = rememberExerciseCatalogMetadata()
    var datePreset by remember(initialDatePreset) { mutableStateOf(initialDatePreset) }
    var focus by remember(initialFocus) { mutableStateOf(initialFocus) }
    var focusDraft by remember { mutableStateOf(focus) }
    var query by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf<ViewerFilterSheet?>(null) }

    val refDay = remember(content, zone) { content.referenceDay(zone) }
    val filter = ArchiveSessionFilter(
        dateRange = datePreset?.range(refDay),
        trainingFocus = focus,
        exerciseNameQuery = if (content.isNameSearchAvailable) query else null,
    )
    val sessions = remember(content, filter, catalogMetadata) {
        runCatching { content.sessions(filter, catalogMetadata) }.getOrDefault(emptyList())
    }
    val hasChipFilters = datePreset != null || focus.isNotEmpty()

    FcPageSecondary(
        title = stringResource(R.string.archive_module_training_records),
        onBack = onBack,
        modifier = modifier.testTag("viewer-records-root"),
        tag = "viewer-records",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("viewer-records-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            if (content.isNameSearchAvailable) {
                FcSearchField(
                    title = stringResource(R.string.viewer_records_search_placeholder),
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.testTag("viewer-records-search"),
                )
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    FcFilterChip(
                        title = stringResource(R.string.history_filter_date_range),
                        selected = datePreset != null,
                        modifier = Modifier.testTag("viewer-records-filter-date"),
                    ) { sheet = ViewerFilterSheet.DATE }
                    FcFilterChip(
                        title = stringResource(R.string.history_filter_focus),
                        selected = focus.isNotEmpty(),
                        modifier = Modifier.testTag("viewer-records-filter-focus"),
                    ) {
                        focusDraft = focus
                        sheet = ViewerFilterSheet.FOCUS
                    }
                }
                if (hasChipFilters) {
                    val summaryParts = buildList {
                        ArchiveViewerPresentation.joinedBodyParts(focus, locale, context)
                            ?.let { add(stringResource(R.string.history_summary_focus, it)) }
                        datePreset?.let { add(stringResource(it.titleRes)) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FcText(
                            stringResource(R.string.history_filter_summary, summaryParts.joinToString(" · ")),
                            Modifier.weight(1f).testTag("viewer-records-filter-summary"),
                            style = FcTypography.caption,
                            color = FcColors.textSecondary,
                        )
                        Spacer(Modifier.width(FcSpacing.space2))
                        FcLinkButton(
                            title = stringResource(R.string.history_filter_clear),
                            modifier = Modifier.testTag("viewer-records-filter-clear"),
                        ) {
                            datePreset = null
                            focus = emptySet()
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                FcSectionLabel(
                    pluralStringResource(R.plurals.history_session_count, sessions.size, sessions.size),
                    Modifier.testTag("viewer-records-count"),
                )
                if (sessions.isEmpty()) {
                    FcText(
                        stringResource(R.string.viewer_records_empty),
                        Modifier.fillMaxWidth().padding(vertical = FcSpacing.space2).testTag("viewer-records-empty"),
                        style = FcTypography.caption,
                        color = FcColors.textSecondary,
                    )
                } else {
                    CompositionLocalProvider(LocalFcCompactRows provides compact) {
                        Column(Modifier.fillMaxWidth()) {
                            FcListRowDivider()
                            sessions.forEachIndexed { index, session ->
                                FcListRow(
                                    title = ArchiveViewerPresentation.day(session.localDate, locale),
                                    modifier = Modifier.testTag("viewer-records-row-$index"),
                                    subtitle = ArchiveViewerPresentation.sessionMeta(session, locale, context),
                                    mode = FcRowMode.Action { onOpenSession(session.key) },
                                )
                                FcListRowDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    when (sheet) {
        ViewerFilterSheet.DATE -> FcBottomSheet(
            title = stringResource(R.string.history_filter_date_range),
            onDismiss = { sheet = null },
            skipPartiallyExpanded = true,
        ) {
            FlowRow(
                Modifier.fillMaxWidth().testTag("viewer-records-date-sheet"),
                horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2),
            ) {
                FcFilterChip(
                    title = stringResource(R.string.common_all),
                    selected = datePreset == null,
                    modifier = Modifier.testTag("viewer-records-date-all"),
                ) {
                    datePreset = null
                    sheet = null
                }
                ViewerDateRangePreset.entries.forEach { preset ->
                    FcFilterChip(
                        title = stringResource(preset.titleRes),
                        selected = datePreset == preset,
                        modifier = Modifier.testTag("viewer-records-date-${preset.days}"),
                    ) {
                        datePreset = preset
                        sheet = null
                    }
                }
            }
        }
        ViewerFilterSheet.FOCUS -> FcBottomSheet(
            title = stringResource(R.string.history_filter_focus),
            onDismiss = { sheet = null },
            subtitle = stringResource(R.string.history_filter_focus_hint),
            skipPartiallyExpanded = true,
        ) {
            Column(
                Modifier.fillMaxWidth().testTag("viewer-records-focus-sheet"),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space3),
            ) {
                FcBodyPartPicker(
                    selected = focusDraft.map { BodyPart.entries.indexOf(it) }.toSet(),
                    onToggle = { index ->
                        val part = BodyPart.entries[index]
                        focusDraft = if (part in focusDraft) focusDraft - part else focusDraft + part
                    },
                    tag = "viewer-records-focus-part",
                )
                FcButton(
                    title = stringResource(R.string.common_done),
                    modifier = Modifier.testTag("viewer-records-focus-done"),
                ) {
                    focus = focusDraft
                    sheet = null
                }
            }
        }
        null -> Unit
    }
}
