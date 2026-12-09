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
import androidx.compose.ui.res.stringResource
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
 * M2-18 viewer settings & M2-20 delete local archive confirmation.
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
        title = stringResource(R.string.nav_settings),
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
            FcSectionLabel(
                stringResource(R.string.viewer_settings_display_section),
                Modifier.padding(top = FcSpacing.space4, bottom = FcSpacing.space2),
            )
            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcLabelValueRow(
                    stringResource(R.string.viewer_settings_weight),
                    Modifier.testTag("viewer-settings-weight-row"),
                ) {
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
                FcLabelValueRow(
                    stringResource(R.string.viewer_settings_length),
                    Modifier.testTag("viewer-settings-length-row"),
                ) {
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
                FcLabelValueRow(
                    stringResource(R.string.viewer_settings_density),
                    Modifier.testTag("viewer-settings-density-row"),
                ) {
                    val values = listOf("standard", "compact")
                    val labels = listOf(
                        stringResource(R.string.viewer_settings_density_standard),
                        stringResource(R.string.viewer_settings_density_compact),
                    )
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
                stringResource(R.string.viewer_settings_display_note),
                Modifier.fillMaxWidth().padding(top = FcSpacing.space2).testTag("viewer-settings-note"),
                style = FcTypography.caption,
                color = FcColors.textSecondary,
            )
            if (state.settingsSaveFailed) {
                FcInlineResult(
                    variant = FcResultVariant.Failure,
                    title = stringResource(R.string.viewer_settings_save_failed_title),
                    description = stringResource(R.string.viewer_settings_save_failed_desc),
                    icon = painterResource(R.drawable.ic_ms_priority_high),
                    modifier = Modifier.padding(top = FcSpacing.space2).testTag("viewer-settings-save-failed"),
                    tag = "viewer-settings-save-failed",
                )
            }
            FcSectionLabel(
                stringResource(R.string.viewer_settings_archive_section),
                Modifier.padding(top = FcSpacing.space6, bottom = FcSpacing.space2),
            )
            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcActionRow(
                    title = stringResource(R.string.archive_replace_title),
                    modifier = Modifier.testTag("viewer-settings-import-newer"),
                    enabled = !state.isDeleting,
                    onClick = onImportNewer,
                )
                FcListRowDivider()
                FcActionRow(
                    title = stringResource(R.string.viewer_settings_delete_local),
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
                    title = stringResource(R.string.viewer_settings_delete_failed_title),
                    description = stringResource(R.string.viewer_settings_delete_failed_desc),
                    icon = painterResource(R.drawable.ic_ms_priority_high),
                    modifier = Modifier.padding(top = FcSpacing.space2).testTag("viewer-settings-delete-failed"),
                    retryTitle = stringResource(R.string.common_retry),
                    onRetry = if (!state.isDeleting) ({ triggerDelete() }) else null,
                    tag = "viewer-settings-delete-result",
                )
            }
        }
    }

    if (isConfirmingDelete) {
        FcConfirmationDialog(
            title = stringResource(R.string.viewer_settings_delete_confirm_title),
            message = stringResource(R.string.viewer_settings_delete_confirm_message),
            confirmTitle = stringResource(R.string.common_delete),
            onConfirm = {
                isConfirmingDelete = false
                triggerDelete()
            },
            onDismiss = { isConfirmingDelete = false },
            cancelTitle = stringResource(R.string.common_cancel),
            tag = "viewer-delete-confirm",
        )
    }
}
