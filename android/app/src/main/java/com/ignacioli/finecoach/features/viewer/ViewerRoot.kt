package com.ignacioli.finecoach.features.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.ignacioli.finecoach.core.archive.ArchiveSnapshot
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcPagePrimary
import com.ignacioli.finecoach.designsystem.FcPlatformShell
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography

/**
 * T050 placeholder landing destination for viewer mode; T052 replaces this with full pages.
 * Deliberately accepts only read-only archive snapshot data and zero Coach write use cases.
 */
@Composable
fun ViewerRoot(
    snapshot: ArchiveSnapshot,
    modifier: Modifier = Modifier,
) {
    val title = snapshot.student?.displayName?.takeIf { it.isNotBlank() } ?: "我的训练档案"
    FcPlatformShell({}, modifier.testTag("viewer-root")) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = FcSpacing.space6),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            FcPagePrimary(
                title = title,
                subtitle = "只读档案 · 来源 ${ArchiveSnapshot.shortSourceLabel(snapshot.manifest.sourceID)}",
                subtitleModifier = Modifier.testTag("viewer-placeholder-subtitle"),
            ) {
                FcText(
                    "查看模式",
                    Modifier.testTag("viewer-placeholder-title"),
                    style = FcTypography.body,
                    color = FcColors.textSecondary,
                )
            }
        }
    }
}
