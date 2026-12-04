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
import androidx.compose.ui.platform.testTag
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.archive.ArchiveSessionFilter
import com.ignacioli.finecoach.core.archive.ViewerDateRangePreset
import com.ignacioli.finecoach.core.domain.common.BodyPart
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
import java.time.ZoneId

private enum class ViewerFilterSheet { DATE, FOCUS }

/** M2-12 训练记录列表与筛选 (in-memory only). */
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
    val sessions = remember(content, filter) {
        runCatching { content.sessions(filter) }.getOrDefault(emptyList())
    }
    val hasChipFilters = datePreset != null || focus.isNotEmpty()

    FcPageSecondary(
        title = "训练记录",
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
                    title = "搜索动作名称",
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.testTag("viewer-records-search"),
                )
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    FcFilterChip(
                        title = "日期范围",
                        selected = datePreset != null,
                        modifier = Modifier.testTag("viewer-records-filter-date"),
                    ) { sheet = ViewerFilterSheet.DATE }
                    FcFilterChip(
                        title = "训练重点",
                        selected = focus.isNotEmpty(),
                        modifier = Modifier.testTag("viewer-records-filter-focus"),
                    ) {
                        focusDraft = focus
                        sheet = ViewerFilterSheet.FOCUS
                    }
                }
                if (hasChipFilters) {
                    val summaryParts = buildList {
                        ArchiveViewerPresentation.joinedBodyParts(focus)?.let { add("训练重点 $it") }
                        datePreset?.let { add(it.title) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FcText(
                            "已筛选：${summaryParts.joinToString(" · ")}",
                            Modifier.weight(1f).testTag("viewer-records-filter-summary"),
                            style = FcTypography.caption,
                            color = FcColors.textSecondary,
                        )
                        Spacer(Modifier.width(FcSpacing.space2))
                        FcLinkButton(
                            title = "清除筛选",
                            modifier = Modifier.testTag("viewer-records-filter-clear"),
                        ) {
                            datePreset = null
                            focus = emptySet()
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                FcSectionLabel("${sessions.size} 次训练", Modifier.testTag("viewer-records-count"))
                if (sessions.isEmpty()) {
                    FcText(
                        "没有符合条件的训练记录",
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
                                    title = ArchiveViewerPresentation.day(session.localDate),
                                    modifier = Modifier.testTag("viewer-records-row-$index"),
                                    subtitle = ArchiveViewerPresentation.sessionMeta(session),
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
            title = "日期范围",
            onDismiss = { sheet = null },
            skipPartiallyExpanded = true,
        ) {
            FlowRow(
                Modifier.fillMaxWidth().testTag("viewer-records-date-sheet"),
                horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2),
            ) {
                FcFilterChip(
                    title = "全部",
                    selected = datePreset == null,
                    modifier = Modifier.testTag("viewer-records-date-all"),
                ) {
                    datePreset = null
                    sheet = null
                }
                ViewerDateRangePreset.entries.forEach { preset ->
                    FcFilterChip(
                        title = preset.title,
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
            title = "训练重点",
            onDismiss = { sheet = null },
            subtitle = "选中多个部位时，命中任一部位即显示。",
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
                    title = "完成",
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
