package com.ignacioli.finecoach.designsystem

import android.view.Window
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

// Debug's T009 registry is injected at the shell, including independent windows.
class FcWindowRegistry(val register: (Window) -> Unit, val unregister: (Window) -> Unit)
val LocalFcWindowRegistry = staticCompositionLocalOf<FcWindowRegistry?> { null }

@Composable
private fun RegisterOverlayWindow(clearDim: Boolean = false) {
    val view = LocalView.current
    val registry = LocalFcWindowRegistry.current
    val window = (view.parent as? DialogWindowProvider)?.window
    DisposableEffect(window, registry) {
        if (window != null) {
            if (clearDim) window.setDimAmount(0f)
            registry?.register?.invoke(window)
        }
        onDispose { if (window != null) registry?.unregister?.invoke(window) }
    }
}

enum class FcStatus(val text: String, val glyph: String, val warning: Boolean, @StringRes val labelRes: Int) {
    Overdue("Overdue", "!", true, R.string.ds_status_overdue),
    Conflict("Conflict", "!", true, R.string.ds_status_conflict),
    CoursePackageInvalid("Package Issue", "!", true, R.string.ds_status_package_invalid),
    NotComparable("Not Comparable", "i", false, R.string.ds_status_not_comparable),
    PermissionDenied("Denied", "i", false, R.string.ds_status_permission_denied),
}

@Composable
fun FcStatusBadge(glyph: String, color: Color, modifier: Modifier = Modifier, icon: Painter? = null,
    visualTag: String? = null, glyphVisualTag: String? = null) {
    require(glyph.isNotBlank() && (glyph == "✓" || icon != null))
    val observation = if (visualTag == null) Modifier.clearAndSetSemantics { }
        else Modifier.testTag(visualTag).semantics(mergeDescendants = true) { hideFromAccessibility() }
    Box(modifier.size(FcComponentMetrics.badge).background(color, CircleShape).then(observation), contentAlignment = Alignment.Center) {
        if (glyph == "✓") FcSymbol(FcGlyph.CheckOnFill, visualTag = glyphVisualTag)
        else if (glyphVisualTag != null) FcText(glyph, Modifier.testTag(glyphVisualTag)
            .semantics(mergeDescendants = true) { hideFromAccessibility() }, style = FcTypography.sectionLabel, color = FcColors.actionOn)
        else Icon(requireNotNull(icon), null, Modifier.size(FcSpacing.space3), tint = FcColors.actionOn)
    }
}

@Composable
fun FcStatusLabel(status: FcStatus, icon: Painter, modifier: Modifier = Modifier, visualTagPrefix: String? = null) =
    FcStatusLabel(stringResource(status.labelRes), status.glyph,
        if (status.warning) FcColors.statusWarning else FcColors.actionPrimary, icon, modifier, visualTagPrefix)

@Composable
fun FcStatusLabel(text: String, glyph: String, color: Color, icon: Painter, modifier: Modifier = Modifier, visualTagPrefix: String? = null) {
    require(text.isNotBlank() && glyph.isNotBlank())
    Row(modifier.clearAndSetSemantics { contentDescription = text }, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        FcStatusBadge(
            glyph,
            color,
            icon = icon,
            visualTag = visualTagPrefix?.let { "$it:Status badge" },
            glyphVisualTag = visualTagPrefix?.let { "$it:$glyph" },
        )
        FcText(text, style = FcTypography.caption, color = FcColors.textSecondary)
    }
}

enum class FcSaveState(val text: String, @StringRes val labelRes: Int) {
    Saving("Saving", R.string.ds_save_saving),
    Saved("Saved", R.string.ds_save_saved),
    Failed("Save failed", R.string.ds_save_failed),
}

@Composable
fun FcSaveStatusView(state: FcSaveState, icon: Painter, modifier: Modifier = Modifier) {
    val color = if (state == FcSaveState.Failed) FcColors.statusDestructive else FcColors.textSecondary
    val label = stringResource(state.labelRes)
    Row(modifier.heightIn(min = FcComponentMetrics.touch).clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        FcSymbol(icon, tint = color)
        FcText(label, style = FcTypography.body, color = color)
    }
}

enum class FcResultVariant(val glyph: String) { Failure("!"), Success("✓"), Info("i") }

