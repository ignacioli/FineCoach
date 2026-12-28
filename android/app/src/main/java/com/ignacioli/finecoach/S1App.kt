package com.ignacioli.finecoach

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.*
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.designsystem.*
import com.ignacioli.finecoach.features.archiveimport.*
import com.ignacioli.finecoach.features.onboarding.OnboardingWelcomeScreen
import com.ignacioli.finecoach.features.viewer.ViewerRoot
import com.ignacioli.finecoach.features.students.*
import com.ignacioli.finecoach.features.packages.*
import com.ignacioli.finecoach.features.exercises.*
import com.ignacioli.finecoach.features.templates.*
import com.ignacioli.finecoach.features.session.*
import com.ignacioli.finecoach.features.history.*
import com.ignacioli.finecoach.features.trends.*
import com.ignacioli.finecoach.features.body.*
import com.ignacioli.finecoach.storage.repository.BodyDataRepository
import com.ignacioli.finecoach.features.insights.*
import com.ignacioli.finecoach.features.today.*
import com.ignacioli.finecoach.storage.local.InsightLocalStateStore
import com.ignacioli.finecoach.features.calendar.*
import com.ignacioli.finecoach.features.settings.*
import com.ignacioli.finecoach.features.appointments.*
import java.time.LocalDate
import java.util.UUID
import com.ignacioli.finecoach.features.resources.*
import com.ignacioli.finecoach.navigation.*
import com.ignacioli.finecoach.notifications.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.conflate

private enum class UnselectedFlow {
    CHOICE,
    IMPORT,
    WELCOME,
    FIRST_STUDENT,
}

