package com.ignacioli.finecoach.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

sealed interface FcRowMode {
    data object Informational : FcRowMode
    class Action(val onClick: () -> Unit) : FcRowMode
    class Selection(val selected: Boolean, val onClick: () -> Unit) : FcRowMode
    class Unavailable(val reason: String) : FcRowMode { init { require(reason.isNotBlank()) } }
}

private fun Modifier.rowInteraction(mode: FcRowMode): Modifier = when (mode) {
    is FcRowMode.Action -> clickable(role = Role.Button, onClick = mode.onClick)
    is FcRowMode.Selection -> semantics { selected = mode.selected }.clickable(role = Role.Checkbox, onClick = mode.onClick)
    is FcRowMode.Unavailable -> semantics { disabled() }
    FcRowMode.Informational -> this
}

val LocalFcCompactRows = compositionLocalOf { false }

@Composable
fun FcListRow(title: String, modifier: Modifier = Modifier, subtitle: String? = null,
    detail: String? = null, mode: FcRowMode = FcRowMode.Informational, leading: Painter? = null,
    reservesLeading: Boolean = false, indented: Boolean = false, favorite: Boolean = false,
    exerciseLibrary: Boolean = false, leadingModifier: Modifier = Modifier, disclosureVisualTag: String? = null) {
    val minRowHeight = if (LocalFcCompactRows.current) FcComponentMetrics.compactRow else FcComponentMetrics.row
    Row(modifier.fillMaxWidth().heightIn(min = minRowHeight).semantics(mergeDescendants = true) { }
        .rowInteraction(mode).padding(start = if (indented) FcSpacing.space4 else 0.dp,
            top = if (exerciseLibrary) FcSpacing.space3 else FcSpacing.space2,
            bottom = if (exerciseLibrary) FcSpacing.space3 else FcSpacing.space2),
        horizontalArrangement = Arrangement.spacedBy(if (exerciseLibrary) FcSpacing.space4 else FcSpacing.space3), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null || reservesLeading) Box(Modifier.size(FcComponentMetrics.icon)) { leading?.let { FcSymbol(it, leadingModifier, tint = FcColors.actionPrimary) } }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
            FcText(title, style = FcTypography.headline, color = if (mode is FcRowMode.Unavailable) FcColors.textDisabled else FcColors.textPrimary)
            subtitle?.takeIf { it.isNotBlank() }?.let { FcText(it, style = FcTypography.caption, color = FcColors.textSecondary) }
        }
        (if (mode is FcRowMode.Unavailable) mode.reason else detail)?.let { FcText(it, style = FcTypography.caption, color = FcColors.textSecondary) }
        if (favorite) FcSymbol(androidx.compose.ui.res.painterResource(com.ignacioli.finecoach.R.drawable.ic_ms_star_filled),
            Modifier.testTag("favorite-star"), tint = FcColors.actionPrimary)
        when (mode) {
            is FcRowMode.Action -> Box(Modifier.testTag("list-row-disclosure")) {
                FcSymbol(FcGlyph.Forward, visualTag = disclosureVisualTag)
            }
            is FcRowMode.Selection -> FcSelectionMark(if (mode.selected) ToggleableState.On else ToggleableState.Off)
            else -> Unit
        }
    }
}

@Composable
private fun FcSelectionMark(state: ToggleableState, partial: Painter? = null) {
    Box(Modifier.size(FcComponentMetrics.badge).background(
        if (state == ToggleableState.Off) FcColors.surfaceSelected else FcColors.actionPrimary,
        androidx.compose.foundation.shape.CircleShape)
        .then(if (state == ToggleableState.Off) Modifier.border(FcComponentMetrics.stroke, FcColors.borderControl, androidx.compose.foundation.shape.CircleShape) else Modifier)
        .clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        if (state == ToggleableState.On) FcSymbol(FcGlyph.CheckOnFill)
        if (state == ToggleableState.Indeterminate) FcSymbol(requireNotNull(partial), tint = FcColors.actionOn)
    }
}

fun fcGroupState(children: List<Boolean>): ToggleableState = when {
    children.isEmpty() || children.none { it } -> ToggleableState.Off
    children.all { it } -> ToggleableState.On
    else -> ToggleableState.Indeterminate
}