@Composable
fun FcInlineResult(variant: FcResultVariant, title: String, description: String, icon: Painter, modifier: Modifier = Modifier,
    retryTitle: String = stringResource(R.string.common_retry), onRetry: (() -> Unit)? = null, tag: String = "result", visualTagPrefix: String? = null) {
    require(title.isNotBlank())
    val failure = variant == FcResultVariant.Failure
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                FcStatusBadge(variant.glyph, if (failure) FcColors.statusDestructive else FcColors.actionPrimary, icon = icon,
                    visualTag = visualTagPrefix?.let { "$it:Status badge" }, glyphVisualTag = visualTagPrefix?.let { "$it:${variant.glyph}" })
                FcText(title, style = FcTypography.style("callout", 600), color = if (failure) FcColors.statusDestructive else FcColors.textPrimary)
            }
            FcText(description, style = FcTypography.caption, color = FcColors.textSecondary)
        }
        onRetry?.let { FcLinkButton(retryTitle, Modifier.align(Alignment.CenterHorizontally).testTag("$tag-retry"), onClick = it) }
    }
}

@Composable
fun FcAvatar(name: String, modifier: Modifier = Modifier) {
    Box(modifier.size(FcComponentMetrics.touch).background(FcColors.surfaceSelected, CircleShape).semantics(mergeDescendants = true) { hideFromAccessibility() },
        contentAlignment = Alignment.Center) {
        FcText(name.take(1), style = FcTypography.headline, color = FcColors.actionPrimary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FcBottomSheet(title: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = null,
    skipPartiallyExpanded: Boolean = false, panelFlow: Boolean = false,
    titleStyle: androidx.compose.ui.text.TextStyle = FcTypography.headline, accessory: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = FcColors.surfacePage,
        sheetState = sheetState,
        tonalElevation = 0.dp, contentColor = FcColors.textPrimary, scrimColor = FcColors.overlayScrim,
        shape = RoundedCornerShape(topStart = FcShapes.lg, topEnd = FcShapes.lg),
        dragHandle = null) {
        RegisterOverlayWindow()
        // Apply caller semantics inside the anchored M3 surface, after placement.
        Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = FcSpacing.space2)) { Box(Modifier.size(FcSpacing.space8 + FcSpacing.space1,
                FcSpacing.space1 + FcComponentMetrics.hairline).background(FcColors.surfaceDivider, FcShapes.capsule).clearAndSetSemantics { if (panelFlow) testTag = "conformance:Grabber" }) }
            // Constrain content, not ModalBottomSheet's draggable viewport/anchor calculation.
            // The custom drag handle above contributes space.2 + space.1 + hairline.
            Column(Modifier.fillMaxWidth().then(if (panelFlow) Modifier.heightIn(max = FcComponentMetrics.addExerciseSheetHeight -
                FcSpacing.space2 - FcSpacing.space1 - FcComponentMetrics.hairline) else Modifier)
                .then(if (panelFlow) Modifier.padding(top = FcSpacing.space4) else Modifier.padding(horizontal = FcSpacing.space4)).padding(bottom = FcSpacing.space6)
                .testTag("sheet-content"), verticalArrangement = Arrangement.spacedBy(if (panelFlow) FcSpacing.space4 else FcSpacing.space2)) {
                Row(Modifier.fillMaxWidth().then(if (panelFlow) Modifier.padding(horizontal = FcSpacing.space4) else Modifier), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                    FcText(title, Modifier.semantics { heading() }, style = titleStyle, color = FcColors.textPrimary)
                    }
                    accessory?.invoke()
                }
                subtitle?.let { FcText(it, style = FcTypography.style("callout", 400), color = FcColors.textSecondary) }
                content()
            }
        }
    }
}

