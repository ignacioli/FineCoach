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

private val blockedSteps = listOf(
    "先完整备份 Coach 数据（设置 → 备份与恢复）",
    "删除并重新安装精练教练，再导入档案",
    "或者在没有 Coach 数据的设备上导入",
)

/** M2-09 blocked explanation when a Coach install opens an `.fcarchive` file. */
@Composable
fun ArchiveImportBlockedScreen(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FcPageSecondary(
        title = "无法导入档案",
        onBack = onDismiss,
        modifier = modifier.testTag("archive-blocked-root"),
        tag = "archive-blocked-header",
        bottom = {
            FcButton(
                title = "知道了",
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
                text = "这台设备上已有 Coach 数据",
                glyph = "!",
                color = FcColors.statusWarning,
                icon = painterResource(R.drawable.ic_ms_priority_high),
                modifier = Modifier.fillMaxWidth(),
            )
            FcText(
                "为避免和 Coach 数据混在一起，档案只能导入到没有 Coach 数据的精练教练。这里不会删除或改动任何 Coach 数据。",
                Modifier.fillMaxWidth(),
                style = FcTypography.body,
                color = FcColors.textPrimary,
            )
            Column(
                Modifier.fillMaxWidth().padding(top = FcSpacing.space2),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
            ) {
                FcSectionLabel("可以这样做")
                Column(Modifier.fillMaxWidth()) {
                    FcListRowDivider()
                    blockedSteps.forEachIndexed { index, step ->
                        FcListRow(
                            title = "${index + 1}  $step",
                            mode = FcRowMode.Informational,
                        )
                        FcListRowDivider()
                    }
                }
            }
        }
    }
}
