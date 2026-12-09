package com.ignacioli.finecoach.features.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveReadContent
import com.ignacioli.finecoach.core.presentation.AppLocale
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcLabelValueText
import com.ignacioli.finecoach.designsystem.FcLinkButton
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcSectionLabel
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography
import java.time.ZoneId

/**
 * M2-17 about this archive (D-007, D-008): origin, snapshot time, included modules, and
 * summarized attribution (shown only when exercise info includes built-in exercises).
 * License link points to a fixed URL and never uses archive text as a link target.
 */
@Composable
fun ViewerAboutScreen(
    content: ArchiveReadContent,
    zone: ZoneId,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = AppLocale.currentLocale()
    val uriHandler = LocalUriHandler.current
    val attribution = content.snapshot.attribution
    FcPageSecondary(
        title = stringResource(R.string.viewer_home_about),
        onBack = onBack,
        modifier = modifier.testTag("viewer-about-root"),
        tag = "viewer-about",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("viewer-about-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcLabelValueText(
                    label = stringResource(R.string.archive_label_source),
                    value = ArchiveViewerPresentation.sourceLine(content.sourceLabel, context),
                    modifier = Modifier.testTag("viewer-about-source"),
                )
                FcListRowDivider()
                FcLabelValueText(
                    label = stringResource(R.string.archive_label_snapshot_time),
                    value = ArchiveViewerPresentation.snapshotTime(content.manifest.snapshotAtUTC, zone, locale),
                    modifier = Modifier.testTag("viewer-about-snapshot-time"),
                )
                FcListRowDivider()
                FcLabelValueText(
                    label = stringResource(R.string.archive_label_contents),
                    value = ArchiveViewerPresentation.contentSummary(content.manifest.modules, context),
                    modifier = Modifier.testTag("viewer-about-contents"),
                )
                FcListRowDivider()
            }
            if (content.hasExerciseInfo && attribution != null) {
                Column(
                    Modifier.fillMaxWidth().testTag("viewer-about-attribution"),
                    verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
                ) {
                    FcSectionLabel(stringResource(R.string.viewer_about_attribution_section))
                    Column(Modifier.fillMaxWidth()) {
                        val licenses = ArchiveViewerPresentation.licenseDisplayName(attribution.licenseName)
                        FcText(
                            stringResource(R.string.viewer_about_attribution_body, attribution.sourceName, licenses),
                            style = FcTypography.caption,
                            color = FcColors.textSecondary,
                        )
                        if (ArchiveViewerPresentation.showsLicenseLink(attribution)) {
                            FcLinkButton(
                                title = ArchiveViewerPresentation.LICENSE_LINK_TEXT,
                                modifier = Modifier.testTag("viewer-about-license-link"),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                runCatching { uriHandler.openUri(ArchiveViewerPresentation.LICENSE_LINK_URL) }
                            }
                        }
                        FcText(
                            stringResource(R.string.viewer_about_attribution_custom_note),
                            style = FcTypography.caption,
                            color = FcColors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}
