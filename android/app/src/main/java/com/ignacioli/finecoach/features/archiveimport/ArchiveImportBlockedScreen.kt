package com.ignacioli.finecoach.features.archiveimport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.designsystem.FcButton
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcListRow
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcRowMode
import com.ignacioli.finecoach.designsystem.FcSectionLabel
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcStatusLabel
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography

private val blockedStepResIds = listOf(
    R.string.archive_import_blocked_step_1,
    R.string.archive_import_blocked_step_2,
    R.string.archive_import_blocked_step_3,
)

/** M2-09 blocked explanation when a Coach install opens an `.fcarchive` file. */
@Composable
fun ArchiveImportBlockedScreen(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FcPageSecondary(
        title = stringResource(R.string.archive_import_blocked_title),
        onBack = onDismiss,
        modifier = modifier.testTag("archive-blocked-root"),
        tag = "archive-blocked-header",
        bottom = {
            FcButton(
                title = stringResource(R.string.archive_import_blocked_ack),
                modifier = Modifier.testTag("archive-blocked-acknowledge"),
                onClick = onDismiss,
            )
        },
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("archive-blocked-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            FcStatusLabel(
                text = stringResource(R.string.archive_import_blocked_status),
                glyph = "!",
                color = FcColors.statusWarning,
                icon = painterResource(R.drawable.ic_ms_priority_high),
                modifier = Modifier.fillMaxWidth(),
            )
            FcText(
                stringResource(R.string.archive_import_blocked_body),
                Modifier.fillMaxWidth(),
                style = FcTypography.body,
                color = FcColors.textPrimary,
            )
            Column(
                Modifier.fillMaxWidth().padding(top = FcSpacing.space2),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
            ) {
                FcSectionLabel(stringResource(R.string.archive_import_blocked_steps_label))
                Column(Modifier.fillMaxWidth()) {
                    FcListRowDivider()
                    blockedStepResIds.forEachIndexed { index, stepRes ->
                        FcListRow(
                            title = "${index + 1}  ${stringResource(stepRes)}",
                            mode = FcRowMode.Informational,
                        )
                        FcListRowDivider()
                    }
                }
            }
        }
    }
}
