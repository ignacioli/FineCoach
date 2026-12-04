package com.ignacioli.finecoach.features.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveDisplayConverter
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcStatusLabel
import com.ignacioli.finecoach.features.history.ReadOnlySessionRecordCard

/**
 * M2-13 单次训练记录详情.
 * Reuses S3 ReadOnlySessionRecordCard with edit/template/share controls removed;
 * omits body diagram and equipment icons when exercise info is not included in the archive.
 */
@Composable
fun ViewerSessionDetailScreen(
    content: ArchiveReadContent,
    sessionKey: String,
    converter: ArchiveDisplayConverter,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = remember(content, sessionKey) { content.session(sessionKey) }
    val model = remember(content, session, converter) {
        session?.let { ArchiveViewerPresentation.sessionDisplayModel(it, content, converter) }
    }
    FcPageSecondary(
        title = "训练记录",
        onBack = onBack,
        modifier = modifier.testTag("viewer-session-root"),
        tag = "viewer-session",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("viewer-session-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space6),
        ) {
            model?.let {
                ReadOnlySessionRecordCard(
                    model = it,
                    tagPrefix = "viewer-session",
                    useHistoryItemTags = false,
                )
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                FcListRowDivider()
                FcStatusLabel(
                    text = "只读记录",
                    glyph = "i",
                    color = FcColors.actionPrimary,
                    icon = painterResource(R.drawable.ic_ms_info_i),
                    modifier = Modifier.fillMaxWidth().padding(top = FcSpacing.space2).testTag("viewer-session-readonly"),
                )
            }
        }
    }
}
