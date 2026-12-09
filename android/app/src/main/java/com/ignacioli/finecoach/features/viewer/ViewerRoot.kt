package com.ignacioli.finecoach.features.viewer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.ArchiveReadStore
import com.ignacioli.finecoach.core.archive.ArchiveSnapshot
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore
import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStoreReadAdapter
import com.ignacioli.finecoach.designsystem.FcInlineResult
import com.ignacioli.finecoach.designsystem.FcPlatformShell
import com.ignacioli.finecoach.designsystem.FcResultVariant
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.LocalFcCompactRows
import java.time.ZoneId
import kotlinx.coroutines.launch

sealed interface ViewerDestination {
    data object Home : ViewerDestination
    data object Records : ViewerDestination
    data class SessionDetail(val sessionKey: String) : ViewerDestination
    data object BodyData : ViewerDestination
    data class MetricHistory(val metricKey: String) : ViewerDestination
    data object Trends : ViewerDestination
    data object Exercises : ViewerDestination
    data object About : ViewerDestination
    data object Settings : ViewerDestination
}

/**
 * Viewer-mode root (M2-11 and its read-only subpages).
 * Deliberately accepts only read-only archive snapshot/store and navigation callbacks;
 * never holds Coach write use cases, repositories, or DAOs.
 */
@Composable
fun ViewerRoot(
    snapshot: ArchiveSnapshot,
    store: ArchiveSnapshotStore,
    zone: ZoneId = ZoneId.systemDefault(),
    onImportNewer: () -> Unit = {},
    onDeleted: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val readStore = remember(store) { ArchiveSnapshotStoreReadAdapter(store) }
    ViewerRoot(
        snapshot = snapshot,
        readStore = readStore,
        zone = zone,
        onImportNewer = onImportNewer,
        onDeleted = onDeleted,
        modifier = modifier,
    )
}

@Composable
fun ViewerRoot(
    snapshot: ArchiveSnapshot,
    readStore: ArchiveReadStore,
    zone: ZoneId = ZoneId.systemDefault(),
    onImportNewer: () -> Unit = {},
    onDeleted: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state = remember(snapshot, readStore) { ArchiveViewerState(readStore, snapshot) }
    val backStack = remember(snapshot) { mutableStateListOf<ViewerDestination>(ViewerDestination.Home) }
    val scope = rememberCoroutineScope()

    fun pop() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    fun push(destination: ViewerDestination) {
        backStack.add(destination)
    }

    LaunchedEffect(snapshot) {
        if (state.content == null) state.load()
    }

    BackHandler(enabled = backStack.size > 1) { pop() }

    val content = state.content
    if (content == null) {
        FcPlatformShell({}, modifier.fillMaxSize().testTag("viewer-root")) {
            Column(
                Modifier.fillMaxWidth().padding(top = FcSpacing.space4),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
            ) {
                if (state.loadFailed) {
                    FcInlineResult(
                        variant = FcResultVariant.Failure,
                        title = stringResource(R.string.viewer_load_error_title),
                        description = stringResource(R.string.viewer_load_error_desc),
                        icon = painterResource(R.drawable.ic_ms_priority_high),
                        modifier = Modifier.testTag("viewer-load-error"),
                        retryTitle = stringResource(R.string.common_retry),
                        onRetry = { scope.launch { state.load() } },
                        tag = "viewer-load-error",
                    )
                }
            }
        }
        return
    }

    val current = backStack.lastOrNull() ?: ViewerDestination.Home
    CompositionLocalProvider(LocalFcCompactRows provides (state.settings.density == "compact")) {
        androidx.compose.foundation.layout.Box(modifier.fillMaxSize().testTag("viewer-root")) {
            when (current) {
                ViewerDestination.Home -> ViewerHomeScreen(
                    content = content,
                    zone = zone,
                    onRecords = { push(ViewerDestination.Records) },
                    onBodyData = { push(ViewerDestination.BodyData) },
                    onTrends = { push(ViewerDestination.Trends) },
                    onExercises = { push(ViewerDestination.Exercises) },
                    onAbout = { push(ViewerDestination.About) },
                    onSettings = { push(ViewerDestination.Settings) },
                )
                ViewerDestination.Records -> ViewerRecordsScreen(
                    content = content,
                    zone = zone,
                    onOpenSession = { push(ViewerDestination.SessionDetail(it)) },
                    onBack = ::pop,
                )
                is ViewerDestination.SessionDetail -> ViewerSessionDetailScreen(
                    content = content,
                    sessionKey = current.sessionKey,
                    converter = state.converter,
                    onBack = ::pop,
                )
                ViewerDestination.BodyData -> ViewerBodyDataScreen(
                    content = content,
                    converter = state.converter,
                    onOpenMetric = { push(ViewerDestination.MetricHistory(it)) },
                    onBack = ::pop,
                )
                is ViewerDestination.MetricHistory -> ViewerMetricHistoryScreen(
                    content = content,
                    metricKey = current.metricKey,
                    converter = state.converter,
                    onBack = ::pop,
                )
                ViewerDestination.Trends -> ViewerTrendsScreen(
                    content = content,
                    converter = state.converter,
                    zone = zone,
                    onBack = ::pop,
                )
                ViewerDestination.Exercises -> ViewerExercisesScreen(
                    content = content,
                    onBack = ::pop,
                )
                ViewerDestination.About -> ViewerAboutScreen(
                    content = content,
                    zone = zone,
                    onBack = ::pop,
                )
                ViewerDestination.Settings -> ViewerSettingsScreen(
                    state = state,
                    onImportNewer = onImportNewer,
                    onDeleted = onDeleted,
                    onBack = ::pop,
                )
            }
        }
    }
}
