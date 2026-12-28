package com.ignacioli.finecoach.features.today
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.domain.appointment.*
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.features.appointments.*
import com.ignacioli.finecoach.features.insights.InsightBoardState
import com.ignacioli.finecoach.features.insights.InsightRoutes
import com.ignacioli.finecoach.features.insights.InsightTodaySection
import com.ignacioli.finecoach.features.insights.insightDestination
import com.ignacioli.finecoach.navigation.S1Routes
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

@Composable
fun TodayS2Screen(training: TodayUiState, state: AppointmentListState, onNavigate: (String) -> Unit,
    onCalendar: () -> Unit, onCreate: (LocalDate) -> Unit, onAppointment: (UUID) -> Unit, onSettings: () -> Unit = {},
    insights: InsightBoardState? = null) {
    val scope = rememberCoroutineScope()
    val locale = AppLocale.currentLocale()
    val listSeparator = stringResource(R.string.common_list_separator)
    val heroEntries = training.activeEntries.map { entry ->
        entry.toHeroEntry(locale, listSeparator, stringResource(R.string.today_elapsed_minutes, entry.elapsedMinutes.toInt()))
    }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(state, training, insights) {
        coroutineScope {
            launch { training.load() }
            launch { state.load() }
            if (insights != null && insights.snapshot == null) {
                launch { insights.load() }
            }
        }
    }
    val ordered = TodayOrderingPolicy.order(state.rows, state.today, state.clock.now(), state.zone)
    FcPlatformShell({}) {
        FcPagePrimary(stringResource(R.string.nav_today), Modifier.fillMaxSize(),
            subtitle = LocaleDateFormatting.monthDayWithWeekday(state.today, locale), subtitleModifier = Modifier.testTag("today-date"),
            actions = {
                FcTitleAddButton(stringResource(R.string.today_add_appointment_accessibility), painterResource(R.drawable.ic_ms_add), Modifier.testTag("today-add"), Modifier.testTag("conformance:icon / plus")) { onCreate(state.today) }
                FcTitleIconButton(stringResource(R.string.nav_calendar), painterResource(R.drawable.ic_ms_calendar_month), Modifier.testTag("today-calendar"),
                    Modifier.testTag("conformance:icon / calendar"), onClick = onCalendar)
                FcTitleIconButton(stringResource(R.string.nav_settings), painterResource(R.drawable.ic_ms_settings), Modifier.testTag("today-settings"),
                    Modifier.testTag("conformance:icon / gearshape"), onClick = onSettings)
            }, segments = { FcSegmentedSwitch(listOf(stringResource(R.string.nav_today), stringResource(R.string.nav_students)), 0, { if (it == 1) onNavigate(S1Routes.STUDENTS) }, tag = "root") }) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = FcSpacing.space6)
                .testTag("today-content"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
                if (state.error != null || training.error != null) {
                    FcText(stringResource(R.string.today_load_error), style = FcTypography.caption, color = FcColors.statusDestructive)
                    FcButton(stringResource(R.string.common_retry), Modifier.testTag("today-retry")) {
                        scope.launch {
                            launch { training.load() }
                            launch { state.load() }
                        }
                    }
                }
                when (heroEntries.size) {
                    0 -> Unit
                    1 -> heroEntries.single().let { row -> FcHeroCard(stringResource(R.string.ds_status_in_progress), row.title, row.subtitle, Modifier.testTag("hero-${row.id}"),
                        stringResource(R.string.common_resume_session), { onNavigate(S1Routes.activeSession(SessionID.parse(row.id))) }) }
                    else -> FcMultiHeroCard(heroEntries, { onNavigate(S1Routes.activeSession(SessionID.parse(it))) })
                }
                if (state.loaded && training.hasCompletedInitialLoad && heroEntries.isEmpty() && ordered.isEmpty()) {
                    FcEmptyState(stringResource(R.string.today_empty_title), stringResource(R.string.today_empty_description), Modifier.testTag("today-empty"), ambient = true)
                }
                val overdue = ordered.filter { it.section == TodayOrderingSection.overdue }
                if (overdue.isNotEmpty()) Column {
                    FcListRowDivider()
                    overdue.forEach { item ->
                        FcAppointmentRow(item.appointment.startTime.hourMinute(), state.title(item.appointment), state.status(item.appointment, true),
                            Modifier.testTag("today-appointment-${item.appointment.id}"), showsDisclosure = false, overdue = true, onClick = { onAppointment(item.appointment.id) })
                        FcListRowDivider()
                    }
                }
                ordered.firstOrNull { it.section == TodayOrderingSection.nextUp }?.appointment?.let { row ->
                    val focusText = BodyPart.entries.filter { it in row.trainingFocus }.joinToString(listSeparator) { it.displayName(locale) }
                    Column(verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                        FcSectionLabel(stringResource(R.string.today_section_next_up))
                        Column { FcListRowDivider(Modifier.testTag("conformance:DS-LIST-ROW · divider"))
                            FcAppointmentRow(row.startTime.hourMinute(), state.names[row.studentID].orEmpty(), state.status(row),
                                Modifier.testTag("today-appointment-${row.id}"), prominent = true,
                                subtitle = listOf(stringResource(R.string.common_duration_minutes, row.durationMinutes), focusText).filter { it.isNotBlank() }.joinToString(" · "), onClick = { onAppointment(row.id) }) }
                    }
                }
                val remaining = ordered.filter { it.section == TodayOrderingSection.remainingToday }
                if (remaining.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(FcSpacing.space2)) {
                    FcSectionLabel(stringResource(R.string.today_section_later_today))
                    Column { FcListRowDivider(Modifier.testTag("conformance:DS-LIST-ROW · divider"))
                        remaining.forEach { item ->
                            FcAppointmentRow(item.appointment.startTime.hourMinute(), state.title(item.appointment), state.status(item.appointment),
                                Modifier.testTag("today-appointment-${item.appointment.id}"), showsDisclosure = false, onClick = { onAppointment(item.appointment.id) })
                            FcListRowDivider(Modifier.testTag("conformance:DS-LIST-ROW · divider"))
                        }
                    }
                }
                val resolved = ordered.filter { it.section == TodayOrderingSection.resolved }
                if (resolved.isNotEmpty()) Column {
                    FcGroupEntryRow(stringResource(R.string.today_section_resolved), resolved.size, Modifier.testTag("today-resolved")) { expanded = !expanded }
                    if (expanded) resolved.forEach { item -> FcAppointmentRow(item.appointment.startTime.hourMinute(), state.title(item.appointment),
                        state.status(item.appointment), Modifier.testTag("today-resolved-${item.appointment.id}")) }
                }
                if (insights != null) InsightTodaySection(insights, { insight ->
                    insightDestination(insight, state.today)?.let(onNavigate)
                }, { onNavigate(InsightRoutes.LIST) })
            }
        }
    }
}
