package com.ignacioli.finecoach.designsystem

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.text.FontFamily

/** AD-05 / S5-D04/D06: platform font fallback and approved widget geometry. */
object FcWidgetTokens {
    private val compactSide = FcSpacing.space8 * 5 + FcSpacing.space2 + FcSpacing.space1 / 2 // 170, AD-05.
    val small = DpSize(compactSide, compactSide)
    val medium = DpSize(compactSide * 2 + FcSpacing.space3 + FcSpacing.space1 / 2, compactSide) // 354, AD-05.
    val family = FontFamily.SansSerif
    val smallTimeColumn = FcSpacing.space8 + FcSpacing.space6 + FcSpacing.space1 + FcComponentMetrics.hairline // Locked AD-05 small time slot.
    fun lineBox(style: androidx.compose.ui.text.TextStyle, fontScale: Float) = (style.lineHeight.value * fontScale).dp
    val timeColumn = FcSpacing.space8 + FcSpacing.space4
    val fineGap = FcSpacing.space1 / 2
    val stroke = FcComponentMetrics.hairline
    val rowGap = FcSpacing.space1 + stroke
}
