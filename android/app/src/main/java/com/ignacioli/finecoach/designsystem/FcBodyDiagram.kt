package com.ignacioli.finecoach.designsystem
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Constraints
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.domain.common.BodyPart
import java.util.Locale

/** Already aggregated catalog-derived presentation; primary wins over secondary. */
data class TrainedBodyPartsSummary(val primary: Set<BodyPart>, val secondary: Set<BodyPart>) {
    val isEmpty get() = primary.isEmpty() && secondary.isEmpty()
}

private fun partNames(parts: Set<BodyPart>, locale: Locale, separator: String): String =
    BodyPart.entries.filter { it in parts }.joinToString(separator) { it.displayName(locale) }

/** DS-BODY-DIAGRAM: pure presentation, no session/catalog lookup or scoring. */
@Composable
fun FcBodyDiagram(summary: TrainedBodyPartsSummary, modifier: Modifier = Modifier, tag: String = "body-diagram") {
    if (summary.isEmpty) return
    val locale = AppLocale.currentLocale()
    val listSeparator = stringResource(R.string.common_list_separator)
    val secondary = summary.secondary - summary.primary
    val primaryText = stringResource(R.string.ds_body_diagram_primary, partNames(summary.primary, locale, listSeparator))
    val secondaryText = stringResource(R.string.ds_body_diagram_secondary, partNames(secondary, locale, listSeparator))
    val descSeparator = stringResource(R.string.ds_body_diagram_desc_separator)
    val frontLabel = stringResource(R.string.ds_body_diagram_front)
    val backLabel = stringResource(R.string.ds_body_diagram_back)
    Column(modifier.fillMaxWidth().testTag(tag).semantics(mergeDescendants = true) {
        contentDescription = listOfNotNull(primaryText.takeIf { summary.primary.isNotEmpty() }, secondaryText.takeIf { secondary.isNotEmpty() }).joinToString(descSeparator)
    }, verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = FcSpacing.space8), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space8)) {
            listOf(false, true).forEach { back ->
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    BodyFigure(summary, back, "$tag-${if (back) "back" else "front"}")
                    FcText(if (back) backLabel else frontLabel, Modifier.testTag("$tag-${if (back) "back" else "front"}-label"), style = FcTypography.caption, color = FcColors.textSecondary)
                }
            }
        }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FcSpacing.space6), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
            if (summary.primary.isNotEmpty()) Legend(primaryText, FcColors.actionPrimary, Modifier, "$tag-primary")
            if (secondary.isNotEmpty()) Legend(secondaryText, FcColors.textDisabled, Modifier, "$tag-secondary")
        }
    }
}
@Composable
private fun Legend(text: String, color: Color, modifier: Modifier, tag: String) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(FcSpacing.space2 + FcSpacing.space1 / 2).background(color, RoundedCornerShape(50)).testTag("conformance:Ellipse"))
        FcText(text, Modifier.testTag("$tag-label"), style = FcTypography.caption, color = FcColors.textPrimary)
    }
}

// Approved S4 T002 vector geometry, in a 104 × 280 unit canvas per figure.
internal data class BodyBlock(val x: Int, val y: Int, val w: Int, val h: Int, val radius: Int, val part: BodyPart?)
internal fun bodyBlocks(back: Boolean): List<BodyBlock> {
    fun b(x: Int,y: Int,w: Int,h: Int,r: Int,p: BodyPart?) = BodyBlock(x,y,w,h,r,p)
    return listOf(b(38,0,28,28,14,null),b(6,34,26,22,11,BodyPart.shoulders),b(72,34,26,22,11,BodyPart.shoulders),
        b(0,58,16,80,8,BodyPart.arms),b(88,58,16,80,8,BodyPart.arms)) +
        (if (back) listOf(b(24,34,56,72,10,BodyPart.back),b(26,110,52,30,12,BodyPart.glutes))
        else listOf(b(24,34,56,36,10,BodyPart.chest),b(26,74,52,46,8,BodyPart.core),b(28,124,48,14,6,null))) +
        listOf(b(26,142,24,72,10,BodyPart.thighs),b(54,142,24,72,10,BodyPart.thighs),
            b(28,218,20,62,10,BodyPart.calves),b(56,218,20,62,10,BodyPart.calves))
}
internal fun bodyFill(summary: TrainedBodyPartsSummary, part: BodyPart?): Color = when {
    part == null -> FcColors.surfaceSubtle
    part in summary.primary -> FcColors.actionPrimary
    part in summary.secondary -> FcColors.textDisabled
    else -> FcColors.surfaceSubtle
}
@Composable
private fun BodyFigure(summary: TrainedBodyPartsSummary, back: Boolean, tag: String) {
    val blocks = bodyBlocks(back)
    Layout(modifier = Modifier.width(FcSpacing.space8 * 3 + FcSpacing.space2).aspectRatio(104f / 280f), content = {
        blocks.forEachIndexed { index, block ->
            val shape = RoundedCornerShape(block.radius * 100 / minOf(block.w,block.h))
            Box(Modifier.background(bodyFill(summary,block.part),shape).border(FcComponentMetrics.hairline, FcColors.borderControl,shape).testTag(if (back && index in listOf(2,8,10)) "$tag-right-${when(index) { 2 -> "shoulder"; 8 -> "thigh"; else -> "calf" }}" else "conformance:" + when { index == 0 -> "Head"; block.part == null -> "Pelvis"; else -> "Part / ${block.part.zhLabel}" }))
        }
    }) { measurables, constraints ->
        val scale = constraints.maxWidth / 104f
        val placed = measurables.mapIndexed { index, measurable ->
            val block = blocks[index]
            measurable.measure(Constraints.fixed((block.w * scale).toInt(), (block.h * scale).toInt()))
        }
        layout(constraints.maxWidth, (280 * scale).toInt()) { placed.forEachIndexed { index, item ->
            val block = blocks[index]; item.placeRelative((block.x * scale).toInt(), (block.y * scale).toInt())
        } }
    }
}
