package com.ignacioli.finecoach.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.ignacioli.finecoach.R

// S1-D38: 38dp visual rhythm; each 44dp hit target is centered on its visible graphic (edit ±3dp, circle 0/+6dp); overlap bands go to the lower row.
private val setVisualRhythm = FcComponentMetrics.touch - FcSpacing.space3 / 2

// Prefer the approved size whenever it fits. The default step grid (min=13.6,
// step=0.25) does not contain the 17sp endpoint and unnecessarily shrinks values.
private object SetValueAutoSize : TextAutoSize {
    override fun equals(other: Any?) = other === this
    override fun hashCode() = System.identityHashCode(this)
    private val fallback = TextAutoSize.StepBased(minFontSize = FcTypography.body.fontSize * 0.8f,
        maxFontSize = FcTypography.body.fontSize)
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val normal = FcTypography.body.fontSize
        val result = performLayout(constraints, text, normal)
        return if (!result.didOverflowWidth && !result.didOverflowHeight && (0 until result.lineCount).none { result.isLineEllipsized(it) }) normal
            else with(fallback) { getFontSize(constraints, text) }
    }
}

@Composable
private fun SetValues(values: String, modifier: Modifier) {
    BasicText(values, modifier.fcLineBox(FcTypography.body, FcLineCount()),
        style = FcTypography.body.copy(color = FcColors.textPrimary, textAlign = TextAlign.Start),
        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, autoSize = SetValueAutoSize)
}

private fun Modifier.setHitLayout(visualWidth: Dp? = null, circle: Boolean = false) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val width = visualWidth?.roundToPx() ?: placeable.width
    val height = if (placeable.height > FcComponentMetrics.touch.roundToPx()) placeable.height else setVisualRhythm.roundToPx()
    layout(width, height) {
        placeable.placeRelative((width - placeable.width) / 2,
            (height - placeable.height) / 2 + if (circle) (FcSpacing.space3 / 4).roundToPx() else 0)
    }
}

