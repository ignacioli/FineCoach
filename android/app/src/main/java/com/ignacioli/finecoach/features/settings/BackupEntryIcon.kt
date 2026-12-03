package com.ignacioli.finecoach.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.ignacioli.finecoach.designsystem.*

/** Approved 42-settings-s4 layer 9/1 and 9/2; feature-owned vector, not a new DS icon. */
@Composable
internal fun backupEntryIcon() = rememberVectorPainter(remember {
    ImageVector.Builder("backup", FcComponentMetrics.icon, FcComponentMetrics.icon, 24f, 24f)
        .addPath(PathParser().parsePathString("M8 3 H16 A5 5 0 0 1 21 8 V16 A5 5 0 0 1 16 21 H8 A5 5 0 0 1 3 16 V8 A5 5 0 0 1 8 3 Z M8 8 H16").toNodes(),
            stroke=SolidColor(FcColors.actionPrimary),strokeLineWidth=1.75f)
        .build()
})
