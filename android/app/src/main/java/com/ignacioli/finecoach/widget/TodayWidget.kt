package com.ignacioli.finecoach.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.*
import androidx.glance.semantics.semantics
import androidx.glance.semantics.testTag
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.S1Runtime
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore
import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.navigation.SystemEntryRoute
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.dropWhile

/** Process-local invalidation only. No business data or refresh signal is persisted. */
internal object TodayWidgetRefreshSignal {
    private val generation = MutableStateFlow(0L)
    val changes = generation.asStateFlow()
    fun invalidate() { generation.update { it + 1 } }
}

/** All reads fail closed. No widget snapshot is persisted. */
internal object TodayWidgetData {
    suspend fun read(context: Context, now: Instant, zone: ZoneId): WidgetTodayProjection? = try {
        if (S1Runtime.restoreInProgress) null else withContext(Dispatchers.IO) {
            val graph = when (val result = S1Runtime.open(context)) {
                is ApplicationResult.Success -> result.value
                is ApplicationResult.Failure -> return@withContext null
            }
            val state = InstallStateResolver(ArchiveSnapshotStore.defaultStore(context), RoomCoachInstallProbe(graph.database)).resolve()
            read(state, now, zone, { graph.appointmentRepository.inDateRange(now.atZone(zone).toLocalDate(), now.atZone(zone).toLocalDate()) }, graph.studentRepository::displayNames)
        }
    } catch (cancelled: CancellationException) { throw cancelled
    } catch (_: Exception) { null }

    suspend fun read(state: InstallState, now: Instant, zone: ZoneId,
        appointments: suspend () -> ApplicationResult<List<com.ignacioli.finecoach.core.domain.appointment.Appointment>>,
        names: suspend (Set<com.ignacioli.finecoach.core.domain.common.StudentID>) -> ApplicationResult<Map<com.ignacioli.finecoach.core.domain.common.StudentID, String>>,
    ): WidgetTodayProjection? {
        if (state != InstallState.COACH) return null
        val rows = when (val result = appointments()) { is ApplicationResult.Success -> result.value; is ApplicationResult.Failure -> return null }
        val displayNames = when (val result = names(rows.map { it.studentID }.toSet())) { is ApplicationResult.Success -> result.value; is ApplicationResult.Failure -> return null }
        if (rows.any { it.studentID !in displayNames }) return null
        return WidgetTodayProjection.build(rows, { displayNames.getValue(it) }, now, zone)
    }
}

class TodayWidget internal constructor(
    private val now: () -> Instant,
    private val zone: () -> ZoneId,
    private val read: suspend (Context, Instant, ZoneId) -> WidgetTodayProjection?,
    private val category: (Context, GlanceId) -> Int?,
) : GlanceAppWidget() {
    constructor() : this(Instant::now, ZoneId::systemDefault, TodayWidgetData::read, ::hostCategory)
    override val sizeMode = SizeMode.Responsive(setOf(FcWidgetTokens.small, FcWidgetTokens.medium))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialGeneration = TodayWidgetRefreshSignal.changes.value
        val initial = load(context, id)
        provideContent {
            // updateAll does not restart provideGlance during a live Glance session.
            // StateFlow replays invalidations that happen between the initial read and collection.
            val input by produceState(initial) {
                TodayWidgetRefreshSignal.changes.dropWhile { it == initialGeneration }.collect { value = load(context, id) }
            }
            TodayWidgetContent(input.projection, input.now, input.zone, showsNames(input.category), LocalSize.current.width >= FcWidgetTokens.medium.width)
        }
    }
    private data class Input(val projection: WidgetTodayProjection?, val now: Instant, val zone: ZoneId, val category: Int?)
    private suspend fun load(context: Context, id: GlanceId): Input {
        val time = now(); val tz = zone()
        val host = withContext(Dispatchers.IO) {
            try { category(context, id) } catch (_: RuntimeException) { null }
        }
        return Input(read(context, time, tz), time, tz, host)
    }
    companion object {
        private fun hostCategory(context: Context, id: GlanceId): Int? = try {
            val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
            AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
                .getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, 0)
        } catch (_: RuntimeException) { null }
        internal fun showsNames(category: Int?) = category == AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
    }
}

internal fun GlanceModifier.widgetTag(tag: String) = semantics { testTag = tag }