@Composable
fun S1Root(activity: MainActivity) {
    val context = LocalContext.current
    val archiveStore = remember(context) { ArchiveSnapshotStore.defaultStore(context) }
    val archiveFiles = com.ignacioli.finecoach.platform.files.rememberArchiveImportFiles(context)
    var graph by remember { mutableStateOf<S1AppGraph?>(null) }
    var installState by remember { mutableStateOf<InstallState?>(null) }
    var viewerSnapshot by remember { mutableStateOf<ArchiveSnapshot?>(null) }
    var unselectedFlow by remember { mutableStateOf(UnselectedFlow.CHOICE) }
    var onboardingBusy by remember { mutableStateOf(false) }
    var onboardingError by remember { mutableStateOf<String?>(null) }
    var postOnboardingRoute by remember { mutableStateOf<String?>(null) }
    var viewerReplaceRequested by remember { mutableStateOf(false) }
    var viewerEpoch by remember { mutableIntStateOf(0) }
    var activeOpen by remember { mutableStateOf<Pair<String, ArchiveOpenDestination>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val rootScope = rememberCoroutineScope()

    fun makeUseCases(): ArchiveImportUseCases {
        val probe = graph?.let { RoomCoachInstallProbe(it.database) } ?: object : CoachInstallProbe {
            override suspend fun read(): CoachInstallSnapshot = throw IllegalStateException("Coach database unavailable")
        }
        return ArchiveImportUseCases(archiveStore, InstallStateResolver(archiveStore, probe), archiveFiles, com.ignacioli.finecoach.widget.TodayWidgetRefresher(context))
    }

    suspend fun reloadInstallState() {
        val openedGraph = graph
        val probe = openedGraph?.let { RoomCoachInstallProbe(it.database) } ?: object : CoachInstallProbe {
            override suspend fun read(): CoachInstallSnapshot = throw IllegalStateException("Coach database unavailable")
        }
        val state = withContext(Dispatchers.IO) { InstallStateResolver(archiveStore, probe).resolve() }
        viewerSnapshot = if (state == InstallState.VIEWER) withContext(Dispatchers.IO) { archiveStore.load() } else null
        installState = state
        com.ignacioli.finecoach.widget.TodayWidgetRefresher(context).refresh()
        failed = false
    }

    LaunchedEffect(attempt, S1Runtime.graphRevision) {
        try { withContext(Dispatchers.IO) { com.ignacioli.finecoach.storage.backup.FileFlowJanitor.cleanup(context) } }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true; installState = null; return@LaunchedEffect }
        val opened = when (val result = S1Runtime.open(context)) {
            is ApplicationResult.Failure -> null
            is ApplicationResult.Success -> result.value
        }
        graph = opened
        try {
            reloadInstallState()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
            installState = null
            viewerSnapshot = null
        }
    }

    val onboardingSaveError = stringResource(R.string.student_error_generic)
    fun completeOnboarding(route: String) {
        val currentGraph = graph ?: return
        if (onboardingBusy) return
        onboardingBusy = true
        onboardingError = null
        rootScope.launch {
            try {
                withContext(Dispatchers.IO) { RoomCoachInstallProbe.markOnboardingCompleted(currentGraph.database) }
                postOnboardingRoute = route
                unselectedFlow = UnselectedFlow.CHOICE
                reloadInstallState()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onboardingError = onboardingSaveError
            } finally {
                onboardingBusy = false
            }
        }
    }

    LaunchedEffect(installState, activity.systemEntryRoute) {
        val state = installState ?: return@LaunchedEffect
        if (state != InstallState.COACH) {
            SessionOngoingNotifications(context).cleanup(emptySet())
            if (activity.systemEntryRoute != null) {
                activeOpen = null
                viewerReplaceRequested = false
                viewerEpoch++
                unselectedFlow = UnselectedFlow.CHOICE
                activity.consumeSystemEntryRoute()
            }
            activity.consumeRestNotificationRoute()
        }
    }

    val pendingUri = activity.pendingArchiveUri
    LaunchedEffect(installState, activity.archiveOpenRevision, pendingUri) {
        val currentState = installState ?: return@LaunchedEffect
        val uri = pendingUri ?: return@LaunchedEffect
        activeOpen = uri to ArchiveOpenRouter.destination(currentState)
        activity.consumePendingArchiveUri()
    }

    Box(Modifier.fillMaxSize()) {
        when (installState) {
            null -> if (!failed) FcLaunch(Modifier.testTag("s1-loading")) else FcPlatformShell({}, Modifier.testTag("s1-loading")) {
                FcText(stringResource(R.string.student_error_generic), Modifier.testTag("s1-load-error"),
                    style = FcTypography.caption, color = FcColors.statusDestructive)
                FcButton(stringResource(R.string.common_retry), Modifier.testTag("s1-load-retry")) { failed = false; attempt++ }
            }
            InstallState.VIEWER -> if (viewerReplaceRequested) {
                val useCases = remember(archiveStore, graph, archiveFiles) { makeUseCases() }
                val replaceState = remember(useCases) { ArchiveReplaceState(useCases) }
                DisposableEffect(replaceState) { onDispose { replaceState.leave() } }
                LaunchedEffect(replaceState.replaced) {
                    if (replaceState.replaced) {
                        viewerReplaceRequested = false
                        viewerEpoch++
                        reloadInstallState()
                    }
                }
                ArchiveReplaceScreen(
                    state = replaceState,
                    zone = graph?.zone ?: java.time.ZoneId.systemDefault(),
                    onPickFile = { rootScope.launch { replaceState.pickFile(archiveFiles) } },
                    onBack = { viewerReplaceRequested = false },
                )
            } else {
                viewerSnapshot?.let { snapshot ->
                    key(viewerEpoch) {
                        ViewerRoot(
                            snapshot = snapshot,
                            store = archiveStore,
                            zone = graph?.zone ?: java.time.ZoneId.systemDefault(),
                            onImportNewer = { viewerReplaceRequested = true },
                            onDeleted = {
                                viewerReplaceRequested = false
                                rootScope.launch { reloadInstallState() }
                            },
                        )
                    }
                }
            }
            InstallState.COACH -> graph?.let { value ->
                LaunchedEffect(value) { value.reminders.permissionRequest.collect { if (it) { activity.requestRestNotificationPermission(); value.reminders.permissionRequest.value = false } } }
                S1App(value, activity.restNotificationSessionID, activity::consumeRestNotificationRoute, activity.notificationPermissionRevision, activity.appointmentNotificationRevision, activity.permissionProgress.inFlight,
                    systemEntry = activity.systemEntryRoute, consumeSystemEntry = activity::consumeSystemEntryRoute,
                    initialRoute = postOnboardingRoute,
                    onInitialRouteConsumed = { postOnboardingRoute = null },
                    onDatabaseRestored = { database -> graph = S1Runtime.replace(database, context) })
            }
            InstallState.UNSELECTED -> when (unselectedFlow) {
                UnselectedFlow.IMPORT -> {
                    val useCases = remember(archiveStore, graph, archiveFiles) { makeUseCases() }
                    val importState = remember(useCases) { ArchiveImportState(useCases) }
                    DisposableEffect(importState) { onDispose { importState.leave() } }
                    LaunchedEffect(importState.hostAction) {
                        when (importState.hostAction) {
                            ArchiveImportHostAction.NONE -> Unit
                            ArchiveImportHostAction.BLOCKED, ArchiveImportHostAction.ALREADY_INSTALLED -> {
                                unselectedFlow = UnselectedFlow.CHOICE
                                runCatching { reloadInstallState() }
                            }
                        }
                    }
                    ArchiveImportScreen(
                        state = importState,
                        zone = graph?.zone ?: java.time.ZoneId.systemDefault(),
                        onPickFile = { rootScope.launch { importState.pickFile(archiveFiles) } },
                        onBack = { unselectedFlow = UnselectedFlow.CHOICE },
                        onStartViewing = {
                            rootScope.launch {
                                unselectedFlow = UnselectedFlow.CHOICE
                                reloadInstallState()
                            }
                        },
                    )
                }
                UnselectedFlow.WELCOME -> OnboardingWelcomeScreen(
                    onAddFirstStudent = {
                        onboardingError = null
                        unselectedFlow = UnselectedFlow.FIRST_STUDENT
                    },
                    onSkip = { completeOnboarding(S1Routes.STUDENTS) },
                    onBack = {
                        onboardingError = null
                        unselectedFlow = UnselectedFlow.CHOICE
                    },
                    busy = onboardingBusy,
                    errorMessage = onboardingError,
                )
                UnselectedFlow.FIRST_STUDENT -> graph?.let { currentGraph ->
                    val editor = remember(currentGraph) {
                        StudentFeatureFactory.editorViewModel(StudentEditorMode.FirstCreate, currentGraph.students)
                    }
                    StudentEditorScreen(
                        viewModel = editor,
                        onCancel = {
                            onboardingError = null
                            unselectedFlow = UnselectedFlow.WELCOME
                        },
                        onSaved = { record ->
                            completeOnboarding(
                                if (record != null) S1Routes.studentDetail(record.studentID)
                                else S1Routes.STUDENTS,
                            )
                        },
                        sessionRepository = currentGraph.sessions,
                        historyRepository = currentGraph.historyRepository,
                        appointments = currentGraph.appointments,
                        makeDeleteViewModel = { studentID ->
                            StudentFeatureFactory.deleteViewModel(
                                studentID,
                                currentGraph.students,
                                currentGraph.sessions,
                                currentGraph.historyRepository,
                                currentGraph.appointments,
                            )
                        },
                    )
                }
                UnselectedFlow.CHOICE -> FirstLaunchChoiceScreen(
                    onChooseCoach = {
                        onboardingError = null
                        unselectedFlow = UnselectedFlow.WELCOME
                    },
                    onChooseImport = { unselectedFlow = UnselectedFlow.IMPORT },
                )
            }
        }

        activeOpen?.let { (uri, destination) ->
            when (destination) {
                ArchiveOpenDestination.BLOCKED -> ArchiveImportBlockedScreen(onDismiss = { activeOpen = null })
                ArchiveOpenDestination.IMPORT_PREFILLED -> {
                    val useCases = remember(uri, archiveStore, graph, archiveFiles) { makeUseCases() }
                    val importState = remember(uri, useCases) { ArchiveImportState(useCases) }
                    LaunchedEffect(uri) { importState.selectFile(archiveFiles.describeExternal(uri)) }
                    DisposableEffect(importState) { onDispose { importState.leave() } }
                    LaunchedEffect(importState.hostAction) {
                        when (importState.hostAction) {
                            ArchiveImportHostAction.NONE -> Unit
                            ArchiveImportHostAction.BLOCKED -> activeOpen = uri to ArchiveOpenDestination.BLOCKED
                            ArchiveImportHostAction.ALREADY_INSTALLED -> {
                                activeOpen = null
                                runCatching { reloadInstallState() }
                            }
                        }
                    }
                    ArchiveImportScreen(
                        state = importState,
                        zone = graph?.zone ?: java.time.ZoneId.systemDefault(),
                        onPickFile = { rootScope.launch { importState.pickFile(archiveFiles) } },
                        onBack = { activeOpen = null },
                        onStartViewing = {
                            rootScope.launch {
                                activeOpen = null
                                reloadInstallState()
                            }
                        },
                    )
                }
                ArchiveOpenDestination.REPLACE_PREFILLED -> {
                    val useCases = remember(uri, archiveStore, graph, archiveFiles) { makeUseCases() }
                    val replaceState = remember(uri, useCases) { ArchiveReplaceState(useCases) }
                    LaunchedEffect(uri) { replaceState.selectFile(archiveFiles.describeExternal(uri)) }
                    DisposableEffect(replaceState) { onDispose { replaceState.leave() } }
                    LaunchedEffect(replaceState.replaced) {
                        if (replaceState.replaced) {
                            activeOpen = null
                            reloadInstallState()
                        }
                    }
                    ArchiveReplaceScreen(
                        state = replaceState,
                        zone = graph?.zone ?: java.time.ZoneId.systemDefault(),
                        onPickFile = { rootScope.launch { replaceState.pickFile(archiveFiles) } },
                        onBack = { activeOpen = null },
                    )
                }
            }
        }

        if(S1Runtime.restoreInProgress) {
            androidx.activity.compose.BackHandler { }
            FcLaunch(Modifier.fillMaxSize().then(Modifier.clickable { }))
        }
    }
}

