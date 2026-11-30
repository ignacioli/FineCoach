package com.ignacioli.finecoach.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/** DS-KEYBOARD-ACCESSORY-ROW: the whole rectangular row invokes the caller's done action. */
@Composable
fun FcKeyboardAccessoryRow(modifier: Modifier = Modifier, onDone: () -> Unit) {
    Column(modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.touch)
        .background(FcColors.surfacePage).clickable(role = Role.Button, onClick = onDone)) {
        FcListRowDivider()
        Box(Modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.touch - FcComponentMetrics.hairline)
            .padding(end = FcSpacing.space4), contentAlignment = Alignment.CenterEnd) {
            FcText("完成", style = FcTypography.headline, color = FcColors.actionPrimary)
        }
    }
}
