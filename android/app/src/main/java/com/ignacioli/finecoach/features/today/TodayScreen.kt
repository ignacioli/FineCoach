package com.ignacioli.finecoach.features.today
import com.ignacioli.finecoach.core.presentation.AppLocale

import androidx.compose.foundation.layout.*
import java.time.ZoneId
import java.util.Locale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.navigation.S1Routes
import kotlinx.coroutines.launch
import java.time.Duration

data class TodayActiveEntry(
    val sessionID: SessionID,
    val studentDisplayName: String,
    val trainingFocus: Set<BodyPart>,
    val elapsedMinutes: Long,
)

class TodayUiState(private val sessions: SessionRepositoryPort, private val students: StudentUseCases, private val clock: AppClock, private val zone: ZoneId = ZoneId.systemDefault()) {
    var todayDate by mutableStateOf(clock.now().atZone(zone).toLocalDate()); private set
    var hasCompletedInitialLoad by mutableStateOf(false); private set
    var items by mutableStateOf<List<FcHeroEntry>>(emptyList()); private set
    var activeEntries by mutableStateOf<List<TodayActiveEntry>>(emptyList()); private set
    var loading by mutableStateOf(true); private set
    var error by mutableStateOf<ApplicationError?>(null); private set
    suspend fun load() {
        todayDate = clock.now().atZone(zone).toLocalDate()
        loading = true
        val result = sessions.listActiveSessions()
        if (result is ApplicationResult.Failure) { error = result.error; loading = false; return }
        val rows = mutableListOf<FcHeroEntry>()
        val entries = mutableListOf<TodayActiveEntry>()
        for (snapshot in (result as ApplicationResult.Success).value.sortedBy { it.startedAtUTC }) {
            val student = students.find(snapshot.studentID)
            val content = sessions.loadContent(snapshot.sessionID)
            if (student is ApplicationResult.Failure || content is ApplicationResult.Failure) {
                error = (student as? ApplicationResult.Failure)?.error ?: (content as ApplicationResult.Failure).error
                loading = false; return
            }
            val name = (student as ApplicationResult.Success).value?.displayName
            val session = (content as ApplicationResult.Success).value?.session
            if (name == null || session == null || session.state != SessionState.inProgress || session.studentID != snapshot.studentID) {
                error = ApplicationError(ApplicationErrorCode.invalidState); loading = false; return
            }
            val elapsed = session.elapsedSeconds.toLong() + maxOf(0, Duration.between(session.lastCheckpointUTC, clock.now()).seconds)
            val elapsedMinutes = elapsed / 60
            val locale = Locale.getDefault()
            val focus = session.trainingFocus.joinToString(
                if (com.ignacioli.finecoach.core.presentation.AppLocale.isSimplifiedChinese(locale)) "、" else ", ",
            ) { it.displayName(locale) }
            entries += TodayActiveEntry(snapshot.sessionID, name, session.trainingFocus, elapsedMinutes)
            rows += FcHeroEntry(snapshot.sessionID.value, if (focus.isBlank()) name else "$name · $focus", "")
        }
        activeEntries = entries; items = rows; error = null; hasCompletedInitialLoad = true; loading = false
    }
}

@Composable
internal fun TodayActiveEntry.toHeroEntry(locale: Locale, listSeparator: String, elapsedText: String): FcHeroEntry {
    val focus = trainingFocus.joinToString(listSeparator) { it.displayName(locale) }
    val title = if (focus.isBlank()) studentDisplayName else "$studentDisplayName · $focus"
    return FcHeroEntry(sessionID.value, title, elapsedText)
}

@Composable
fun TodayScreen(state: TodayUiState, onNavigate: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val locale = AppLocale.currentLocale()
    val listSeparator = stringResource(R.string.common_list_separator)
    val heroEntries = state.activeEntries.map { entry ->
        entry.toHeroEntry(locale, listSeparator, stringResource(R.string.today_elapsed_minutes, entry.elapsedMinutes.toInt()))
    }
    LaunchedEffect(state) { state.load() }
    FcPlatformShell({}) {
        FcPagePrimary(stringResource(R.string.nav_today), Modifier.fillMaxSize(),
            segments = { FcSegmentedSwitch(listOf(stringResource(R.string.nav_today), stringResource(R.string.nav_students)), 0, { if (it == 1) onNavigate(S1Routes.STUDENTS) }, tag = "root") },
            subtitleModifier = Modifier.testTag("today-date"), subtitle = LocaleDateFormatting.monthDayWithWeekday(state.todayDate, locale)) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = FcSpacing.space6).testTag("today-content"), verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
            if (state.error != null) {
                FcText(stringResource(R.string.today_load_error), Modifier.testTag("today-error"), style = FcTypography.caption, color = FcColors.statusDestructive)
                FcButton(stringResource(R.string.common_retry), Modifier.testTag("today-retry")) { scope.launch { state.load() } }
            }
            when {
                !state.hasCompletedInitialLoad -> Spacer(Modifier.fillMaxWidth().testTag("today-loading"))
                heroEntries.isEmpty() -> FcEmptyState(stringResource(R.string.today_empty_title), stringResource(R.string.today_empty_description),
                    Modifier.fillMaxWidth().padding(vertical = FcSpacing.space4).testTag("today-empty"), ambient = true)
                heroEntries.size == 1 -> heroEntries.single().let { row -> FcHeroCard(stringResource(R.string.ds_status_in_progress), row.title, row.subtitle,
                    Modifier.testTag("hero-${row.id}"), stringResource(R.string.common_resume_session), { onNavigate(S1Routes.activeSession(SessionID.parse(row.id))) }) }
                else -> FcMultiHeroCard(heroEntries, { onNavigate(S1Routes.activeSession(SessionID.parse(it))) }, Modifier.testTag("today-hero"))
            }
        }
        }
    }
}