@Composable
private fun OnResume(action: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(action)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) scope.launch { latest() } }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun AfterStopResume(action: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(action)
    DisposableEffect(lifecycle) {
        var stopped = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stopped = true
            if (event == Lifecycle.Event.ON_RESUME && stopped) {
                stopped = false
                scope.launch { latest() }
            }
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
}

@Composable
fun S1App(graph: S1AppGraph, notificationSession: SessionID? = null, consumeNotification: () -> Unit = {}, permissionRevision: Int = 0, appointmentNotificationRevision: Int = 0, permissionInFlight: Boolean = false, readSavedReminderStatus: (suspend () -> ReminderSettingsState.Status)? = null,
    initialRoute: String? = null, onInitialRouteConsumed: () -> Unit = {},
    systemEntry: SystemEntryRoute? = null, consumeSystemEntry: () -> Unit = {},
    onDatabaseRestored: suspend (com.ignacioli.finecoach.storage.FineCoachDatabase) -> Unit = {}) {
    val currentGraph by rememberUpdatedState(graph)
    val currentReopened by rememberUpdatedState(onDatabaseRestored)
    val backupFiles = com.ignacioli.finecoach.platform.files.rememberBackupFiles(graph.context)
    val backupScope = rememberCoroutineScope()
    var showBackup by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var reminderEpoch by remember { mutableIntStateOf(0) }
    var reminderJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val backup = remember {
        com.ignacioli.finecoach.features.backup.BackupState(backupFiles,
            com.ignacioli.finecoach.storage.backup.RoomBackupOperations(graph.context, { currentGraph.database }, { currentReopened(it) },
                beforeRestore = { S1Runtime.beginRestore(); reminderJob?.let { it.cancel(); it.join() } }, afterRestore = { S1Runtime.endRestore(); reminderEpoch++ }, widgets = com.ignacioli.finecoach.widget.TodayWidgetRefresher(graph.context)))
    }
    val nav = rememberNavController()
    val navigator = remember(nav) { S1Navigator(nav) }
    var reportSessionID by remember { mutableStateOf<SessionID?>(null) }
    var archiveStudentID by remember { mutableStateOf<StudentID?>(null) }
    var recovered by remember(graph) { mutableStateOf(false) }
    var recoveryError by remember { mutableStateOf(false) }
    var recoveryAttempt by remember { mutableIntStateOf(0) }
    var notificationMissing by remember { mutableStateOf(false) }
    var adjustmentRequested by remember { mutableStateOf<CoursePackageID?>(null) }
    val reminderRequests = remember(graph) { Channel<Unit>(Channel.CONFLATED) }
    var lastReminderPermissionRevision by remember(graph) { mutableIntStateOf(permissionRevision) }
    val adapter = remember(graph) { RestNotifications(graph.context) }
    LaunchedEffect(graph, recoveryAttempt) {
        graph.rests.notifications = adapter
        val recoveryResult = kotlinx.coroutines.coroutineScope {
            val catalogJob = launch { graph.prepareExerciseCatalog() }
            val result = graph.recovery.reconcileOnLaunch()
            catalogJob.join()
            result
        }
        when (recoveryResult) {
            is ApplicationResult.Failure -> recoveryError = true
            is ApplicationResult.Success -> { recovered = true; recoveryError = false }
        }
    }
    val ongoing = remember(graph) { SessionOngoingNotifications(graph.context) }
    LaunchedEffect(graph, recovered, permissionRevision, S1Runtime.restoreInProgress) {
        if (recovered && !S1Runtime.restoreInProgress) {
            val coordinator = SessionOngoingCoordinator(graph.sessions, graph.rests, ongoing, graph.clock)
            val requests = Channel<Unit>(Channel.CONFLATED)
            launch {
                graph.database.invalidationTracker.createFlow("sessions", "session_exercises", "training_sets")
                    .conflate().collect { requests.trySend(Unit) }
            }
            launch { snapshotFlow { graph.rests.snapshot() }.collect { requests.trySend(Unit) } }
            for (request in requests) coordinator.reconcile()
        }
    }
    // Recovery publishes the S1 UI before reminder work starts on the IO dispatcher.
    LaunchedEffect(graph, recovered, reminderEpoch, S1Runtime.restoreInProgress) {
        if (recovered && !S1Runtime.restoreInProgress) launch(Dispatchers.IO) {
            reminderJob = coroutineContext[kotlinx.coroutines.Job]
            reminderRequests.trySend(Unit)
            launch {
                graph.database.invalidationTracker.createFlow("appointments", emitInitialState = false)
                    .conflate().collect { reminderRequests.trySend(Unit) }
            }
            for (request in reminderRequests) graph.reminders.reconcile(force = true)
        }
    }
    LaunchedEffect(permissionRevision) {
        graph.rests.rescheduleAll()
        if (permissionRevision != lastReminderPermissionRevision) {
            lastReminderPermissionRevision = permissionRevision
            reminderRequests.trySend(Unit)
        }
    }
    LaunchedEffect(recovered, initialRoute) {
        if (recovered) {
            initialRoute?.let { route ->
                navigator.open(route)
                onInitialRouteConsumed()
            }
        }
    }
    LaunchedEffect(recovered, systemEntry, backup.busy) {
        if (recovered && systemEntry != null && !backup.busy) {
            when (val result = graph.sessions.listActiveSessions()) {
                is ApplicationResult.Failure -> Unit // Leave the current page intact on an unavailable store.
                is ApplicationResult.Success -> systemEntry.destination(InstallState.COACH, result.value.map { it.sessionID }.toSet())?.let {
                    showBackup = false
                    showAbout = false
                    navigator.open(it)
                }
            }
            consumeSystemEntry()
        }
    }
    LaunchedEffect(recovered, notificationSession, backup.busy) {
        if (recovered && notificationSession != null && !backup.busy) {
            when (val result = graph.sessions.find(notificationSession)) {
                is ApplicationResult.Failure -> notificationMissing = true
                is ApplicationResult.Success -> if (result.value?.state == SessionState.inProgress) {
                    showBackup = false
                    showAbout = false
                    navigator.open(S1Routes.activeSession(notificationSession))
                } else notificationMissing = true
            }
            consumeNotification()
        }
    }
    if (!recovered) {
        FcPlatformShell({}, Modifier.testTag("s1-recovery-state")) {
            if (recoveryError) {
                FcText(stringResource(R.string.s1_recovery_failed), Modifier.testTag("s1-recovery-error"),
                    style = FcTypography.caption, color = FcColors.statusDestructive)
                FcButton(stringResource(R.string.common_retry), Modifier.testTag("s1-recovery-retry")) { recoveryError = false; recoveryAttempt++ }
            }
        }; return
    }
    AfterStopResume { reminderRequests.trySend(Unit) }
    LaunchedEffect(appointmentNotificationRevision, backup.busy) {
        if (appointmentNotificationRevision > 0 && !backup.busy) {
            showBackup = false
            showAbout = false
            nav.navigate(S1Routes.TODAY) { popUpTo(S1Routes.TODAY) { inclusive = true }; launchSingleTop = true }
        }
    }
    val back = { navigator.back() }
    val scope = rememberCoroutineScope()
    var selectedAppointment by remember { mutableStateOf<UUID?>(null) }
    val insightStore = remember(graph) { InsightLocalStateStore(graph.context.filesDir) }
    val insightBoard = remember(graph) {
        InsightBoardState(InsightUseCases(graph.studentRepository, ProgressUseCases(graph.historyRepository, graph.sessions), graph.appointmentRepository, graph.credits, {
            when (val found = graph.exerciseRepository.listPreferences()) {
                is ApplicationResult.Failure -> found
                is ApplicationResult.Success -> ApplicationResult.Success(found.value.values.filter { it.isAssisted }.map { it.exerciseID }.toSet())
            }
        }, insightStore::activeKeys, insightStore::snooze, insightStore::unsnooze, insightStore::firstNudgePlayed, insightStore::markFirstNudgePlayed),
            graph.students, { graph.exerciseRepository.listCatalog() }, graph.clock, graph.zone,
            exerciseMetadata = { graph.exerciseRepository.browseMetadata },
            exercisePreferences = {
                (graph.exerciseRepository.listPreferences() as? ApplicationResult.Success)?.value.orEmpty()
            })
    }
    var appointmentRevision by remember { mutableIntStateOf(0) }
    var savedReminderDenied by rememberSaveable { mutableStateOf(false) }
    var awaitingNotificationGrant by rememberSaveable { mutableStateOf(false) }
    var grantBaseline by rememberSaveable { mutableIntStateOf(permissionRevision) }
    SideEffect { graph.reminders.observedPermissionRevision = permissionRevision }
    val savedReminderStatus = remember(graph, readSavedReminderStatus) { ReminderSettingsState {
        withContext(Dispatchers.IO) {
            readSavedReminderStatus?.invoke() ?: readReminderSettingsStatus(graph.reminders::enabled) {
                graph.database.storeMetadataDao().find(AppointmentReminders.PERMISSION_REQUESTED) != null
            }
        }
    } }
    suspend fun refreshSavedReminder() {
        savedReminderStatus.refresh()
        savedReminderDenied = savedReminderStatus.error == null && savedReminderStatus.status == ReminderSettingsState.Status.denied
    }
    val queuedPermission by graph.reminders.permissionRequest.collectAsState()
    LaunchedEffect(awaitingNotificationGrant, permissionRevision, permissionInFlight, queuedPermission) {
        if (awaitingNotificationGrant && (permissionRevision != grantBaseline || (!permissionInFlight && !queuedPermission))) {
            refreshSavedReminder()
            awaitingNotificationGrant = false
        }
    }
    val onAppointmentSaved: (AppointmentEditorState) -> Unit = { editor ->
        val baseline = graph.reminders.takePendingPermissionBaseline()
        if (baseline != null) {
            grantBaseline = baseline
            awaitingNotificationGrant = true
            savedReminderDenied = false
            if (permissionRevision != baseline) {
                awaitingNotificationGrant = false
                scope.launch { refreshSavedReminder() }
            }
        } else if (editor.reminderEnabled) {
            scope.launch { refreshSavedReminder() }
        } else savedReminderDenied = false
        appointmentRevision++
        back()
    }

    archiveStudentID?.let { id ->
        S4ArchiveExportDestination(graph,id) { archiveStudentID=null }
        return
    }
    reportSessionID?.let { id ->
        S4ShareDestination(graph,id,{ reportSessionID=null }) {
            reportSessionID=null
            nav.navigate(S1Routes.TODAY) { popUpTo(S1Routes.TODAY) { inclusive=true }; launchSingleTop=true }
        }
        return
    }
    NavHost(

        nav, startDestination = S1Routes.TODAY,
        modifier = Modifier.fillMaxSize().testTag("s1-navigation").semantics { testTagsAsResourceId = true },
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
        // Navigation 2.10 has separate predictive-back defaults (S2-D14).
        predictivePopEnterTransition = { EnterTransition.None },
        predictivePopExitTransition = { ExitTransition.None },
        sizeTransform = null,
    ) {
        composable(S1Routes.TODAY) {
            val today = remember { TodayUiState(graph.sessions, graph.students, graph.clock, graph.zone) }
            val appointments = remember { AppointmentListState(graph.appointments, graph.students, graph.clock, graph.zone) }
            OnResume { today.load(); appointments.load(); insightBoard.load() }
            LaunchedEffect(appointmentRevision) { today.load(); appointments.load(); insightBoard.load() }
            TodayS2Screen(today, appointments, navigator::open,
                onSettings = { nav.navigate(S2Routes.SETTINGS) },
                onCalendar = { nav.navigate(S2Routes.CALENDAR) },
                onCreate = { date -> nav.navigate(S2Routes.createAppointment(date)) },
                onAppointment = { id -> selectedAppointment = id },
                insights = insightBoard)
        }
        composable(S1Routes.INSIGHTS) {
            OnResume { insightBoard.load() }
            InsightsListScreen(insightBoard, back) { insight ->
                insightDestination(insight, graph.clock.today(graph.zone))?.let(navigator::open)
            }
        }
        composable(S1Routes.INSIGHT_APPOINTMENT) { entry ->
            val date = LocalDate.parse(requireNotNull(entry.arguments?.getString("date")))
            val studentID = StudentID.parse(requireNotNull(entry.arguments?.getString("studentID")))
            val editor = remember(date, studentID) {
                AppointmentEditorState(graph.appointments, graph.students, graph.clock, graph.zone, date).also { it.studentID = studentID }
            }
            AppointmentEditorScreen(editor, back) { onAppointmentSaved(editor) }
        }
        composable(S1Routes.INSIGHT_TREND) { entry ->
            val id = StudentID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_STUDENT_ID)))
            val exerciseID = StableExerciseID.parse(requireNotNull(entry.arguments?.getString("exerciseID")))
            val trends = remember(id, exerciseID) { TrendsState(id, sessionProgress(graph), graph.zone, graph.exerciseRepository).also { it.selectExercise(exerciseID) } }
            OnResume { trends.load() }
            TrendsScreen(trends, back)
        }
        composable(S2Routes.SETTINGS) {
            val state=remember(graph) { ReminderSettingsState {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    readReminderSettingsStatus(graph.reminders::enabled) {
                        graph.database.storeMetadataDao().find(AppointmentReminders.PERMISSION_REQUESTED) != null
                    }
                }
            } }
            OnResume { state.refresh() }
            SettingsBackupContent(
                showBackup = showBackup,
                backup = backup,
                settings = state,
                onBack = back,
                onOpenBackup = { showAbout = false; showBackup = true },
                onCloseBackup = { showBackup = false },
                operationScope = backupScope,
                showAbout = showAbout,
                onOpenAbout = { showBackup = false; showAbout = true },
                onCloseAbout = { showAbout = false },
            ) { openNotificationSettings(graph.context) }
        }
        composable(S2Routes.CALENDAR) {
            val appointments = remember { AppointmentListState(graph.appointments, graph.students, graph.clock, graph.zone) }
            val calendar = remember { CalendarUiState(appointments) }
            OnResume { calendar.load() }
            LaunchedEffect(appointmentRevision) { calendar.load() }
            CalendarScreen(calendar, back,
                onCreate = { date -> nav.navigate(S2Routes.createAppointment(date)) },
                onAppointment = { id -> selectedAppointment = id })
        }
        composable(S2Routes.APPOINTMENT_CREATE) { entry ->
            val date = LocalDate.parse(requireNotNull(entry.arguments?.getString(S2Routes.ARG_DATE)))
            val editor = remember(date) { AppointmentEditorState(graph.appointments, graph.students, graph.clock, graph.zone, date) }
AppointmentEditorScreen(editor, back) { onAppointmentSaved(editor) }
        }
        composable(S2Routes.APPOINTMENT_EDIT) { entry ->
            val id = UUID.fromString(requireNotNull(entry.arguments?.getString(S2Routes.ARG_APPOINTMENT)))
            val editor = remember(id) { AppointmentEditorState(graph.appointments, graph.students, graph.clock, graph.zone, graph.clock.today(graph.zone), id) }
AppointmentEditorScreen(editor, back) { onAppointmentSaved(editor) }
        }
        composable(S1Routes.STUDENTS) {
            val state = remember { StudentListViewModel(graph.students, sessionRepository = graph.sessions, creditUseCases = graph.credits, clock = graph.clock, zoneId = graph.zone) }
            OnResume { state.reload() }
            StudentListScreen(state, navigator::open, { navigator.open(S1Routes.TODAY) }, showRootSwitch = true, autoLoad = false)
        }
        composable(S1Routes.STUDENT_CREATE) {
            val state = remember { StudentFeatureFactory.editorViewModel(StudentEditorMode.Add, graph.students) }
            StudentEditorScreen(state, back, { record -> if (record != null) { navigator.back(); navigator.open(S1Routes.studentDetail(record.studentID)) } }, sessionRepository = graph.sessions, historyRepository = graph.historyRepository, appointments = graph.appointments,
                makeDeleteViewModel = { studentID -> StudentFeatureFactory.deleteViewModel(studentID, graph.students, graph.sessions, graph.historyRepository, graph.appointments) })
        }
        composable(S1Routes.STUDENT_DETAIL) { entry ->
            val id = StudentID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_STUDENT_ID)))
            val state = remember(id) { StudentDetailViewModel(id, graph.students, graph.sessions, graph.credits, graph.historyRepository, graph.clock, graph.zone, appointments = graph.appointments) }
            OnResume { state.reload(); insightBoard.load() }
            StudentDetailScreen(state, navigator::open, back, autoLoad = false, insights = insightBoard, onAppointment = { selectedAppointment = it }, onArchiveExport = { archiveStudentID=id })
        }
        composable(S1Routes.STUDENT_EDIT) { entry ->
            val id = StudentID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_STUDENT_ID)))
            val state = remember(id) { StudentFeatureFactory.editorViewModel(StudentEditorMode.Edit(id), graph.students) }
            StudentEditorScreen(state, back, { back() }, onArchived = back, onDeleted = { navigator.open(S1Routes.STUDENTS) },
                onRoute = navigator::open, sessionRepository = graph.sessions, historyRepository = graph.historyRepository, appointments = graph.appointments,
                makeDeleteViewModel = { studentID -> StudentFeatureFactory.deleteViewModel(studentID, graph.students, graph.sessions, graph.historyRepository, graph.appointments) })
        }
        composable(S1Routes.STUDENT_PACKAGES) { entry ->
            val id = StudentID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_STUDENT_ID)))
            var create by remember { mutableStateOf(false) }
            var manual by remember { mutableStateOf<CoursePackageID?>(null) }
            when {
                create -> CoursePackageEditorScreen(id, graph.credits, graph.clock, graph.zone, { create = false }, { create = false })
                manual != null -> ManualCreditAdjustmentScreen(manual!!, graph.credits, { manual = null }, { manual = null })
                else -> CoursePackageListScreen(id, graph.credits, graph.zone, back, { create = true }, { manual = it }, { navigator.open(S1Routes.packageDetail(it)) }, students = graph.students)
            }
        }
        composable(S1Routes.PACKAGE_DETAIL) { entry ->
            val id = CoursePackageID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_PACKAGE_ID)))
            if (adjustmentRequested == id) {
                val done = { adjustmentRequested = null; back() }
                ManualCreditAdjustmentScreen(id, graph.credits, done, done)
            } else S1PackageTrail(graph, id, back)
        }
        composable(S1Routes.STUDENT_TRENDS) { entry ->
            val id = StudentID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_STUDENT_ID)))
            val trends = remember(id) { TrendsState(id, sessionProgress(graph), graph.zone, graph.exerciseRepository) }
            OnResume { trends.load() }
            TrendsScreen(trends, back)
        }
        composable(S1Routes.STUDENT_BODY) { entry ->
            val id = StudentID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_STUDENT_ID)))
            val body = remember(id) { BodyDataState(id, BodyDataUseCases(BodyDataRepository(graph.database, graph.clock), graph.clock, graph.zone) { UUID.randomUUID() },
                com.ignacioli.finecoach.storage.local.BodyDataUnitPreferences(graph.context.filesDir), graph.students) }
            OnResume { body.load() }
            BodyDataScreen(body, back)
        }
        composable(S1Routes.STUDENT_HISTORY) { entry ->
            val id = StudentID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_STUDENT_ID)))
            val state = remember(id) { HistoryUiState(graph.history, id, graph.students, exercises = graph.exerciseRepository) }
            OnResume { state.list() }
            HistoryListScreen(state, graph.zone, navigator::open, back, sessionProgress(graph))
        }
        composable(S1Routes.HISTORY_DETAIL) { entry ->
            val id = SessionID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_SESSION_ID)))
            val state = remember(id) { HistoryUiState(graph.history, null, graph.students, sessionProgress(graph), graph.zone, graph.exerciseRepository) }
            val templates = remember(id) { HistoryTemplateState(graph.templates, graph.clock, graph.ids) }
            HistoryDetailScreen(state, id, graph.zone, back, templates, onShare = { reportSessionID=id })
        }
        composable(S1Routes.RESOURCE_HUB) {
            ResourceHubScreen(graph.exerciseRepository, graph.templates, navigator::open, back)
        }
        composable(S1Routes.EXERCISES) {
            val state = remember { ExerciseUiState(graph.exercises, graph.exerciseRepository, graph.historyRepository, graph.sessions) }
            ExerciseLibraryScreen(state, back)
        }
        composable(S1Routes.TEMPLATES) {
            val state = remember { TemplateUiState(graph.templates, graph.clock, graph.ids) }
            TemplateListScreen(state, navigator::open, back)
        }
        composable(S1Routes.TEMPLATE_DETAIL) { entry ->
            val id = TemplateID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_TEMPLATE_ID)))
            val state = remember(id) { TemplateUiState(graph.templates, graph.clock, graph.ids) }
            val exercises = remember { ExerciseUiState(graph.exercises, graph.exerciseRepository, graph.historyRepository, graph.sessions) }
            TemplateEditorScreen(state, id, exercises, back)
        }
        composable(S1Routes.SESSION_ACTIVE) { entry ->
            val id = SessionID.parse(requireNotNull(entry.arguments?.getString(S1Routes.ARG_SESSION_ID)))
            S1ActiveDestination(graph, id, back, { nav.navigate(S1Routes.TODAY) { popUpTo(S1Routes.TODAY) { inclusive=true }; launchSingleTop=true } }, { adjustmentRequested = it; navigator.open(S1Routes.packageDetail(it)) }, { reportSessionID=id })
        }
    }
    selectedAppointment?.let { id ->
        val actions = remember(id) { CourseActionState(id, graph.appointments, graph.credits, graph.students, graph.clock, graph.zone) }
        CourseActionSheet(actions, { selectedAppointment = null }, {
            selectedAppointment = null
            appointmentRevision++
        }, { editID -> selectedAppointment = null; nav.navigate(S2Routes.editAppointment(editID)) },
            { sessionID -> selectedAppointment = null; navigator.open(S1Routes.activeSession(sessionID)) })
    }
    SavedReminderReadError(savedReminderStatus) { scope.launch { refreshSavedReminder() } }
    if (savedReminderDenied) FcConfirmationDialog(stringResource(R.string.settings_saved_appointment_title), stringResource(R.string.s1_saved_reminder_denied_message), stringResource(R.string.settings_open_system_settings),
        { savedReminderDenied=false; nav.navigate(S2Routes.SETTINGS) }, { savedReminderDenied=false }, cancelTitle=stringResource(R.string.common_done),tag="saved-reminder-denied")
    if (notificationMissing) FcConfirmationDialog(stringResource(R.string.s1_notification_unavailable_title), stringResource(R.string.s1_notification_unavailable_message), stringResource(R.string.onboarding_sheet_close), { notificationMissing = false }, { notificationMissing = false }, tag = "notification-unavailable")
}

