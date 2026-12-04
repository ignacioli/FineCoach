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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveImportSummary
import com.ignacioli.finecoach.core.archive.ArchiveImportUseCases
import com.ignacioli.finecoach.core.archive.ArchiveReplaceCommitOutcome
import com.ignacioli.finecoach.core.archive.ArchiveReplaceFailure
import com.ignacioli.finecoach.core.archive.ArchiveReplacePrepareOutcome
import com.ignacioli.finecoach.core.archive.ArchiveReplacementPreview
import com.ignacioli.finecoach.designsystem.FcButton
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcInlineResult
import com.ignacioli.finecoach.designsystem.FcLabelValueRow
import com.ignacioli.finecoach.designsystem.FcLabelValueText
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcResultVariant
import com.ignacioli.finecoach.designsystem.FcSectionLabel
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTextField
import com.ignacioli.finecoach.designsystem.FcTypography
import com.ignacioli.finecoach.platform.files.ArchiveImportFiles
import com.ignacioli.finecoach.platform.files.SelectedArchiveFile
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class ArchiveReplaceState(
    private val useCases: ArchiveImportUseCases,
    prefilledFile: SelectedArchiveFile? = null,
) {
    var selectedFile by mutableStateOf(prefilledFile)
        private set
    var password by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var preview by mutableStateOf<ArchiveReplacementPreview?>(null)
        private set
    var failure by mutableStateOf<ArchiveReplaceFailure?>(null)
        private set
    var replaced by mutableStateOf(false)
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
            when (val outcome = useCases.prepareReplacement(file, password)) {
                is ArchiveReplacePrepareOutcome.Ready -> {
                    preview = outcome.preview
                }
                is ArchiveReplacePrepareOutcome.Rejected -> {
                    if (outcome.failure != ArchiveReplaceFailure.IMPORT_IN_PROGRESS) {
                        failure = outcome.failure
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            failure = ArchiveReplaceFailure.INTERRUPTED
        } finally {
            busy = false
        }
    }

    suspend fun confirm() {
        if (preview == null || busy) return
        busy = true
        failure = null
        try {
            when (val outcome = useCases.confirmReplacement()) {
                is ArchiveReplaceCommitOutcome.Replaced -> {
                    password = ""
                    preview = null
                    replaced = true
                }
                is ArchiveReplaceCommitOutcome.Rejected -> {
                    password = ""
                    preview = null
                    failure = outcome.failure
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            password = ""
            preview = null
            failure = ArchiveReplaceFailure.INTERRUPTED
        } finally {
            busy = false
        }
    }

    fun backToForm() {
        if (busy) return
        useCases.cancelReplacement()
        password = ""
        preview = null
    }

    fun leave() {
        useCases.cancelReplacement()
        password = ""
    }
}

/** M2-19a / M2-19b archive replacement flow in viewer mode. */
@Composable
fun ArchiveReplaceScreen(
    state: ArchiveReplaceState,
    zone: ZoneId,
    onPickFile: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val preview = state.preview
    if (preview != null) {
        ArchiveReplaceConfirmScreen(
            preview = preview,
            zone = zone,
            busy = state.busy,
            onBack = { state.backToForm() },
            onConfirm = { scope.launch { state.confirm() } },
            modifier = modifier,
        )
        return
    }
    FcPageSecondary(
        title = "导入较新档案",
        onBack = {
            if (!state.busy) {
                state.leave()
                onBack()
            }
        },
        modifier = modifier.testTag("archive-replace-root"),
        subtitle = "新档案会整体替换当前档案，不会逐条合并",
        tag = "archive-replace-header",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("archive-replace-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcLabelValueRow(
                    label = "档案文件",
                    modifier = Modifier.testTag("archive-replace-file"),
                    onClick = if (!state.busy) onPickFile else null,
                ) {
                    val file = state.selectedFile
                    if (file != null) {
                        FcText(
                            ArchiveImportPresentation.fileDisplayName(file.displayName),
                            style = FcTypography.body,
                            color = FcColors.textPrimary,
                        )
                    } else {
                        FcText(
                            "未选择",
                            style = FcTypography.body,
                            color = FcColors.textSecondary,
                        )
                    }
                }
                FcListRowDivider()
            }
            FcTextField(
                title = "输入档案密码",
                value = state.password,
                onValueChange = { state.password = it },
                modifier = Modifier.testTag("archive-replace-password"),
                secure = true,
                enabled = !state.busy,
            )
            FcButton(
                title = "导入",
                modifier = Modifier.testTag("archive-replace-submit"),
                enabled = state.canImport,
            ) {
                scope.launch { state.submit() }
            }
            if (state.busy) {
                FcText(
                    "正在导入…",
                    Modifier.testTag("archive-replace-progress"),
                    style = FcTypography.caption,
                    color = FcColors.textSecondary,
                )
            } else {
                state.failure?.let { error ->
                    FcInlineResult(
                        variant = FcResultVariant.Failure,
                        title = "无法替换",
                        description = ArchiveImportPresentation.replaceFailureMessage(error),
                        icon = painterResource(R.drawable.ic_ms_priority_high),
                        modifier = Modifier.testTag("archive-replace-failure"),
                        retryTitle = "重试",
                        onRetry = if (state.canImport) ({ scope.launch { state.submit() } }) else null,
                        tag = "archive-replace-result",
                    )
                }
            }
        }
    }
}

@Composable
fun ArchiveReplaceConfirmScreen(
    preview: ArchiveReplacementPreview,
    zone: ZoneId,
    busy: Boolean,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FcPageSecondary(
        title = "导入较新档案",
        onBack = { if (!busy) onBack() },
        modifier = modifier.testTag("archive-replace-confirm-root"),
        subtitle = "新档案会整体替换当前档案，不会逐条合并",
        tag = "archive-replace-confirm-header",
        bottom = {
            FcButton(
                title = "替换为新档案",
                modifier = Modifier.testTag("archive-replace-confirm"),
                enabled = !busy,
                onClick = onConfirm,
            )
        },
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("archive-replace-confirm-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            ArchiveFactsSection("当前档案", preview.current, zone)
            ArchiveFactsSection("新档案", preview.candidate, zone, Modifier.padding(top = FcSpacing.space2))
        }
    }
}

@Composable
private fun ArchiveFactsSection(
    title: String,
    summary: ArchiveImportSummary,
    zone: ZoneId,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        FcSectionLabel(title)
        Column(Modifier.fillMaxWidth()) {
            FcListRowDivider()
            FcLabelValueText("来源", ArchiveImportPresentation.sourceLine(summary.sourceLabel))
            FcListRowDivider()
            FcLabelValueText("快照时间", ArchiveImportPresentation.snapshotTime(summary.snapshotAtUTC, zone))
            FcListRowDivider()
            FcLabelValueText("包含内容", ArchiveImportPresentation.contentSummary(summary.modules))
            FcListRowDivider()
        }
    }
}
