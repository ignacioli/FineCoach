package com.ignacioli.finecoach.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcComponentMetrics

/** Feature-owned vector icons for Coach Settings & About (same stroke style as backupEntryIcon). */
@Composable
internal fun sourceCodeEntryIcon() = rememberVectorPainter(remember {
    ImageVector.Builder("sourceCode", FcComponentMetrics.icon, FcComponentMetrics.icon, 24f, 24f)
        .addPath(
            PathParser().parsePathString("M8 8 L3.5 12 L8 16 M13.5 6 L10.5 18 M16 8 L20.5 12 L16 16").toNodes(),
            stroke = SolidColor(FcColors.actionPrimary),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()
})

@Composable
internal fun fontLicenseEntryIcon() = rememberVectorPainter(remember {
    ImageVector.Builder("fontLicense", FcComponentMetrics.icon, FcComponentMetrics.icon, 24f, 24f)
        .addPath(
            PathParser().parsePathString(
                "M4 17 L7.5 7 L11 17 M5.2 14 H9.8 M14.5 12.2 C14.5 11.1 15.6 10.5 17 10.5 C18.4 10.5 19.5 11.1 19.5 12.2 V17 M19.5 14 C18.8 13.5 17.5 13.3 16.3 13.5 C15 13.7 14.3 14.4 14.3 15.3 C14.3 16.3 15.2 17 16.6 17 C17.9 17 18.9 16.4 19.5 15.6",
            ).toNodes(),
            stroke = SolidColor(FcColors.actionPrimary),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()
})
