package com.ignacioli.finecoach.features.appointments
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.domain.appointment.*
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun AppointmentEditorScreen(state: AppointmentEditorState, onBack: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val locale = AppLocale.currentLocale()
    var field by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state) { state.load() }
    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    FcPlatformShell(onBack) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = FcSpacing.space6)
            .testTag("appointment-editor-content")) {
            FcPageHeader(
                stringResource(if (state.editing) R.string.appointment_editor_title_edit else R.string.appointment_editor_title_new),
                onBack = onBack, tag = "appointment-editor",
            )
            Spacer(Modifier.height(FcSpacing.space4))
            FcListRowDivider(Modifier.testTag("conformance:Divider"))
            FcLabelValueRow(stringResource(R.string.appointment_field_student), Modifier.testTag("appointment-student"), onClick = if (state.editing) null else ({ field = if (field == "student") null else "student" })) {
                FcText(state.students.firstOrNull { it.studentID == state.studentID }?.displayName.orEmpty(), style = FcTypography.body, color = FcColors.textPrimary)
            }
            if (field == "student") state.students.forEach { student ->
                FcListRow(student.displayName, Modifier.testTag("appointment-student-${student.studentID.value}"),
                    mode = FcRowMode.Selection(student.studentID == state.studentID) { state.studentID = student.studentID; field = null })
            }
            FcListRowDivider(Modifier.testTag("conformance:Divider"))
            EditorValueRow(stringResource(R.string.appointment_field_date), LocaleDateFormatting.monthDayWithWeekday(state.date, locale), "appointment-date") { field = if (field == "date") null else "date" }
            if (field == "date") FcAppointmentDatePicker(state.date) { state.date = it }
            FcListRowDivider(Modifier.testTag("conformance:Divider"))
            EditorValueRow(stringResource(R.string.appointment_field_start_time), state.time.hourMinute(), "appointment-time") { field = "time" }
            FcListRowDivider(Modifier.testTag("conformance:Divider"))
            EditorValueRow(stringResource(R.string.appointment_field_duration), stringResource(R.string.common_duration_minutes, state.duration), "appointment-duration") { field = if (field == "duration") null else "duration" }
            if (field == "duration") FlowRow(horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                for (minutes in 15..240 step 15) FcFilterChip(stringResource(R.string.common_duration_minutes, minutes), state.duration == minutes,
                    Modifier.testTag("appointment-duration-$minutes")) { state.duration = minutes; field = null }
            }
            FcListRowDivider(Modifier.testTag("conformance:Divider"))
            Column(Modifier.fillMaxWidth().padding(vertical = FcSpacing.space3), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FcText(stringResource(R.string.appointment_field_focus), style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
                    Spacer(Modifier.weight(1f))
                    FcText(stringResource(R.string.appointment_focus_hint), style = FcTypography.caption, color = FcColors.textSecondary)
                }
                FcBodyPartPicker(state.focus.map { it.ordinal }.toSet(), { index ->
                    val part = BodyPart.entries[index]; state.focus = if (part in state.focus) state.focus - part else state.focus + part
                }, Modifier.fillMaxWidth(), tag = "appointment-focus", conformanceTags = true)
            }
            FcListRowDivider(Modifier.testTag("conformance:Divider"))
            if (!state.editing) {
                Column(Modifier.fillMaxWidth().padding(vertical = FcSpacing.space3), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    FcText(stringResource(R.string.appointment_field_repeat), style = FcTypography.style("callout", 400), color = FcColors.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2), verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                        (listOf<RecurrenceInterval?>(null) + RecurrenceInterval.entries).forEachIndexed { index, repeat ->
                            FcFilterChip(intervalLabel(repeat), state.interval == repeat, Modifier.testTag("appointment-repeat-$index"), Modifier.testTag("conformance:Chip")) { state.interval = repeat }
                        }
                    }
                }
                FcListRowDivider(Modifier.testTag("conformance:Divider"))
                if (state.interval != null) {
                    FcLabelValueRow(stringResource(R.string.appointment_field_end_mode)) {
                        FcFilterChip(stringResource(R.string.appointment_end_by_date), !state.endByCount, Modifier.testTag("appointment-end-date-mode"), Modifier.testTag("conformance:Chip")) { state.endByCount = false }
                        Spacer(Modifier.width(FcSpacing.space2))
                        FcFilterChip(stringResource(R.string.appointment_end_by_count), state.endByCount, Modifier.testTag("appointment-end-count-mode"), Modifier.testTag("conformance:Chip")) { state.endByCount = true }
                    }
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                    if (state.endByCount) {
                        FcLabelValueRow(stringResource(R.string.appointment_field_repeat_count)) {
                            FcTextField(stringResource(R.string.appointment_field_repeat_count), state.count.toString(), { state.count = it.toIntOrNull() ?: 0 },
                                Modifier.testTag("appointment-count"), inline = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                        }
                    } else {
                        EditorValueRow(stringResource(R.string.appointment_field_end_date), LocaleDateFormatting.monthDay(state.endDate, locale), "appointment-end-date") { field = if (field == "end-date") null else "end-date" }
                        if (field == "end-date") FcAppointmentDatePicker(state.endDate, state.date) { state.endDate = it }
                    }
                    FcListRowDivider(Modifier.testTag("conformance:Divider"))
                }
            } else state.series?.let { series ->
                FcLabelValueText(stringResource(R.string.appointment_field_repeat), intervalLabel(series.intervalDays))
                FcListRowDivider(Modifier.testTag("conformance:Divider"))
                FcLabelValueText(stringResource(R.string.appointment_field_end_mode), when (val end = series.termination) {
                    is RecurrenceTermination.EndDate -> stringResource(R.string.appointment_series_ends_on, LocaleDateFormatting.monthDay(end.date, locale))
                    is RecurrenceTermination.RepeatCount -> pluralStringResource(R.plurals.appointment_series_repeat_count, end.count, end.count)
                })
                FcListRowDivider(Modifier.testTag("conformance:Divider"))
            }
            FcLabelValueRow(stringResource(R.string.appointment_field_reminder)) {
                Box(Modifier.heightIn(min = FcComponentMetrics.touch).testTag("appointment-reminder-lead")
                    .clickable(enabled = state.reminderEnabled, role = Role.Button) { field = if (field == "lead") null else "lead" },
                    contentAlignment = Alignment.CenterStart) {
                    FcText(stringResource(R.string.appointment_reminder_lead_minutes, state.lead.minutes), style = FcTypography.body,
                        color = if (state.reminderEnabled) FcColors.textPrimary else FcColors.textSecondary)
                }
                Spacer(Modifier.weight(1f))
                FcToggle(stringResource(R.string.appointment_field_reminder), state.reminderEnabled, { state.reminderEnabled = it }, Modifier.testTag("appointment-reminder"),
                    trackModifier = Modifier.testTag("conformance:Switch track on"), knobModifier = Modifier.testTag("conformance:Switch knob"))
            }
            if (field == "lead" && state.reminderEnabled) FlowRow(horizontalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                ReminderLeadMinutes.entries.forEach { lead -> FcFilterChip(stringResource(R.string.appointment_reminder_lead_minutes, lead.minutes), state.lead == lead,
                    Modifier.testTag("appointment-lead-${lead.minutes}")) { state.lead = lead; field = null } }
            }
            FcListRowDivider(Modifier.testTag("conformance:Divider"))
            state.previewMessage?.let { FcText(resolveMessage(it, locale), Modifier.padding(top = FcSpacing.space3).testTag("appointment-preview"), style = FcTypography.caption, color = FcColors.textSecondary) }
            state.errorMessage?.let { FcText(resolveMessage(it, locale), Modifier.padding(top = FcSpacing.space3).testTag("appointment-error"), style = FcTypography.caption, color = FcColors.statusDestructive) }
            if (!state.loaded && state.errorMessage != null) FcButton(stringResource(R.string.common_retry), Modifier.testTag("appointment-retry")) { scope.launch { state.load() } }
        }
        FcPinnedAction { FcButton(stringResource(R.string.common_save), Modifier.testTag("appointment-save"), enabled = state.loaded && !state.busy) { scope.launch { state.save() } } }
    }
    if (field == "time") FcAppointmentTimePicker(state.time, { state.time = it; field = null }, { field = null })
    if (state.scopeRequested) FcBottomSheet(stringResource(R.string.appointment_scope_title), state::dismissScope,
        modifier = Modifier.testTag("appointment-scope"), subtitle = stringResource(R.string.appointment_scope_subtitle)) {
        val day = state.original?.date?.let { LocaleDateFormatting.monthDay(it, locale) }.orEmpty()
        Column(Modifier.fillMaxWidth()) {
            FcListRowDivider()
            FcActionRow(stringResource(R.string.appointment_scope_single), Modifier.testTag("appointment-scope-single"),
                subtitle = stringResource(R.string.appointment_scope_single_detail, day)) {
                scope.launch { state.save(AppointmentEditorState.Scope.single) }
            }
            FcListRowDivider()
            FcActionRow(stringResource(R.string.appointment_scope_future), Modifier.testTag("appointment-scope-future"),
                subtitle = if (state.original?.date == state.date) {
                    pluralStringResource(R.plurals.appointment_scope_future_detail, state.affectedCount, day, state.affectedCount)
                } else {
                    stringResource(R.string.appointment_scope_date_changed)
                },
                enabled = state.original?.date == state.date) { scope.launch { state.save(AppointmentEditorState.Scope.future) } }
            FcListRowDivider()
            FcLinkButton(stringResource(R.string.common_cancel), Modifier.fillMaxWidth().padding(top = FcSpacing.space2).testTag("appointment-scope-cancel"), onClick = state::dismissScope)
        }
    }
    state.conflictMessage?.let { msg -> FcConfirmationDialog(stringResource(R.string.appointment_conflict_title), resolveMessage(msg, locale),
        stringResource(R.string.appointment_conflict_confirm), { scope.launch { state.overrideConflict() } },
        state::dismissConflict, tag = "appointment-conflict") }
}

