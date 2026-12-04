package com.ignacioli.finecoach.features.archiveimport

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcComponentMetrics
import com.ignacioli.finecoach.designsystem.FcHubRow
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPlatformShell
import com.ignacioli.finecoach.designsystem.FcRowMode
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography

/** M2-07 first launch choice: mutually exclusive Coach vs Student archive viewer entry. */
@Composable
fun FirstLaunchChoiceScreen(
    onChooseCoach: () -> Unit,
    onChooseImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FcPlatformShell({}, modifier.testTag("first-launch-root")) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = FcSpacing.space6)
                .testTag("first-launch-content"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space3),
        ) {
            Spacer(Modifier.height(FcSpacing.space8))
            Image(
                painterResource(R.drawable.mascot_empty_state),
                contentDescription = null,
                Modifier.size(FcComponentMetrics.illustration).testTag("first-launch-mascot"),
            )
            FcText(
                "打算怎样使用精练教练？",
                Modifier.padding(top = FcSpacing.space6).semantics { heading() },
                style = FcTypography.headline,
                color = FcColors.actionPrimary,
                textAlign = TextAlign.Center,
            )
            FcText(
                "两种方式互斥，之后不能直接切换。",
                style = FcTypography.caption,
                color = FcColors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Column(Modifier.fillMaxWidth().padding(top = FcSpacing.space4)) {
                FcListRowDivider()
                FcHubRow(
                    title = "Coach 使用",
                    icon = painterResource(R.drawable.ic_ms_person),
                    modifier = Modifier.testTag("first-launch-coach"),
                    subtitle = "管理学员，记录训练",
                    mode = FcRowMode.Action(onChooseCoach),
                )
                FcListRowDivider()
                FcHubRow(
                    title = "导入个人训练档案",
                    icon = painterResource(R.drawable.ic_ms_download),
                    modifier = Modifier.testTag("first-launch-import"),
                    subtitle = "只读查看教练交付的档案",
                    mode = FcRowMode.Action(onChooseImport),
                )
                FcListRowDivider()
            }
        }
    }
}
