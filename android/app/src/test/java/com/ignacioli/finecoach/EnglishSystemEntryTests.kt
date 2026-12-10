// fictional-data: invented synthetic IDs, exercises, students, and appointments for English system-entry tests.
package com.ignacioli.finecoach

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.assertHasClickAction
import androidx.glance.testing.unit.hasTestTag
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.AppointmentUseCases
import com.ignacioli.finecoach.core.domain.appointment.AppointmentNotificationContentBuilder
import com.ignacioli.finecoach.core.domain.common.CoursePackageID
import com.ignacioli.finecoach.core.domain.common.MeasurementUnit
import com.ignacioli.finecoach.core.domain.common.NormalizedName
import com.ignacioli.finecoach.core.domain.common.RecordMode
import com.ignacioli.finecoach.core.domain.common.SessionExerciseID
import com.ignacioli.finecoach.core.domain.common.SessionID
import com.ignacioli.finecoach.core.domain.common.SetSide
import com.ignacioli.finecoach.core.domain.common.StudentID
import com.ignacioli.finecoach.core.domain.common.TrainingSetID
import com.ignacioli.finecoach.core.domain.credit.CoursePackage
import com.ignacioli.finecoach.core.domain.training.DurationTextParser
import com.ignacioli.finecoach.core.domain.training.LastExercisePerformance
import com.ignacioli.finecoach.core.domain.training.TrainingSet
import com.ignacioli.finecoach.core.domain.training.TrainingSetInput
import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import com.ignacioli.finecoach.core.systementry.SessionActivityProjection
import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import com.ignacioli.finecoach.designsystem.FcWidgetTokens
import com.ignacioli.finecoach.features.body.BodyDataDisplay
import com.ignacioli.finecoach.notifications.AppointmentReminders
import com.ignacioli.finecoach.notifications.RestNotifications
import com.ignacioli.finecoach.notifications.SessionOngoingNotifications
import com.ignacioli.finecoach.widget.TodayWidget
import com.ignacioli.finecoach.widget.TodayWidgetContent
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS")
class EnglishSystemEntryTests {
    private var previousLocale: Locale? = null
    private val context: Context get() = ApplicationProvider.getApplicationContext<Application>()
    private val cjk = Regex("[\\u4e00-\\u9fff]")

    @Before
    fun lockEnglishLocale() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun restoreLocale() {
        previousLocale?.let(Locale::setDefault)
    }

    private fun assertEnglishOnly(label: String, text: String?) {
        assertNotNull("$label must not be null", text)
        assertTrue("$label must not be blank", !text.isNullOrBlank())
        assertFalse("$label must not contain CJK: $text", cjk.containsMatchIn(text!!))
    }

    @Test
    fun appointmentRemindersAndContentBuilderProduceGenericEnglishWithoutSensitiveData() = s2Run {
        val manager = context.getSystemService(NotificationManager::class.java)
        val reminders = AppointmentReminders(context, db, repository, clock) { zone }
        assertEquals("Session Reminder", manager.getNotificationChannel(AppointmentReminders.CHANNEL).name.toString())

        val title = AppointmentNotificationContentBuilder.title()
        val body = AppointmentNotificationContentBuilder.body(Instant.parse("2026-03-09T16:00:00Z"), zone)
        assertEquals("Session Reminder", title)
        assertEquals("You have a session at 09:00.", body)
        assertEnglishOnly("appointment title", title)
        assertEnglishOnly("appointment body", body)

        val student = student()
        val row = row(student)
        AppointmentUseCases(repository, reminders).createSingle(row).requireSuccess()
        clock.advanceSeconds(Duration.between(now, row.startInstant(zone).minusSeconds(3600)).seconds)
        reminders.receive(Intent().setAction(AppointmentReminders.ACTION).putExtra(AppointmentReminders.ID, row.id.toString()))

        val posted = shadowOf(manager).allNotifications.single()
        val postedTitle = posted.extras.getString(Notification.EXTRA_TITLE)
        val postedText = posted.extras.getString(Notification.EXTRA_TEXT)
        assertEquals(Notification.VISIBILITY_PUBLIC, posted.visibility)
        assertEquals("Session Reminder", postedTitle)
        assertEquals("You have a session at 09:00.", postedText)
        assertEnglishOnly("posted appointment title", postedTitle)
        assertEnglishOnly("posted appointment text", postedText)
        assertFalse(postedText!!.contains("虚构排课"))
        assertFalse(postedText.contains("Back"))
    }