@Composable private fun WidgetLabel(text: String, style: androidx.compose.ui.text.TextStyle, tag: String,
    secondary: Boolean = false, bold: Boolean = false, modifier: GlanceModifier = GlanceModifier) {
    Text(text, modifier.height(FcWidgetTokens.lineBox(style, LocalContext.current.resources.configuration.fontScale)).widgetTag(tag), style = TextStyle(fontSize = style.fontSize, fontFamily = FcWidgetTokens.family,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = ColorProvider(if (secondary) FcColors.textOnActionSecondary else FcColors.actionOn)), maxLines = 1)
}

/** SE-HOME-SMALL/MEDIUM: a single full-surface, read-only entry. */
@Composable internal fun TodayWidgetContent(projection: WidgetTodayProjection?, now: Instant, zone: ZoneId, showNames: Boolean, medium: Boolean) {
    val prefix = if (medium) "widget-medium" else "widget-small"
    val context = LocalContext.current
    Column(GlanceModifier.fillMaxSize().background(FcColors.actionPrimary)
        .cornerRadius(android.R.dimen.system_app_widget_background_radius)
        .widgetTag("$prefix-background").clickable(actionStartActivity(SystemEntryRoute(SystemEntryRoute.Page.today).intent(context)))
        .padding(FcSpacing.space4)) {
        val state = projection?.displayState(now, zone) ?: WidgetTodayProjection.DisplayState.placeholder
        if (state != WidgetTodayProjection.DisplayState.classes) {
            val text = when (state) {
                WidgetTodayProjection.DisplayState.noClasses -> context.getString(R.string.widget_today_empty)
                WidgetTodayProjection.DisplayState.allFinished -> context.getString(R.string.widget_today_finished)
                else -> context.getString(R.string.widget_today_placeholder)
            }
            WidgetLabel(text, FcTypography.sectionLabel, "$prefix-state", bold = true)
        } else {
            val p = requireNotNull(projection)
            val remaining = p.remainingCount(now, zone)
            val count = context.resources.getQuantityString(R.plurals.widget_today_remaining, remaining, remaining)
            if (!medium) {
                WidgetLabel(context.getString(R.string.widget_today_next_class), FcTypography.sectionLabel, "$prefix-label", secondary = true, bold = true)
                Spacer(GlanceModifier.height(FcWidgetTokens.fineGap))
                val next = requireNotNull(p.nextEntry(now, zone))
                WidgetLabel(time(next, zone), FcTypography.title, "$prefix-time", bold = true, modifier = GlanceModifier.width(FcWidgetTokens.smallTimeColumn))
                if (showNames) {
                    Spacer(GlanceModifier.height(FcWidgetTokens.fineGap))
                    WidgetLabel(next.studentDisplayName, FcTypography.body, "$prefix-student")
                }
                Spacer(GlanceModifier.defaultWeight())
                WidgetLabel(count, FcTypography.caption, "$prefix-count", secondary = true)
            } else {
                WidgetLabel(count, FcTypography.sectionLabel, "$prefix-count", secondary = true, bold = true)
                Spacer(GlanceModifier.height(FcSpacing.space3 + FcWidgetTokens.fineGap))
                p.mediumEntries(now, zone).forEachIndexed { index, entry ->
                    Column(GlanceModifier.fillMaxWidth()) {
                        Row(GlanceModifier.fillMaxWidth().widgetTag("$prefix-row-${index + 1}"), verticalAlignment = Alignment.CenterVertically) {
                            WidgetLabel(time(entry, zone), FcTypography.callout, "$prefix-time-${index + 1}", bold = true,
                                modifier = GlanceModifier.width(FcWidgetTokens.timeColumn))
                            if (showNames) {
                                Spacer(GlanceModifier.width(FcSpacing.space4))
                                WidgetLabel(entry.studentDisplayName, FcTypography.body, "$prefix-student-${index + 1}")
                            }
                        }
                        if (index < p.mediumEntries(now, zone).lastIndex) {
                            Spacer(GlanceModifier.height(FcWidgetTokens.rowGap))
                            Box(GlanceModifier.fillMaxWidth().height(FcWidgetTokens.stroke).background(FcColors.surfaceDividerOnAction).widgetTag("$prefix-divider-${index + 1}")) {}
                            Spacer(GlanceModifier.height(FcWidgetTokens.rowGap))
                        }
                    }
                }
            }
        }
    }
}
private fun time(entry: WidgetTodayProjection.Entry, zone: ZoneId) = DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.ROOT).format(entry.startAtUTC.atZone(zone))