/** DS-SET-ROW: visible state, ordinal, values, status/undo and edit; hit areas do not set row height. */
@Composable
fun FcSetRow(ordinal: Int, values: String, completed: Boolean, pending: Boolean,
    onConfirm: () -> Unit, onEdit: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, tag: String = "set-row", onUndo: (() -> Unit)? = null,
    isNewRecord: Boolean = false, recordFloatSequence: Int? = null) {
    val setTitle = stringResource(R.string.ds_set_ordinal, ordinal)
    val stateLabel = stringResource(
        when {
            completed -> R.string.ds_set_state_completed
            pending -> R.string.ds_set_state_pending
            else -> R.string.ds_set_state_draft
        },
    )
    val newRecordPrefix = if (completed && isNewRecord) stringResource(R.string.ds_set_new_record_prefix) else ""
    val confirmActionLabel = stringResource(R.string.ds_set_action_confirm)
    val editActionLabel = stringResource(R.string.common_edit)
    val undoActionLabel = stringResource(R.string.common_undo)
    val confirmAccessibility = if (completed) stateLabel else stringResource(R.string.ds_set_confirm_accessibility)
    val editAccessibility = stringResource(R.string.ds_set_edit_accessibility)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val valueMinimum = with(density) { measurer.measure(values,
        FcTypography.body.copy(fontSize = FcTypography.body.fontSize * 0.8f), maxLines = 1).size.width.toDp() }
    val titleMinimum = with(density) { measurer.measure(setTitle, FcTypography.body, maxLines = 1).size.width.toDp() }
    val trailingTextWidth = with(density) {
        if (onUndo != null) measurer.measure(undoActionLabel, FcTypography.style("callout", 600), maxLines = 1).size.width.toDp()
        else measurer.measure(stateLabel, FcTypography.style("callout", 400), maxLines = 1).size.width.toDp()
    }
    val trailingSlotWidth = maxOf(FcComponentMetrics.field, trailingTextWidth)
    val fixedRowChrome = FcComponentMetrics.badge + FcSpacing.space3 * 3 +
        trailingSlotWidth + FcSpacing.space1 * 2 + (FcSpacing.space4 + FcSpacing.space1)
    val twoRowChrome = fixedRowChrome - FcSpacing.space3
    val singleRowFits = fixedRowChrome + titleMinimum + valueMinimum * 0.75f <= maxWidth
    val titleMaximum = (maxWidth - fixedRowChrome - valueMinimum).coerceAtLeast(titleMinimum)
    val twoRowTitleMaximum = (maxWidth - twoRowChrome).coerceAtLeast(titleMinimum)
    val rowSemantics = Modifier.semantics(mergeDescendants = true) {
        stateDescription = newRecordPrefix + stateLabel
        customActions = buildList {
            if (enabled && !completed) add(CustomAccessibilityAction(confirmActionLabel) { onConfirm(); true })
            if (enabled) add(CustomAccessibilityAction(editActionLabel) { onEdit(); true })
            if (enabled && onUndo != null) add(CustomAccessibilityAction(undoActionLabel) { onUndo(); true })
        }
    }
    @Composable
    fun LeadingConfirm() {
        Box(Modifier.setHitLayout(FcComponentMetrics.badge, circle = true).size(FcComponentMetrics.touch).testTag("$tag-confirm")
            .semantics { contentDescription = confirmAccessibility }
            .clickable(enabled = enabled && !completed, onClick = onConfirm), contentAlignment = Alignment.Center) {
            if (completed) Box(Modifier.size(FcComponentMetrics.badge).testTag("$tag-circle")
                .background(FcColors.actionPrimary, CircleShape), contentAlignment = Alignment.Center) {
                FcText(FcGlyph.CheckOnFill.glyph, Modifier.testTag("$tag-check").semantics { hideFromAccessibility() },
                    style = FcTypography.sectionLabel, color = FcColors.actionOn)
            } else Canvas(Modifier.size(FcComponentMetrics.badge).testTag("$tag-circle")) {
                drawCircle(if (pending) FcColors.borderControl else FcColors.textSecondary,
                    style = Stroke(width = (if (pending) FcComponentMetrics.stroke else FcComponentMetrics.hairline).toPx(),
                        pathEffect = if (pending) null else PathEffect.dashPathEffect(floatArrayOf(
                            (FcSpacing.space1 - FcComponentMetrics.hairline).toPx(), (FcSpacing.space1 / 2).toPx()))))
            }
        }
    }
    @Composable
    fun SetTitleAndBadge(titleModifier: Modifier = Modifier) {
        if (completed && isNewRecord) {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(titleModifier,
                horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2), itemVerticalAlignment = Alignment.CenterVertically) {
                FcText(setTitle, style = FcTypography.body, color = FcColors.textPrimary)
                FcSetRowRecordBadge(Modifier.testTag("$tag-record"))
            }
        } else FcText(setTitle, titleModifier, style = FcTypography.body, color = if (completed) FcColors.textPrimary else FcColors.textSecondary)
    }
    @Composable
    fun SetValueBox(boxModifier: Modifier, alignment: Alignment) {
        Box(boxModifier, contentAlignment = alignment) {
            SetValues(values, Modifier.testTag("$tag-values"))
            val float = remember { Animatable(1f) }
            var floating by remember { mutableStateOf(false) }
            val distance = with(LocalDensity.current) { FcSpacing.space6.toPx() }
            LaunchedEffect(recordFloatSequence) {
                floating = false
                if (recordFloatSequence != null && completed && isNewRecord) {
                    float.snapTo(0f); floating = true
                    // motion.duration.emphasis + motion.curve.standard (easeOut), README §14.2.
                    float.animateTo(1f, tween(FcMotion.durationEmphasisMillis, easing = FcMotion.curveStandard))
                    floating = false
                }
            }
            if (floating) SetValues(values, Modifier.testTag("$tag-record-float").graphicsLayer {
                translationY = -distance * float.value; alpha = 1f - float.value
            }.clearAndSetSemantics { hideFromAccessibility() })
        }
    }
    @Composable
    fun TrailingCluster() {
        // S1-D42: P0-a2 trailing cluster on token gaps — values → space.3 + space.1 → status column
        // (field width) → space.1 → edit; keeps the 38dp rhythm and each 44dp hit box.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
            Box(Modifier.padding(start = FcSpacing.space1).widthIn(min = FcComponentMetrics.field), contentAlignment = Alignment.CenterStart) {
                if (onUndo != null) FcLinkButton(undoActionLabel, Modifier.setHitLayout().testTag("$tag-undo"), enabled, contentAlignment = Alignment.CenterStart, onClick = onUndo)
                else FcText(stateLabel,
                    style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
            }
            Box(Modifier.setHitLayout(FcSpacing.space4 + FcSpacing.space1).size(FcComponentMetrics.touch).testTag("$tag-edit")
                .semantics { contentDescription = editAccessibility }.clickable(enabled = enabled, onClick = onEdit), contentAlignment = Alignment.Center) {
                FcSymbol(painterResource(R.drawable.ic_ms_edit), Modifier.size(FcSpacing.space4 + FcSpacing.space1).testTag("$tag-edit-icon"), tint = FcColors.actionPrimary)
            }
        }
    }
    if (singleRowFits) {
        Row(modifier.fillMaxWidth().heightIn(min = setVisualRhythm).then(rowSemantics),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
            LeadingConfirm()
            SetTitleAndBadge(if (completed && isNewRecord) Modifier.widthIn(max = titleMaximum) else Modifier)
            SetValueBox(Modifier.weight(1f), Alignment.CenterEnd)
            TrailingCluster()
        }
    } else {
        Column(modifier.fillMaxWidth().then(rowSemantics), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
            Row(Modifier.fillMaxWidth().heightIn(min = setVisualRhythm),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space3)) {
                LeadingConfirm()
                Box(Modifier.weight(1f)) {
                    SetTitleAndBadge(if (completed && isNewRecord) Modifier.widthIn(max = twoRowTitleMaximum) else Modifier)
                }
                TrailingCluster()
            }
            SetValueBox(Modifier.fillMaxWidth().padding(start = FcComponentMetrics.badge + FcSpacing.space3), Alignment.CenterStart)
        }
    }
    }
}

/** DS-SET-ROW's informational part, also used in the session-gains action slot. */
@Composable
fun FcSetRowRecordBadge(modifier: Modifier = Modifier, visualTagPrefix: String? = null) {
    val badgeText = stringResource(R.string.ds_set_new_record_badge)
    if (visualTagPrefix != null) {
        Box(modifier.background(FcColors.surfaceSelected, FcShapes.capsule)
            .testTag("$visualTagPrefix capsule").semantics(mergeDescendants = true) { hideFromAccessibility() }
            .padding(horizontal = FcSpacing.space2, vertical = FcSpacing.space1)) {
            FcText(badgeText, Modifier.testTag("$visualTagPrefix label"), style = FcTypography.sectionLabel, color = FcColors.actionPrimary)
        }
        return
    }

    FcText(badgeText, modifier.background(FcColors.surfaceSelected, FcShapes.capsule)
        .padding(horizontal = FcSpacing.space2, vertical = FcSpacing.space1)
        .clearAndSetSemantics { hideFromAccessibility() },
        style = FcTypography.sectionLabel, color = FcColors.actionPrimary)
}
