// fictional-data: synthetic S5 seed, widget projection, ongoing activity and viewer checks only.
package com.ignacioli.finecoach.seed

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.S1AppGraph
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.domain.appointment.AppointmentStatus
import com.ignacioli.finecoach.core.domain.common.SessionState
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.core.systementry.SessionActivityProjection
import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import com.ignacioli.finecoach.features.session.RestTimerStore
import com.ignacioli.finecoach.navigation.SystemEntryRoute
import com.ignacioli.finecoach.notifications.RestNotifications
import com.ignacioli.finecoach.notifications.SessionOngoingCoordinator
import com.ignacioli.finecoach.notifications.SessionOngoingNotifications
import com.ignacioli.finecoach.platform.files.*
import com.ignacioli.finecoach.storage.FineCoachDatabase
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import com.ignacioli.finecoach.widget.TodayWidgetData
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN")
class S5SeedFixtureTests {
    private val previousLocale = java.util.Locale.getDefault()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val worker = Executors.newSingleThreadExecutor()

    @Before fun prepare() {
        java.util.Locale.setDefault(java.util.Locale.SIMPLIFIED_CHINESE)
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        context.getSharedPreferences("rest-notification-deadlines", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("dismissed-session-activities", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After fun cleanUp() {
        java.util.Locale.setDefault(previousLocale)
        worker.shutdownNow()
        context.deleteDatabase(FineCoachDatabaseFactory.DATABASE_NAME)
        context.getSharedPreferences("rest-notification-deadlines", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("dismissed-session-activities", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun <T> withMultiSeed(action: suspend (FineCoachDatabase, S1AppGraph, S1SeedFixture) -> T): T =
        worker.submit(Callable {
            runBlocking {
                S1DebugSeed.load(context, "multi")
                val db = FineCoachDatabaseFactory.create(context)
                try {
                    action(db, S1DebugSeed.graph(db, context), S1SeedFixture.read(context))
                } finally {
                    db.close()
                }
            }
        }).get(30, TimeUnit.SECONDS)

    private fun <T> requireOk(result: ApplicationResult<T>): T = when (result) {
        is ApplicationResult.Success -> result.value
        is ApplicationResult.Failure -> error("Unexpected domain failure")
    }

    @Test fun multiTodayAppointmentsUseRelativeLocalTimesAndWidgetProjectionShowsClassesWithTruncation() {
        for (sample in listOf(LocalTime.of(9, 15), LocalTime.of(22, 10), LocalTime.of(23, 50))) {
            val s1 = S5SeedFixture.todayStartTime(20010, sample, "08:00")
            val s2 = S5SeedFixture.todayStartTime(20020, sample, "10:00")
            val s3 = S5SeedFixture.todayStartTime(20030, sample, "14:00")
            val active = S5SeedFixture.todayStartTime(20080, sample, "09:00")
            assertTrue("Scheduled start times must stay ordered", s1 < s2 && s2 < s3)
            assertTrue("Scheduled classes must follow install anchor", s1 > sample && active <= sample)
        }
        withMultiSeed { _, graph, _ ->
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val now = Instant.now()
            val appointments = requireOk(graph.appointmentRepository.inDateRange(today, today))
            val scheduled = appointments.filter { it.status == AppointmentStatus.scheduled }
            val inProgress = appointments.filter { it.status == AppointmentStatus.inProgress }
            val finished = appointments.filter { it.status == AppointmentStatus.completed || it.status == AppointmentStatus.absent }
            assertTrue("Expected enough scheduled classes today", scheduled.size >= 3)
            assertTrue("Expected in-progress appointment today", inProgress.isNotEmpty())
            assertTrue("Expected finished appointments today", finished.isNotEmpty())

            val names = requireOk(graph.studentRepository.displayNames(appointments.map { it.studentID }.toSet()))
            val projection = WidgetTodayProjection.build(appointments, { names.getValue(it) }, now, zone)
            assertEquals("Expected classes display state", WidgetTodayProjection.DisplayState.classes, projection.displayState(now, zone))
            assertTrue("Expected widget entries beyond medium truncation cap", projection.entries.size > 3)
            assertEquals("Expected truncated medium rows", 3, projection.mediumEntries(now, zone).size)
            assertNotNull("Expected non-null next entry", projection.nextEntry(now, zone))
            assertTrue("Expected non-zero finished count", projection.finishedCount > 0)
        }
    }

    @Test fun multiActiveSessionsProduceTwoOngoingNotificationsAndDoNotFabricatePersistedRestState() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        withMultiSeed { _, graph, _ ->
            val active = requireOk(graph.sessions.listActiveSessions())
            assertEquals("Expected concurrent active sessions", 2, active.size)
            assertEquals("Expected distinct active students", 2, active.map { it.studentID }.distinct().size)

            val now = Instant.now()
            val coordinator = SessionOngoingCoordinator(graph.sessions, graph.rests, SessionOngoingNotifications(context), AppClock { now })
            coordinator.reconcile(InstallState.COACH)

            val manager = context.getSystemService(NotificationManager::class.java)
            val ongoing = manager.activeNotifications.filter { it.notification.channelId == SessionOngoingNotifications.CHANNEL }
            assertEquals("Expected one ongoing notification per active session", active.size, ongoing.size)
            assertEquals("Expected matching session notification tags", active.map { it.sessionID.value }.toSet(), ongoing.map { it.tag }.toSet())

            val restNotifications = RestNotifications(context)
            val students = requireOk(graph.studentRepository.displayNames(active.map { it.studentID }.toSet())).values
            for (session in active) {
                assertNull("Expected no persisted rest deadline in seed", restNotifications.pendingDeadline(session.sessionID))
                assertNull("Expected no in-memory rest deadline on fresh seed", graph.rests.end(session.sessionID))
            }
            for (item in ongoing) {
                val payload = item.notification.extras.toString() + item.notification.publicVersion.extras.toString()
                for (name in students) {
                    assertFalse("Notification must not leak student identity", payload.contains(name))
                }
            }
        }
    }

    @Test fun twoActiveSessionsSupportConcurrentRestingAndOverdueNotifications() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        withMultiSeed { _, graph, _ ->
            val active = requireOk(graph.sessions.listActiveSessions())
            assertEquals("Expected two active sessions", 2, active.size)
            val first = active[0].sessionID
            val second = active[1].sessionID
            val firstContent = requireNotNull(requireOk(graph.sessions.loadContent(first))) { "Missing first session content" }
            val secondContent = requireNotNull(requireOk(graph.sessions.loadContent(second))) { "Missing second session content" }
            assertTrue("Expected exercises in active sessions", firstContent.exercises.isNotEmpty() && secondContent.exercises.isNotEmpty())

            var now = Instant.now()
            val clock = AppClock { now }
            val scheduler = RestNotifications(context)
            val rests = RestTimerStore(clock, scheduler)
            rests.selectExercise(first, firstContent.exercises.first().sessionExerciseID)
            rests.selectExercise(second, secondContent.exercises.first().sessionExerciseID)

            // Trigger rest on both; advance clock past the second deadline to verify resting vs overdue side by side.
            rests.start(second, firstContent.exercises.first().displayNameSnapshot)
            val overdueDeadline = requireNotNull(rests.end(second)) { "Missing overdue rest deadline" }
            now = overdueDeadline.plusSeconds(15)
            rests.start(first, firstContent.exercises.first().displayNameSnapshot)
            val futureDeadline = requireNotNull(rests.end(first)) { "Missing future rest deadline" }

            assertTrue("Expected future and past deadlines", futureDeadline > now && overdueDeadline <= now)
            val coordinator = SessionOngoingCoordinator(graph.sessions, rests, SessionOngoingNotifications(context), clock)
            coordinator.reconcile(InstallState.COACH)

            val manager = context.getSystemService(NotificationManager::class.java)
            val ongoing = manager.activeNotifications.filter { it.notification.channelId == SessionOngoingNotifications.CHANNEL }
            val restingNotification = ongoing.single { it.tag == first.value }.notification
            val overdueNotification = ongoing.single { it.tag == second.value }.notification

            assertTrue("Expected resting countdown chronometer", restingNotification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            assertTrue("Expected resting countdown flag", restingNotification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
            assertNull("Expected no overdue label on resting notification", restingNotification.extras.getString(Notification.EXTRA_SUB_TEXT))

            assertTrue("Expected overdue chronometer", overdueNotification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            assertFalse("Expected overdue count-up flag", overdueNotification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
            assertEquals("Expected overdue subtext", SessionActivityProjection.OVERDUE, overdueNotification.extras.getString(Notification.EXTRA_SUB_TEXT))
        }
    }

    @Test fun viewerArchiveModeShowsWidgetPlaceholderRoutesShortcutsHomeAndHasNoOngoingNotifications() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        withMultiSeed { db, graph, fixture ->
            val reader = ArchiveSourceReader(db, ExerciseCatalogLoader(context.assets).load(fixture.now), graph.zone)
            val student = S3SeedFixture.studentID(fixture, S4SeedFixture.archiveRole).value
            val frames = ArchiveProjection.frames(reader.read(student), ArchiveSelection(), reader.identity(student), fixture.now)
            val bytes = FcpaCodec.encode(frames, S4SeedFixtureTests.PASSWORD)

            val root = File(context.cacheDir, "s5-viewer-${UUID.randomUUID()}")
            val probe = object : CoachInstallProbe {
                override suspend fun read() = CoachInstallSnapshot(false, false)
            }
            try {
                val store = ArchiveSnapshotStore(root)
                val resolver = InstallStateResolver(store, probe)
                val outcome = ArchiveImportUseCases(store, resolver, object : ArchiveFileReader {
                    override suspend fun read(file: SelectedArchiveFile) = bytes.copyOf()
                }).importArchive(SelectedArchiveFile("fixture", "s4-viewer.fcarchive"), S4SeedFixtureTests.PASSWORD)
                assertTrue("Expected viewer import success", outcome is ArchiveImportOutcome.Imported)
                assertEquals("Expected viewer install state", InstallState.VIEWER, resolver.resolve())

                val widgetProjection = TodayWidgetData.read(InstallState.VIEWER, Instant.now(), ZoneId.systemDefault(),
                    { error("Must not read coach appointments in viewer mode") },
                    { error("Must not read coach names in viewer mode") })
                assertNull("Expected widget placeholder in viewer mode", widgetProjection)

                val activeIds = requireOk(graph.sessions.listActiveSessions()).map { it.sessionID }.toSet()
                for (page in listOf(SystemEntryRoute.Page.today, SystemEntryRoute.Page.startTraining, SystemEntryRoute.Page.continueTraining)) {
                    assertNull("Expected shortcut to fall back to viewer home", SystemEntryRoute(page).destination(InstallState.VIEWER, activeIds))
                }

                SessionOngoingCoordinator(graph.sessions, graph.rests, SessionOngoingNotifications(context), graph.clock).reconcile(InstallState.VIEWER)
                val manager = context.getSystemService(NotificationManager::class.java)
                val ongoing = manager.activeNotifications.filter { it.notification.channelId == SessionOngoingNotifications.CHANNEL }
                assertTrue("Expected no ongoing notifications in viewer mode", ongoing.isEmpty())
            } finally {
                root.deleteRecursively()
            }
        }
    }
}