@Composable
private fun S1ActiveDestination(graph: S1AppGraph, id: SessionID, onBack: () -> Unit, onToday: () -> Unit, onAdjust: (CoursePackageID) -> Unit, onShare: () -> Unit) {
    val active = remember(id) { ActiveSessionUiState(graph.active, graph.clock, graph.ids, graph.sessions, graph.historyRepository, graph.exercises, graph.rests, sessionProgress(graph), graph.zone) }
    val exercises = remember { ExerciseUiState(graph.exercises, graph.exerciseRepository, graph.historyRepository, graph.sessions) }
    val templates = remember { TemplateUiState(graph.templates, graph.clock, graph.ids) }
    val summary = remember(id) { SessionSummaryUiState(graph.history, graph.clock, sessionProgress(graph), graph.zone, graph.exerciseRepository) }
    val summaryTemplates = remember(id) { HistoryTemplateState(graph.templates, graph.clock, graph.ids) }
    var finishing by remember { mutableStateOf(false) }
    var summarizing by remember { mutableStateOf(false) }
    val training = remember(id) { movableContentOf {
        ActiveSessionScreen(active, id, exercises, templates, onBack, { finishing = true }, students = graph.studentRepository)
    } }
    LaunchedEffect(id) {
        val existing = graph.sessions.find(id)
        if (existing is ApplicationResult.Success && existing.value?.state == SessionState.completed) summarizing = true
    }
    AfterStopResume {
        active.resume(id)
        if (active.error == null && active.content?.session?.state == SessionState.completed) summarizing = true
    }
    val destinationStateDesc = if (active.busy) stringResource(R.string.common_loading) else stringResource(R.string.s1_state_loaded)
    Box(Modifier.fillMaxSize().testTag("active-destination-${id.value}").semantics { stateDescription = destinationStateDesc }) {
    when {
        summarizing -> SessionSummaryScreen(summary, id, onToday, onToday, onShare = onShare) { summary.detail?.let { HistoryTemplateEntry(summaryTemplates, it.content) } }
        finishing -> {
            val state = remember(id) { FinishSessionUiState(active, graph.finisher, graph.sessions) }
            FinishSessionScreen(state, { finishing = false }, onToday, { summarizing = true }, onAdjust,
                trainingBackground = training)
        }
        else -> training()
    }
    }
}