@Composable
fun FcListGroupRow(title: String, childSelections: List<Boolean>, expanded: Boolean, onExpand: () -> Unit,
    onToggleAll: () -> Unit, collapse: Painter, minus: Painter, modifier: Modifier = Modifier, tag: String = "group", trailingNote: String? = null) {
    val state = fcGroupState(childSelections)
    val selectionText = stringResource(
        when (state) {
            ToggleableState.On -> R.string.ds_group_all_selected
            ToggleableState.Off -> R.string.ds_group_none_selected
            else -> R.string.ds_group_partially_selected
        },
    )
    val expansionText = stringResource(if (expanded) R.string.ds_state_expanded else R.string.ds_state_collapsed)
    val groupDescription = stringResource(R.string.ds_group_state_description, selectionText, expansionText)
    val toggleSelectionLabel = stringResource(R.string.ds_group_toggle_selection, title)
    Row(modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.row)
        .semantics(mergeDescendants = true) {
            stateDescription = groupDescription
        }, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = FcComponentMetrics.touch).testTag("$tag-expand")
            .clickable(role = Role.Button, onClick = onExpand)
            .then(if (trailingNote != null) Modifier.semantics { stateDescription = groupDescription } else Modifier), verticalAlignment = Alignment.CenterVertically) {
            FcText(title, Modifier.weight(1f), style = FcTypography.headline, color = FcColors.textPrimary)
            trailingNote?.let { FcText(it, Modifier.padding(horizontal = FcSpacing.space3), style = FcTypography.caption, color = FcColors.textSecondary) }
            FcSymbol(collapse, Modifier.rotate(if (expanded) 180f else 0f))
        }
        Box(Modifier.sizeIn(minWidth = FcComponentMetrics.touch, minHeight = FcComponentMetrics.touch)
            .testTag("$tag-toggle").semantics { contentDescription = toggleSelectionLabel; toggleableState = state }
            .clickable(role = Role.Checkbox, onClick = onToggleAll), contentAlignment = Alignment.Center) { FcSelectionMark(state, minus) }
    }
}

@Composable
fun FcListRowDivider(modifier: Modifier = Modifier, indented: Boolean = false) {
    Box(modifier.fillMaxWidth().padding(start = if (indented) FcSpacing.space4 else 0.dp)
        .height(FcComponentMetrics.hairline).background(FcColors.surfaceDivider))
}

@Composable
fun FcSectionLabel(title: String, modifier: Modifier = Modifier) {
    Box(Modifier.fillMaxWidth()) { FcText(title, modifier.semantics { heading() }, style = FcTypography.sectionLabel, color = FcColors.textSecondary) }
}

@Composable
fun FcGroupEntryRow(title: String, count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.touch).semantics(mergeDescendants = true) { }
        .clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { FcText("$title · $count", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = FcTypography.sectionLabel, color = FcColors.textSecondary) }
        FcSymbol(FcGlyph.Forward)
    }
}

@Composable
fun FcLabelValueRow(label: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    labelModifier: Modifier = Modifier, trailingControl: Boolean = false,
    value: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.row)
        .then(if (onClick != null) Modifier.semantics(mergeDescendants = true) { }.clickable(role = Role.Button, onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically) {
        Box(if (trailingControl) Modifier.weight(1f) else Modifier.width(FcComponentMetrics.label)) {
            FcText(label, labelModifier, style = FcTypography.style("callout", 400),
                color = if (trailingControl) FcColors.textPrimary else FcColors.textSecondary)
        }
        Row(if (trailingControl) Modifier else Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = value)
        if (onClick != null) FcSymbol(FcGlyph.Forward)
    }
}

@Composable
fun FcLabelValueText(label: String, value: String, modifier: Modifier = Modifier) {
    FcLabelValueRow(label, modifier.semantics(mergeDescendants = true) { }) {
        FcText(value, style = FcTypography.body, color = FcColors.textPrimary)
    }
}