@Composable
private fun resolveMessage(message: AppointmentUiMessage, locale: Locale): String = when (message) {
    is AppointmentUiMessage.Raw -> message.value
    is AppointmentUiMessage.ConflictCount -> pluralStringResource(R.plurals.appointment_conflict_count, message.count, message.count)
    is AppointmentUiMessage.Preview -> pluralStringResource(
        R.plurals.appointment_recurrence_preview,
        message.count,
        message.count,
        LocaleDateFormatting.monthDay(message.first, locale),
        LocaleDateFormatting.monthDay(message.last, locale),
        message.intervalDays,
    )
    is AppointmentUiMessage.Resource -> if (message.arg != null) {
        stringResource(message.resId, message.arg)
    } else {
        stringResource(message.resId)
    }
}

@Composable
private fun EditorValueRow(label: String, value: String, tag: String, onClick: () -> Unit) {
    FcLabelValueRow(label, Modifier.testTag(tag), onClick = onClick) { FcText(value, style = FcTypography.body, color = FcColors.textPrimary) }
}

@Composable
internal fun intervalLabel(interval: RecurrenceInterval?): String = stringResource(
    when (interval) {
        null -> R.string.appointment_repeat_none
        RecurrenceInterval.everyOtherDay -> R.string.appointment_repeat_every_other_day
        RecurrenceInterval.everyTwoDays -> R.string.appointment_repeat_every_two_days
        RecurrenceInterval.everyWeek -> R.string.appointment_repeat_weekly
    },
)
