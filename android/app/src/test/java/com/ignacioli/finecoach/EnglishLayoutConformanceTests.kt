// fictional-data: pure synthetic English screen fixtures; no real coach or student data.
package com.ignacioli.finecoach

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.domain.appointment.Appointment
import com.ignacioli.finecoach.core.domain.appointment.RecurrenceInterval
import com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.core.domain.student.StudentDraft
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.core.interop.fcbk.FcbkError
import com.ignacioli.finecoach.core.interop.fcbk.FcbkException
import com.ignacioli.finecoach.core.reporting.ShareReportPolicy
import com.ignacioli.finecoach.core.reporting.ShareReportSelection
import com.ignacioli.finecoach.core.systementry.WidgetTodayProjection
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcWidgetTokens
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.features.appointments.AppointmentEditorScreen
import com.ignacioli.finecoach.features.appointments.AppointmentEditorState
import com.ignacioli.finecoach.features.appointments.AppointmentListState
import com.ignacioli.finecoach.features.backup.BackupScreen
import com.ignacioli.finecoach.features.backup.BackupState
import com.ignacioli.finecoach.features.calendar.CalendarScreen
import com.ignacioli.finecoach.features.calendar.CalendarUiState
import com.ignacioli.finecoach.features.exercises.CustomExerciseEditor
import com.ignacioli.finecoach.features.exercises.ExerciseLibraryScreen
import com.ignacioli.finecoach.features.exercises.ExercisePicker
import com.ignacioli.finecoach.features.exercises.ExerciseUiState
import com.ignacioli.finecoach.features.history.HistoryDetailScreen
import com.ignacioli.finecoach.features.history.HistoryListScreen
import com.ignacioli.finecoach.features.history.HistoryTemplateState
import com.ignacioli.finecoach.features.history.HistoryUiState
import com.ignacioli.finecoach.features.insights.InsightBoardState
import com.ignacioli.finecoach.features.session.ActiveSessionScreen
import com.ignacioli.finecoach.features.session.ActiveSessionUiState
import com.ignacioli.finecoach.features.settings.CoachAboutScreen
import com.ignacioli.finecoach.features.settings.ReminderSettingsState
import com.ignacioli.finecoach.features.settings.ReminderSettingsWithBackup
import com.ignacioli.finecoach.features.share.ShareReportPreviewScreen
import com.ignacioli.finecoach.features.students.StudentDetailScreen
import com.ignacioli.finecoach.features.students.StudentDetailViewModel
import com.ignacioli.finecoach.features.students.StudentListScreen
import com.ignacioli.finecoach.features.students.StudentListViewModel
import com.ignacioli.finecoach.features.students.StudentTestTags
import com.ignacioli.finecoach.features.templates.TemplateUiState
import com.ignacioli.finecoach.features.today.TodayS2Screen
import com.ignacioli.finecoach.features.today.TodayUiState
import com.ignacioli.finecoach.features.trends.TrendMetric
import com.ignacioli.finecoach.features.trends.TrendsScreen
import com.ignacioli.finecoach.features.trends.TrendsState
import com.ignacioli.finecoach.features.viewer.ViewerHomeScreen
import com.ignacioli.finecoach.platform.files.BackupFiles
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import com.ignacioli.finecoach.storage.backup.BackupOperations
import com.ignacioli.finecoach.storage.local.InsightLocalStateStore
import com.ignacioli.finecoach.storage.repository.AppointmentRepository
import com.ignacioli.finecoach.storage.repository.ExerciseRepository
import com.ignacioli.finecoach.storage.repository.HistoryRepository
import com.ignacioli.finecoach.storage.repository.SessionRepository
import com.ignacioli.finecoach.storage.repository.StudentRepository
import com.ignacioli.finecoach.storage.repository.TemplateRepository
import com.ignacioli.finecoach.widget.TodayWidgetContent
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w390dp-h844dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EnglishLayoutConformanceTests {
    @get:Rule(order = 0)
    val privacy: TestRule = InsightTestPrivacyRule(setOf("todayScreen", "todayLargeFont", "studentDetailScreen", "studentDetailLargeFont"))

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var previousLocale: Locale? = null
    private val closeables = mutableListOf<AutoCloseable>()
    private val cjkRegex = Regex("[\u4E00-\u9FFF]")

    @Before
    fun setEnglishLocale() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        compose.mainClock.autoAdvance = true
        runCatching {
            compose.runOnUiThread { compose.activity.setContent {} }
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        closeables.asReversed().forEach { runCatching { it.close() } }
        closeables.clear()
        previousLocale?.let { Locale.setDefault(it) }
    }

    private fun walkthroughDir(): File {
        val app = File(requireNotNull(System.getProperty("finecoach.storageProjectDirectory")))
        return File(app.parentFile, ".evidence/008/en-walkthrough").apply { mkdirs() }
    }

    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun exists(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun allNodes(): List<SemanticsNode> =
        compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { root ->
            fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::walk)
            walk(root)
        }.distinctBy { it.id }

    private fun captureScreen(fileName: String, includeDialogs: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val baseBitmap = node("conformance-viewport").captureToImage().asAndroidBitmap()
        val outFile = File(walkthroughDir(), fileName)
        if (!includeDialogs) {
            outFile.outputStream().use { baseBitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } else {
            fun buffered(bitmap: Bitmap) = ByteArrayOutputStream().use { bytes ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes)
                ImageIO.read(ByteArrayInputStream(bytes.toByteArray()))
            }
            val windows = allNodes().filter { it.config.contains(SemanticsProperties.IsDialog) }.map { dialog ->
                val b = compose.onNode(androidx.compose.ui.test.SemanticsMatcher("dialog") { it.id == dialog.id }, useUnmergedTree = true)
                    .captureToImage().asAndroidBitmap()
                ConformanceCapture.Window(buffered(b), dialog.boundsInWindow.left.toInt(), dialog.boundsInWindow.top.toInt())
                    .also { b.recycle() }
            }
            val composed = ConformanceCapture.composite(buffered(baseBitmap), windows)
            ImageIO.write(composed, "png", outFile)
        }
        compose.mainClock.autoAdvance = true
    }

    private fun setEnglishContent(fontScale: Float = 1f, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.runOnUiThread {
            val baseConfig = Configuration(compose.activity.resources.configuration).apply {
                setLocale(Locale.US)
                this.fontScale = fontScale
            }
            val localizedContext = compose.activity.createConfigurationContext(baseConfig)
            compose.activity.setContent {
                CompositionLocalProvider(
                    LocalDensity provides Density(2f, fontScale),
                    LocalConfiguration provides baseConfig,
                    LocalContext provides localizedContext,
                ) {
                    FineCoachTheme {
                        ConformanceViewport {
                            Box(Modifier.fillMaxSize().background(FcColors.surfacePage)) {
                                content()
                            }
                        }
                    }
                }
            }
        }
    }

    /** A1: Zero unlocalized Chinese residue across semantics tree. */
    private fun assertNoChineseResidue(screen: String) {
        val hits = mutableListOf<String>()
        for (n in allNodes()) {
            val tag = n.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
            val texts = n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
            val editable = n.config.getOrNull(SemanticsProperties.EditableText)?.text
            val descs = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            val stateDesc = n.config.getOrNull(SemanticsProperties.StateDescription)
            val allStrings = texts + listOfNotNull(editable, stateDesc) + descs
            for (s in allStrings) {
                if (cjkRegex.containsMatchIn(s)) {
                    hits += "tag='$tag' text='$s'"
                }
            }
        }
        assertTrue("[$screen] A1 Chinese residue found: ${hits.joinToString("; ")}", hits.isEmpty())
    }

    /** A2: Zero unexpected text overflow, ellipsization, or horizontal clipping. */
    private fun assertNoTextOverflow(screen: String, allowEllipsisTags: Set<String> = emptySet(), allowSingleLineEllipsisTexts: Set<String> = emptySet()) {
        val issues = mutableListOf<String>()
        for (n in allNodes()) {
            if (!n.layoutInfo.isPlaced || !n.layoutInfo.isAttached) continue
            if (n.config.contains(SemanticsProperties.HideFromAccessibility)) continue
            val bounds = n.boundsInRoot
            if (bounds.width <= 0f || bounds.height <= 0f) continue
            val tag = n.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
            val ancestors = generateSequence(n.parent) { it.parent }.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toList()
            if (tag in allowEllipsisTags || ancestors.any { it in allowEllipsisTags }) continue
            val isEditable = n.config.contains(SemanticsProperties.EditableText)
            val layouts = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val textContent = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("\n") { it.text }.orEmpty()
            if (textContent in allowSingleLineEllipsisTexts) continue
            for (layout in layouts) {
                if (isEditable) continue
                val ellipsized = (0 until layout.lineCount).any { layout.isLineEllipsized(it) }
                if (layout.didOverflowWidth || layout.didOverflowHeight || layout.hasVisualOverflow || ellipsized) {
                    issues += "tag='$tag' text='${layout.layoutInput.text.text}' overflowW=${layout.didOverflowWidth} overflowH=${layout.didOverflowHeight} visual=${layout.hasVisualOverflow} ellipsized=$ellipsized width=${bounds.width} layoutW=${layout.size.width}"
                }
            }
            val hasHorizontalScrollAncestor = generateSequence(n.parent) { it.parent }
                .any { it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) }
            if (!hasHorizontalScrollAncestor && !isEditable && layouts.isNotEmpty()) {
                if (bounds.width < n.size.width - 2f) {
                    issues += "tag='$tag' text='$textContent' horizontallyClipped boundsW=${bounds.width} sizeW=${n.size.width}"
                }
            }
        }
        assertTrue("[$screen] A2 Text overflow/clipping: ${issues.joinToString(" | ")}", issues.isEmpty())
    }

    /** A3: Zero illegal overlap between sibling visible text nodes (excluding intentional chart/field overlays). */
    private fun assertNoSiblingTextOverlap(screen: String) {
        val nodes = allNodes().filter {
            it.layoutInfo.isPlaced && it.layoutInfo.isAttached &&
                !it.config.contains(SemanticsProperties.HideFromAccessibility) &&
                it.boundsInRoot.width > 1f && it.boundsInRoot.height > 1f
        }
        val nodeMap = nodes.associateBy { it.id }
        fun isAncestor(ancestorId: Int, child: SemanticsNode): Boolean {
            var cur = child.parent
            while (cur != null) {
                if (cur.id == ancestorId) return true
                cur = cur.parent
            }
            return false
        }
        fun ancestorsTags(n: SemanticsNode): Set<String> =
            generateSequence(n.parent) { it.parent }.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toSet()

        val textLeaves = nodes.filter { n ->
            val hasText = !n.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty() ||
                n.config.getOrNull(SemanticsProperties.EditableText) != null
            val childHasText = n.children.any { ch ->
                !ch.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty() ||
                    ch.config.getOrNull(SemanticsProperties.EditableText) != null
            }
            val tag = n.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
            val anc = ancestorsTags(n)
            hasText && !childHasText &&
                tag != "set-weight-hint" && tag != "set-split" &&
                "trends-chart-block" !in anc &&
                !n.config.contains(SemanticsProperties.EditableText) &&
                nodeMap.containsKey(n.id)
        }
        val overlaps = mutableListOf<String>()
        for (i in textLeaves.indices) {
            for (j in i + 1 until textLeaves.size) {
                val a = textLeaves[i]
                val b = textLeaves[j]
                if (isAncestor(a.id, b) || isAncestor(b.id, a)) continue
                val ra = a.boundsInRoot
                val rb = b.boundsInRoot
                val iw = minOf(ra.right, rb.right) - maxOf(ra.left, rb.left)
                val ih = minOf(ra.bottom, rb.bottom) - maxOf(ra.top, rb.top)
                if (iw > 2f && ih > 2f) {
                    val ta = a.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
                    val tb = b.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
                    val tagA = a.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
                    val tagB = b.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
                    // Ignore placeholder inside empty FcTextField overlapping sibling if same parent Box
                    if (a.parent?.id == b.parent?.id && (ta.isEmpty() || tb.isEmpty())) continue
                    overlaps += "('$ta'[$tagA] $ra) vs ('$tb'[$tagB] $rb) intersect=${iw}x${ih}"
                }
            }
        }
        assertTrue("[$screen] A3 Text overlap: ${overlaps.joinToString(" | ")}", overlaps.isEmpty())
    }

    /** A4: G4 visible + clickable + touch size + full width controls. */
    private fun assertG4Interaction(
        screen: String,
        label: String,
        n: androidx.compose.ui.test.SemanticsNodeInteraction,
        parentTag: String? = null,
        requireTouchHeight: Boolean = true,
    ) {
        val sem = runCatching { n.fetchSemanticsNode() }.getOrNull()
        val ancInfo = sem?.let {
            generateSequence(it.parent) { p -> p.parent }.take(5).joinToString(" -> ") { p ->
                "${p.config.getOrNull(SemanticsProperties.TestTag) ?: ""}:${p.boundsInRoot}"
            }
        }
        val diag = sem?.let { "bounds=${it.boundsInRoot} size=${it.size} placed=${it.layoutInfo.isPlaced} anc=[$ancInfo]" } ?: "missing"
        try {
            n.assertIsDisplayed().assertIsEnabled().assertHasClickAction()
        } catch (e: AssertionError) {
            throw AssertionError("[$screen] A4 '$label' failed ($diag): ${e.message}", e)
        }
        val bounds = n.getUnclippedBoundsInRoot()
        if (requireTouchHeight) {
            assertTrue("[$screen] A4 '$label' touch height ${bounds.height} < 44.dp", bounds.height >= 44.dp)
        } else {
            assertTrue("[$screen] A4 '$label' visible height ${bounds.height} <= 0.dp", bounds.height > 0.dp)
        }
        if (parentTag != null) {
            val parent = node(parentTag).getUnclippedBoundsInRoot()
            assertEquals("[$screen] A4 '$label' width must equal '$parentTag'", parent.width.value, bounds.width.value, 0.5f)
        }
    }

    private fun assertG4Control(screen: String, tag: String, parentTag: String? = null, requireTouchHeight: Boolean = true) =
        assertG4Interaction(screen, tag, node(tag), parentTag, requireTouchHeight)

    /** Explicit geometric & overflow check for hidden-from-accessibility PR badge on FcSetRow. */
    private fun assertSetRecordBadgeGeometry(screen: String, setTag: String) {
        val record = node("$setTag-record")
        record.assertExists()
        val unclipped = record.getUnclippedBoundsInRoot()
        assertTrue("[$screen] PR badge '$setTag-record' width ${unclipped.width} <= 0.dp", unclipped.width > 0.dp)
        assertTrue("[$screen] PR badge '$setTag-record' height ${unclipped.height} <= 0.dp", unclipped.height > 0.dp)
        val recordSem = record.fetchSemanticsNode()
        val rBounds = recordSem.boundsInRoot
        assertTrue("[$screen] PR badge '$setTag-record' clipped horizontally: bounds=$rBounds size=${recordSem.size}",
            rBounds.width >= recordSem.size.width - 1f)
        assertTrue("[$screen] PR badge '$setTag-record' clipped vertically: bounds=$rBounds size=${recordSem.size}",
            rBounds.height >= recordSem.size.height - 1f)
        val rowBounds = node(setTag).fetchSemanticsNode().boundsInRoot
        assertTrue("[$screen] PR badge '$setTag-record' $rBounds outside row $rowBounds",
            rBounds.left >= rowBounds.left - 1f && rBounds.right <= rowBounds.right + 1f &&
                rBounds.top >= rowBounds.top - 1f && rBounds.bottom <= rowBounds.bottom + 1f)

        fun assertNoOverlap(a: Rect, b: Rect, targetLabel: String) {
            val iw = minOf(a.right, b.right) - maxOf(a.left, b.left)
            val ih = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
            assertTrue("[$screen] PR badge '$setTag-record' overlaps $targetLabel ($a vs $b)", !(iw > 1f && ih > 1f))
        }

        val valuesBounds = node("$setTag-values").fetchSemanticsNode().boundsInRoot
        assertNoOverlap(rBounds, valuesBounds, "set values")
        val editBounds = node("$setTag-edit").fetchSemanticsNode().boundsInRoot
        assertNoOverlap(rBounds, editBounds, "edit button")
        val trailingNodes = allNodes().filter { n ->
            if (n.id == recordSem.id) return@filter false
            val isChildOfRow = generateSequence(n.parent) { it.parent }.any {
                it.config.getOrNull(SemanticsProperties.TestTag) == setTag
            }
            val nTag = n.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
            val hasText = !n.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty()
            isChildOfRow && hasText && nTag != "$setTag-values" && nTag != "$setTag-check" &&
                n.boundsInRoot.left >= valuesBounds.right - 1f
        }
        for (trailing in trailingNodes) {
            assertNoOverlap(rBounds, trailing.boundsInRoot, "trailing status '${trailing.config.getOrNull(SemanticsProperties.Text)}'")
        }
    }

    private fun runStandardChecks(
        screen: String,
        allowEllipsisTags: Set<String> = emptySet(),
        allowSingleLineEllipsisTexts: Set<String> = emptySet(),
        fullWidthControls: List<Pair<String, String?>> = emptyList(),
        compactControls: List<String> = emptyList(),
    ) {
        assertNoChineseResidue(screen)
        assertNoTextOverflow(screen, allowEllipsisTags, allowSingleLineEllipsisTexts)
        assertNoSiblingTextOverlap(screen)
        for ((tag, parentTag) in fullWidthControls) {
            assertG4Control(screen, tag, parentTag, requireTouchHeight = true)
        }
        for (tag in compactControls) {
            assertG4Control(screen, tag, parentTag = null, requireTouchHeight = false)
        }
    }

    // ---- Screen Fixtures ----

    private fun createTodayFixture(): Triple<TodayUiState, AppointmentListState, InsightBoardState> {
        val date = LocalDate.of(2025, 8, 31)
        val room = T008Fixture().also { closeables += AutoCloseable { it.close() } }
        val zone = ZoneId.of("America/New_York")
        val students = StudentUseCases(StudentRepository(room.db, room.clock), room.clock, room.ids)
        lateinit var generation: UUID
        lateinit var sessions: SessionRepository
        room.test {
            generation = room.generation
            sessions = room.sessions
            listOf("Alex Rivera", "Jordan Kim", "Sam Patel", "Casey Morgan").forEachIndexed { i, name ->
                room.student(i + 1)
                room.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ? WHERE id = ?", arrayOf(name, room.studentID(i + 1).value))
            }
        }
        val appointmentsRepo = AppointmentRepository(room.db, room.clock, room.ids, generation, sessions, zone)
        val appointments = AppointmentUseCases(appointmentsRepo)
        val list = AppointmentListState(appointments, students, room.clock, zone)
        val training = TodayUiState(sessions, students, room.clock, zone)
        lateinit var board: InsightBoardState
        room.test {
            room.time = date.atTime(12, 0).atZone(zone).toInstant()
            room.time = room.time.minusSeconds(32 * 60)
            room.ok(sessions.startOrOpen(StartOrOpenSessionCommand(room.studentID(1), setOf(BodyPart.thighs, BodyPart.glutes), room.time)))
            room.time = room.time.plusSeconds(32 * 60)
            suspend fun add(n: Int, time: String, focus: Set<BodyPart> = emptySet()): Appointment =
                room.ok(appointments.createSingle(Appointment(UUID.randomUUID(), room.studentID(n), date = date,
                    startTime = LocalTime.parse(time), trainingFocus = focus, reminderEnabled = false,
                    createdAtUTC = room.time, updatedAtUTC = room.time), overrideConflict = true)).single()
            add(2, "15:00", setOf(BodyPart.thighs))
            add(3, "17:30", setOf(BodyPart.chest))
            add(4, "19:00", setOf(BodyPart.back))
            val canceled = add(1, "08:00")
            room.ok(appointments.cancel(canceled.id))
            val folder = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "en-today-${UUID.randomUUID()}").apply { mkdirs() }
            val store = InsightLocalStateStore(folder)
            store.markFirstNudgePlayed()
            board = InsightBoardState(InsightUseCases(StudentRepository(room.db, room.clock), ProgressUseCases(HistoryRepository(room.db, room.clock, generation, zone), sessions),
                appointmentsRepo, CreditUseCases(com.ignacioli.finecoach.storage.repository.CoursePackageRepository(room.db, room.clock, room.ids, zone), room.clock, room.ids, zone),
                { ApplicationResult.Success(emptySet()) }, store::activeKeys, store::snooze, store::unsnooze, store::firstNudgePlayed, store::markFirstNudgePlayed),
                students, { room.exercises.listCatalog() }, room.clock, zone)
            board.load()
        }
        return Triple(training, list, board)
    }

    private fun renderToday(fontScale: Float, screenshotName: String, screenLabel: String) {
        val (training, list, board) = createTodayFixture()
        setEnglishContent(fontScale) {
            TodayS2Screen(training, list, {}, {}, {}, {}, insights = board)
        }
        compose.waitUntil(15_000) { exists("today-date") && list.loaded && training.activeEntries.isNotEmpty() }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            screenLabel,
            fullWidthControls = listOf(
                "today-add" to null,
                "today-calendar" to null,
                "today-settings" to null,
                "hero-${training.activeEntries.first().sessionID.value}" to "platform-content",
            ),
        )
        captureScreen(screenshotName)
    }

    @Test
    fun todayScreen() = renderToday(1f, "01-today-1.0x.png", "Today 1.0x")

    @Test
    fun todayLargeFont() = renderToday(1.3f, "02-today-1.3x.png", "Today 1.3x")

    private fun renderActiveSession(fontScale: Float, screenshotName: String, screenLabel: String) {
        val room = T008Fixture().also { closeables += AutoCloseable { it.close() } }
        lateinit var state: ActiveSessionUiState
        lateinit var exercises: ExerciseUiState
        lateinit var templates: TemplateUiState
        var sessionID: SessionID? = null
        var ex1ID: SessionExerciseID? = null
        var ex2ID: SessionExerciseID? = null
        var set1ID: TrainingSetID? = null
        var set2ID: TrainingSetID? = null
        room.test {
            room.student(1)
            room.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ? WHERE id = ?", arrayOf("Alex Rivera", room.studentID(1).value))
            room.exercises.prepareCatalog()
            val catalog = room.ok(room.exercises.listCatalog())
            val incline = catalog.single { it.canonicalName == "杠铃上斜卧推" }
            val row = catalog.single { it.exerciseID.value == "d8ec22e5-8575-483f-bd66-5203fd4bfe84" }
            // Seed a prior completed session so "Last" reference and "PR" badge both appear naturally
            val prevAt = room.now.minusSeconds(3 * 86400)
            room.time = prevAt
            val prevSession = room.ok(room.sessions.startOrOpen(StartOrOpenSessionCommand(room.studentID(1), setOf(BodyPart.chest), prevAt)))
            val prevEx1ID = room.ids.newSessionExerciseID()
            val prevEx2ID = room.ids.newSessionExerciseID()
            val prevS1 = TrainingSet.makeDraft(room.ids.newTrainingSetID(), prevEx1ID, 0u,
                TrainingSetInput(RecordMode.weightReps, weightValue = "90", repetitionCount = "8", unit = MeasurementUnit.kilograms), prevAt).confirmed(prevAt)
            val prevS2 = TrainingSet.makeDraft(room.ids.newTrainingSetID(), prevEx2ID, 0u,
                TrainingSetInput(RecordMode.weightReps, weightValue = "24", repetitionCount = "10", unit = MeasurementUnit.kilograms), prevAt).confirmed(prevAt)
            val prevSaved = room.ok(room.sessions.saveContent(SaveSessionContentCommand(prevSession.sessionID, prevSession.revision, emptyList(), listOf(
                SessionExercise(prevEx1ID, prevSession.sessionID, 0u, ExerciseSourceKind.builtIn, incline.exerciseID, NormalizedName.parse("Barbell Incline Bench Press"), RecordMode.weightReps, null, null, listOf(prevS1)).toRecord(),
                SessionExercise(prevEx2ID, prevSession.sessionID, 1u, ExerciseSourceKind.builtIn, row.exerciseID, NormalizedName.parse("Single-Arm Supported Dumbbell Row"), RecordMode.weightReps, null, null, listOf(prevS2)).toRecord(),
            ))))
            val gen = room.generation
            val historyRepo = HistoryRepository(room.db, room.clock, gen, ZoneOffset.UTC)
            val credits = CreditUseCases(com.ignacioli.finecoach.storage.repository.CoursePackageRepository(room.db, room.clock, room.ids, ZoneOffset.UTC), room.clock, room.ids, ZoneOffset.UTC)
            val finisher = FinishSessionUseCases(room.sessions, room.useCases, credits, historyRepo, room.clock, ZoneOffset.UTC)
            room.ok(finisher.finish(prevSession.sessionID, prevSaved.session.revision))

            room.time = room.now.minusSeconds(1920)
            val started = room.ok(room.sessions.startOrOpen(StartOrOpenSessionCommand(room.studentID(1), setOf(BodyPart.chest, BodyPart.shoulders, BodyPart.arms), room.time)))
            val sid = started.sessionID
            sessionID = sid
            val e1 = room.ids.newSessionExerciseID().also { ex1ID = it }
            val s1 = room.ids.newTrainingSetID().also { set1ID = it }
            val s2 = room.ids.newTrainingSetID().also { set2ID = it }
            val ex1 = SessionExercise(e1, sid, 0u, ExerciseSourceKind.builtIn, incline.exerciseID,
                NormalizedName.parse("杠铃上斜卧推"), RecordMode.weightReps, null, null,
                listOf(
                    TrainingSet.makeDraft(s1, e1, 0u, TrainingSetInput(RecordMode.weightReps, weightValue = "102.5", repetitionCount = "8", unit = MeasurementUnit.kilograms), room.time).confirmed(room.time),
                    TrainingSet.makeDraft(s2, e1, 1u, TrainingSetInput(RecordMode.weightReps, weightValue = "105", repetitionCount = "6", unit = MeasurementUnit.kilograms), room.time),
                )).toRecord()
            val e2 = room.ids.newSessionExerciseID().also { ex2ID = it }
            val ex2 = SessionExercise(e2, sid, 1u, ExerciseSourceKind.builtIn, row.exerciseID,
                NormalizedName.parse("Single-Arm Supported Dumbbell Row"), RecordMode.weightReps, null, null, emptyList()).toRecord()
            room.ok(room.sessions.saveContent(SaveSessionContentCommand(sid, started.revision, emptyList(), listOf(ex1, ex2))))
            room.time = room.now
            val useCases = ExerciseUseCases(room.exercises, room.clock, room.ids)
            exercises = ExerciseUiState(useCases, room.exercises)
            templates = TemplateUiState(room.templateUseCases, room.clock, room.ids)
            state = ActiveSessionUiState(room.useCases, room.clock, room.ids, room.sessions, historyRepo, useCases)
        }
        val sid = checkNotNull(sessionID)
        val e1 = checkNotNull(ex1ID)
        val s1 = checkNotNull(set1ID)
        val s2 = checkNotNull(set2ID)
        setEnglishContent(fontScale) {
            ActiveSessionScreen(state, sid, exercises, templates, {}, {},
                students = StudentRepository(room.db, room.clock))
        }
        compose.waitUntil(15_000) { exists("session-add-exercise") && exists("session-exercise-${e1.value}") && !state.busy }
        compose.runOnIdle {
            simulateConformanceStatusBar(compose.activity)
        }
        compose.waitForIdle()
        // Open SetEditor for first exercise
        node("session-exercise-${e1.value}").performClick()
        compose.waitUntil(5_000) { exists("set-save") }
        compose.waitForIdle()
        runStandardChecks(
            screenLabel,
            fullWidthControls = listOf(
                "session-set-${s2.value}-confirm" to null,
                "session-finish" to "platform-content",
            ),
        )
        assertSetRecordBadgeGeometry(screenLabel, "session-set-${s1.value}")
        captureScreen(screenshotName)
        runCatching { node("set-save").performScrollTo() }
        compose.waitForIdle()
        assertG4Control(screenLabel, "set-save", "set-editor-actions")
    }

    @Test
    fun activeSessionScreen() = renderActiveSession(1f, "03-active-session-1.0x.png", "ActiveSession 1.0x")

    @Test
    fun activeSessionLargeFont() = renderActiveSession(1.3f, "04-active-session-1.3x.png", "ActiveSession 1.3x")

    @Test
    fun activeSessionMaxFont() = renderActiveSession(2.0f, "05-active-session-2.0x.png", "ActiveSession 2.0x")

    @Test
    fun exerciseLibraryScreen() {
        val room = T008Fixture().also { closeables += AutoCloseable { it.close() } }
        lateinit var state: ExerciseUiState
        room.test {
            room.exercises.prepareCatalog()
            val useCases = ExerciseUseCases(room.exercises, room.clock, room.ids)
            state = ExerciseUiState(useCases, room.exercises)
            state.reload("")
        }
        setEnglishContent { ExerciseLibraryScreen(state, {}) }
        compose.waitUntil(15_000) { exists("exercise-library-muscle-胸") }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        node("exercise-library-muscle-胸").performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(15_000) { exists("exercise-library-section-胸") }
        compose.waitForIdle()
        runStandardChecks(
            "ExerciseLibrary",
            fullWidthControls = listOf(
                "exercise-library-filter" to null,
            ),
            compactControls = listOf("exercise-library-trailing"),
        )
        captureScreen("06-exercise-library.png")
    }

    @Test
    fun addExercisePickerScreen() {
        val room = T008Fixture().also { closeables += AutoCloseable { it.close() } }
        lateinit var state: ExerciseUiState
        room.test {
            room.student(1)
            room.exercises.prepareCatalog()
            val useCases = ExerciseUseCases(room.exercises, room.clock, room.ids)
            state = ExerciseUiState(useCases, room.exercises)
            state.reload("", studentID = room.studentID(1), recentEnabled = true)
        }
        setEnglishContent {
            ExercisePicker(
                state = state,
                onSelect = { ApplicationResult.Success(Unit) },
                studentID = room.studentID(1),
                onTemplate = {},
                onDismiss = {},
            )
        }
        compose.waitUntil(15_000) { exists("exercise-picker-search-row") && state.entries.isNotEmpty() }
        node("exercise-picker-muscle-胸").performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.waitUntil(15_000) { exists("exercise-picker-section-胸") }
        compose.waitForIdle()
        runStandardChecks(
            "ExercisePicker",
            fullWidthControls = listOf(
                "exercise-picker-filter" to null,
            ),
            compactControls = listOf(
                "session-add-library",
                "session-apply-template",
            ),
        )
        captureScreen("07-exercise-picker.png", includeDialogs = true)
    }

    @Test
    fun customExerciseEditorScreen() {
        val room = T008Fixture().also { closeables += AutoCloseable { it.close() } }
        lateinit var state: ExerciseUiState
        room.test {
            room.exercises.prepareCatalog()
            val useCases = ExerciseUseCases(room.exercises, room.clock, room.ids)
            state = ExerciseUiState(useCases, room.exercises)
        }
        setEnglishContent { CustomExerciseEditor(state, null, {}) }
        compose.waitUntil(15_000) { exists("exercise-save") }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            "CustomExerciseEditor",
            fullWidthControls = listOf(
                "exercise-save" to "exercise-editor-content",
                "exercise-editor-cancel" to "exercise-editor-content",
            ),
        )
        captureScreen("08-custom-exercise-editor.png")
    }

    @Test
    fun studentListScreen() {
        val room = T008Fixture().also { closeables += AutoCloseable { it.close() } }
        lateinit var state: StudentListViewModel
        room.test {
            val students = StudentUseCases(StudentRepository(room.db, room.clock), room.clock, room.ids)
            val zone = ZoneId.of("America/New_York")
            val credits = CreditUseCases(com.ignacioli.finecoach.storage.repository.CoursePackageRepository(room.db, room.clock, room.ids, zone), room.clock, room.ids, zone)
            val active = listOf("Alex Rivera", "Jordan Kim", "Sam Patel").map { name ->
                room.ok(students.create(StudentDraft(name, StudentSex.undisclosed)))
            }
            room.ok(credits.createActivePackage(active[0].studentID, "Standard Package", 12))
            room.ok(credits.createActivePackage(active[2].studentID, "Strength Package", 8))
            room.ok(students.archive(room.ok(students.create(StudentDraft("Archived One", StudentSex.undisclosed))).studentID))
            room.time = room.now.minusSeconds(32 * 60)
            room.ok(room.sessions.startOrOpen(StartOrOpenSessionCommand(active[0].studentID, nowUTC = room.time)))
            room.time = room.now
            state = StudentListViewModel(students, sessionRepository = room.sessions, creditUseCases = credits, clock = room.clock, zoneId = zone)
            state.reload()
        }
        setEnglishContent {
            StudentListScreen(state, {}, showRootSwitch = true, autoLoad = false)
        }
        compose.waitUntil(15_000) { exists(StudentTestTags.STUDENT_LIST_ADD) }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            "StudentList",
            fullWidthControls = listOf(
                StudentTestTags.STUDENT_LIST_ADD to "platform-content",
                StudentTestTags.STUDENT_LIST_IN_PROGRESS to "platform-content",
                StudentTestTags.STUDENT_LIST_ARCHIVED to "platform-content",
            ),
        )
        captureScreen("09-student-list.png")
    }

    private fun renderStudentDetail(fontScale: Float, screenshotName: String, screenLabel: String) {
        val room = T009Fixture().also { closeables += AutoCloseable { it.close() } }
        val zone = ZoneId.of("America/New_York")
        lateinit var state: StudentDetailViewModel
        lateinit var board: InsightBoardState
        room.test {
            room.now = Instant.parse("2025-08-30T04:00:00Z")
            val students = StudentUseCases(StudentRepository(room.db, room.clock), room.clock, room.ids)
            val student = room.ok(students.create(StudentDraft("Alex Rivera", StudentSex.male, trainingGoal = "Muscle Gain", injuryNotes = "Old left knee strain; avoid deep jumping squats")))
            val exercises = ExerciseRepository(room.db, ExerciseCatalogLoader(ApplicationProvider.getApplicationContext<Context>().assets), room.clock)
            exercises.prepareCatalog()
            val catalog = (exercises.listCatalog() as ApplicationResult.Success).value
            val squat = catalog.single { it.canonicalName == "杠铃深蹲" }.exerciseID
            val press = catalog.single { it.canonicalName == "哑铃肩上推举" }.exerciseID
            val generation = UUID.fromString(room.db.storeMetadataDao().find(FineCoachDatabaseFactory.GENERATION_KEY)!!.value)
            suspend fun session(day: LocalDate, squatWeight: String, squatReps: String, pressWeight: String) {
                val at = day.atTime(12, 0).atZone(zone).toInstant()
                room.now = at
                val opened = room.ok(room.sessions.startOrOpen(StartOrOpenSessionCommand(student.studentID, nowUTC = at)))
                fun row(index: Int, source: StableExerciseID, name: String, weight: String, reps: String): SessionExerciseRecord {
                    val exerciseID = room.ids.newSessionExerciseID()
                    val set = TrainingSet.makeDraft(room.ids.newTrainingSetID(), exerciseID, 0u, TrainingSetInput(RecordMode.weightReps,
                        weightValue = weight, repetitionCount = reps, unit = MeasurementUnit.kilograms), at).confirmed(at)
                    return SessionExercise(exerciseID, opened.sessionID, index.toUInt(), ExerciseSourceKind.builtIn, source,
                        NormalizedName.parse(name), RecordMode.weightReps, null, null, listOf(set)).toRecord()
                }
                val saved = room.ok(room.sessions.saveContent(SaveSessionContentCommand(opened.sessionID, opened.revision, emptyList(),
                    listOf(row(0, squat, "杠铃深蹲", squatWeight, squatReps), row(1, press, "哑铃肩上推举", pressWeight, "8")))))
                room.finish(saved)
            }
            session(LocalDate.of(2025, 8, 30), "102.5", "1", "22.5")
            for (day in listOf(LocalDate.of(2025, 9, 7), LocalDate.of(2025, 9, 15), LocalDate.of(2025, 9, 23))) session(day, "90", "4", "20")
            room.now = Instant.parse("2025-09-25T07:00:00Z")
            val started = room.ok(room.sessions.startOrOpen(StartOrOpenSessionCommand(student.studentID, setOf(BodyPart.thighs, BodyPart.glutes), room.now)))
            val exerciseID = room.ids.newSessionExerciseID()
            val sets = (0 until 12).map { index ->
                TrainingSet.makeDraft(room.ids.newTrainingSetID(), exerciseID, index.toUInt(), TrainingSetInput(RecordMode.weightReps,
                    weightValue = "20", repetitionCount = "10", unit = MeasurementUnit.kilograms), room.now).confirmed(room.now)
            }
            val content = room.ok(room.sessions.saveContent(SaveSessionContentCommand(started.sessionID, started.revision, emptyList(),
                listOf(SessionExercise(exerciseID, started.sessionID, 0u, ExerciseSourceKind.sessionOnly, null, NormalizedName.parse("Leg Extension Conditioning"),
                    RecordMode.weightReps, null, null, sets).toRecord()))))
            room.finish(content)
            room.now = Instant.parse("2025-09-26T02:00:00Z")
            val pkg = (room.ok(room.credits.createActivePackage(student.studentID, "20-Session Package", 20, endDate = LocalDate.of(2025, 12, 31))) as SaveCoursePackageResult.Saved).record
            room.ok(room.credits.recordManualCorrection(pkg.coursePackageID, CreditDirection.debit, 12, "Previous credits"))
            val appointments = AppointmentUseCases(AppointmentRepository(room.db, room.clock, room.ids, generation, room.sessions, zone))
            room.ok(appointments.createSingle(Appointment(UUID.randomUUID(), student.studentID, date = LocalDate.of(2025, 9, 27),
                startTime = LocalTime.of(15, 0), trainingFocus = setOf(BodyPart.thighs, BodyPart.glutes), reminderEnabled = false,
                createdAtUTC = room.now, updatedAtUTC = room.now), overrideConflict = true))
            state = StudentDetailViewModel(student.studentID, students, room.sessions, room.credits, room.history, room.clock, zone, appointments)
            state.reload()
            val folder = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "en-detail-${UUID.randomUUID()}").apply { mkdirs() }
            val store = InsightLocalStateStore(folder)
            store.markFirstNudgePlayed()
            board = InsightBoardState(InsightUseCases(StudentRepository(room.db, room.clock), ProgressUseCases(room.history, room.sessions),
                AppointmentRepository(room.db, room.clock, room.ids, generation, room.sessions, zone), room.credits,
                { ApplicationResult.Success(emptySet()) }, store::activeKeys, store::snooze, store::unsnooze, store::firstNudgePlayed, store::markFirstNudgePlayed),
                students, { exercises.listCatalog() }, room.clock, zone)
            board.load()
        }
        setEnglishContent(fontScale) {
            StudentDetailScreen(state, {}, {}, autoLoad = false, insights = board)
        }
        compose.waitUntil(15_000) { exists("studentDetail.startTraining") && exists("studentDetail.insights") }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            screenLabel,
            fullWidthControls = listOf(
                "studentDetail.startTraining" to "platform-content",
            ),
        )
        captureScreen(screenshotName)
    }

    @Test
    fun studentDetailScreen() = renderStudentDetail(1f, "10-student-detail-1.0x.png", "StudentDetail 1.0x")

    @Test
    fun studentDetailLargeFont() = renderStudentDetail(1.3f, "11-student-detail-1.3x.png", "StudentDetail 1.3x")

    @Test
    fun historyDetailScreen() {
        val room = T009Fixture().also { closeables += AutoCloseable { it.close() } }
        val zone = ZoneId.of("America/New_York")
        var sessionID: SessionID? = null
        lateinit var state: HistoryUiState
        lateinit var templates: HistoryTemplateState
        room.test {
            val completedAt = LocalDate.of(2025, 9, 25).atTime(12, 0).atZone(zone).toInstant()
            room.now = completedAt.minusSeconds(58 * 60)
            room.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ?", arrayOf("Alex Rivera"))
            room.coursePackage()
            val started = room.ok(room.sessions.startOrOpen(StartOrOpenSessionCommand(room.studentID, setOf(BodyPart.thighs, BodyPart.glutes), room.now)))
            val sid = started.sessionID
            sessionID = sid
            val context = ApplicationProvider.getApplicationContext<Context>()
            val repository = ExerciseRepository(room.db, ExerciseCatalogLoader(context.assets), room.clock)
            repository.prepareCatalog()
            val catalog = room.ok(repository.listCatalog())
            val specs = listOf(
                "杠铃深蹲" to listOf("60" to "12", "80" to "10", "90" to "8", "90" to "8"),
                "腿屈伸" to listOf("35" to "15", "40" to "12", "40" to "12"),
                "器械髋外展" to listOf("45" to "15", "50" to "15", "50" to "12"),
                "哑铃箭步蹲" to listOf("12" to "10", "12" to "10"),
            )
            val exercises = specs.mapIndexed { order, (name, values) ->
                val source = catalog.single { it.canonicalName == name }
                val id = room.ids.newSessionExerciseID()
                SessionExercise(id, sid, order.toUInt(), ExerciseSourceKind.builtIn, source.exerciseID,
                    NormalizedName.parse(name), RecordMode.weightReps, null, null,
                    values.mapIndexed { index, (w, r) ->
                        TrainingSet.makeDraft(room.ids.newTrainingSetID(), id, index.toUInt(),
                            TrainingSetInput(RecordMode.weightReps, weightValue = w, repetitionCount = r, unit = MeasurementUnit.kilograms), room.now).confirmed(room.now)
                    }).toRecord()
            }
            val saved = room.ok(room.sessions.saveContent(SaveSessionContentCommand(sid, started.revision, emptyList(), exercises)))
            room.now = completedAt
            room.ok(room.finisher.finish(sid, saved.session.revision))
            state = HistoryUiState(room.historyCases, room.studentID, StudentUseCases(StudentRepository(room.db, room.clock), room.clock, room.ids), exercises = repository)
            val gen = UUID.fromString(room.db.storeMetadataDao().find(FineCoachDatabaseFactory.GENERATION_KEY)!!.value)
            templates = HistoryTemplateState(TemplateUseCases(TemplateRepository(room.db, room.clock, room.ids, gen), room.clock), room.clock, room.ids)
        }
        setEnglishContent {
            HistoryDetailScreen(state, checkNotNull(sessionID), zone, {}, templates)
        }
        compose.waitUntil(15_000) { exists("history-save-template") && state.studentName == "Alex Rivera" && !state.busy }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            "HistoryDetail",
            fullWidthControls = listOf(
                "history-edit-focus-entry" to "history-actions",
                "history-save-template" to "history-actions",
            ),
        )
        captureScreen("12-history-detail.png")
    }

    private fun renderTrends(fontScale: Float, screenshotName: String, screenLabel: String) {
        val f = T009Fixture().also { closeables += AutoCloseable { it.close() } }
        val zone = ZoneId.of("America/New_York")
        lateinit var state: TrendsState
        f.test {
            f.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ?", arrayOf("Alex Rivera"))
            val repo = ExerciseRepository(f.db, ExerciseCatalogLoader(ApplicationProvider.getApplicationContext<Context>().assets), f.clock)
            repo.prepareCatalog()
            val catalog = f.ok(repo.listCatalog())
            fun id(name: String) = catalog.single { it.canonicalName == name }.exerciseID
            val squat = id("杠铃深蹲")
            val bench = id("杠铃平板卧推")
            suspend fun session(day: LocalDate, w: String, r: String) {
                val at = day.atTime(12, 0).atZone(zone).toInstant()
                f.now = at
                val opened = f.ok(f.sessions.startOrOpen(StartOrOpenSessionCommand(f.studentID, nowUTC = at)))
                val ex1 = f.ids.newSessionExerciseID()
                val s1 = TrainingSet.makeDraft(f.ids.newTrainingSetID(), ex1, 0u, TrainingSetInput(RecordMode.weightReps, weightValue = w, repetitionCount = r, unit = MeasurementUnit.kilograms), at).confirmed(at)
                val ex2 = f.ids.newSessionExerciseID()
                val s2 = TrainingSet.makeDraft(f.ids.newTrainingSetID(), ex2, 0u, TrainingSetInput(RecordMode.weightReps, weightValue = "70", repetitionCount = "6", unit = MeasurementUnit.kilograms), at).confirmed(at)
                val rows = listOf(
                    SessionExercise(ex1, opened.sessionID, 0u, ExerciseSourceKind.builtIn, squat, NormalizedName.parse("杠铃深蹲"), RecordMode.weightReps, null, null, listOf(s1)).toRecord(),
                    SessionExercise(ex2, opened.sessionID, 1u, ExerciseSourceKind.builtIn, bench, NormalizedName.parse("杠铃平板卧推"), RecordMode.weightReps, null, null, listOf(s2)).toRecord(),
                )
                f.finish(f.ok(f.sessions.saveContent(SaveSessionContentCommand(opened.sessionID, opened.revision, emptyList(), rows))))
            }
            session(LocalDate.of(2025, 8, 7), "60", "7")
            session(LocalDate.of(2025, 8, 15), "70", "6")
            session(LocalDate.of(2025, 9, 2), "80", "6")
            session(LocalDate.of(2025, 9, 25), "90", "4")
            state = TrendsState(f.studentID, ProgressUseCases(f.history, f.sessions), zone, repo)
            state.load()
        }
        val metric = state.content!!.metrics.indexOf(TrendMetric.estimatedOneRepMax)
        state.selectMetric(metric)
        setEnglishContent(fontScale) { TrendsScreen(state) {} }
        compose.waitUntil(15_000) { exists("trends-caption") && exists("trends-best-0") }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            screenLabel,
            fullWidthControls = listOf(
                "trends-exercise" to "trends-root",
            ),
            compactControls = listOf(
                "trends-metric-0",
                "trends-metric-1",
                "trends-metric-2",
                "trends-metric-3",
            ),
        )
        captureScreen(screenshotName)
    }

    @Test
    fun trendsScreen() = renderTrends(1f, "13-trends-1.0x.png", "Trends 1.0x")

    @Test
    fun trendsLargeFont() = renderTrends(1.3f, "14-trends-1.3x.png", "Trends 1.3x")

    @Test
    fun calendarScreen() {
        val room = T008Fixture().also { closeables += AutoCloseable { it.close() } }
        val zone = ZoneId.of("America/New_York")
        val date = LocalDate.of(2025, 9, 1)
        val students = StudentUseCases(StudentRepository(room.db, room.clock), room.clock, room.ids)
        lateinit var generation: UUID
        lateinit var sessions: SessionRepository
        room.test {
            generation = room.generation
            sessions = room.sessions
            listOf("Alex Rivera", "Jordan Kim").forEachIndexed { i, name ->
                room.student(i + 1)
                room.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ? WHERE id = ?", arrayOf(name, room.studentID(i + 1).value))
            }
            room.time = date.atTime(10, 0).atZone(zone).toInstant()
        }
        val appointments = AppointmentUseCases(AppointmentRepository(room.db, room.clock, room.ids, generation, sessions, zone))
        val list = AppointmentListState(appointments, students, room.clock, zone)
        room.test {
            room.ok(appointments.createSingle(Appointment(UUID.randomUUID(), room.studentID(1), date = date, startTime = LocalTime.of(15, 0), trainingFocus = setOf(BodyPart.thighs, BodyPart.glutes), reminderEnabled = false, createdAtUTC = room.time, updatedAtUTC = room.time), overrideConflict = true))
            room.ok(appointments.createSingle(Appointment(UUID.randomUUID(), room.studentID(2), date = date, startTime = LocalTime.of(17, 30), trainingFocus = setOf(BodyPart.chest), reminderEnabled = false, createdAtUTC = room.time, updatedAtUTC = room.time), overrideConflict = true))
        }
        val state = CalendarUiState(list, date)
        setEnglishContent { CalendarScreen(state, {}, {}, {}) }
        compose.waitUntil(15_000) { compose.waitForIdle(); list.loaded }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            "Calendar",
            fullWidthControls = listOf(
                "calendar-add" to "platform-content",
                "calendar-previous" to null,
                "calendar-next" to null,
            ),
        )
        captureScreen("15-calendar.png")
    }

    @Test
    fun appointmentEditorScreen() {
        val room = T008Fixture().also { closeables += AutoCloseable { it.close() } }
        val zone = ZoneId.of("America/New_York")
        val date = LocalDate.of(2025, 9, 27)
        val students = StudentUseCases(StudentRepository(room.db, room.clock), room.clock, room.ids)
        lateinit var generation: UUID
        lateinit var sessions: SessionRepository
        room.test {
            generation = room.generation
            sessions = room.sessions
            room.student(1)
            room.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ? WHERE id = ?", arrayOf("Jordan Kim", room.studentID(1).value))
        }
        val appointments = AppointmentUseCases(AppointmentRepository(room.db, room.clock, room.ids, generation, sessions, zone))
        val state = AppointmentEditorState(appointments, students, room.clock, zone, date).apply {
            studentID = room.studentID(1)
            time = LocalTime.of(15, 0)
            interval = RecurrenceInterval.everyTwoDays
            endDate = LocalDate.of(2025, 10, 30)
            focus = setOf(BodyPart.thighs, BodyPart.glutes)
        }
        setEnglishContent { AppointmentEditorScreen(state, {}, {}) }
        compose.waitUntil(15_000) { compose.waitForIdle(); state.loaded }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            "AppointmentEditor",
            fullWidthControls = listOf(
                "appointment-save" to "platform-content",
            ),
        )
        captureScreen("16-appointment-editor.png")
    }

    @Test
    fun backupScreen() {
        val state = BackupState(
            object : BackupFiles {
                override suspend fun create(name: String, content: ByteArray) = false
                override suspend fun open() = byteArrayOf(70, 67, 66, 75)
            },
            object : BackupOperations {
                override suspend fun export(password: String) = byteArrayOf()
                override suspend fun restore(content: ByteArray, password: String) {
                    throw FcbkException(FcbkError.AUTHENTICATION_FAILED)
                }
            },
        )
        setEnglishContent { BackupScreen(state, {}) }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks("Backup")
        captureScreen("17-backup.png")
        val primaryButtons = compose.onAllNodesWithTag("conformance:Primary button", useUnmergedTree = true)
        assertEquals("[Backup] expected export and restore primary buttons", 2, primaryButtons.fetchSemanticsNodes().size)
        val exportButton = primaryButtons[0]
        exportButton.performScrollTo()
        compose.waitForIdle()
        assertG4Interaction("Backup", "backup-export", exportButton, parentTag = "backup-content")
        val pickFileButton = node("conformance:Secondary button")
        pickFileButton.performScrollTo()
        compose.waitForIdle()
        assertG4Interaction("Backup", "backup-pick-file", pickFileButton, parentTag = "backup-content")
        val restoreButton = primaryButtons[1]
        restoreButton.performScrollTo()
        compose.waitForIdle()
        assertG4Interaction("Backup", "backup-restore", restoreButton, parentTag = "backup-content")
    }

    @Test
    fun shareReportPreviewScreen() {
        val zone = ZoneId.of("America/New_York")
        val at = Instant.parse("2025-09-25T15:00:00Z")
        fun uuid(key: String) = UUID.nameUUIDFromBytes(key.toByteArray()).toString()
        val student = StudentID.parse(uuid("en-student"))
        val catalog = ExerciseCatalogLoader(ApplicationProvider.getApplicationContext<Context>().assets).load(at)
        val specs = listOf("杠铃深蹲", "腿屈伸", "器械髋外展", "哑铃箭步蹲")
        val sources = specs.map { n -> catalog.records.single { it.canonicalName == n }.exerciseID }
        val weights = listOf(listOf("60" to "12", "80" to "10", "90" to "8"), listOf("35" to "15", "40" to "12"), listOf("45" to "15", "50" to "15"), listOf("12" to "10", "12" to "10"))
        fun session(number: Int, date: Instant, current: Boolean): CompletedSession {
            val sid = SessionID.parse(uuid("en-session-$number"))
            val exercises = specs.mapIndexed { i, name ->
                val eid = SessionExerciseID.parse(uuid("en-ex-$number-$i"))
                val enName = catalog.metadata[sources[i]]?.englishName?.ifBlank { name } ?: name
                val values = if (current) weights[i] else listOf("50" to "8")
                val sets = values.mapIndexed { n, (w, r) ->
                    TrainingSet.makeDraft(TrainingSetID.parse(uuid("en-set-$number-$i-$n")), eid, n.toUInt(),
                        TrainingSetInput(RecordMode.weightReps, weightValue = w, repetitionCount = r, unit = MeasurementUnit.kilograms), date).confirmed(date)
                }
                SessionExercise(eid, sid, i.toUInt(), ExerciseSourceKind.builtIn, sources[i], NormalizedName.parse(enName), RecordMode.weightReps, null, sets = sets)
            }
            return CompletedSession(sid, student, NormalizedName.parse("Alex Rivera"), date.minusSeconds(3480), date, setOf(BodyPart.thighs, BodyPart.glutes),
                SessionNotes(null, null, emptyMap()), exercises,
                SessionStatistics(exercises.sumOf { it.sets.size }, DecimalValue.parse("3480"),
                    exercises.flatMap { it.sets }.mapNotNull { it.ordinaryVolumeContribution() }.fold(DecimalValue.ZERO) { a, b -> a.adding(b) }), 1uL)
        }
        val completed = session(25, at, true)
        val history = (0 until 24).map { i -> session(i, at.minusSeconds((i + 1L) * 3 * 86400), false) }
        val gains = SessionGains.evaluate(completed, history, zone)
        val dto = ShareReportPolicy.makeDTO(completed, ShareReportSelection(gains = true), gains, catalog.metadata, Locale.US)
        setEnglishContent { ShareReportPreviewScreen(dto, zone, {}, {}, {}) }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            "ShareReportPreview",
            fullWidthControls = listOf(
                "share-done" to "share-done-container",
            ),
        )
        captureScreen("18-share-preview.png")
    }

    @Test
    fun viewerHomeScreen() {
        val snapshotAt = Instant.parse("2026-09-25T10:30:00Z")
        val zone = ZoneId.of("America/New_York")
        val catalogSquat = ArchiveCatalog(listOf("大腿"), listOf("臀", "核心"), "杠铃", "wger.de", "CC-BY-SA-3.0", "CC-BY-SA-3.0")
        val sessions = (0 until 12).map { index ->
            val day = LocalDate.of(2026, 9, 25).minusDays((index * 3).toLong())
            ArchiveSession(
                completedAtUTC = snapshotAt.minusSeconds(index * 3L * 86400L + 3600L),
                localDate = day.toString(),
                durationMinutes = 52,
                trainingFocus = listOf("thighs", "glutes"),
                summary = null,
                sections = listOf(
                    ArchiveSection(null, listOf(
                        ArchiveExercise("ex-squat", "builtIn", false, "Barbell Squat", catalogSquat, "weightReps",
                            listOf(ArchiveSet("kilograms", "none", weightValue = "90", repetitionCount = "8")))
                    ))
                ),
            )
        }
        val frames = ArchiveProjection.frames(
            source = ArchiveSource(
                student = ArchiveStudent("", "male"),
                sessions = sessions,
                bodyMetrics = listOf(
                    ArchiveMetric(BuiltInBodyMetric.weight.id.toString(), BuiltInBodyMetric.weight.name, null, null, listOf(ArchiveMeasurement("2026-09-25", "68.5", "kg"))),
                    ArchiveMetric(BuiltInBodyMetric.bodyFatPercent.id.toString(), BuiltInBodyMetric.bodyFatPercent.name, null, null, listOf(ArchiveMeasurement("2026-09-25", "18.2", "%"))),
                ),
            ),
            selection = ArchiveSelection(setOf(ArchiveModule.trainingRecords, ArchiveModule.trends, ArchiveModule.bodyData)),
            identity = ArchiveIdentity(
                UUID.fromString("11111111-1111-4111-8111-111111111111"),
                UUID.fromString("00000000-0000-4000-8000-000000004821"),
            ),
            now = snapshotAt,
        )
        val snapshot = ArchiveSnapshot.fromFrames(frames)
        val content = ArchiveReadContent(snapshot)
        setEnglishContent { ViewerHomeScreen(content, zone, {}, {}, {}, {}, {}, {}) }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            "ViewerHome",
            fullWidthControls = listOf(
                "viewer-home-records" to "platform-content",
                "viewer-home-body" to "platform-content",
                "viewer-home-trends" to "platform-content",
                "viewer-home-about" to "platform-content",
            ),
        )
        captureScreen("19-viewer-home.png")
    }

    @OptIn(androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi::class)
    @Test
    fun todayWidgetsSmallAndMedium() = runBlocking {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val enConfig = Configuration(baseContext.resources.configuration).apply {
            setLocale(Locale.US)
            fontScale = 1f
        }
        val context = baseContext.createConfigurationContext(enConfig)
        val now = Instant.parse("2026-12-05T14:00:00Z")
        val zone = ZoneId.of("America/New_York")
        val entries = listOf("15:00" to "Alex Rivera", "17:30" to "Jordan Kim", "19:00" to "Sam Patel").mapIndexed { i, (time, name) ->
            WidgetTodayProjection.Entry(LocalDate.parse("2026-12-05").atTime(LocalTime.parse(time)).atZone(zone).toInstant(), name, "opaque-$i")
        }
        val projection = WidgetTodayProjection(now.atZone(zone).toLocalDate(), now, entries, 0)

        for (medium in listOf(false, true)) {
            val size = if (medium) FcWidgetTokens.medium else FcWidgetTokens.small
            val width = (size.width.value * 2).toInt()
            val height = (size.height.value * 2).toInt()
            val composed = GlanceRemoteViews().compose(context, size) {
                TodayWidgetContent(projection, now, zone, showNames = true, medium = medium)
            }
            val controller = Robolectric.buildActivity(Activity::class.java).setup()
            try {
                val activity = controller.get()
                val view = composed.remoteViews.apply(activity, FrameLayout(activity))
                activity.setContentView(view)
                view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, width, height)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                val fileName = if (medium) "21-widget-medium.png" else "20-widget-small.png"
                File(walkthroughDir(), fileName).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

                // Collect all TextViews and clickable targets
                val textViews = mutableListOf<Pair<TextView, Rect>>()
                val clickTargets = mutableListOf<View>()
                fun walk(v: View, x: Float, y: Float) {
                    if (v.isClickable) clickTargets += v
                    if (v is TextView) {
                        textViews += v to Rect(x, y, x + v.width, y + v.height)
                    }
                    if (v is ViewGroup) {
                        for (i in 0 until v.childCount) {
                            val ch = v.getChildAt(i)
                            walk(ch, x + ch.left - v.scrollX, y + ch.top - v.scrollY)
                        }
                    }
                }
                walk(view, 0f, 0f)
                val label = if (medium) "TodayWidgetMedium" else "TodayWidgetSmall"
                assertEquals("[$label] expected 1 widget-wide click target", 1, clickTargets.size)
                assertEquals("[$label] click target width", width, clickTargets.single().width)
                assertEquals("[$label] click target height", height, clickTargets.single().height)

                for ((tv, rect) in textViews) {
                    val txt = tv.text?.toString().orEmpty()
                    assertTrue("[$label] A1 Chinese residue in widget: '$txt'", !cjkRegex.containsMatchIn(txt))
                    val layout = tv.layout
                    check(layout != null) { "[$label] TextView missing layout for '$txt'" }
                    for (line in 0 until layout.lineCount) {
                        assertEquals("[$label] A2 widget text ellipsized '$txt'", 0, layout.getEllipsisCount(line))
                        val availW = (tv.width - tv.compoundPaddingLeft - tv.compoundPaddingRight).toFloat()
                        assertTrue("[$label] A2 widget text overflows width '$txt': lineW=${layout.getLineWidth(line)} availW=$availW",
                            layout.getLineWidth(line) <= availW + 1f)
                    }
                    val availH = tv.height - tv.compoundPaddingTop - tv.compoundPaddingBottom
                    assertTrue("[$label] A2 widget text overflows height '$txt': layoutH=${layout.height} availH=$availH",
                        layout.height <= availH + 2)
                }
                for (i in textViews.indices) {
                    for (j in i + 1 until textViews.size) {
                        val (tva, ra) = textViews[i]
                        val (tvb, rb) = textViews[j]
                        val iw = minOf(ra.right, rb.right) - maxOf(ra.left, rb.left)
                        val ih = minOf(ra.bottom, rb.bottom) - maxOf(ra.top, rb.top)
                        assertTrue("[$label] A3 widget text overlap '${tva.text}' vs '${tvb.text}'", !(iw > 2f && ih > 2f))
                    }
                }
            } finally {
                controller.pause().stop().destroy()
            }
        }
    }

    @Test
    fun historyListCompareScreen() {
        val f = T009Fixture().also { closeables += AutoCloseable { it.close() } }
        val zone = ZoneId.of("America/New_York")
        lateinit var state: HistoryUiState
        lateinit var progress: ProgressUseCases
        f.test {
            f.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ?", arrayOf("Alex Rivera"))
            val repo = ExerciseRepository(f.db, ExerciseCatalogLoader(ApplicationProvider.getApplicationContext<Context>().assets), f.clock)
            repo.prepareCatalog()
            val catalog = f.ok(repo.listCatalog())
            val squat = catalog.single { it.canonicalName == "杠铃深蹲" }.exerciseID
            suspend fun createCompleted(day: LocalDate, weight: String) {
                val at = day.atTime(12, 0).atZone(zone).toInstant()
                f.now = at
                val opened = f.ok(f.sessions.startOrOpen(StartOrOpenSessionCommand(f.studentID, setOf(BodyPart.thighs, BodyPart.glutes), at)))
                val ex = f.ids.newSessionExerciseID()
                val s = TrainingSet.makeDraft(f.ids.newTrainingSetID(), ex, 0u, TrainingSetInput(RecordMode.weightReps, weightValue = weight, repetitionCount = "8", unit = MeasurementUnit.kilograms), at).confirmed(at)
                val row = SessionExercise(ex, opened.sessionID, 0u, ExerciseSourceKind.builtIn, squat, NormalizedName.parse("杠铃深蹲"), RecordMode.weightReps, null, null, listOf(s)).toRecord()
                f.finish(f.ok(f.sessions.saveContent(SaveSessionContentCommand(opened.sessionID, opened.revision, emptyList(), listOf(row)))))
            }
            createCompleted(LocalDate.of(2025, 9, 10), "80")
            createCompleted(LocalDate.of(2025, 9, 20), "90")
            progress = ProgressUseCases(f.history, f.sessions)
            state = HistoryUiState(f.historyCases, f.studentID, StudentUseCases(StudentRepository(f.db, f.clock), f.clock, f.ids), progress, zone, repo)
        }
        setEnglishContent { HistoryListScreen(state, zone, {}, {}, progress) }
        compose.waitUntil(15_000) { exists("history-list-trailing") && state.records.size == 2 && !state.busy }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            "HistoryList",
            compactControls = listOf("history-list-trailing"),
        )
        captureScreen("22-history-list.png")
    }

    @Test
    fun settingsAndAboutScreens() {
        val settingsState = ReminderSettingsState { ReminderSettingsState.Status.enabled }
        setEnglishContent {
            ReminderSettingsWithBackup(settingsState, onBack = {}, onBackup = {}, onAbout = {}, onOpenSettings = { false })
        }
        compose.waitUntil(15_000) { settingsState.status != null }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        runStandardChecks(
            "CoachSettings",
            fullWidthControls = listOf(
                "settings-notifications" to "settings-content",
                "settings-backup" to "settings-content",
                "settings-about" to "settings-content",
                "settings-source-code" to "settings-content",
            ),
        )

        setEnglishContent {
            CoachAboutScreen(onBack = {})
        }
        compose.waitUntil(15_000) { exists("about-source-wger.de") }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.waitForIdle()
        node("about-provenance").performScrollTo()
        node("about-cc-by-sa-4").performScrollTo()
        node("about-cc-by-sa-3").performScrollTo()
        compose.waitForIdle()
        runStandardChecks(
            "CoachAbout",
            fullWidthControls = listOf(
                "about-provenance" to "about-content",
                "about-cc-by-sa-4" to "about-content",
                "about-cc-by-sa-3" to "about-content",
            ),
        )
    }
}
