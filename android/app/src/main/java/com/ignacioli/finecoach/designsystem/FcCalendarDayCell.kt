package com.ignacioli.finecoach.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import com.ignacioli.finecoach.R

/** DS-CALENDAR-DAY: the marker slot is reserved even when there is no appointment. */
@Composable
fun FcCalendarDayCell(day: Int, selected: Boolean, hasAppointments: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val dayDesc = stringResource(R.string.ds_calendar_day_accessibility, day)
    val appointmentStateDesc = stringResource(
        if (hasAppointments) R.string.ds_calendar_has_appointments else R.string.ds_calendar_no_appointments,
    )
    Column(modifier.fillMaxWidth().heightIn(min = FcComponentMetrics.touch)
        .semantics(mergeDescendants = true) {
            this.selected = selected
            contentDescription = dayDesc
            stateDescription = appointmentStateDesc
        }.clickable(role = Role.Button, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(FcSpacing.space6 + FcSpacing.space1)
            .then(if (selected) Modifier.background(FcColors.actionPrimary, CircleShape).testTag("conformance:DS-CALENDAR-DAY · selected") else Modifier),
            contentAlignment = Alignment.Center) {
            FcText(day.toString(), style = FcTypography.style("compact", if (selected) 600 else 400),
                color = if (selected) FcColors.actionOn else FcColors.textPrimary)
        }
        Box(Modifier.padding(top = FcSpacing.space1).size(FcSpacing.space1)
            .then(if (hasAppointments && !selected) Modifier.background(FcColors.actionPrimary, CircleShape).testTag("conformance:Has-appointment dot") else Modifier))
    }
}

@Composable
fun FcCalendarMonthButton(previous: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = stringResource(if (previous) R.string.ds_calendar_previous_month else R.string.ds_calendar_next_month)
    Box(modifier.size(FcComponentMetrics.touch).semantics { contentDescription = label }
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        FcSymbol(if (previous) FcGlyph.Back else FcGlyph.Forward)
    }
}
