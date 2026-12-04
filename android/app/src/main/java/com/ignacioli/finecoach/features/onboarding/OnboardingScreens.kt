package com.ignacioli.finecoach.features.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.designsystem.FcBottomSheet
import com.ignacioli.finecoach.designsystem.FcButton
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcComponentMetrics
import com.ignacioli.finecoach.designsystem.FcHubRow
import com.ignacioli.finecoach.designsystem.FcLinkButton
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageHeader
import com.ignacioli.finecoach.designsystem.FcPlatformShell
import com.ignacioli.finecoach.designsystem.FcRowMode
import com.ignacioli.finecoach.designsystem.FcShapes
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcSymbol
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography

/** W-01b coach welcome points screen. */
@Composable
fun OnboardingWelcomeScreen(
    onAddFirstStudent: () -> Unit,
    onSkip: () -> Unit,
    onBack: (() -> Unit)? = null,
    busy: Boolean = false,
    errorMessage: String? = null,
    initialShowDataSheet: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var showDataSheet by remember { mutableStateOf(initialShowDataSheet) }

    FcPlatformShell(onBack ?: {}, modifier.testTag("onboarding-root")) {
        if (onBack != null) {
            FcPageHeader(title = "", onBack = onBack, tag = "onboarding")
        }
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(
                    top = if (onBack == null) FcSpacing.space8 else FcSpacing.space6,
                    bottom = FcSpacing.space4,
                )
                .testTag("onboarding-content"),
            horizontalAlignment = Alignment.Start,
        ) {
            Image(
                painterResource(R.drawable.mascot_avatar),
                contentDescription = null,
                modifier = Modifier
                    .size(FcComponentMetrics.hub)
                    .clip(RoundedCornerShape(FcShapes.lg))
                    .testTag("onboarding-mascot"),
            )
            FcText(
                "欢迎使用精练教练",
                Modifier.padding(top = FcSpacing.space6)
                    .semantics { heading() }
                    .testTag("onboarding-title"),
                style = FcTypography.display,
                color = FcColors.actionPrimary,
            )
            FcText(
                "为私教准备的课堂记录本",
                Modifier.padding(top = FcSpacing.space2).testTag("onboarding-lead"),
                style = FcTypography.style("callout", 400),
                color = FcColors.textSecondary,
            )
            Column(
                Modifier.fillMaxWidth().padding(top = FcSpacing.space8),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space3),
            ) {
                WelcomePointRow(
                    title = "没网也能记",
                    icon = painterResource(R.drawable.ic_ms_description),
                    modifier = Modifier.testTag("onboarding-point-offline"),
                )
                WelcomePointRow(
                    title = "资料只在这台手机",
                    icon = painterResource(R.drawable.ic_ms_smartphone),
                    modifier = Modifier.testTag("onboarding-point-local"),
                )
                WelcomePointRow(
                    title = "私人信息不会分享出去",
                    icon = painterResource(R.drawable.ic_ms_lock),
                    modifier = Modifier.testTag("onboarding-point-private"),
                )
            }
            FcLinkButton(
                title = "了解数据怎样保存和分享",
                modifier = Modifier.padding(top = FcSpacing.space6).testTag("onboarding-data-link"),
                contentAlignment = Alignment.CenterStart,
                onClick = { showDataSheet = true },
            )
        }
        Column(
            Modifier.fillMaxWidth()
                .padding(vertical = FcSpacing.space2)
                .testTag("onboarding-actions"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
        ) {
            errorMessage?.let { message ->
                FcText(
                    message,
                    Modifier.fillMaxWidth().testTag("onboarding-error"),
                    style = FcTypography.caption,
                    color = FcColors.statusDestructive,
                )
            }
            FcButton(
                title = "添加第一位学员",
                modifier = Modifier.testTag("onboarding-start"),
                enabled = !busy,
                onClick = onAddFirstStudent,
            )
            FcLinkButton(
                title = "稍后再添加",
                modifier = Modifier.fillMaxWidth().testTag("onboarding-skip"),
                enabled = !busy,
                onClick = onSkip,
            )
        }
    }

    if (showDataSheet) {
        OnboardingDataSheet(onDismiss = { showDataSheet = false })
    }
}

@Composable
private fun WelcomePointRow(
    title: String,
    icon: Painter?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth()
            .padding(vertical = FcSpacing.space2)
            .semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(FcComponentMetrics.icon)) {
            icon?.let { FcSymbol(it, tint = FcColors.actionPrimary) }
        }
        FcText(title, style = FcTypography.headline, color = FcColors.textPrimary)
    }
}

/** W-02 bottom sheet explaining offline/local/privacy guarantees during coach onboarding. */
@Composable
fun OnboardingDataSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FcBottomSheet(
        title = "数据怎样保存",
        onDismiss = onDismiss,
        modifier = modifier.testTag("onboarding-sheet"),
        subtitle = "精练教练不需要账号，也没有服务器。",
        skipPartiallyExpanded = true,
        titleStyle = FcTypography.title,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .testTag("onboarding-sheet-rows"),
        ) {
            FcHubRow(
                title = "没网也能记",
                icon = painterResource(R.drawable.ic_ms_description),
                modifier = Modifier.testTag("onboarding-sheet-offline"),
                subtitle = "训练中每一组都随手记下，没有网络也能完整保存。",
                mode = FcRowMode.Informational,
            )
            FcListRowDivider()
            FcHubRow(
                title = "资料只在这台手机",
                icon = painterResource(R.drawable.ic_ms_smartphone),
                modifier = Modifier.testTag("onboarding-sheet-local"),
                subtitle = "不用注册登录，学员资料和训练记录默认只存在本机，不会上传。卸载 App 或丢失手机时会一起丢失，可在「设置 → 备份与恢复」手动备份。",
                mode = FcRowMode.Informational,
            )
            FcListRowDivider()
            FcHubRow(
                title = "私人信息不会分享出去",
                icon = painterResource(R.drawable.ic_ms_lock),
                modifier = Modifier.testTag("onboarding-sheet-private"),
                subtitle = "给学员发训练报告时，由你挑选包含哪些内容。性别、身体数据、伤病、电话、微信和你的私人备注永远不会进入报告。",
                mode = FcRowMode.Informational,
            )
            FcListRowDivider()
            FcHubRow(
                title = "只有你在使用",
                icon = painterResource(R.drawable.ic_ms_person),
                modifier = Modifier.testTag("onboarding-sheet-operator"),
                subtitle = "学员不需要注册登录，也不在这台手机上操作。",
                mode = FcRowMode.Informational,
            )
            FcListRowDivider()
            FcHubRow(
                title = "现在不会询问权限",
                icon = painterResource(R.drawable.ic_ms_notifications),
                modifier = Modifier.testTag("onboarding-sheet-permission"),
                subtitle = "不会弹出通知、通讯录等系统权限。只有为课程打开提醒时，才会询问通知权限。",
                mode = FcRowMode.Informational,
            )
        }
        FcLinkButton(
            title = "知道了",
            modifier = Modifier.fillMaxWidth().testTag("onboarding-sheet-close"),
            onClick = onDismiss,
        )
    }
}