    @Test
    fun restNotificationsUseEnglishResourceCopyAndRedactPublicVersion() {
        val adapter = RestNotifications(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        assertEquals("Rest Alerts", manager.getNotificationChannel(RestNotifications.CHANNEL).name.toString())
        assertEquals("Rest Ended", adapter.title())
        assertEquals("Ready for your next set", adapter.body())
        assertEnglishOnly("rest title", adapter.title())
        assertEnglishOnly("rest body", adapter.body())

        val idA = SessionID.parse("abcdef00-0000-4000-8000-000000000011")
        val idB = SessionID.parse("abcdef00-0000-4000-8000-000000000012")
        val end = Instant.now().plusSeconds(120)
        adapter.replace(idA, end, "Barbell Squat")
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        val intentA = shadowOf(alarms.scheduledAlarms.single().operation).savedIntent
        adapter.receive(intentA, end.plusSeconds(1))

        val postedA = manager.activeNotifications.single { it.tag == idA.value && it.id == 0 }.notification
        assertEquals("Rest Ended", postedA.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Barbell Squat · Ready for your next set", postedA.extras.getString(Notification.EXTRA_TEXT))
        assertEquals("Rest Ended", postedA.publicVersion.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Ready for your next set", postedA.publicVersion.extras.getString(Notification.EXTRA_TEXT))
        assertFalse(postedA.publicVersion.extras.toString().contains("Barbell Squat"))
        assertEnglishOnly("rest public text", postedA.publicVersion.extras.getString(Notification.EXTRA_TEXT))

        adapter.replace(idB, end)
        val intentB = shadowOf(alarms.scheduledAlarms.last().operation).savedIntent
        adapter.receive(intentB, end.plusSeconds(1))
        val postedB = manager.activeNotifications.single { it.tag == idB.value && it.id == 0 }.notification
        assertEquals("Ready for your next set", postedB.extras.getString(Notification.EXTRA_TEXT))
        assertEnglishOnly("rest generic text", postedB.extras.getString(Notification.EXTRA_TEXT))
    }

    @Test
    fun sessionOngoingNotificationsAndProjectionRenderEnglishPluralsAndStates() {
        val now = Instant.parse("2026-12-05T08:00:00Z")
        val empty = SessionActivityProjection("", 0, null)
        assertEquals("Session in Progress", empty.title)
        assertNull(empty.secondaryText(now))
        assertNull(empty.shortCriticalText(now))
        assertEquals("0 sets", empty.compactTrailingText(now))

        val oneSet = SessionActivityProjection("Barbell Squat", 1, null)
        assertEquals("Barbell Squat", oneSet.title)
        assertEquals("1 set done", oneSet.secondaryText(now))
        assertEquals("1 set", oneSet.shortCriticalText(now))
        assertEquals("1 set", oneSet.compactTrailingText(now))

        val twoSets = SessionActivityProjection("Barbell Squat", 2, null)
        assertEquals("2 sets done", twoSets.secondaryText(now))
        assertEquals("2 sets", twoSets.shortCriticalText(now))

        val resting = twoSets.copy(restEndsAt = now.plusSeconds(90))
        assertEquals("Set 2 · Rest", resting.secondaryText(now))
        assertNull(resting.shortCriticalText(now))
        assertEquals("1:30", resting.compactTrailingText(now))

        val overdue = twoSets.copy(restEndsAt = now)
        assertEquals("Set 2 · Rest ended", overdue.secondaryText(now))
        assertEquals("Overdue", overdue.shortCriticalText(now))

        val notifications = SessionOngoingNotifications(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        assertEquals("Session in Progress", manager.getNotificationChannel(SessionOngoingNotifications.CHANNEL).name.toString())

        val id = SessionID.parse("abcde000-0000-4000-8000-000000000013")
        val builtOne = notifications.build(id, oneSet, now)
        assertEquals("Barbell Squat", builtOne.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("1 set done", builtOne.extras.getString(Notification.EXTRA_TEXT))
        assertEquals("Session in Progress", builtOne.publicVersion.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("1 set", builtOne.shortCriticalText)

        val builtOverdue = notifications.build(id, overdue, now)
        assertEquals("Set 2 · Rest ended", builtOverdue.extras.getString(Notification.EXTRA_TEXT))
        assertEquals("Overdue", builtOverdue.extras.getString(Notification.EXTRA_SUB_TEXT))
        assertEquals("Overdue", builtOverdue.shortCriticalText)
        assertFalse(builtOverdue.publicVersion.extras.toString().contains("Barbell Squat"))
        assertEnglishOnly("ongoing public title", builtOverdue.publicVersion.extras.getString(Notification.EXTRA_TITLE))
        assertEnglishOnly("ongoing overdue subtext", builtOverdue.extras.getString(Notification.EXTRA_SUB_TEXT))
    }

    @Test
    fun todayWidgetRendersEnglishCopyPluralsAndPrivacyInSmallAndMedium() {
        val now = Instant.parse("2026-12-05T07:00:00Z")
        val zone = ZoneId.of("Asia/Shanghai")
        val singleProjection = WidgetTodayProjection(
            now.atZone(zone).toLocalDate(),
            now,
            listOf(WidgetTodayProjection.Entry(now, "Alex Morgan", "opaque-1")),
            0,
        )
        val multiProjection = WidgetTodayProjection(
            now.atZone(zone).toLocalDate(),
            now,
            (0..2).map { WidgetTodayProjection.Entry(now.plusSeconds(it * 3600L), "Alex Morgan $it", "opaque-$it") },
            0,
        )

        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(FcWidgetTokens.small)
            provideComposable { TodayWidgetContent(singleProjection, now, zone, showNames = true, medium = false) }
            onNode(hasTestTag("widget-small-background")).assertHasClickAction()
            onNode(hasTextEqualTo("Next Class")).assertExists()
            onNode(hasTextEqualTo("15:00")).assertExists()
            onNode(hasTextEqualTo("Alex Morgan")).assertExists()
            onNode(hasTextEqualTo("1 left today")).assertExists()
        }

        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(FcWidgetTokens.medium)
            provideComposable { TodayWidgetContent(multiProjection, now, zone, showNames = true, medium = true) }
            onNode(hasTestTag("widget-medium-background")).assertHasClickAction()
            onNode(hasTextEqualTo("3 left today")).assertExists()
            (0..2).forEach { onNode(hasTextEqualTo("Alex Morgan $it")).assertExists() }
        }

        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(FcWidgetTokens.small)
            provideComposable { TodayWidgetContent(multiProjection, now, zone, showNames = TodayWidget.showsNames(AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD), medium = false) }
            (0..2).forEach { onNode(hasTextEqualTo("Alex Morgan $it")).assertDoesNotExist() }
        }

        for (medium in listOf(false, true)) {
            runGlanceAppWidgetUnitTest {
                setContext(context)
                setAppWidgetSize(if (medium) FcWidgetTokens.medium else FcWidgetTokens.small)
                provideComposable { TodayWidgetContent(null, now, zone, showNames = true, medium = medium) }
                onNode(hasTextEqualTo("Open the app for today")).assertExists()
            }
            runGlanceAppWidgetUnitTest {
                setContext(context)
                setAppWidgetSize(if (medium) FcWidgetTokens.medium else FcWidgetTokens.small)
                provideComposable { TodayWidgetContent(singleProjection.copy(entries = emptyList()), now, zone, showNames = true, medium = medium) }
                onNode(hasTextEqualTo("No sessions today")).assertExists()
            }
            runGlanceAppWidgetUnitTest {
                setContext(context)
                setAppWidgetSize(if (medium) FcWidgetTokens.medium else FcWidgetTokens.small)
                provideComposable { TodayWidgetContent(singleProjection.copy(entries = emptyList(), finishedCount = 2), now, zone, showNames = true, medium = medium) }
                onNode(hasTextEqualTo("All done for today")).assertExists()
            }
        }
    }

    @Test
    fun englishSection13FormattingContractsHoldAcrossDatesDurationsPackagesAndSets() {
        val now = Instant.parse("2026-09-25T10:30:00Z")
        fun makeSet(input: TrainingSetInput): TrainingSet = TrainingSet.makeDraft(
            TrainingSetID.fromUUID(UUID(0, 1)),
            SessionExerciseID.fromUUID(UUID(0, 2)),
            0u,
            input,
            now,
        )

        // N1: number + space + Latin unit; N2: percent tight to number
        assertEquals("120 kg", "${BodyDataDisplay.format(BigDecimal("120"), "kg")} kg")
        assertEquals("265 lb", "${BodyDataDisplay.format(BigDecimal("265"), "lb")} lb")
        assertEquals("3.2 km", "${BodyDataDisplay.format(BigDecimal("3.2"), "km")} km")
        assertEquals("175 cm", "${BodyDataDisplay.format(BigDecimal("175"), "cm")} cm")
        assertEquals("68.9 in", "${BodyDataDisplay.format(BigDecimal("68.9"), "in")} in")
        assertEquals("18%", "${BodyDataDisplay.format(BigDecimal("18"), "%")}%")

        // N3, N4, N5, N6, N8: sets, durations, cardio
        val weightRepsSet = makeSet(TrainingSetInput(RecordMode.weightReps, weightValue = "120", repetitionCount = "8", unit = MeasurementUnit.kilograms))
        assertEquals("120 kg × 8", weightRepsSet.displaySummary("kg", Locale.US))
        val splitSet = makeSet(TrainingSetInput(RecordMode.weightReps, repetitionCount = "10", unit = MeasurementUnit.kilograms, side = SetSide.bilateral, leftValue = "8", rightValue = "9"))
        assertEquals("L 8 kg / R 9 kg × 10", splitSet.displaySummary("kg", Locale.US))
        val eachSideSet = makeSet(TrainingSetInput(RecordMode.weightReps, repetitionCount = "10", unit = MeasurementUnit.kilograms, side = SetSide.bilateral, leftValue = "8", rightValue = "8"))
        assertEquals("8 kg each × 10", eachSideSet.displaySummary("kg", Locale.US))
        val bilateralSet = makeSet(TrainingSetInput(RecordMode.weightReps, weightValue = "10", repetitionCount = "8", unit = MeasurementUnit.kilograms, side = SetSide.bilateral))
        assertEquals("10 kg (bilateral) × 8", bilateralSet.displaySummary("kg", Locale.US))

        assertEquals("1 rep", makeSet(TrainingSetInput(RecordMode.reps, repetitionCount = "1", unit = MeasurementUnit.repetitions)).displaySummary(locale = Locale.US))
        assertEquals("20 reps", makeSet(TrainingSetInput(RecordMode.reps, repetitionCount = "20", unit = MeasurementUnit.repetitions)).displaySummary(locale = Locale.US))

        assertEquals("5m 30s", DurationTextParser.formatForEditing("330", Locale.US))
        assertEquals("5m", DurationTextParser.formatForEditing("300", Locale.US))
        assertEquals("30s", DurationTextParser.formatForEditing("30", Locale.US))
        assertEquals("1h 15m", DurationTextParser.formatSessionDurationForEditing("4500", Locale.US))
        assertEquals("2h", DurationTextParser.formatSessionDurationForEditing("7200", Locale.US))
        assertEquals("55m", DurationTextParser.formatSessionDurationForEditing("3300", Locale.US))

        val cardioSet = makeSet(
            TrainingSetInput(
                RecordMode.cardio,
                durationSeconds = "1200",
                distanceValue = "3.2",
                speedValue = "8.5",
                resistanceValue = "5",
                unit = MeasurementUnit.seconds,
            ),
        )
        assertEquals("20m · 3.2 km · Speed 8.5 · Level 5", cardioSet.displaySummary(locale = Locale.US))

        val lastSingle = LastExercisePerformance(SessionID.fromUUID(UUID(0, 3)), now, listOf(weightRepsSet))
        val lastDouble = LastExercisePerformance(SessionID.fromUUID(UUID(0, 3)), now, listOf(weightRepsSet, weightRepsSet))
        assertEquals("Last 120 kg × 8 · 1 set", lastSingle.referenceText(Locale.US))
        assertEquals("Last 120 kg × 8 · 2 sets", lastDouble.referenceText(Locale.US))

        // N3 & N7: English resource plurals for credits, sets, duration
        assertEquals("1 credit left", context.resources.getQuantityString(R.plurals.student_package_remaining_credits, 1, 1))
        assertEquals("8 credits left", context.resources.getQuantityString(R.plurals.student_package_remaining_credits, 8, 8))
        assertEquals("1 / 10 credit left", context.resources.getQuantityString(R.plurals.package_balance_note, 1, 1, 10))
        assertEquals("8 / 10 credits left", context.resources.getQuantityString(R.plurals.package_balance_note, 8, 8, 10))
        assertEquals("1 set", context.resources.getQuantityString(R.plurals.session_last_set_count, 1, 1))
        assertEquals("12 sets", context.resources.getQuantityString(R.plurals.session_last_set_count, 12, 12))
        assertEquals("32 min", context.getString(R.string.common_duration_minutes, 32))

        val unnamedDatedPackage = CoursePackage(
            coursePackageID = CoursePackageID.fromUUID(UUID(0, 4)),
            studentID = StudentID.fromUUID(UUID(0, 5)),
            totalCredits = 10,
            startDate = LocalDate.of(2026, 2, 1),
            createdAtUTC = now,
            updatedAtUTC = now,
        )
        assertEquals("Package · 2026-02-01", unnamedDatedPackage.displayName(Locale.US))
        assertEquals("Package", unnamedDatedPackage.copy(startDate = null).displayName(Locale.US))

        // N9: English date & weekday formatting
        val date = LocalDate.of(2026, 9, 25)
        assertEquals("Sep 25 · Fri", LocaleDateFormatting.monthDayWithWeekday(date, Locale.US))
        assertEquals("Sep 25, 2026", LocaleDateFormatting.fullDate(date, Locale.US))
        assertEquals("September 2026", LocaleDateFormatting.yearMonth(YearMonth.of(2026, 9), Locale.US))
        assertEquals("Fri, Sep 25", LocaleDateFormatting.monthDayFullWeekday(date, Locale.US))
        assertEquals(listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"), LocaleDateFormatting.weekdayHeadersSundayFirst(Locale.US))

        val allOutputs = listOf(
            weightRepsSet.displaySummary("kg", Locale.US),
            splitSet.displaySummary("kg", Locale.US),
            eachSideSet.displaySummary("kg", Locale.US),
            bilateralSet.displaySummary("kg", Locale.US),
            cardioSet.displaySummary(locale = Locale.US),
            lastSingle.referenceText(Locale.US),
            lastDouble.referenceText(Locale.US),
            unnamedDatedPackage.displayName(Locale.US),
            LocaleDateFormatting.monthDayWithWeekday(date, Locale.US),
            LocaleDateFormatting.fullDate(date, Locale.US),
            LocaleDateFormatting.yearMonth(YearMonth.of(2026, 9), Locale.US),
        )
        allOutputs.forEachIndexed { index, text -> assertEnglishOnly("output-$index", text) }
    }
}
