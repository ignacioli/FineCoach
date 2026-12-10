package com.ignacioli.finecoach.features.archiveimport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveImportFailure
import com.ignacioli.finecoach.core.archive.ArchiveImportOutcome
import com.ignacioli.finecoach.core.archive.ArchiveImportSummary
import com.ignacioli.finecoach.core.archive.ArchiveImportUseCases
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.designsystem.FcButton
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcInlineResult
import com.ignacioli.finecoach.designsystem.FcLabelValueRow
import com.ignacioli.finecoach.designsystem.FcLabelValueText
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcResultVariant
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcStatusLabel
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTextField
import com.ignacioli.finecoach.designsystem.FcTypography
import com.ignacioli.finecoach.platform.files.ArchiveImportFiles
import com.ignacioli.finecoach.platform.files.SelectedArchiveFile
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

enum class ArchiveImportHostAction {
    NONE,
    BLOCKED,
    ALREADY_INSTALLED,
}

class ArchiveImportState(
    private val useCases: ArchiveImportUseCases,
    prefilledFile: SelectedArchiveFile? = null,
) {
    var selectedFile by mutableStateOf(prefilledFile)
        private set
    var password by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var failure by mutableStateOf<ArchiveImportFailure?>(null)
        private set
    var summary by mutableStateOf<ArchiveImportSummary?>(null)
        private set
    var hostAction by mutableStateOf(ArchiveImportHostAction.NONE)
        private set

    val canImport: Boolean
        get() = selectedFile != null && password.isNotEmpty() && !busy

    fun selectFile(file: SelectedArchiveFile) {
        selectedFile = file
        failure = null
    }

    suspend fun pickFile(files: ArchiveImportFiles) {
        if (busy) return
        val picked = files.pick() ?: return
        selectFile(picked)
    }

    suspend fun submit() {
        val file = selectedFile ?: return
        if (password.isEmpty() || busy) return
        busy = true
        failure = null
        try {
            when (val outcome = useCases.importArchive(file, password)) {
                is ArchiveImportOutcome.Imported -> {
                    password = ""
                    summary = outcome.summary
                }
                is ArchiveImportOutcome.Failed -> {
                    if (outcome.failure != ArchiveImportFailure.IMPORT_IN_PROGRESS) {
                        failure = outcome.failure
                    }
                }
                ArchiveImportOutcome.Blocked -> {
                    password = ""
                    hostAction = ArchiveImportHostAction.BLOCKED
                }
                ArchiveImportOutcome.AlreadyInstalled -> {
                    password = ""
                    hostAction = ArchiveImportHostAction.ALREADY_INSTALLED
                }
                ArchiveImportOutcome.Interrupted -> {
                    failure = null
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            failure = null
        } finally {
            busy = false
        }
    }

    fun leave() {
        password = ""
    }
}

/** M2-08a / M2-08b / M2-10 archive first-import flow. */
@Composable
fun ArchiveImportScreen(
    state: ArchiveImportState,
    zone: ZoneId,
    onPickFile: () -> Unit,
    onBack: () -> Unit,
    onStartViewing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val locale = AppLocale.currentLocale()
    val summary = state.summary
    if (summary != null) {
        ArchiveImportSummaryScreen(
            summary = summary,
            zone = zone,
            onStart = onStartViewing,
            modifier = modifier,
        )
        return
    }
    FcPageSecondary(
        title = stringResource(R.string.archive_import_title),
        onBack = {
            if (!state.busy) {
                state.leave()
                onBack()
            }
        },
        modifier = modifier.testTag("archive-import-root"),
        subtitle = stringResource(R.string.archive_import_subtitle),
        tag = "archive-import-header",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("archive-import-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcLabelValueRow(
                    label = stringResource(R.string.archive_import_file_label),
                    modifier = Modifier.testTag("archive-import-file"),
                    onClick = if (!state.busy) onPickFile else null,
                ) {
                    val file = state.selectedFile
                    if (file != null) {
                        FcText(
                            ArchiveImportPresentation.fileDisplayName(file.displayName, locale, context),
                            style = FcTypography.body,
                            color = FcColors.textPrimary,
                        )
                    } else {
                        FcText(
                            stringResource(R.string.archive_import_file_unselected),
                            style = FcTypography.body,
                            color = FcColors.textSecondary,
                        )
                    }
                }
                FcListRowDivider()
            }
            FcTextField(
                title = stringResource(R.string.archive_import_password_label),
                value = state.password,
                onValueChange = { state.password = it },
                modifier = Modifier.testTag("archive-import-password"),
                secure = true,
                enabled = !state.busy,
            )
            FcButton(
                title = stringResource(R.string.archive_import_submit),
                modifier = Modifier.testTag("archive-import-submit"),
                enabled = state.canImport,
            ) {
                scope.launch { state.submit() }
            }
            if (state.busy) {
                FcText(
                    stringResource(R.string.archive_import_busy),
                    Modifier.testTag("archive-import-progress"),
                    style = FcTypography.caption,
                    color = FcColors.textSecondary,
                )
            } else {
                state.failure?.let { error ->
                    FcInlineResult(
                        variant = FcResultVariant.Failure,
                        title = stringResource(R.string.archive_import_failure_title),
                        description = ArchiveImportPresentation.failureMessage(error, context),
                        icon = painterResource(R.drawable.ic_ms_priority_high),
                        modifier = Modifier.testTag("archive-import-failure"),
                        retryTitle = stringResource(R.string.common_retry),
                        onRetry = if (state.canImport) ({ scope.launch { state.submit() } }) else null,
                        tag = "archive-import-result",
                    )
                }
            }
        }
    }
}

@Composable
fun ArchiveImportSummaryScreen(
    summary: ArchiveImportSummary,
    zone: ZoneId,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = AppLocale.currentLocale()
    FcPageSecondary(
        title = stringResource(R.string.archive_import_summary_title),
        onBack = onStart,
        modifier = modifier.testTag("archive-summary-root"),
        subtitle = stringResource(R.string.archive_import_summary_subtitle),
        tag = "archive-summary-header",
        bottom = {
            FcButton(
                title = stringResource(R.string.archive_import_summary_start),
                modifier = Modifier.testTag("archive-summary-start"),
                onClick = onStart,
            )
        },
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("archive-summary-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcLabelValueText(
                    stringResource(R.string.archive_label_source),
                    ArchiveImportPresentation.sourceLine(summary.sourceLabel, context),
                )
                FcListRowDivider()
                FcLabelValueText(
                    stringResource(R.string.archive_label_snapshot_time),
                    ArchiveImportPresentation.snapshotTime(summary.snapshotAtUTC, zone, locale),
                )
                FcListRowDivider()
                FcLabelValueText(
                    stringResource(R.string.archive_label_contents),
                    ArchiveImportPresentation.contentSummary(summary.modules, context),
                )
                FcListRowDivider()
            }
            FcStatusLabel(
                text = stringResource(R.string.archive_import_summary_readonly),
                glyph = "i",
                color = FcColors.actionPrimary,
                icon = painterResource(R.drawable.ic_ms_info_i),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