@Composable
private fun S1PackageTrail(graph: S1AppGraph, id: CoursePackageID, onBack: () -> Unit) {
    var owner by remember(id) { mutableStateOf<StudentID?>(null) }
    var failed by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        when (val result = graph.packageOwner(id)) {
            is ApplicationResult.Failure -> failed = true
            is ApplicationResult.Success -> { owner = result.value; failed = result.value == null }
        }
    }
    owner?.let { CreditAdjustmentTrailScreen(it, id, graph.credits, graph.zone, onBack) } ?: FcPlatformShell(onBack) {
        FcPageHeader(stringResource(R.string.package_trail_title), onBack = onBack, tag = "package-trail-loading")
        FcListRow(if (failed) stringResource(R.string.package_trail_unavailable) else stringResource(R.string.common_loading))
    }
}

private fun sessionProgress(graph: S1AppGraph) = ProgressUseCases(graph.historyRepository, graph.sessions) {
    when (val result = graph.exerciseRepository.listPreferences()) {
        is ApplicationResult.Failure -> result
        is ApplicationResult.Success -> ApplicationResult.Success(result.value.values.filter { it.isAssisted }.map { it.exerciseID }.toSet())
    }
}

/** Both visible entries load the same durable session and S3 gains before opening settings. */
@Composable
private fun S4ShareDestination(graph: S1AppGraph, id: SessionID, onBack: () -> Unit, onDone: () -> Unit) {
    val loaded = remember(graph,id) { HistoryUiState(graph.history,null,graph.students,sessionProgress(graph),graph.zone,graph.exerciseRepository) }
    var report by remember(graph,id) { mutableStateOf<com.ignacioli.finecoach.features.share.ShareReportState?>(null) }
    val context = LocalContext.current
    val files = com.ignacioli.finecoach.platform.files.rememberShareReportFiles(context)
    val activity = androidx.compose.ui.platform.LocalView.current.context as android.app.Activity
    val renderer = remember(activity,graph.zone) { com.ignacioli.finecoach.features.share.ComposeShareReportRenderer(activity,graph.zone) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(id) {
        loaded.load(id)
        if (loaded.error == null && loaded.studentName.isNotBlank()) loaded.detail?.let { detail ->
            report = com.ignacioli.finecoach.features.share.ShareReportState(
                com.ignacioli.finecoach.core.domain.training.CompletedSession.make(detail.content.toDomain().session,NormalizedName.parse(loaded.studentName)),
                loaded.gains,loaded.exerciseMetadata.ifEmpty { graph.exerciseRepository.browseMetadata },loaded.exercisePreferences)
        }
    }
    val state=report
    if (state == null) {
        com.ignacioli.finecoach.designsystem.FcPageSecondary(stringResource(R.string.share_settings_title),onBack) {
            com.ignacioli.finecoach.designsystem.FcText(if (loaded.error == null) stringResource(R.string.common_loading) else stringResource(R.string.common_load_failed_retry),style=com.ignacioli.finecoach.designsystem.FcTypography.body,color=com.ignacioli.finecoach.designsystem.FcColors.textPrimary)
        }
    } else if (state.preview) {
        val locale = com.ignacioli.finecoach.core.presentation.AppLocale.currentLocale()
        com.ignacioli.finecoach.features.share.ShareReportPreviewScreen(state.dto(locale),graph.zone,{ if (!state.busy) state.preview=false },
            { scope.launch { state.share(context.cacheDir,renderer,files,locale) } },onDone,state.busy,state.outcome,state.outcomeRes)
    } else com.ignacioli.finecoach.features.share.ShareReportSettingsScreen(state,graph.zone,onBack,{ state.preview=true })
}

@Composable
private fun S4ArchiveExportDestination(graph: S1AppGraph, id: StudentID, onBack: () -> Unit) {
    var state by remember(graph,id) { mutableStateOf<com.ignacioli.finecoach.features.archiveexport.ArchiveExportState?>(null) }
    var failed by remember(graph,id) { mutableStateOf(false) }
    val files=com.ignacioli.finecoach.platform.files.rememberArchiveExportFiles(graph.context)
    val save=com.ignacioli.finecoach.platform.files.rememberBackupFiles(graph.context)
    val scope=rememberCoroutineScope()
    LaunchedEffect(graph,id) {
        try {
            val reader=withContext(Dispatchers.IO) { com.ignacioli.finecoach.core.archive.ArchiveSourceReader(graph.database,ExerciseCatalogLoader(graph.context.assets).load(graph.clock.now()),graph.zone) }
            val source=withContext(Dispatchers.IO) { reader.read(id.value.toString()) }
            state=com.ignacioli.finecoach.features.archiveexport.ArchiveExportState(source,{ reader.identity(id.value.toString()) },graph.clock::now,graph.zone,graph.context.cacheDir)
        } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
        } catch(_: Exception) { failed=true }
    }
    DisposableEffect(state) { val current=state; onDispose { current?.leave() } }
    val current=state
    val locale = com.ignacioli.finecoach.core.presentation.AppLocale.currentLocale()
    if(current == null) FcPageSecondary(stringResource(R.string.student_detail_export_archive),onBack) {
        FcText(if(failed) stringResource(R.string.common_load_failed_retry) else stringResource(R.string.common_loading),style=FcTypography.body,color=FcColors.textPrimary)
    } else com.ignacioli.finecoach.features.archiveexport.ArchiveExportScreen(current,onBack,
        { scope.launch { current.deliver(graph.context.cacheDir,files,locale=locale) } },
        { scope.launch { current.deliver(graph.context.cacheDir,files,save,locale=locale) } })
}
