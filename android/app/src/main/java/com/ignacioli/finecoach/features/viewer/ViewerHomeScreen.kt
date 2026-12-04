package com.ignacioli.finecoach.features.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcHubRow
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPagePrimary
import com.ignacioli.finecoach.designsystem.FcPlatformShell
import com.ignacioli.finecoach.designsystem.FcRowMode
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcStatusLabel
import com.ignacioli.finecoach.designsystem.FcTitleIconButton
import java.time.ZoneId

/** M2-11 查看模式首页 (S4-D28). Only read-only entry rows, settings gear, and unavailable state. */
@Composable
fun ViewerHomeScreen(
    content: ArchiveReadContent,
    zone: ZoneId,
    onRecords: () -> Unit,
    onBodyData: () -> Unit,
    onTrends: () -> Unit,
    onExercises: () -> Unit,
    onAbout: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val notIncluded = FcRowMode.Unavailable("档案未包含")
    FcPlatformShell({}, modifier.testTag("viewer-home-shell")) {
        FcPagePrimary(
            title = ArchiveViewerPresentation.homeTitle(content),
            modifier = Modifier.fillMaxSize().testTag("viewer-home-root"),
            actions = {
                FcTitleIconButton(
                    label = "设置",
                    painter = painterResource(R.drawable.ic_ms_settings),
                    modifier = Modifier.testTag("viewer-home-settings"),
                    visualModifier = Modifier.testTag("conformance:icon / gearshape"),
                    onClick = onSettings,
                )
            },
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = FcSpacing.space6)
                    .testTag("viewer-home-content"),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
            ) {
                FcStatusLabel(
                    text = ArchiveViewerPresentation.banner(content, zone),
                    glyph = "i",
                    color = FcColors.actionPrimary,
                    icon = painterResource(R.drawable.ic_ms_info_i),
                    modifier = Modifier.fillMaxWidth().testTag("viewer-home-banner"),
                    visualTagPrefix = "conformance",
                )
                Column(Modifier.fillMaxWidth()) {
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                    FcHubRow(
                        title = "训练记录",
                        icon = painterResource(R.drawable.ic_ms_list_alt),
                        modifier = Modifier.testTag("viewer-home-records"),
                        detail = "${content.snapshot.sessions.size} 次",
                        mode = if (content.hasTrainingRecords) FcRowMode.Action(onRecords) else notIncluded,
                        iconModifier = Modifier.testTag("conformance:icon / list.bullet.rectangle"),
                    )
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                    FcHubRow(
                        title = "身体数据",
                        icon = painterResource(R.drawable.ic_ms_accessibility_new),
                        modifier = Modifier.testTag("viewer-home-body"),
                        detail = "${content.snapshot.bodyMetrics.size} 项指标",
                        mode = if (content.hasBodyData) FcRowMode.Action(onBodyData) else notIncluded,
                        iconModifier = Modifier.testTag("conformance:icon / figure.stand"),
                    )
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                    FcHubRow(
                        title = "趋势与个人最佳",
                        icon = painterResource(R.drawable.ic_ms_trending_up),
                        modifier = Modifier.testTag("viewer-home-trends"),
                        mode = if (content.isTrendsAvailable) FcRowMode.Action(onTrends) else notIncluded,
                        iconModifier = Modifier.testTag("conformance:icon / chart.line.uptrend.xyaxis"),
                    )
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                    FcHubRow(
                        title = "动作资料",
                        icon = painterResource(R.drawable.ic_ms_menu_book),
                        modifier = Modifier.testTag("viewer-home-exercises"),
                        mode = if (content.hasExerciseInfo) FcRowMode.Action(onExercises) else notIncluded,
                        iconModifier = Modifier.testTag("conformance:icon / book"),
                    )
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                    FcHubRow(
                        title = "关于本档案",
                        icon = painterResource(R.drawable.ic_ms_info),
                        modifier = Modifier.testTag("viewer-home-about"),
                        mode = FcRowMode.Action(onAbout),
                        iconModifier = Modifier.testTag("conformance:icon / info.circle"),
                    )
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                }
            }
        }
    }
}
