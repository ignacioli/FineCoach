package com.ignacioli.finecoach.features.viewer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.designsystem.FcActionRow
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcConfirmationDialog
import com.ignacioli.finecoach.designsystem.FcInlineResult
import com.ignacioli.finecoach.designsystem.FcLabelValueRow
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcResultVariant
import com.ignacioli.finecoach.designsystem.FcSectionLabel
import com.ignacioli.finecoach.designsystem.FcSegmentedSwitch
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography
import kotlinx.coroutines.launch

/**
 * M2-18 查看模式设置 & M2-20 删除本机档案确认.
 * Display settings write only display-settings.json; deletion uses visible destructive row + confirmation dialog.
 */
@Composable
fun ViewerSettingsScreen(
    state: ArchiveViewerState,
    onImportNewer: () -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialConfirmDelete: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var isConfirmingDelete by remember(initialConfirmDelete) { mutableStateOf(initialConfirmDelete) }

    fun triggerDelete() {
        scope.launch {
            if (state.deleteArchive()) {
                onDeleted()
            }
        }
    }

    FcPageSecondary(
        title = "设置",
        onBack = onBack,
        modifier = modifier.testTag("viewer-settings-root"),
        tag = "viewer-settings",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = FcSpacing.space6)
                .testTag("viewer-settings-content"),
        ) {
            FcSectionLabel("显示", Modifier.padding(top = FcSpacing.space4, bottom = FcSpacing.space2))
            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcLabelValueRow("重量", Modifier.testTag("viewer-settings-weight-row")) {
                    val options = listOf("kg", "lb")
                    val index = options.indexOf(state.settings.weightUnit).coerceAtLeast(0)
                    FcSegmentedSwitch(
                        options = options,
                        selection = index,
                        onSelect = { idx -> state.updateSettings { it.copy(weightUnit = options[idx]) } },
                        modifier = Modifier.testTag("viewer-settings-weight"),
                        tag = "viewer-settings-weight",
                    )
                }
                FcListRowDivider()
                FcLabelValueRow("围度与身高", Modifier.testTag("viewer-settings-length-row")) {
                    val options = listOf("cm", "in")
                    val index = options.indexOf(state.settings.lengthUnit).coerceAtLeast(0)
                    FcSegmentedSwitch(
                        options = options,
                        selection = index,
                        onSelect = { idx -> state.updateSettings { it.copy(lengthUnit = options[idx]) } },
                        modifier = Modifier.testTag("viewer-settings-length"),
                        tag = "viewer-settings-length",
                    )
                }
                FcListRowDivider()
                FcLabelValueRow("列表密度", Modifier.testTag("viewer-settings-density-row")) {
                    val values = listOf("standard", "compact")
                    val labels = listOf("标准", "紧凑")
                    val index = values.indexOf(state.settings.density).coerceAtLeast(0)
                    FcSegmentedSwitch(
                        options = labels,
                        selection = index,
                        onSelect = { idx -> state.updateSettings { it.copy(density = values[idx]) } },
                        modifier = Modifier.testTag("viewer-settings-density"),
                        tag = "viewer-settings-density",
                    )
                }
                FcListRowDivider()
            }
            FcText(
                "只改变这台设备上的显示，不改变档案内容。",
                Modifier.fillMaxWidth().padding(top = FcSpacing.space2).testTag("viewer-settings-note"),
                style = FcTypography.caption,
                color = FcColors.textSecondary,
            )
            if (state.settingsSaveFailed) {
                FcInlineResult(
                    variant = FcResultVariant.Failure,
                    title = "设置没有保存",
                    description = "稍后再试一次。",
                    icon = painterResource(R.drawable.ic_ms_priority_high),
                    modifier = Modifier.padding(top = FcSpacing.space2).testTag("viewer-settings-save-failed"),
                    tag = "viewer-settings-save-failed",
                )
            }
            FcSectionLabel("档案", Modifier.padding(top = FcSpacing.space6, bottom = FcSpacing.space2))
            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcActionRow(
                    title = "导入较新档案",
                    modifier = Modifier.testTag("viewer-settings-import-newer"),
                    enabled = !state.isDeleting,
                    onClick = onImportNewer,
                )
                FcListRowDivider()
                FcActionRow(
                    title = "删除本机档案",
                    modifier = Modifier.testTag("viewer-settings-delete"),
                    destructive = true,
                    enabled = !state.isDeleting,
                    trash = painterResource(R.drawable.ic_ms_delete),
                    onClick = { isConfirmingDelete = true },
                )
                FcListRowDivider()
            }
            if (state.deleteFailed) {
                FcInlineResult(
                    variant = FcResultVariant.Failure,
                    title = "删除失败",
                    description = "本机档案没有删除完成，再试一次。",
                    icon = painterResource(R.drawable.ic_ms_priority_high),
                    modifier = Modifier.padding(top = FcSpacing.space2).testTag("viewer-settings-delete-failed"),
                    retryTitle = "重试",
                    onRetry = if (!state.isDeleting) ({ triggerDelete() }) else null,
                    tag = "viewer-settings-delete-result",
                )
            }
        }
    }

    if (isConfirmingDelete) {
        FcConfirmationDialog(
            title = "删除本机档案？",
            message = "删除后这台设备上无法再查看档案，显示设置一并清除。不影响 Coach 的原始数据和档案文件本身。",
            confirmTitle = "删除",
            onConfirm = {
                isConfirmingDelete = false
                triggerDelete()
            },
            onDismiss = { isConfirmingDelete = false },
            cancelTitle = "取消",
            tag = "viewer-delete-confirm",
        )
    }
}