@Composable
fun FcPageHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null,
    onBack: (() -> Unit)? = null, tag: String = "page", trailingTitle: String? = null,
    trailingEnabled: Boolean = true, backVisualTag: String? = null, onTrailing: () -> Unit = {}) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val backLabel = stringResource(R.string.common_back)
            if (onBack != null) Box(Modifier.width(FcSpacing.space4).alignByBaseline()
                .testTag("$tag-back").semantics { contentDescription = backLabel }
                .clickable(role = Role.Button, onClick = onBack)) {
                FcSymbol(FcGlyph.PageBack, visualTag = backVisualTag)
            }
            Box(Modifier.weight(1f).alignByBaseline()) {
                FcText(title, Modifier.semantics { heading() },
                    style = FcTypography.titleLarge, color = FcColors.textPrimary)
            }
            trailingTitle?.let { FcLinkButton(it, Modifier.testTag("$tag-trailing"), trailingEnabled,
                compactLayout = true, onClick = onTrailing) }
        }
        subtitle?.let { FcText(it, Modifier.padding(top = FcSpacing.space2,
            start = if (onBack != null) FcSpacing.space4 else 0.dp),
            style = FcTypography.style("callout", 400), color = FcColors.textSecondary) }
    }
}

@Composable
fun FcHubRow(title: String, icon: Painter?, modifier: Modifier = Modifier, subtitle: String? = null,
    detail: String? = null, mode: FcRowMode = FcRowMode.Informational,
    subtitleContent: (@Composable () -> Unit)? = null, trailingContent: (@Composable () -> Unit)? = null,
    iconModifier: Modifier = Modifier) {
    require(mode !is FcRowMode.Selection)
    Row(modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.hub).semantics(mergeDescendants = true) { }.rowInteraction(mode),
        horizontalArrangement = Arrangement.spacedBy(FcSpacing.space4), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(FcComponentMetrics.icon)) { icon?.let { FcSymbol(it, iconModifier, tint = if (mode is FcRowMode.Unavailable) FcColors.textDisabled else FcColors.actionPrimary) } }
        Column(Modifier.weight(1f)) {
            FcText(title, style = FcTypography.headline, color = if (mode is FcRowMode.Unavailable) FcColors.textDisabled else FcColors.textPrimary)
            if (subtitleContent != null) subtitleContent() else subtitle?.let { FcText(it, style = FcTypography.caption, color = FcColors.textSecondary) }
        }
        if (trailingContent != null) trailingContent() else (if (mode is FcRowMode.Unavailable) mode.reason else detail)?.let { FcText(it, style = FcTypography.caption, color = FcColors.textSecondary) }
        if (mode is FcRowMode.Action) FcSymbol(FcGlyph.Forward)
    }
}

@Composable
fun FcActionRow(title: String, modifier: Modifier = Modifier, subtitle: String? = null, detail: String? = null,
    destructive: Boolean = false, enabled: Boolean = true, trash: Painter? = null, onClick: () -> Unit) {
    val color = if (!enabled) FcColors.textDisabled else if (destructive) FcColors.statusDestructive else FcColors.textPrimary
    val trailingDetail = subtitle == null && detail != null
    Row(modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.row).semantics(mergeDescendants = true) { }
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(vertical = if (subtitle != null) FcSpacing.space3 else FcSpacing.space2),
        horizontalArrangement = Arrangement.spacedBy(FcSpacing.space3), verticalAlignment = Alignment.CenterVertically) {
        if (destructive && trash != null) FcSymbol(trash, tint = color)
        Column(if (trailingDetail) Modifier else Modifier.weight(1f)) {
            FcText(title, style = if (subtitle == null) FcTypography.body else FcTypography.headline, color = color)
            subtitle?.let { FcText(it, style = FcTypography.caption, color = FcColors.textSecondary) }
        }
        detail?.let {
            Box(if (trailingDetail) Modifier.weight(1f) else Modifier.widthIn(max = FcComponentMetrics.label), contentAlignment = Alignment.CenterEnd) {
                FcText(it, style = FcTypography.caption, color = FcColors.textSecondary,
                    textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!destructive) FcSymbol(FcGlyph.Forward, tint = if (enabled) FcColors.textSecondary else FcColors.textDisabled)
    }
}

@Composable
fun FcUndoRow(description: String, modifier: Modifier = Modifier, tag: String = "undo", onUndo: () -> Unit) {
    val undoLabel = stringResource(R.string.common_undo)
    Row(modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.row).semantics(mergeDescendants = true) {
        customActions = listOf(CustomAccessibilityAction(undoLabel) { onUndo(); true })
    }, verticalAlignment = Alignment.CenterVertically) {
        FcText(description, Modifier.weight(1f), style = FcTypography.body, color = FcColors.textSecondary)
        FcLinkButton(undoLabel, Modifier.testTag("$tag-action"), onClick = onUndo)
    }
}