@Composable
fun FcConfirmationDialog(title: String, message: String, confirmTitle: String, onConfirm: () -> Unit,
    onDismiss: () -> Unit, cancelTitle: String = stringResource(R.string.common_cancel), tag: String = "confirm",
    secondaryTitle: String? = null, onSecondary: () -> Unit = {}) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        RegisterOverlayWindow(clearDim = true)
        Box(Modifier.fillMaxSize().testTag(tag)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(FcColors.overlayScrim)
            .testTag("$tag-scrim").clickable(onClick = onDismiss).safeDrawingPadding().padding(FcSpacing.space4), contentAlignment = Alignment.Center) {
            val availableHeight = maxHeight
            Column(Modifier.widthIn(max = FcComponentMetrics.dialogWidth).fillMaxWidth().heightIn(max = availableHeight * 0.8f)
                .background(FcColors.surfaceElevated, RoundedCornerShape(FcShapes.lg))
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { }
                .testTag("$tag-card").padding(FcSpacing.space4), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                FcText(title, Modifier.semantics { heading() }, style = FcTypography.headline, color = FcColors.textPrimary, textAlign = TextAlign.Center)
                FcText(message, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    style = FcTypography.caption, color = FcColors.textSecondary, textAlign = TextAlign.Center)
                BoxWithConstraints(Modifier.fillMaxWidth().testTag("$tag-actions")) {
                    val measurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    val width = with(density) { ((maxWidth - FcSpacing.space2) / 2).toPx() }
                    val longest = maxOf(measurer.measure(confirmTitle, FcTypography.style("callout", 600)).size.width,
                        measurer.measure(cancelTitle, FcTypography.style("callout", 600)).size.width)
                    if (secondaryTitle != null) {
                        // 44dp touch rows around 36dp visuals leave an 8dp visual gap.
                        Column(Modifier.fillMaxWidth().padding(top = FcSpacing.space6)) {
                            DialogAction(confirmTitle, true, Modifier.fillMaxWidth().testTag("$tag-accept"), onConfirm, "$tag-accept-visual")
                            DialogAction(secondaryTitle, false, Modifier.fillMaxWidth().testTag("$tag-secondary"), onSecondary, "$tag-secondary-visual")
                            DialogAction(cancelTitle, false, Modifier.fillMaxWidth().testTag("$tag-cancel"), onDismiss, "$tag-cancel-visual")
                        }
                    } else if (longest + with(density) { FcSpacing.space4.toPx() } <= width) {
                        Row(horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                            DialogAction(cancelTitle, false, Modifier.weight(1f).testTag("$tag-cancel"), onDismiss, "$tag-cancel-visual")
                            DialogAction(confirmTitle, true, Modifier.weight(1f).testTag("$tag-accept"), onConfirm, "$tag-accept-visual")
                        }
                    } else Column(verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                        DialogAction(confirmTitle, true, Modifier.fillMaxWidth().testTag("$tag-accept"), onConfirm, "$tag-accept-visual")
                        DialogAction(cancelTitle, false, Modifier.fillMaxWidth().testTag("$tag-cancel"), onDismiss, "$tag-cancel-visual")
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun DialogAction(title: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit, visualTag: String? = null) {
    Box(modifier.heightIn(min = FcComponentMetrics.touch).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().heightIn(min = FcSpacing.space8 + FcSpacing.space1)
            .then(if (visualTag == null) Modifier else Modifier.testTag(visualTag))
            .background(if (primary) FcColors.actionPrimary else FcColors.surfaceSelected, RoundedCornerShape(FcShapes.dialogAction))
            .padding(horizontal = FcSpacing.space2, vertical = FcSpacing.space1), contentAlignment = Alignment.Center) {
            FcText(title, style = FcTypography.style("callout", 600), color = if (primary) FcColors.actionOn else FcColors.actionPrimary, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FcDatePickerDialog(initialMillis: Long?, onSelect: (Long?) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(onDismissRequest = onDismiss, tonalElevation = 0.dp, colors = DatePickerDefaults.colors(containerColor = FcColors.surfaceElevated),
        confirmButton = { FcLinkButton(stringResource(R.string.ds_picker_confirm), Modifier.testTag("date-accept")) { onSelect(state.selectedDateMillis) } },
        dismissButton = { FcLinkButton(stringResource(R.string.common_cancel), Modifier.testTag("date-cancel"), onClick = onDismiss) }) {
        RegisterOverlayWindow()
        DatePicker(state = state, modifier = Modifier.testTag("date-picker"), colors = DatePickerDefaults.colors(containerColor = FcColors.surfaceElevated,
            titleContentColor = FcColors.textSecondary, headlineContentColor = FcColors.textPrimary,
            weekdayContentColor = FcColors.textSecondary, subheadContentColor = FcColors.textPrimary,
            yearContentColor = FcColors.textPrimary, currentYearContentColor = FcColors.actionPrimary,
            selectedYearContentColor = FcColors.actionOn, selectedYearContainerColor = FcColors.actionPrimary,
            disabledYearContentColor = FcColors.textDisabled, dayContentColor = FcColors.textPrimary,
            disabledDayContentColor = FcColors.textDisabled, disabledSelectedDayContentColor = FcColors.textSecondary,
            disabledSelectedDayContainerColor = FcColors.surfaceDivider,
            selectedDayContainerColor = FcColors.actionPrimary, selectedDayContentColor = FcColors.actionOn,
            todayContentColor = FcColors.actionPrimary, todayDateBorderColor = FcColors.actionPrimary))
    }
}

/** AD-02 appointment date selector expands inline, not in a dialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FcAppointmentDatePicker(date: java.time.LocalDate, minimum: java.time.LocalDate? = null, onSelect: (java.time.LocalDate) -> Unit) {
    val initial = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    val selectable = remember(minimum) { object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long): Boolean = minimum == null ||
            java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(java.time.ZoneOffset.UTC).toLocalDate() >= minimum
    } }
    val state = rememberDatePickerState(initialSelectedDateMillis = initial, selectableDates = selectable)
    LaunchedEffect(state.selectedDateMillis) {
        state.selectedDateMillis?.let { onSelect(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate()) }
    }
    DatePicker(state, Modifier.fillMaxWidth().testTag("appointment-date-picker"), showModeToggle = false,
        colors = DatePickerDefaults.colors(containerColor = FcColors.surfacePage,
            titleContentColor = FcColors.textSecondary, headlineContentColor = FcColors.textPrimary,
            weekdayContentColor = FcColors.textSecondary, subheadContentColor = FcColors.textPrimary,
            yearContentColor = FcColors.textPrimary, currentYearContentColor = FcColors.actionPrimary,
            selectedYearContentColor = FcColors.actionOn, selectedYearContainerColor = FcColors.actionPrimary,
            disabledYearContentColor = FcColors.textDisabled, dayContentColor = FcColors.textPrimary,
            disabledDayContentColor = FcColors.textDisabled, disabledSelectedDayContentColor = FcColors.textSecondary,
            disabledSelectedDayContainerColor = FcColors.surfaceDivider,
            selectedDayContainerColor = FcColors.actionPrimary, selectedDayContentColor = FcColors.actionOn,
            todayContentColor = FcColors.actionPrimary, todayDateBorderColor = FcColors.actionPrimary))
}

/** AD-02 24-hour clock with an explicit direct-entry mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FcAppointmentTimePicker(initial: java.time.LocalTime, onSelect: (java.time.LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    var input by remember { mutableStateOf(false) }
    TimePickerDialog(onDismissRequest = onDismiss, containerColor = FcColors.surfaceElevated,
        shape = RoundedCornerShape(FcShapes.lg), title = {},
        confirmButton = { FcLinkButton(stringResource(R.string.ds_picker_confirm), Modifier.testTag("appointment-time-accept")) { onSelect(java.time.LocalTime.of(state.hour, state.minute)) } },
        dismissButton = { FcLinkButton(stringResource(R.string.common_cancel), Modifier.testTag("appointment-time-cancel"), onClick = onDismiss) },
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                onDisplayModeChange = { input = !input },
                displayMode = if (input) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker,
                modifier = Modifier.testTag("appointment-time-mode"))
        }) {
        RegisterOverlayWindow()
        val colors = TimePickerDefaults.colors(clockDialColor = FcColors.surfaceCanvas,
            selectorColor = FcColors.actionPrimary, containerColor = FcColors.surfaceElevated,
            clockDialSelectedContentColor = FcColors.actionOn, clockDialUnselectedContentColor = FcColors.textPrimary,
            timeSelectorSelectedContainerColor = FcColors.actionPrimary, timeSelectorUnselectedContainerColor = FcColors.surfaceCanvas,
            timeSelectorSelectedContentColor = FcColors.actionOn, timeSelectorUnselectedContentColor = FcColors.textPrimary)
        if (input) TimeInput(state, Modifier.testTag("appointment-time-input"), colors = colors)
        else TimePicker(state, Modifier.testTag("appointment-time-clock"), colors = colors)
    }
}
