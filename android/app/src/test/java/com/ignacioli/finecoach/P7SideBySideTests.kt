// fictional-data: names, dates and injury notes reproduce synthetic design examples only.
package com.ignacioli.finecoach

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.*
import com.ignacioli.finecoach.core.domain.training.*
import com.ignacioli.finecoach.core.domain.template.*
import com.ignacioli.finecoach.features.exercises.*
import com.ignacioli.finecoach.features.templates.*
import com.ignacioli.finecoach.features.session.*
import com.ignacioli.finecoach.features.history.*
import com.ignacioli.finecoach.features.insights.InsightBoardState
import com.ignacioli.finecoach.features.insights.InsightTodaySection
import com.ignacioli.finecoach.features.insights.InsightsListScreen
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.unit.Density
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.student.StudentDraft
import com.ignacioli.finecoach.designsystem.FineCoachTheme
import com.ignacioli.finecoach.features.packages.*
import com.ignacioli.finecoach.features.students.*
import com.ignacioli.finecoach.storage.entity.CreditAdjustmentEntity
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import com.ignacioli.finecoach.storage.local.InsightLocalStateStore
import com.ignacioli.finecoach.storage.repository.AppointmentRepository
import com.ignacioli.finecoach.storage.repository.CoursePackageRepository
import com.ignacioli.finecoach.storage.repository.StudentRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class P7SideBySideTests {
    @get:org.junit.Rule(order = 0) val insightPrivacy: org.junit.rules.TestRule = InsightTestPrivacyRule(setOf("s5SettingsSystemEntry", "insightsList", "insightsSwipe", "s4WelcomePoints", "s4WelcomeDataSheet", "s4ArchiveSelectionDefault", "s4ArchiveSelectionPartial", "s4ArchivePreview", "s4ArchiveWarning", "s4ArchiveMismatch", "s4ArchiveGenerated", "s4ArchiveHanded", "s4ArchiveCancelled", "s4ArchiveFailed", "s4FirstLaunchChoice", "s4ImportFileSelected", "s4ImportFailed", "s4ImportBlocked", "s4ImportSummary", "s4ReplaceConfirm", "s4ReplaceRejected", "s4ViewerHomeS4", "s4ViewerRecordsFiltered", "s4ViewerSessionDetailPlaceholder", "s4ViewerBodyData", "s4ViewerTrendsPlaceholder", "s4ViewerExerciseInfo", "s4ViewerAboutAttribution", "s4ViewerSettings", "s4ViewerDeleteConfirm"))
    @Test fun s4WelcomePoints() = measure("W-01b-welcome-points", "OnboardingWelcomeScreen", "全新安装选 Coach 后欢迎页（W-01b）", "已复用 mascot_avatar 64dp，并按 AD-01 接入 outlined/300 的 ic_ms_description / ic_ms_smartphone / ic_ms_lock；P7 capture 不代表视觉验收。", designPath = "design/m2-hifi/screens/W-01b-welcome-points.png") {
        show { com.ignacioli.finecoach.features.onboarding.OnboardingWelcomeScreen(onAddFirstStudent = {}, onSkip = {}, onBack = {}) }
        "onboarding-start"
    }
    @Test fun s4WelcomeDataSheet() = measure("W-02-welcome-data-sheet", "OnboardingWelcomeScreen + OnboardingDataSheet", "W-01b 点击数据保存说明打开 W-02 面板", "已按 AD-01 接入 outlined/300 的 description / smartphone / lock / person / notifications 5 枚图标；P7 capture 不代表视觉验收。", sheetTag = "onboarding-sheet", designPath = "design/m2-hifi/screens/W-02-welcome-data-sheet.png") {
        show { com.ignacioli.finecoach.features.onboarding.OnboardingWelcomeScreen(onAddFirstStudent = {}, onSkip = {}, onBack = {}, initialShowDataSheet = true) }
        "onboarding-sheet-close"
    }
    @Test fun s5SettingsSystemEntry() = measure("F-c-settings-note", "ReminderSettingsWithBackup",
        "虚构通知状态 enabled；教练设置说明", "Android 文案改写稿按 AD-06，非核心屏，P7 capture 不代表视觉验收",
        scrollTag = "settings-content", designPath = "design/system-entry/screens/F-c-settings-note.png") {
        val state = com.ignacioli.finecoach.features.settings.ReminderSettingsState { com.ignacioli.finecoach.features.settings.ReminderSettingsState.Status.enabled }
        show { com.ignacioli.finecoach.features.settings.ReminderSettingsWithBackup(state, {}, onBackup = {}, onOpenSettings = { false }) }
        compose.waitUntil(15_000) { state.status != null }
        "settings-system-entry-note"
    }

    @Test fun s4ViewerHomeS4() = measure("M2-11-viewer-home-s4", "ViewerHomeScreen", "虚构只读档案，未导出显示名、未包含动作资料", "按 DS-PAGE-FLOW 与 FcHubRow/FcTitleIconButton 实现；AD-01 outlined/300 info/menu_book/accessibility_new/trending_up 与 list_alt/settings；P7 capture 不代表视觉验收。", designPath = "design/m2-hifi/screens/M2-11-viewer-home-s4.png") {
        val snapshot = viewerCaptureSnapshot(includeExerciseInfo = false, sessionCount = 24)
        val content = com.ignacioli.finecoach.core.archive.ArchiveReadContent(snapshot)
        show { com.ignacioli.finecoach.features.viewer.ViewerHomeScreen(content, ZoneId.of("Asia/Shanghai"), {}, {}, {}, {}, {}, {}) }
        "viewer-home-about"
    }
    @Test fun s4ViewerRecordsFiltered() = measure("M2-12-viewer-records-filtered", "ViewerRecordsScreen", "虚构档案，日期范围近 30 天 + 训练重点大腿/臀", "未含动作资料时隐藏搜索框；P7 capture 不代表视觉验收。", designPath = "design/m2-hifi/screens/M2-12-viewer-records-filtered.png") {
        val snapshot = viewerCaptureSnapshot(includeExerciseInfo = false, sessionCount = 6)
        val content = com.ignacioli.finecoach.core.archive.ArchiveReadContent(snapshot)
        show {
            com.ignacioli.finecoach.features.viewer.ViewerRecordsScreen(
                content = content,
                zone = ZoneId.of("Asia/Shanghai"),
                onOpenSession = {},
                onBack = {},
                initialDatePreset = com.ignacioli.finecoach.core.archive.ViewerDateRangePreset.LAST_30,
                initialFocus = setOf(BodyPart.thighs, BodyPart.glutes),
            )
        }
        "viewer-records-filter-summary"
    }
    @Test fun s4ViewerSessionDetailPlaceholder() = measure("M2-13-viewer-session-detail-placeholder", "ViewerSessionDetailScreen", "虚构单次记录，未含动作资料", "复用 S3 ReadOnlySessionRecordCard；占位动作编号且无示意图；底部只读状态。", scrollTag = "viewer-session-content", designPath = "design/m2-hifi/screens/M2-13-viewer-session-detail-placeholder.png") {
        val snapshot = viewerCaptureSnapshot(includeExerciseInfo = false, sessionCount = 4)
        val content = com.ignacioli.finecoach.core.archive.ArchiveReadContent(snapshot)
        val key = content.sessions().first().key
        show {
            com.ignacioli.finecoach.features.viewer.ViewerSessionDetailScreen(
                content = content,
                sessionKey = key,
                converter = com.ignacioli.finecoach.core.archive.ArchiveDisplayConverter(com.ignacioli.finecoach.core.archive.ArchiveDisplaySettings.DEFAULTS),
                onBack = {},
            )
        }
        "viewer-session-readonly"
    }
    @Test fun s4ViewerBodyData() = measure("M2-14-viewer-body-data", "ViewerBodyDataScreen", "虚构档案，体重 68.5 kg / 体脂率 18.2 %", "复用 BodyMetricValueRow；去掉学员名与自定义入口；展示当前单位说明。", designPath = "design/m2-hifi/screens/M2-14-viewer-body-data.png") {
        val snapshot = viewerCaptureSnapshot(includeExerciseInfo = false, sessionCount = 2)
        val content = com.ignacioli.finecoach.core.archive.ArchiveReadContent(snapshot)
        show {
            com.ignacioli.finecoach.features.viewer.ViewerBodyDataScreen(
                content = content,
                converter = com.ignacioli.finecoach.core.archive.ArchiveDisplayConverter(com.ignacioli.finecoach.core.archive.ArchiveDisplaySettings.DEFAULTS),
                onOpenMetric = {},
                onBack = {},
            )
        }
        "viewer-body-unit-summary"
    }
    @Test fun s4ViewerTrendsPlaceholder() = measure("M2-15-viewer-trends-placeholder", "ViewerTrendsScreen", "虚构档案多节力量与时长记录，未含动作资料", "复用 S3 TrendsBodyContent、FcTrendChart 与 PersonalBestRow；占位动作名称。", designPath = "design/m2-hifi/screens/M2-15-viewer-trends-placeholder.png") {
        val snapshot = viewerCaptureSnapshot(includeExerciseInfo = false, sessionCount = 6)
        val content = com.ignacioli.finecoach.core.archive.ArchiveReadContent(snapshot)
        show {
            com.ignacioli.finecoach.features.viewer.ViewerTrendsScreen(
                content = content,
                converter = com.ignacioli.finecoach.core.archive.ArchiveDisplayConverter(com.ignacioli.finecoach.core.archive.ArchiveDisplaySettings.DEFAULTS),
                zone = ZoneId.of("Asia/Shanghai"),
                onBack = {},
            )
        }
        "viewer-trends-best-0"
    }
    @Test fun s4ViewerExerciseInfo() = measure("M2-16-viewer-exercise-info", "ViewerExercisesScreen", "虚构档案，含内置/自定义/仅本次动作", "纯文字无图片；不可点击行；内置带器材图标、自定义/仅本次留空。", designPath = "design/m2-hifi/screens/M2-16-viewer-exercise-info.png") {
        val snapshot = viewerCaptureSnapshot(includeExerciseInfo = true, sessionCount = 4)
        val content = com.ignacioli.finecoach.core.archive.ArchiveReadContent(snapshot)
        show { com.ignacioli.finecoach.features.viewer.ViewerExercisesScreen(content = content, onBack = {}) }
        "viewer-exercises-row-0"
    }
    @Test fun s4ViewerAboutAttribution() = measure("M2-17-viewer-about-attribution", "ViewerAboutScreen", "虚构档案，含动作资料来源署名", "展示来源、快照时间、包含内容与 wger.de / CC-BY-SA 固定链接署名。", designPath = "design/m2-hifi/screens/M2-17-viewer-about-attribution.png") {
        val snapshot = viewerCaptureSnapshot(includeExerciseInfo = true, sessionCount = 2)
        val content = com.ignacioli.finecoach.core.archive.ArchiveReadContent(snapshot)
        show { com.ignacioli.finecoach.features.viewer.ViewerAboutScreen(content = content, zone = ZoneId.of("Asia/Shanghai"), onBack = {}) }
        "viewer-about-attribution"
    }
    @Test fun s4ViewerSettings() = measure("M2-18-viewer-settings", "ViewerSettingsScreen", "虚构查看模式设置页默认态", "重量/围度/列表密度仅改本机 display-settings.json；删除带垃圾桶图标。", designPath = "design/m2-hifi/screens/M2-18-viewer-settings.png") {
        val state = viewerCaptureState()
        show { com.ignacioli.finecoach.features.viewer.ViewerSettingsScreen(state = state, onImportNewer = {}, onDeleted = {}, onBack = {}) }
        "viewer-settings-delete"
    }
    @Test fun s4ViewerDeleteConfirm() = measure("M2-20-delete-confirm", "ViewerSettingsScreen delete confirmation", "虚构删除本机档案确认弹窗", "复用 FcConfirmationDialog；取消不变，确认清空快照与显示设置。", sheetTag = "viewer-delete-confirm-card", designPath = "design/m2-hifi/screens/M2-20-delete-confirm.png") {
        val state = viewerCaptureState()
        show { com.ignacioli.finecoach.features.viewer.ViewerSettingsScreen(state = state, onImportNewer = {}, onDeleted = {}, onBack = {}, initialConfirmDelete = true) }
        "viewer-delete-confirm-accept"
    }
    @Test fun s4FirstLaunchChoice() = measure("M2-07-first-launch-choice", "FirstLaunchChoiceScreen", "全新空安装态", "已按 AD-01 接入 outlined/300 的 ic_ms_person 与 ic_ms_download；P7 capture 不代表视觉验收。", designPath = "design/m2-hifi/screens/M2-07-first-launch-choice.png") {
        show { com.ignacioli.finecoach.features.archiveimport.FirstLaunchChoiceScreen({}, {}) }
        "first-launch-import"
    }
    @Test fun s4ImportFileSelected() = measure("M2-08a-import-file-selected", "ArchiveImportScreen", "虚构 .fcarchive 已选 + 密码已输入", "仅展示待导入表单态，不触发实际解码。", designPath = "design/m2-hifi/screens/M2-08a-import-file-selected.png") {
        val state = com.ignacioli.finecoach.features.archiveimport.ArchiveImportState(
            archiveImportUseCases(fictionalFcpaBytes()),
            com.ignacioli.finecoach.platform.files.SelectedArchiveFile("file:///tmp/fictional.fcarchive", "虚构训练档案-20260925-1030.fcarchive"),
        ).apply { password = "fictional-pass" }
        show { com.ignacioli.finecoach.features.archiveimport.ArchiveImportScreen(state, ZoneId.of("Asia/Shanghai"), {}, {}, {}) }
        "archive-import-submit"
    }
    @Test fun s4ImportFailed() = measure("M2-08b-import-failed", "ArchiveImportScreen", "虚构 .fcarchive + 错误口令提交后", "内联失败提示复用 FcInlineResult（含重试按钮）。", designPath = "design/m2-hifi/screens/M2-08b-import-failed.png") {
        val state = com.ignacioli.finecoach.features.archiveimport.ArchiveImportState(
            archiveImportUseCases(fictionalFcpaBytes()),
            com.ignacioli.finecoach.platform.files.SelectedArchiveFile("file:///tmp/fictional.fcarchive", "虚构训练档案-20260925-1030.fcarchive"),
        )
        state.password = "wrong-fictional-pass"
        kotlinx.coroutines.runBlocking { state.submit() }
        show { com.ignacioli.finecoach.features.archiveimport.ArchiveImportScreen(state, ZoneId.of("Asia/Shanghai"), {}, {}, {}) }
        "archive-import-failure"
    }
    @Test fun s4ImportBlocked() = measure("M2-09-import-blocked", "ArchiveImportBlockedScreen", "教练安装态从外部打开 .fcarchive", "不读取文件内容；顶部返回与底部「知道了」均返回。", designPath = "design/m2-hifi/screens/M2-09-import-blocked.png") {
        show { com.ignacioli.finecoach.features.archiveimport.ArchiveImportBlockedScreen({}) }
        "archive-blocked-acknowledge"
    }
    @Test fun s4ImportSummary() = measure("M2-10-import-summary", "ArchiveImportSummaryScreen", "虚构档案解码并写入快照后摘要", "展示来源编号、快照时间与包含内容；底部「开始查看」进入查看模式。", designPath = "design/m2-hifi/screens/M2-10-import-summary.png") {
        val state = com.ignacioli.finecoach.features.archiveimport.ArchiveImportState(
            archiveImportUseCases(fictionalFcpaBytes()),
            com.ignacioli.finecoach.platform.files.SelectedArchiveFile("file:///tmp/fictional.fcarchive", "虚构训练档案-20260925-1030.fcarchive"),
        )
        state.password = "fictional-pass"
        kotlinx.coroutines.runBlocking { state.submit() }
        show { com.ignacioli.finecoach.features.archiveimport.ArchiveImportScreen(state, ZoneId.of("Asia/Shanghai"), {}, {}, {}) }
        "archive-summary-start"
    }
    @Test fun s4ReplaceConfirm() = measure("M2-19a-replace-confirm", "ArchiveReplaceConfirmScreen", "viewer 态提交同来源、同学员、严格更新的虚构档案", "并排对比当前档案与新档案，确认后原子切换。", designPath = "design/m2-hifi/screens/M2-19a-replace-confirm.png") {
        val existingBytes = fictionalFcpaBytes(Instant.parse("2026-09-25T10:30:00Z"))
        val existing = com.ignacioli.finecoach.core.archive.ArchiveSnapshot.fromFrames(com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec.decode(existingBytes, "fictional-pass"))
        val newerBytes = fictionalFcpaBytes(Instant.parse("2026-09-26T10:30:00Z"))
        val state = com.ignacioli.finecoach.features.archiveimport.ArchiveReplaceState(
            archiveImportUseCases(newerBytes, existingSnapshot = existing),
            com.ignacioli.finecoach.platform.files.SelectedArchiveFile("file:///tmp/fictional-newer.fcarchive", "虚构训练档案-20260926-1030.fcarchive"),
        )
        state.password = "fictional-pass"
        kotlinx.coroutines.runBlocking { state.submit() }
        show { com.ignacioli.finecoach.features.archiveimport.ArchiveReplaceScreen(state, ZoneId.of("Asia/Shanghai"), {}, {}) }
        "archive-replace-confirm"
    }
    @Test fun s4ReplaceRejected() = measure("M2-19b-replace-rejected", "ArchiveReplaceScreen", "viewer 态提交快照时间未更新的虚构档案", "原快照保持不变，展示拒绝原因与重试按钮。", designPath = "design/m2-hifi/screens/M2-19b-replace-rejected.png") {
        val existingBytes = fictionalFcpaBytes(Instant.parse("2026-09-25T10:30:00Z"))
        val existing = com.ignacioli.finecoach.core.archive.ArchiveSnapshot.fromFrames(com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec.decode(existingBytes, "fictional-pass"))
        val state = com.ignacioli.finecoach.features.archiveimport.ArchiveReplaceState(
            archiveImportUseCases(existingBytes, existingSnapshot = existing),
            com.ignacioli.finecoach.platform.files.SelectedArchiveFile("file:///tmp/fictional-same.fcarchive", "虚构训练档案-20260925-1030.fcarchive"),
        )
        state.password = "fictional-pass"
        kotlinx.coroutines.runBlocking { state.submit() }
        show { com.ignacioli.finecoach.features.archiveimport.ArchiveReplaceScreen(state, ZoneId.of("Asia/Shanghai"), {}, {}) }
        "archive-replace-failure"
    }
    @Test fun s4ArchiveSelectionDefault() = archiveCapture("M2-02a-export-selection-default") { }
    @Test fun s4ArchiveSelectionPartial() = archiveCapture("M2-02b-export-selection-expanded-partial") { it.expand(1); it.expand(2); it.toggleMetric("fictional-metric") }
    @Test fun s4ArchivePreview() = archiveCapture("M2-03-export-preview") { kotlinx.coroutines.runBlocking { it.preview() } }
    @Test fun s4ArchiveWarning() = archiveCapture("M2-04-delivery-warning") { kotlinx.coroutines.runBlocking { it.preview() }; it.continueFlow() }
    @Test fun s4ArchiveMismatch() = archiveCapture("M2-05-archive-password-mismatch") {
        kotlinx.coroutines.runBlocking { it.preview(); it.continueFlow(); it.continueFlow(); it.password="fictional-password"; it.confirmation="fictional-different"; it.generate() }
    }
    @Test fun s4ArchiveGenerated() = archiveDeliveryCapture("M2-06a-delivery-generated",null)
    @Test fun s4ArchiveHanded() = archiveDeliveryCapture("M2-06b-delivery-handed-to-system",com.ignacioli.finecoach.platform.files.ArchiveExportHandoff.selected)
    @Test fun s4ArchiveCancelled() = archiveDeliveryCapture("M2-06c-delivery-cancelled",com.ignacioli.finecoach.platform.files.ArchiveExportHandoff.cancelled)
    @Test fun s4ArchiveFailed() = archiveDeliveryCapture("M2-06d-delivery-failed",null,true)
    private fun archiveDeliveryCapture(id:String,result:com.ignacioli.finecoach.platform.files.ArchiveExportHandoff?,fail:Boolean=false) = archiveCapture(id) { state ->
        kotlinx.coroutines.runBlocking {
            state.preview(); state.continueFlow(); state.continueFlow(); state.password="fictional-password"; state.confirmation=state.password; state.generate()
            if(result != null || fail) state.deliver(compose.activity.cacheDir,object:com.ignacioli.finecoach.platform.files.ArchiveExportFiles {
                override suspend fun share(files:List<File>):com.ignacioli.finecoach.platform.files.ArchiveExportHandoff {
                    if(fail) error("Fictional adapter failure")
                    return checkNotNull(result)
                }
            })
        }
    }
    private fun archiveCapture(id:String,prepare:(com.ignacioli.finecoach.features.archiveexport.ArchiveExportState)->Unit) = measure(id,"ArchiveExportScreen","虚构学员、训练、测量与固定时区","真实投影与生产 flow；数据量不同于设计示例；P7 capture 不代表视觉验收。",designPath="design/m2-hifi/screens/$id.png") {
        val state=archiveFixture(); releaseFixture=state::leave; prepare(state)
        show { com.ignacioli.finecoach.features.archiveexport.ArchiveExportScreen(state,{}, {}, {}) }
        "archive-content"
    }
    private fun fictionalFcpaBytes(snapshotAt: Instant = Instant.parse("2026-09-25T10:30:00Z")): ByteArray {
        val frames = com.ignacioli.finecoach.core.archive.ArchiveProjection.frames(
            source = com.ignacioli.finecoach.core.archive.ArchiveSource(
                student = com.ignacioli.finecoach.core.archive.ArchiveStudent("虚构学员", "male"),
                sessions = listOf(
                    com.ignacioli.finecoach.core.archive.ArchiveSession(
                        completedAtUTC = snapshotAt.minusSeconds(3600),
                        localDate = "2026-09-25",
                        durationMinutes = 45,
                        trainingFocus = listOf("chest"),
                        summary = null,
                        sections = listOf(
                            com.ignacioli.finecoach.core.archive.ArchiveSection(
                                name = null,
                                exercises = listOf(
                                    com.ignacioli.finecoach.core.archive.ArchiveExercise(
                                        identity = null,
                                        kind = "oneOff",
                                        isAssisted = false,
                                        name = "虚构卧推",
                                        catalog = null,
                                        recordMode = "reps",
                                        sets = listOf(com.ignacioli.finecoach.core.archive.ArchiveSet("repetitions", "none", repetitionCount = "8")),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                bodyMetrics = emptyList(),
            ),
            selection = com.ignacioli.finecoach.core.archive.ArchiveSelection(
                setOf(
                    com.ignacioli.finecoach.core.archive.ArchiveModule.displayName,
                    com.ignacioli.finecoach.core.archive.ArchiveModule.trainingRecords,
                ),
            ),
            identity = com.ignacioli.finecoach.core.archive.ArchiveIdentity(
                UUID.fromString("11111111-1111-4111-8111-111111111111"),
                UUID.fromString("22222222-2222-4222-8222-222222222222"),
            ),
            now = snapshotAt,
        )
        return com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec.encode(frames, "fictional-pass")
    }
    private fun archiveImportUseCases(
        bytes: ByteArray,
        existingSnapshot: com.ignacioli.finecoach.core.archive.ArchiveSnapshot? = null,
    ): com.ignacioli.finecoach.core.archive.ArchiveImportUseCases {
        val dir = File(
            ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir,
            "p7-archive-import-${UUID.randomUUID()}",
        ).apply { mkdirs() }
        releaseFixture = { dir.deleteRecursively() }
        val store = com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore(dir).apply {
            if (existingSnapshot != null) commit(existingSnapshot)
        }
        val resolver = InstallStateResolver(store, object : CoachInstallProbe {
            override suspend fun read() = CoachInstallSnapshot(onboardingCompleted = false, hasWorkData = false)
        })
        val reader = object : com.ignacioli.finecoach.platform.files.ArchiveFileReader {
            override suspend fun read(file: com.ignacioli.finecoach.platform.files.SelectedArchiveFile) = bytes.copyOf()
        }
        return com.ignacioli.finecoach.core.archive.ArchiveImportUseCases(store, resolver, reader)
    }
    private fun viewerCaptureState(): com.ignacioli.finecoach.features.viewer.ArchiveViewerState {
        val snapshot = viewerCaptureSnapshot(includeExerciseInfo = false, sessionCount = 2)
        val store = object : com.ignacioli.finecoach.core.archive.ArchiveReadStore {
            override fun loadSnapshot() = snapshot
            override fun readDisplaySettings() = com.ignacioli.finecoach.core.archive.ArchiveDisplaySettings.DEFAULTS
            override fun writeDisplaySettings(settings: com.ignacioli.finecoach.core.archive.ArchiveDisplaySettings) = Unit
            override fun deleteAll() = Unit
        }
        return com.ignacioli.finecoach.features.viewer.ArchiveViewerState(store, snapshot)
    }
    private fun viewerCaptureSnapshot(includeExerciseInfo: Boolean, sessionCount: Int): com.ignacioli.finecoach.core.archive.ArchiveSnapshot {
        val snapshotAt = Instant.parse("2026-09-25T10:30:00Z")
        val catalogSquat = com.ignacioli.finecoach.core.archive.ArchiveCatalog(listOf("大腿"), listOf("臀", "核心"), "杠铃", "wger.de", "CC-BY-SA-3.0", "Creative Commons Attribution-ShareAlike 3.0 Unported.")
        val catalogLunge = com.ignacioli.finecoach.core.archive.ArchiveCatalog(listOf("大腿"), listOf("臀"), "哑铃", "wger.de", "CC-BY-SA-4.0", "Creative Commons Attribution-ShareAlike 4.0 International.")
        val catalogPress = com.ignacioli.finecoach.core.archive.ArchiveCatalog(listOf("胸"), listOf("肩", "臂"), "固定器械", "wger.de", "CC-BY-SA-3.0", "Creative Commons Attribution-ShareAlike 3.0 Unported.")
        val catalogPlank = com.ignacioli.finecoach.core.archive.ArchiveCatalog(listOf("核心"), emptyList(), "徒手", "wger.de", "CC-BY-SA-3.0", "Creative Commons Attribution-ShareAlike 3.0 Unported.")
        val sessions = (0 until sessionCount).map { index ->
            val day = LocalDate.of(2026, 9, 25).minusDays((index * 7).toLong())
            val completed = snapshotAt.minusSeconds(index * 7L * 86400L + 3600L)
            val weight = (90 - index * 5).coerceAtLeast(60)
            com.ignacioli.finecoach.core.archive.ArchiveSession(
                completedAtUTC = completed,
                localDate = day.toString(),
                durationMinutes = 58 - (index % 3) * 3,
                trainingFocus = if (index % 2 == 0) listOf("thighs", "glutes") else listOf("thighs"),
                summary = if (index == 0) "深蹲深度稳定，下次可尝试加片。" else null,
                sections = listOf(
                    com.ignacioli.finecoach.core.archive.ArchiveSection(
                        name = null,
                        exercises = listOf(
                            com.ignacioli.finecoach.core.archive.ArchiveExercise("e-squat", "builtIn", false, "杠铃深蹲", catalogSquat, "weightReps",
                                listOf(
                                    com.ignacioli.finecoach.core.archive.ArchiveSet("kilograms", "none", weightValue = "60", repetitionCount = "12"),
                                    com.ignacioli.finecoach.core.archive.ArchiveSet("kilograms", "none", weightValue = weight.toString(), repetitionCount = "8"),
                                )),
                            com.ignacioli.finecoach.core.archive.ArchiveExercise("e-lunge", "builtIn", false, "哑铃箭步蹲", catalogLunge, "weightReps",
                                listOf(com.ignacioli.finecoach.core.archive.ArchiveSet("kilograms", "none", weightValue = "40", repetitionCount = "12"))),
                            com.ignacioli.finecoach.core.archive.ArchiveExercise("e-press", "builtIn", false, "坐姿推胸", catalogPress, "weightReps",
                                listOf(com.ignacioli.finecoach.core.archive.ArchiveSet("kilograms", "none", weightValue = "50", repetitionCount = "15"))),
                            com.ignacioli.finecoach.core.archive.ArchiveExercise("e-plank", "builtIn", false, "平板支撑", catalogPlank, "duration",
                                listOf(com.ignacioli.finecoach.core.archive.ArchiveSet("seconds", "none", durationSeconds = "1920"))),
                            com.ignacioli.finecoach.core.archive.ArchiveExercise("e-band", "custom", false, "弹力带侧走", null, "reps",
                                listOf(com.ignacioli.finecoach.core.archive.ArchiveSet("repetitions", "none", repetitionCount = "15"))),
                            com.ignacioli.finecoach.core.archive.ArchiveExercise(null, "oneOff", false, "壶铃摆荡", null, "reps",
                                listOf(com.ignacioli.finecoach.core.archive.ArchiveSet("repetitions", "none", repetitionCount = "12"))),
                        ),
                    ),
                ),
            )
        }
        val modules = buildSet {
            add(com.ignacioli.finecoach.core.archive.ArchiveModule.trainingRecords)
            add(com.ignacioli.finecoach.core.archive.ArchiveModule.trends)
            add(com.ignacioli.finecoach.core.archive.ArchiveModule.summaries)
            add(com.ignacioli.finecoach.core.archive.ArchiveModule.bodyData)
            if (includeExerciseInfo) add(com.ignacioli.finecoach.core.archive.ArchiveModule.exerciseInfo)
        }
        val frames = com.ignacioli.finecoach.core.archive.ArchiveProjection.frames(
            source = com.ignacioli.finecoach.core.archive.ArchiveSource(
                student = com.ignacioli.finecoach.core.archive.ArchiveStudent("", "male"),
                sessions = sessions,
                bodyMetrics = listOf(
                    com.ignacioli.finecoach.core.archive.ArchiveMetric(
                        com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric.weight.id.toString(),
                        com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric.weight.name, null, null,
                        listOf(com.ignacioli.finecoach.core.archive.ArchiveMeasurement("2026-09-25", "68.5", "kg")),
                    ),
                    com.ignacioli.finecoach.core.archive.ArchiveMetric(
                        com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric.bodyFatPercent.id.toString(),
                        com.ignacioli.finecoach.core.domain.body.BuiltInBodyMetric.bodyFatPercent.name, null, null,
                        listOf(com.ignacioli.finecoach.core.archive.ArchiveMeasurement("2026-09-25", "18.2", "%")),
                    ),
                ),
            ),
            selection = com.ignacioli.finecoach.core.archive.ArchiveSelection(selected = modules),
            identity = com.ignacioli.finecoach.core.archive.ArchiveIdentity(
                UUID.fromString("11111111-1111-4111-8111-111111111111"),
                UUID.fromString("22222222-2222-4222-8222-222222222222"),
            ),
            now = snapshotAt,
        )
        return com.ignacioli.finecoach.core.archive.ArchiveSnapshot.fromFrames(frames)
    }
    @Test fun s4ShareSettings() = measure("28-share-settings-v2", "ShareReportSettingsScreen", "虚构王小明，固定时区与完成 session", "组数据计算得到 139 次；本节收获沿用 S3 输出；新增开关依 task。", designPath="design/m1-b-hifi/screens/28-share-settings-v2.png") {
        val f=ShareReportFixture(); val state=f.state()
        show { com.ignacioli.finecoach.features.share.ShareReportSettingsScreen(state,f.zone,{},{}) }
        "share-generate"
    }
    @Test fun s4ShareGainsToggle() = measure("D-c-share-toggle", "ShareReportSettingsScreen", "虚构王小明，收获关闭", "真实 S3 提示为 1 项新纪录、第 25 节课；保留个人最佳独立开关。", designPath="design/progress-milestones/screens/D-c-share-toggle.png") {
        val f=ShareReportFixture(); val state=f.state()
        show { com.ignacioli.finecoach.features.share.ShareReportSettingsScreen(state,f.zone,{},{}) }
        "share-gains"
    }
    @Test fun s4ShareGainsCard() = measure("D-c2-share-toggle-hint-card", "ShareReportCard gains block", "虚构王小明，S3 收获开", "只渲染产品卡片区块；参考图含说明文字与另一个 session 的示例，未伪造 domain 结果。", designPath="design/progress-milestones/screens/D-c2-share-toggle-hint-card.png") {
        val f=ShareReportFixture()
        show { com.ignacioli.finecoach.designsystem.FcPlatformShell({}) {
            com.ignacioli.finecoach.features.share.ShareReportCard(f.dto(),f.zone,blocks=listOf("gains"))
        } }
        "share-block-gains"
    }
    @Test fun s3RecordRow() = measure("D-a-record-row", "ActiveSessionScreen",
        "虚构历史 24 节；深蹲历史 120 kg，本次 122.5 kg × 6；无分享入口",
        "使用现有训练页；学员名、时长与画板不同；持有标记来自真实 SessionGains。",
        designPath = "design/progress-milestones/screens/D-a-record-row.png") {
        val f = S3GainsCaptureFixture().also { releaseFixture = it::close }
        show { ActiveSessionScreen(f.active, f.content.session.sessionID, f.exercises, f.templates, {}, {}) }
        await("set-save")
        node("session-exercise-${f.squat.sessionExerciseID.value}").performScrollTo().performClick()
        "session-set-${f.squat.sets.last().trainingSetID.value}-record"
    }

    @Test fun s3RecordPartialStates() = measure("D-a2-record-partial-states", "FcSetRow states",
        "虚构深蹲纪录在第三组；第一次动作不标；大字体在单独区块展示",
        "局部组件状态；说明文字未复制；不触发 haptic 或 float。",
        designPath = "design/progress-milestones/screens/D-a2-record-partial-states.png") {
        show { com.ignacioli.finecoach.designsystem.FcPlatformShell({}) {
            com.ignacioli.finecoach.designsystem.FcSectionLabel("深蹲 · 上次最佳 120 kg × 8")
            for ((n, weight) in listOf("120", "122.5", "125").withIndex()) {
                com.ignacioli.finecoach.designsystem.FcSetRow(n + 1, "$weight kg × 5", true, false, {}, {},
                    tag = "partial-$n", isNewRecord = n == 2)
            }
            com.ignacioli.finecoach.designsystem.FcSectionLabel("壶铃摇摆 · 没有历史记录")
            com.ignacioli.finecoach.designsystem.FcSetRow(1, "16 kg × 15", true, false, {}, {})
            com.ignacioli.finecoach.designsystem.FcSectionLabel("大字体")
            CompositionLocalProvider(LocalDensity provides Density(2f, 1.5f)) {
                com.ignacioli.finecoach.designsystem.FcSetRow(2, "122.5 kg × 6", true, false, {}, {},
                    tag = "partial-large", isNewRecord = true)
            }
        } }
        "partial-large-record"
    }

    @Test fun s3SessionGains() = measure("D-b-session-gains-s3", "SessionSummaryScreen",
        "虚构 25 节；新纪录深蹲、进步卧推、第 25 节；备注为空",
        "S3 无分享入口；本 fixture 未加入时长动作；其余使用真实 Room 和 ProgressUseCases。",
        scrollTag = "summary-content", designPath = "design/progress-milestones/screens/D-b-session-gains.png") {
        val f = S3GainsCaptureFixture().also { releaseFixture = it::close }
        f.finishForSummary()
        show { SessionSummaryScreen(f.summary, f.content.session.sessionID, {}, {}) }
        "summary-gains"
    }

    @Test fun s3SessionGainsMilestoneOnly() = measure("D-b2-session-gains-states", "SessionSummaryScreen milestone-only",
        "虚构第 10 节；动作与历史持平，只有里程碑；备注为空",
        "批量图展示真实总结页的只有里程碑状态；空态和双里程碑另有行为测试。",
        scrollTag = "summary-content", designPath = "design/progress-milestones/screens/D-b2-session-gains-states.png") {
        val f = S3GainsCaptureFixture(milestoneOnly = true).also { releaseFixture = it::close }
        f.finishForSummary()
        show { SessionSummaryScreen(f.summary, f.content.session.sessionID, {}, {}) }
        "summary-gains-milestone"
    }
    // Queue IO resumptions on the test UI scheduler instead of resuming on IO workers.
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var releaseFixture: (() -> Unit)? = null
    private var focusManager: FocusManager? = null
    /** Clears Compose focus (not just the View's), so no text caret is captured. */
    private fun clearComposeFocus() = compose.runOnIdle { checkNotNull(focusManager).clearFocus(force = true) }
    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun await(tag: String) = compose.waitUntil(15_000) {
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    @After fun close() {
        compose.mainClock.autoAdvance = true
        compose.runOnUiThread { compose.activity.setContent {} }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        releaseFixture?.invoke()
        releaseFixture = null
    }

    private fun show(content: @Composable () -> Unit) {
        compose.runOnUiThread {
            compose.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                    focusManager = LocalFocusManager.current
                    FineCoachTheme { ConformanceViewport { content() } }
                }
            }
        }
    }

    private fun measure(id: String, composable: String, fixture: String, mismatches: String, sheetTag: String? = null, scrollTag: String? = null, designPath: String? = null, render: () -> String) {
        // A failed or non-scrolling capture must not inherit a previous fixture's scroll record.
        File(p7Output(), "$id.scroll.txt").let { if (it.exists()) check(it.delete()) { "Cannot clear prior scroll evidence for $id" } }
        var reason: String? = null
        val bitmap = try {
            await(render())
            compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            compose.mainClock.advanceTimeBy(1000)
            compose.waitForIdle()
val first = node("conformance-viewport").captureToImage().asAndroidBitmap()
when {
    sheetTag != null -> captureSheet(first, sheetTag)
    scrollTag != null -> {
        val scroll = node(scrollTag)
        val range = scroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        val before = range.value()
        val viewport = scroll.fetchSemanticsNode().boundsInRoot.height
        val frames = mutableListOf(first)
        val positions = mutableListOf(before)
        while (range.value() < range.maxValue() && frames.size < 10) {
            val old = range.value()
            scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, viewport) }
            compose.mainClock.advanceTimeBy(500)
            compose.waitForIdle()
            if (range.value() <= old) break
            positions += range.value()
            frames += node("conformance-viewport").captureToImage().asAndroidBitmap()
        }
        check(range.value() >= range.maxValue()) { "Scroll did not reach end: ${range.value()} / ${range.maxValue()}" }
        File(p7Output(), "$id.scroll.txt").writeText("id=$id; fixture=$fixture; requested=$viewport px; before=$before; after=${range.value()}; max=${range.maxValue()}; positions=$positions; viewports=${frames.size}; full viewports retain repeated chrome")
        if (frames.size == 1) first else Bitmap.createBitmap(780, 1688 * frames.size, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            frames.forEachIndexed { n, frame -> canvas.drawBitmap(frame, 0f, n * 1688f, null); frame.recycle() }
        }
    }

    else -> first
}
        } catch (failure: Exception) {
            reason = "${failure.javaClass.simpleName}: ${failure.message.orEmpty()}"
            P7SheetWriter.placeholder(reason)
        } catch (failure: AssertionError) {
            reason = "${failure.javaClass.simpleName}: ${failure.message.orEmpty()}"
            P7SheetWriter.placeholder(reason)
        }
        P7SheetWriter.write(id, bitmap, composable, fixture, mismatches, reason, designPath)
        bitmap.recycle()
    }

private fun p7Output() = File(checkNotNull(System.getProperty("finecoach.storageProjectDirectory")), "build/outputs/p7").apply { mkdirs() }

private fun buffered(bitmap: Bitmap) = ByteArrayOutputStream().use { bytes ->
    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes))
    ImageIO.read(ByteArrayInputStream(bytes.toByteArray()))
}

private fun captureSheet(activity: Bitmap, panelTag: String): Bitmap {
    fun descendants(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::descendants)
    val dialogs = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap(::descendants).distinctBy { it.id }.filter { it.config.contains(SemanticsProperties.IsDialog) }
    check(dialogs.isNotEmpty()) { "No real dialog window for $panelTag" }
    val windows = dialogs.map { dialog ->
        val image = compose.onNode(SemanticsMatcher("dialog id") { it.id == dialog.id }, useUnmergedTree = true)
            .captureToImage().asAndroidBitmap()
        ConformanceCapture.Window(buffered(image), dialog.boundsInWindow.left.toInt(), dialog.boundsInWindow.top.toInt()).also { image.recycle() }
    }
    val base = buffered(activity)
    val composite = ConformanceCapture.composite(base, windows)
    val panel = node(panelTag).fetchSemanticsNode().boundsInWindow
    var contributed = 0
    val colors = mutableSetOf<Int>()
    for (y in panel.top.toInt().coerceAtLeast(0) until panel.bottom.toInt().coerceAtMost(1688))
        for (x in panel.left.toInt().coerceAtLeast(0) until panel.right.toInt().coerceAtMost(780)) {
            if (base.getRGB(x, y) != composite.getRGB(x, y)) contributed++
            colors += composite.getRGB(x, y)
        }
    check(contributed > 0 && colors.size > 1) { "Sheet pixels absent/uniform: $panelTag; contribution=$contributed; colors=${colors.size}" }
    File(p7Output(), "$panelTag.capture.txt").writeText("windows=${windows.size}; panel=$panel; windowContributionPixels=$contributed; distinctColors=${colors.size}")
    activity.recycle()
    return Bitmap.createBitmap(composite.width, composite.height, Bitmap.Config.ARGB_8888).also {
        it.setPixels(composite.getRGB(0, 0, composite.width, composite.height, null, 0, composite.width), 0, composite.width, 0, 0, composite.width, composite.height)
    }
}

    @Test fun emptyState() = measure(
        "16-empty-state", "StudentListScreen",
        "T008Fixture 空数据库；showRootSwitch=true；0 students / 0 archived",
        "PNG 未见 S2+ 内容；Android 产品另有资料库入口。",
    ) {
        val f = T008Fixture().also { releaseFixture = it::close }
        val students = StudentUseCases(StudentRepository(f.db, f.clock), f.clock, f.ids)
        val state = StudentListViewModel(students, clock = f.clock)
        f.test { state.reload() }
        show { StudentListScreen(state, {}, showRootSwitch = true, autoLoad = false) }
        StudentTestTags.STUDENT_LIST_EMPTY
    }

    @Test fun editProfile() = measure(
        "27-edit-profile", "StudentEditorScreen (Edit)",
        "StudentDetailConformanceFixture；王小明 / 男 / 增肌 / 左膝旧伤，避免深屈膝跳跃；其余选填留空",
        "Android 另有其他/不透露性别、隐私说明；删除说明不同；保存学员 vs 保存。首屏可能无法展示完整管理区，保留真实布局。",
    ) {
        val f = StudentDetailConformanceFixture().also { releaseFixture = it::close }
        val student = checkNotNull(f.state.uiState.student)
        val students = StudentUseCases(StudentRepository(f.room.db, f.room.clock), f.room.clock, f.room.ids)
        val state = StudentEditorViewModel(StudentEditorMode.Edit(student.studentID), students, student)
        show { StudentEditorScreen(state, {}, {}, autoLoad = false) }
        StudentTestTags.EDITOR_ROOT
    }

    @Test fun packageDetail() = measure(
        "04-package-detail", "CoursePackageListScreen",
        "T009Fixture；张伟 / total 20 / balance 8 / 有效期 2026-12-31；三条可见流水匹配日期和原因",
        "为使余额 8 与 ledger 一致，另有 8月1日人工扣减 11 课时历史流水（PNG 仅展示三条最新记录）；Android 另有课包管理区。",
    ) {
        val f = T009Fixture().also { releaseFixture = it::close }
        val students = StudentUseCases(StudentRepository(f.db, f.clock), f.clock, f.ids)
        f.test {
            f.now = Instant.parse("2026-08-01T19:00:00Z")
            f.ok(students.update(f.studentID, StudentDraft("张伟", StudentSex.male)))
            val pkg = f.coursePackage(20, LocalDate.of(2026, 12, 31))
            f.ok(f.credits.recordManualCorrection(pkg.coursePackageID, CreditDirection.debit, 11, "虚构较早课时"))
            val events = listOf(
                Triple("2026-09-01", CreditDirection.debit, CreditReasonKind.sessionComplete),
                Triple("2026-08-28", CreditDirection.credit, CreditReasonKind.sessionReopen),
                Triple("2026-08-25", CreditDirection.debit, CreditReasonKind.appointmentAbsent),
            )
            for ((day, direction, kind) in events) {
                val id = f.ids.newCreditAdjustmentID()
                f.db.s1Dao().insert(CreditAdjustmentEntity(
                    UUID.fromString(id.value), UUID.fromString(pkg.coursePackageID.value), direction, 1,
                    kind, if (kind == CreditReasonKind.sessionComplete) "深蹲训练" else null,
                    null, null, CreditLedgerSourceEventKeyFactory.manualCorrection(id).value, Instant.parse("${day}T19:00:00Z"),
                ))
            }
            f.now = Instant.parse("2026-09-02T19:00:00Z")
            check(f.ok(f.credits.balance(f.studentID, pkg.coursePackageID)) == 8L)
        }
        show { CoursePackageListScreen(f.studentID, f.credits, f.zone, {}, {}, {}, {}, students = students) }
        "package-list-manual"
    }

    @Test fun newPackageStepper() = measure(
        "36-new-package-stepper", "CoursePackageEditorScreen (new)",
        "T009Fixture 无课包；私教20节 / 20；开始日期 on 2026-09-29；结束日期 off；AD-02 原生日期选择器（关闭）",
        "日期值匹配；日期行遵循 AD-02，Android 不显示 iOS chevron。",
    ) {
        val f = T009Fixture().also { releaseFixture = it::close }
        f.now = Instant.parse("2026-09-29T19:00:00Z")
        show { CoursePackageEditorScreen(f.studentID, f.credits, f.clock, f.zone, {}, {}) }
        await("package-editor-name")
        compose.waitUntil(15_000) {
            node("package-editor-save").fetchSemanticsNode().config.getOrNull(
                androidx.compose.ui.semantics.SemanticsProperties.Disabled,
            ) == null
        }
        node("package-editor-name").performTextInput("私教20节")
        repeat(10) { node("package-editor-credits-plus").performClick() }
        node("package-editor-has-start").performClick()
        clearComposeFocus()
        "package-editor-start"
    }

    @Test fun manualAdjustmentStepper() = measure(
        "37-manual-adjustment-stepper", "ManualCreditAdjustmentScreen",
        "T009Fixture 有效课包；扣减 / 1 / 虚构原因补录上周缺勤；未保存",
        "默认扣减 1；填入虚构原因并清除 Compose 焦点，保存调整 enabled，与 PNG 深色按钮状态一致。",
    ) {
        val f = T009Fixture().also { releaseFixture = it::close }
        lateinit var pkg: CoursePackageRecord
        f.test { pkg = f.coursePackage(20) }
        show { ManualCreditAdjustmentScreen(pkg.coursePackageID, f.credits, {}, {}) }
        await("package-manual-reason")
        node("package-manual-reason").performTextInput("补录上周缺勤")
        clearComposeFocus()
        node("package-manual-save").assertIsEnabled()
        "package-manual-save"
    }
    @Test fun exerciseFilterSheet() = measure(
        "33-exercise-filter-sheet", "ExerciseLibraryScreen / ExerciseFilterSheet",
        "ExerciseConformanceFixture；胸 21；器械全部；显示已隐藏 off",
        "保留现有 Android sheet 高度、器械分类与控件；合成真实 dialog window。", sheetTag = "exercise-library-filter-content",
    ) {
        val f = ExerciseConformanceFixture().also { releaseFixture = it::close }
        show { ExerciseLibraryScreen(f.state) {} }
        await("exercise-library-muscle-胸")
        node("exercise-library-muscle-胸").performClick()
        node("exercise-library-filter").performClick()
        "exercise-library-filter-content"
    }

    @Test fun exerciseOptionsSheet() = measure(
        "34-exercise-options-sheet", "ExerciseLibraryScreen / 动作选项",
        "ExerciseConformanceFixture；胸 21；杠铃平板卧推 favorite on / hidden off / assisted off",
        "S1-D92：动作名/副标题及四个即时 toggles；第四个单侧动作按 iOS 补齐，PNG 仅有三个。",
        sheetTag = "exercise-options-content",
    ) {
        val f = ExerciseConformanceFixture().also { releaseFixture = it::close }
        f.room.test { f.room.ok(f.state.useCases.updatePreference(UpdateExercisePreferenceCommand(
            StableExerciseID.parse("fictional-conformance-0"), "杠铃平板卧推", true, false, false, null))) }
        show { ExerciseLibraryScreen(f.state) {} }
        await("exercise-options-fictional-conformance-0")
        compose.waitUntil(15_000) { f.state.preference(StableExerciseID.parse("fictional-conformance-0")).isFavorite }
        node("exercise-library-muscle-胸").performClick()
        node("exercise-options-fictional-conformance-0").performClick()
        "exercise-options-content"
    }

    @Test fun trainingTemplate() = measure(
        "05-training-template", "TemplateListScreen",
        "上肢推/胸/6 动作；下肢力量/大腿/5 动作；全身热身/无重点/4 动作；真实模板 repository",
        "S1 存在训练模板屏，无需 placeholder；副标题为跨学员使用说明；行不显示动作数，重点用大腿。",
    ) {
        val f = TrainingConformanceFixture().also { releaseFixture = it::close }
        f.room.test {
            listOf(Triple("上肢推", setOf(BodyPart.chest), 6), Triple("下肢力量", setOf(BodyPart.thighs), 5),
                Triple("全身热身", emptySet<BodyPart>(), 4)).asReversed().forEachIndexed { i, (name, focus, count) ->
                f.room.time = f.room.now.plusSeconds(i.toLong())
                val t = f.room.ok(f.room.templateUseCases.save(SaveTemplateCommand(null, name, focus, null)))
                val rows = (0 until count).map { n -> TemplateExercise(f.room.ids.newTemplateExerciseID(), t.templateID,
                    null, n.toUInt(), ExerciseSourceKind.sessionOnly, null, NormalizedName.parse("虚构计划动作 $n"), RecordMode.weightReps, emptyList()).toRecord() }
                f.room.ok(f.room.templates.saveContent(SaveTemplateContentCommand(t.templateID, t.revision, emptyList(), rows)))
            }
        }
        show { TemplateListScreen(f.templates, {}, {}) }
        compose.waitUntil(15_000) { f.templates.templates.size == 3 }
        "template-list-content"
    }

    @Test fun cardio() = measure(
        "15-cardio", "ActiveSessionScreen / SetEditor (cardio)",
        "王小明；跑步机；32:00 / 5.0 / 9.4 / 阻力空；未确认",
        "Android 使用训练中组合页面，另有学员/时间/添加动作/结束训练；有氧复用标签-值行，确认文案遵循 iOS；内联 editor 保持既有保存行为。",
    ) {
        val f = TrainingConformanceFixture().also { releaseFixture = it::close }
        f.room.test {
            val row = SessionExercise(f.room.ids.newSessionExerciseID(), f.content.session.sessionID, 0u,
                ExerciseSourceKind.sessionOnly, null, NormalizedName.parse("跑步机"), RecordMode.cardio, null, null, emptyList()).toRecord()
            f.content = f.room.ok(f.room.sessions.saveContent(SaveSessionContentCommand(f.content.session.sessionID,
                f.content.session.revision, emptyList(), listOf(row))))
        }
        show { ActiveSessionScreen(f.state, f.content.session.sessionID, f.exercises, f.templates, {}, {},
            students = StudentRepository(f.room.db, f.room.clock)) }
        await("set-duration")
        listOf("set-duration" to "32:00", "set-distance" to "5.0", "set-speed" to "9.4").forEach { (tag, value) -> node(tag).performTextInput(value) }
        clearComposeFocus()
        "set-resistance"
    }

    @Test fun historyList() = measure(
        "32-training-history-v2", "HistoryListScreen",
        "王小明；2025-09-25/18/11/04（周四）；12/10/11/9 组；58/52/55/47 分钟；近30天；大腿、臀筛选",
        "设计的课程比较/个人最佳不在 S1 HistoryListScreen；保留清除筛选及未扣课说明。4条记录全部适配首屏；scroll range=0 时仅保留一个 viewport；实际滚动范围另记。",
        scrollTag = "history-list-content",
    ) {
        val f = T009Fixture().also { releaseFixture = it::close }
        val students = StudentUseCases(StudentRepository(f.db, f.clock), f.clock, f.ids)
        lateinit var state: HistoryUiState
        f.test {
            f.ok(students.update(f.studentID, StudentDraft("王小明", StudentSex.male)))
            listOf(Triple("04", 9, 47), Triple("11", 11, 55), Triple("18", 10, 52), Triple("25", 12, 58)).forEachIndexed { index, (day, count, minutes) ->
                f.now = Instant.parse("2025-09-${day}T18:00:00Z")
                val c = f.content()
                val row = c.exercises.single()
                val sets = (0 until count).map { n -> row.sets.single().copy(trainingSetID = f.ids.newTrainingSetID(), orderIndex = n.toUInt()) }
                val updated = f.ok(f.sessions.saveContent(SaveSessionContentCommand(c.session.sessionID, c.session.revision, emptyList(), listOf(row.copy(sets = sets)))))
                f.now = f.now.plusSeconds(minutes * 60L)
                f.finish(updated)
                val done = f.ok(f.sessions.loadContent(c.session.sessionID))!!
                val focus = when (index) { 0 -> setOf(BodyPart.thighs, BodyPart.calves); 1 -> setOf(BodyPart.thighs); else -> setOf(BodyPart.thighs, BodyPart.glutes) }
                f.ok(f.historyCases.saveFocusEdit(UpdateHistoryTrainingFocusCommand(done.session.sessionID, done.session.revision, focus)))
            }
            f.now = Instant.parse("2025-09-29T19:00:00Z")
            state = HistoryUiState(f.historyCases, f.studentID, students)
            state.list(HistoryQuery(f.studentID, HistoryWindowDays.days30, setOf(BodyPart.thighs, BodyPart.glutes)))
            check(state.records.size == 4 && state.error == null)
        }
        show { HistoryListScreen(state, f.zone, {}, {}) }
        "history-count"
    }
    private fun active(f: TrainingConformanceFixture) {
        show { ActiveSessionScreen(f.state, f.content.session.sessionID, f.exercises, f.templates, {}, {},
            students = StudentRepository(f.room.db, f.room.clock)) }
        await("session-add-exercise")
        compose.waitUntil(15_000) { !f.state.busy }
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
    }

    private fun swipe(tag: String) {
        compose.mainClock.autoAdvance = true
        node(tag).performScrollTo().assertIsDisplayed().performTouchInput { swipeLeft(startX = width * .9f, endX = width * .5f) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    private fun crop(id: String, label: String, vararg tags: String, parent: Boolean = false): Bitmap {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(320)
        val bounds = tags.map { if (parent) node(it).onParent().fetchSemanticsNode().boundsInRoot else node(it).fetchSemanticsNode().boundsInRoot }
        val top = bounds.minOf { it.top }.toInt().coerceAtLeast(0)
        val bottom = kotlin.math.ceil(bounds.maxOf { it.bottom }.toDouble()).toInt().coerceAtMost(1688)
        check(bottom > top) { "Empty crop for $label: $bounds" }
        val full = node("conformance-viewport").captureToImage().asAndroidBitmap()
        val result = Bitmap.createBitmap(full, 0, top, 780, bottom - top)
        if (result !== full) full.recycle()
        File(p7Output(), "$id.crops.txt").appendText("$label: x=0 y=$top width=780 height=${bottom - top}; tags=${tags.toList()} parent=$parent\n")
        return result
    }

    private fun board(id: String, path: String, composable: String, fixture: String, mismatches: String,
        designHeight: Int? = null, capture: () -> List<Pair<String, Bitmap?>>) {
        val design = checkNotNull(ImageIO.read(File(checkNotNull(System.getProperty("finecoach.storageProjectDirectory"))).parentFile.parentFile.resolve(path)))
        check(design.width == 780 && (designHeight == null || design.height == designHeight)) {
            "Unexpected board dimensions for $path: ${design.width}×${design.height}"
        }
        File(p7Output(), "$id.crops.txt").writeText(
            "Design board ${design.width}×${design.height}px @2x; Android viewport 780×1688px. " +
                "Native-scale state crops in design order (not full-board viewport scaling); labels are artifact annotations.\n")
        val bitmap = P7SheetWriter.stack(capture())
        P7SheetWriter.write(id, bitmap, composable, fixture, mismatches, designPath = path, board = true)
        bitmap.recycle()
    }

    @Test fun todayMultiSession() = board(
        "W08-a-today-multi-session", "design/m1-b-hifi/screens/W08-a-today-multi-session.png", "TodayScreen / 1, 2, 3 active sessions",
        "王小明32分钟；陈嘉怡5分钟（2人）/18分钟（3人）；李思远2分钟；真实 repository；按开始时间升序",
        "PNG 实际含1/2/3人卡片三态，逐态裁剪；S1 hero title 来自训练重点（大腿/胸）而非深蹲训练/上肢训练/卧推训练；保留真实标题。",
    ) {
        val f = TodayConformanceFixture().also { releaseFixture = it::close }
        val now = f.room.time
        val parts = mutableListOf<Pair<String, Bitmap?>>()
        show { com.ignacioli.finecoach.features.today.TodayScreen(f.state) {} }
        await("hero-${f.sessionID.value}")
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        parts += "1人：王小明 / 32分钟" to crop("W08-a-today-multi-session", "1 person", "hero-${f.sessionID.value}")
        compose.mainClock.autoAdvance = true
        var second: SessionID? = null
        f.room.test {
            f.room.student(2)
            f.room.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ? WHERE id = ?", arrayOf("陈嘉怡", f.room.studentID(2).value))
            f.room.time = now.minusSeconds(5 * 60)
            second = f.room.ok(f.room.sessions.startOrOpen(StartOrOpenSessionCommand(f.room.studentID(2), setOf(BodyPart.chest), f.room.time))).sessionID
            f.room.time = now
            f.state.load()
        }
        await("today-hero")
        parts += "2人：王小明32 / 陈嘉怡5分钟" to crop("W08-a-today-multi-session", "2 people", "today-hero")
        compose.mainClock.autoAdvance = true
        f.room.test {
            f.room.db.openHelper.writableDatabase.execSQL("UPDATE sessions SET startedAtUTC = ?, lastCheckpointUTC = ? WHERE id = ?", arrayOf(now.minusSeconds(18 * 60).toString(), now.minusSeconds(18 * 60).toString(), checkNotNull(second).value))
            f.room.student(3)
            f.room.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ? WHERE id = ?", arrayOf("李思远", f.room.studentID(3).value))
            f.room.time = now.minusSeconds(2 * 60)
            f.room.ok(f.room.sessions.startOrOpen(StartOrOpenSessionCommand(f.room.studentID(3), setOf(BodyPart.chest), f.room.time)))
            f.room.time = now
            f.state.load()
        }
        parts += "3人：王小明32 / 陈嘉怡18 / 李思远2分钟" to crop("W08-a-today-multi-session", "3 people", "today-hero")
        parts
    }

    @Test fun unilateralPartialStates() = board(
        "P0-a2b-partial-states", "design/experience-p0/screens/P0-a2b-partial-states.png", "ActiveSessionScreen / SetEditor / swipe / recent undo",
        "单侧深蹲：每侧12.5×10；展开后左12.5右15×10；动作左滑；刚确认组4秒内",
        "设计板 390×860pt（780×1720px，2x）；提示行标签列链接与确认遵循 S1-D99；四态按原始像素裁剪拼接，非整屏映射；动作操作顺序为删除/移入分区；刚确认组展示真实撤销；swipe 行高度/裁剪导致动作名及操作文案部分不可见，保留原始像素。",
        designHeight = 1720,
    ) {
        val id = "P0-a2b-partial-states"
        val f = TrainingConformanceFixture().also { releaseFixture = it::close }
        f.room.test {
            val r = f.squat.copy(sets = listOf(f.squat.sets.single().copy(weightValue = "12.5".toBigDecimal(), repetitionCount = "10".toBigDecimal(), side = SetSide.bilateral, leftValue = "12.5".toBigDecimal(), rightValue = "12.5".toBigDecimal())))
            val section = SectionRecord(f.room.ids.newSectionID(), SessionSectionOwnerKind.session, f.content.session.sessionID, null, "辅助训练", 1u)
            f.content = f.room.ok(f.room.sessions.saveContent(SaveSessionContentCommand(f.content.session.sessionID, f.content.session.revision, listOf(section), listOf(r))))
            f.room.ok(f.exercises.useCases.updatePreference(UpdateExercisePreferenceCommand(checkNotNull(r.sourceID), "深蹲", false, false, false, true)))
        }
        active(f)
        await("set-split")
        val parts = mutableListOf<Pair<String, Bitmap?>>()
        parts += "单侧动作 · 默认左右相同" to crop(id, "same sides", "set-add-editor-content")
        compose.mainClock.autoAdvance = true
        node("set-split").performClick()
        node("set-right-input").performTextReplacement("15")
        clearComposeFocus()
        parts += "单侧动作 · 左右不同（展开后）" to crop(id, "different sides", "set-add-editor-content")
        swipe("session-exercise-${f.squat.sessionExerciseID.value}-swipe")
        parts += "动作行 · 左滑后" to crop(id, "exercise swipe", "session-exercise-${f.squat.sessionExerciseID.value}-swipe")
        compose.mainClock.autoAdvance = true
        node("session-exercise-${f.squat.sessionExerciseID.value}-swipe").performTouchInput { swipeRight() }
        node("set-save").performScrollTo().performClick()
        compose.waitUntil(15_000) { !f.state.busy && f.state.undoableSetID != null }
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(320)
        val set = checkNotNull(f.state.undoableSetID)
        node("session-set-${set.value}").performScrollTo()
        parts += "刚确认的组 · 4秒内" to crop(id, "just confirmed", "session-set-${set.value}")
        parts
    }

    private fun sectionFixture(): TrainingConformanceFixture {
        val f = TrainingConformanceFixture().also { releaseFixture = it::close }
        f.room.test {
            f.room.db.openHelper.writableDatabase.execSQL("UPDATE students SET displayName = ?", arrayOf("李娜"))
            val sid = f.content.session.sessionID
            val auxiliary = SectionRecord(f.room.ids.newSectionID(), SessionSectionOwnerKind.session, sid, null, "辅助训练", 1u)
            val core = SectionRecord(f.room.ids.newSectionID(), SessionSectionOwnerKind.session, sid, null, "核心", 4u)
            fun row(name: String, order: UInt, section: SectionID, mode: RecordMode = RecordMode.weightReps) = SessionExercise(
                f.room.ids.newSessionExerciseID(), sid, order, ExerciseSourceKind.sessionOnly, null, NormalizedName.parse(name), mode, null, section, emptyList()).toRecord()
            val squat = f.squat.copy(sets = (0..2).map { n -> f.squat.sets.single().copy(trainingSetID = f.room.ids.newTrainingSetID(), orderIndex = n.toUInt()) })
            f.content = f.room.ok(f.room.sessions.saveContent(SaveSessionContentCommand(sid, f.content.session.revision, listOf(auxiliary, core), listOf(squat, row("哑铃飞鸟", 2u, auxiliary.sectionID), row("三头下压", 3u, auxiliary.sectionID), row("平板支撑", 5u, core.sectionID, RecordMode.duration)))))
        }
        return f
    }

    @Test fun sectionDeleteConfirmation() = measure(
        "B-a-section-swipe-delete-confirm", "ActiveSessionScreen / FcConfirmationDialog",
        "李娜；深蹲3组120×8；辅助训练含哑铃飞鸟/三头下压；核心含平板支撑；删除分区确认尚未提交",
        "通过真实分区左滑及可见删除分区按钮打开确认框；保留 Android 训练页和 dialog 布局；标题训练重点与PNG空白课不同；实际显示逐组明细及有氧输入。",
        sheetTag = "session-delete-section-confirm-card", designPath = "design/experience-t2/screens/B-a-section-swipe-delete-confirm.png",
    ) {
        val f = sectionFixture()
        active(f)
        swipe("session-section-${f.content.sections.first().sectionID.value}-swipe")
        node("session-section-delete").performClick()
        "session-delete-section-confirm-card"
    }

    @Test fun sectionPartialStates() = board(
        "B-b-partial-states", "design/experience-t2/screens/B-b-partial-states.png", "ActiveSessionScreen / section swipe / completed set swipe / undo",
        "辅助训练分区；深蹲第1组120kg×8；真实左滑、删除组、撤销行；其余状态逐项标 gap；分区标题左滑后名称移出左边界、操作区文案纵向裁剪是产品原状",
        "not in S1: 身体数据单条左滑、身体数据删除后4秒（S2）；not in S1: 模板动作行左滑删除（模板本身已在S1，但当前是动作菜单移除+确认，未实现图示swipe）。",
    ) {
        val id = "B-b-partial-states"
        val f = sectionFixture()
        active(f)
        val parts = mutableListOf<Pair<String, Bitmap?>>()
        val section = "session-section-${f.content.sections.first().sectionID.value}-swipe"
        swipe(section)
        parts += "分区标题 · 左滑后" to crop(id, "section swipe", section)
        val set = f.content.exercises.first().sets.first()
        swipe("session-set-${set.trainingSetID.value}-swipe")
        parts += "已完成的组 · 左滑后（Δ9）" to crop(id, "completed set swipe", "session-set-${set.trainingSetID.value}-swipe")
        compose.mainClock.autoAdvance = true
        node("session-set-delete").performClick()
        await("session-deleted-action")
        compose.waitUntil(15_000) { !f.state.busy }
        parts += "删除后4秒内（Δ9）" to crop(id, "deleted set undo", "session-deleted-action", parent = true)
        parts += "not in S1: 身体数据 · 单条记录左滑后（S2）" to null
        parts += "not in S1: 身体数据 · 删除后4秒内（S2）" to null
        parts += "not in S1: 模板 · 动作行左滑后（现有菜单移除）" to null
        parts
    }

    @Test fun sessionGains() = measure(
        "D-b-session-gains", "SessionSummaryScreen (S1)",
        "完成12组/58分钟；训练重点大腿、臀；私密备注：膝盖内扣，下次降到120kg练动作。；公开总结空",
        "S3-only 区域：本节收获（深蹲新纪录/上次120×8→本次125×5；卧推上次80×8→本次80×10；平板支撑60→75秒）、第25节课累计里程碑及PR badge。S1 时长显示3480秒而非58分钟；S1 summary 未实现生成训练报告/跳过分享，当前为保存并返回今日；templateSlot使用导航中的真实另存模板入口。滚动范围为0时只保留一个viewport，非0时滚到末尾竖拼。",
        scrollTag = "summary-content", designPath = "design/progress-milestones/screens/D-b-session-gains.png",
    ) {
        val f = T009Fixture().also { releaseFixture = it::close }
        lateinit var c: SessionContentRecord
        lateinit var state: SessionSummaryUiState
        f.test {
            state = SessionSummaryUiState(f.historyCases, f.clock)
            c = f.content()
            val r = c.exercises.single()
            c = f.ok(f.sessions.saveContent(SaveSessionContentCommand(c.session.sessionID, c.session.revision, emptyList(), listOf(r.copy(displayNameSnapshot = "深蹲", sets = (0 until 12).map { n -> r.sets.single().copy(trainingSetID = f.ids.newTrainingSetID(), orderIndex = n.toUInt()) } )))))
            f.now = f.now.plusSeconds(58 * 60)
            f.finish(c)
            val done = f.ok(f.sessions.loadContent(c.session.sessionID))!!
            f.ok(f.historyCases.saveSummary(SaveCompletedSessionSummaryCommand(done.session.sessionID, done.session.revision, setOf(BodyPart.thighs, BodyPart.glutes), "", "膝盖内扣，下次降到 120 kg 练动作。", f.now)))
        }
        lateinit var templates: HistoryTemplateState
        f.test { templates = HistoryTemplateState(TemplateUseCases(com.ignacioli.finecoach.storage.repository.TemplateRepository(f.db, f.clock, f.ids, java.util.UUID.fromString(f.db.storeMetadataDao().find(com.ignacioli.finecoach.storage.FineCoachDatabaseFactory.GENERATION_KEY)!!.value)), f.clock), f.clock, f.ids) }
        show { SessionSummaryScreen(state, c.session.sessionID, {}, {}) { state.detail?.let { HistoryTemplateEntry(templates, it.content) } } }
        await("summary-save")
        "summary-content"
    }

    @Test fun editOccurrenceScope() = measure(
        "24-edit-occurrence-scope", "AppointmentEditorScreen / FcBottomSheet",
        "张伟；2025-09-27 周六 15:00；60 分钟；大腿、臀；每隔两天直到 2025-10-30；打开提醒后保存，范围面板未落盘",
        "画板高 900pt，Android viewport 844pt。受影响节数是真实 series 的 scheduled 非例外数，不改成画板上的 12。",
        sheetTag = "appointment-scope", designPath = "design/m1-b-hifi/screens/24-edit-occurrence-scope.png",
    ) {
        val day = java.time.LocalDate.of(2025, 9, 27)
        val f = S2ScreenFixture(day, todayHero = false).also { releaseFixture = it::close }
        lateinit var first: com.ignacioli.finecoach.core.domain.appointment.Appointment
        f.room.test {
            val existing = f.room.ok(f.appointments.all()).first { it.startTime == java.time.LocalTime.of(15, 0) && it.date == day }
            f.room.ok(f.appointments.deleteFuture(existing.id, true))
            first = f.room.ok(f.appointments.createRecurring(com.ignacioli.finecoach.core.domain.appointment.RecurrenceSeries(
                UUID.randomUUID(), f.room.studentID(2), com.ignacioli.finecoach.core.domain.appointment.RecurrenceInterval.everyTwoDays,
                com.ignacioli.finecoach.core.domain.appointment.RecurrenceTermination.EndDate(java.time.LocalDate.of(2025, 10, 30)),
                java.time.LocalTime.of(15, 0), defaultReminderEnabled = false, createdAtUTC = f.room.time, updatedAtUTC = f.room.time),
                day, setOf(BodyPart.thighs, BodyPart.glutes))).first()
        }
        val state = com.ignacioli.finecoach.features.appointments.AppointmentEditorState(f.appointments, f.students, f.room.clock, f.zone, day, first.id)
        show { com.ignacioli.finecoach.features.appointments.AppointmentEditorScreen(state, {}, {}) }
        compose.waitUntil(15_000) { state.loaded }
        compose.runOnIdle { state.reminderEnabled = true }
        node("appointment-save").performClick()
        compose.waitUntil(15_000) { state.scopeRequested }
        "appointment-scope"
    }

    @Test fun courseActionSheet() = measure(
        "18-course-action-sheet-s2", "TodayS2Screen / CourseActionSheet",
        "2025-08-31 周日；王小明进行中 32 分钟大腿；张伟 15:00 60 分钟大腿、臀；未来误建可删",
        "删除误建是 T002 已批准的 B 行；面板盖在今日上。",
        sheetTag = "course-sheet", designPath = "design/m1-b-hifi/screens/18-course-action-sheet-s2.png",
    ) {
        val f = S2ScreenFixture().also { releaseFixture = it::close }
        val credits = com.ignacioli.finecoach.core.application.CreditUseCases(
            com.ignacioli.finecoach.storage.repository.CoursePackageRepository(f.room.db, f.room.clock, f.room.ids, f.zone), f.room.clock, f.room.ids, f.zone)
        lateinit var row: com.ignacioli.finecoach.core.domain.appointment.Appointment
        f.room.test {
            row = f.room.ok(f.appointments.all()).first { it.startTime == java.time.LocalTime.of(15, 0) }
            f.room.ok(f.appointments.updateTrainingFocus(row.id, setOf(BodyPart.thighs, BodyPart.glutes)))
            f.room.ok(credits.createActivePackage(row.studentID, null, 5))
        }
        val actions = com.ignacioli.finecoach.features.appointments.CourseActionState(row.id, f.appointments, credits, f.students, f.room.clock, f.zone)
        show {
            com.ignacioli.finecoach.features.today.TodayS2Screen(f.training, f.list, {}, {}, {}, {})
            com.ignacioli.finecoach.features.appointments.CourseActionSheet(actions, {}, {}, {}, {})
        }
        compose.waitUntil(15_000) { actions.row != null && actions.deletable && actions.name.isNotBlank() }
        "course-sheet"
    }

@Test fun settingsBackupS4() = measure("42-settings-s4", "ReminderSettingsWithBackup",
    "虚构通知状态 enabled；S4-D10 备份行单行且无日期副标题", "负责人看图 PENDING。",
    designPath="design/m1-b-hifi/screens/42-settings-s4.png") {
    val state=com.ignacioli.finecoach.features.settings.ReminderSettingsState { com.ignacioli.finecoach.features.settings.ReminderSettingsState.Status.enabled }
    show { com.ignacioli.finecoach.features.settings.ReminderSettingsWithBackup(state,{},onBackup={},onOpenSettings={false}) }
    compose.waitUntil(15_000) { state.status!=null }
    "settings-backup"
}
@Test fun backupRestoreSuccessS4() = measure("39-backup-restore-success", "BackupScreen success",
    "fictional-data 注入 restore success，经 pick/request/confirm 同一 state flow", "复用 DS-INLINE-RESULT；负责人看图 PENDING。",
    scrollTag="backup-content",designPath="design/m1-b-hifi/screens/39-backup-restore-success.png") {
    val state=com.ignacioli.finecoach.features.backup.BackupState(object: com.ignacioli.finecoach.platform.files.BackupFiles {
        override suspend fun create(name:String,content:ByteArray)=false
        override suspend fun open()=byteArrayOf(70,67,66,75)
    },object: com.ignacioli.finecoach.storage.backup.BackupOperations {
        override suspend fun export(password:String)=byteArrayOf()
        override suspend fun restore(content:ByteArray,password:String) {}
    })
    kotlinx.coroutines.runBlocking { state.pick(); state.requestRestore(); state.confirmRestore() }
    show { com.ignacioli.finecoach.features.backup.BackupScreen(state,{}) }
    "backup-content"
}
@Test fun backupRestoreConfirmationS4() = measure("38-backup-restore-confirm", "BackupScreen confirmation",
    "fictional-data; request only, no data mutation", "S4-D09 批准恢复确认画板；按 DS-CONFIRM-DIALOG 与 iOS 确认文案。",sheetTag="backup-confirm",designPath="design/m1-b-hifi/screens/38-backup-restore-confirm.png") {
    val state=backupFailureFixture()
    kotlinx.coroutines.runBlocking { state.pick(); state.requestRestore() }
    show { com.ignacioli.finecoach.features.backup.BackupScreen(state,{}) }
    "backup-confirm-accept"
}

    @Test fun settingsReminders() = measure(
        "42-settings-s2", "ReminderSettingsScreen",
        "通知权限已允许；副标题「提醒已开启」；不写 Room",
        "S2-D01 只留通知行；没有备份、关于或其他设置项。",
        designPath = "design/m1-b-hifi/screens/42-settings-s2.png",
    ) {
        val state = com.ignacioli.finecoach.features.settings.ReminderSettingsState { com.ignacioli.finecoach.features.settings.ReminderSettingsState.Status.enabled }
        show { com.ignacioli.finecoach.features.settings.ReminderSettingsScreen(state, {}) { false } }
        compose.waitUntil(15_000) { state.status != null }
        "settings-content"
    }

    @Test fun settingsNotificationDenied() = measure(
        "43-settings-notification-denied-s2", "ReminderSettingsScreen",
        "通知权限已拒绝；FcStatus.PermissionDenied 与「前往设置」；不写 Room",
        "README §7.2 状态文字是「权限拒绝」；42/43 画板写「权限已拒绝」。不改共享状态文案。",
        designPath = "design/m1-b-hifi/screens/43-settings-notification-denied-s2.png",
    ) {
        val state = com.ignacioli.finecoach.features.settings.ReminderSettingsState { com.ignacioli.finecoach.features.settings.ReminderSettingsState.Status.denied }
        show { com.ignacioli.finecoach.features.settings.ReminderSettingsScreen(state, {}) { false } }
        compose.waitUntil(15_000) { state.status != null }
        "settings-notifications"
    }

    @Test fun ad02DateAndTimePickers() {
        val day = java.time.LocalDate.of(2025, 9, 27)
        val f = S2ScreenFixture(day, todayHero = false).also { releaseFixture = it::close }
        val state = com.ignacioli.finecoach.features.appointments.AppointmentEditorState(f.appointments, f.students, f.room.clock, f.zone, day).apply {
            studentID = f.room.studentID(2); time = java.time.LocalTime.of(16, 0)
            focus = setOf(BodyPart.thighs, BodyPart.glutes)
        }
        show { com.ignacioli.finecoach.features.appointments.AppointmentEditorScreen(state, {}, {}) }
        compose.waitUntil(15_000) { state.loaded }
        node("appointment-date").performScrollTo().performClick()
        await("appointment-date-picker")
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        val date = node("conformance-viewport").captureToImage().asAndroidBitmap()
        compose.mainClock.autoAdvance = true
        node("appointment-time").performScrollTo().performClick()
        await("appointment-time-clock")
        compose.runOnIdle { simulateConformanceStatusBar(compose.activity) }
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        val base = node("conformance-viewport").captureToImage().asAndroidBitmap()
        val time = captureSheet(base, "appointment-time-clock")
        val stacked = P7SheetWriter.stack(listOf("日期：行内展开" to date, "时间：24 小时表盘" to time))
        P7SheetWriter.writeUnscaled("AD-02-date-time-picker", stacked, "AppointmentEditorScreen / FcAppointmentDatePicker / FcAppointmentTimePicker",
            "张伟；2025-09-27；开始时间 16:00；日期在行下展开，时间是 M3 24 小时弹窗",
            "批准画板宽 2753px，含课包日期与说明；Android 只拼安排页的日期展开和时间弹窗，原始像素并排，不缩放画板。",
            "design/android-differences/screens/AD-02-date-time-picker.png")
        stacked.recycle()
    }

    @Test fun trainingHistoryCompareEntry() = measure(
        "07-training-history", "HistoryListScreen",
        "虚构学员；可见「选择」进入两节课比较",
        "07 是已批准历史画板。课程比较在选择模式里，默认列表只增加可见的「选择」。",
        scrollTag = "history-list-content",
        designPath = "design/m1-b-hifi/screens/07-training-history.png",
    ) {
        val f = T009Fixture().also { releaseFixture = it::close }
        lateinit var progress: ProgressUseCases
        val state = HistoryUiState(f.historyCases, f.studentID)
        f.test {
            f.finish(f.content())
            progress = ProgressUseCases(f.history, f.sessions)
        }
        show { HistoryListScreen(state, f.zone, {}, {}, progress) }
        "history-list-trailing"
    }

    @Test fun bodyDataList() = measure(
        "06-body-data", "BodyDataScreen",
        "虚构学员；内置指标列表，没有录入数值",
        "06 为已批准身体数据画板。本捕获是空列表，录入和删除在 G4。",
        scrollTag = "body-list",
        designPath = "design/m1-b-hifi/screens/06-body-data.png",
    ) {
        val f = T009Fixture().also { releaseFixture = it::close }
        val state = com.ignacioli.finecoach.features.body.BodyDataState(f.studentID,
            BodyDataUseCases(com.ignacioli.finecoach.storage.repository.BodyDataRepository(f.db, f.clock), f.clock, f.zone) { java.util.UUID.randomUUID() }, students = StudentUseCases(com.ignacioli.finecoach.storage.repository.StudentRepository(f.db, f.clock), f.clock, f.ids))
        f.test { state.load() }
        show { com.ignacioli.finecoach.features.body.BodyDataScreen(state) {} }
        "body-custom"
    }

    @Test fun insightsList() = measure(
        "E-a2-insights-list", "InsightsListScreen",
        "虚构学员；课包余额 1；完整列表按课包分组",
        "E-a2 是需要留意完整列表。这一张是虚构一条课包提示，供负责人并排看，不是严格门禁。",
        designPath = "design/insights/screens/E-a2-insights-list.png",
    ) {
        val board = insightBoard()
        show { InsightsListScreen(board, {}, {}) }
        "insights-list-content"
    }

    @Test fun insightsSwipe() = measure(
        "E-d-insights-swipe-snooze", "InsightTodaySection",
        "虚构学员；部分左滑露出暂不提醒胶囊；本测试捕获外观，不断言暂不提醒存储",
        "E-d 画板高 620dp，P7 视口仍是 844dp。胶囊是左滑露出的可见操作。",
        designPath = "design/insights/screens/E-d-insights-swipe-snooze.png",
    ) {
        val board = insightBoard()
        val key = "package:${board.visible().single().studentID.value}"
        show { InsightTodaySection(board, {}, {}) }
        compose.onNodeWithTag("insights.row.$key").performTouchInput { swipeLeft(startX = right, endX = right - 180f) }
        "insights.snooze.$key"
    }

    private fun insightBoard(): InsightBoardState {
        val f = T009Fixture().also { releaseFixture = it::close }
        val zone = ZoneId.of("Asia/Shanghai")
        lateinit var board: InsightBoardState
        f.test {
            f.now = Instant.parse("2025-08-31T04:00:00Z")
            val students = StudentUseCases(StudentRepository(f.db, f.clock), f.clock, f.ids)
            val student = f.ok(students.create(StudentDraft("虚构甲", StudentSex.undisclosed))).studentID
            val credits = CreditUseCases(CoursePackageRepository(f.db, f.clock, f.ids, zone), f.clock, f.ids, zone)
            f.ok(credits.createActivePackage(student, "虚构课包", 1, endDate = LocalDate.of(2025, 11, 2)))
            val folder = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "p7-insights-${UUID.randomUUID()}").apply { mkdirs() }
            val store = InsightLocalStateStore(folder)
            store.markFirstNudgePlayed()
            val generation = UUID.fromString(f.db.storeMetadataDao().find(FineCoachDatabaseFactory.GENERATION_KEY)!!.value)
            board = InsightBoardState(InsightUseCases(StudentRepository(f.db, f.clock), ProgressUseCases(f.history, f.sessions),
                AppointmentRepository(f.db, f.clock, f.ids, generation, f.sessions, zone), credits,
                { ApplicationResult.Success(emptySet()) }, store::activeKeys, store::snooze, store::unsnooze,
                store::firstNudgePlayed, store::markFirstNudgePlayed), students, { ApplicationResult.Success(emptyList()) }, f.clock, zone)
            board.load()
        }
        return board
    }
}
