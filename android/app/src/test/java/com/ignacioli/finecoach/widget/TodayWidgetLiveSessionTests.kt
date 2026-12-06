// fictional-data: all students, appointments and clock values below are invented.
package com.ignacioli.finecoach.widget

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.runComposition
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.S1Runtime
import com.ignacioli.finecoach.core.application.*
import com.ignacioli.finecoach.core.domain.appointment.*
import com.ignacioli.finecoach.core.domain.common.StudentID
import com.ignacioli.finecoach.designsystem.FcWidgetTokens
import java.time.*
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-xhdpi")
class TodayWidgetLiveSessionTests {
    @Test fun startupReadsOnceAndEachInvalidationReadsOnce() = live { renders ->
        renders.expect { "今天还有 1 节" in it }
        assertEquals(1, reads.get())
        rows.set(rows.get() + row(2)); refresher.refresh()
        renders.expect { "今天还有 2 节" in it }
        assertEquals(2, reads.get())
        rows.set(emptyList()); refresher.refresh()
        renders.expect { "今天没有课" in it }
        assertEquals(3, reads.get())
    }
    private class Fixture {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val zone = ZoneId.of("Asia/Shanghai")
        val time = AtomicReference(Instant.parse("2026-12-05T06:00:00Z"))
        val reads = AtomicInteger()
        val category = AtomicReference<Int?>(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
        val state = AtomicReference(InstallState.COACH)
        val failure = AtomicReference("")
        val student = StudentID.fromUUID(UUID(0, 1))
        fun row(index: Long) = Appointment(UUID(0, index), student, date = LocalDate.of(2026, 12, 5),
            startTime = LocalTime.of(15 + index.toInt(), 0), createdAtUTC = time.get(), updatedAtUTC = time.get())
        val rows = AtomicReference(listOf(row(1)))
        val widget = TodayWidget(time::get, { zone }, { context, now, zone ->
            reads.incrementAndGet()
            if (S1Runtime.restoreInProgress) TodayWidgetData.read(context, now, zone) else {
                TodayWidgetData.read(state.get(), now, zone, {
                    if (failure.get() == "result") ApplicationResult.Failure(ApplicationError(ApplicationErrorCode.persistenceFailed))
                    else ApplicationResult.Success(rows.get())
                }, {
                    ApplicationResult.Success(if (failure.get() == "names") emptyMap() else mapOf(student to "虚构学员"))
                })
            }
        }, { _, _ -> category.get() })
        // Keep the real refresh path (including its invalidation); isolate host delivery and alarms.
        val refresher = TodayWidgetRefresher(context, enabled = { true }, now = time::get, zone = { zone },
            read = { _, _ -> null }, update = {}, schedule = {})
    }
    private fun live(check: suspend Fixture.(Channel<Set<String>>) -> Unit) = runBlocking {
        withTimeout(15_000) {
            val fixture = Fixture()
            val renders = Channel<Set<String>>(Channel.UNLIMITED)
            val job = launch(Dispatchers.Default) {
                fixture.widget.runComposition(fixture.context, sizes = listOf(FcWidgetTokens.small)).collect { remote ->
                    val root = remote.apply(fixture.context, FrameLayout(fixture.context))
                    val texts = mutableSetOf<String>()
                    fun walk(view: View) {
                        if (view is TextView) texts.add(view.text.toString())
                        if (view is ViewGroup) for (index in 0 until view.childCount) walk(view.getChildAt(index))
                    }
                    walk(root)
                    renders.send(texts)
                }
            }
            try { fixture.check(renders) } finally { job.cancelAndJoin(); renders.close() }
        }
    }
    private suspend fun Channel<Set<String>>.expect(predicate: (Set<String>) -> Boolean) {
        withTimeout(5_000) {
            while (!predicate(receive())) { /* Ignore an intermediate render while a read completes. */ }
        }
    }
    @Test fun liveSessionRereadsAfterCreateCompleteAndCancel() = live { renders ->
        renders.expect { "今天还有 1 节" in it }
        val before = reads.get()
        rows.set(rows.get() + row(2)); refresher.refresh()
        renders.expect { "今天还有 2 节" in it }
        assertTrue("Refresh must re-read the source in the same composition", reads.get() > before)
        rows.set(rows.get().mapIndexed { index, row -> if (index == 0) row.copy(status = AppointmentStatus.completed) else row })
        refresher.refresh()
        renders.expect { "今天还有 1 节" in it && "17:00" in it }
        rows.set(rows.get().map { if (it.status == AppointmentStatus.scheduled) it.copy(status = AppointmentStatus.cancelled) else it })
        refresher.refresh()
        renders.expect { "今天的课都上完了" in it }
    }
    @Test fun liveSessionAlarmRefreshUsesNewClockForNextEntryAndDate() = live { renders ->
        rows.set(listOf(row(1), row(2)))
        renders.expect { "16:00" in it }
        time.set(rows.get().first().startInstant(zone).plusSeconds(1)); refresher.refresh()
        renders.expect { "17:00" in it && "今天还有 2 节" in it }
        time.set(time.get().atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant())
        refresher.refresh()
        renders.expect { "今天没有课" in it }
    }
    @Test fun liveSessionRefreshRechecksHostBeforeShowingNames() = live { renders ->
        renders.expect { "虚构学员" in it }
        for (host in listOf(null, AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD, 0)) {
            category.set(host); refresher.refresh()
            renders.expect { "虚构学员" !in it && "16:00" in it }
            category.set(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN); refresher.refresh()
            renders.expect { "虚构学员" in it }
        }
    }
    @Test fun liveSessionRefreshFailsClosedAndRecovers() = live { renders ->
        renders.expect { "虚构学员" in it }
        for (mode in listOf("result", "names")) {
            failure.set(mode); refresher.refresh()
            renders.expect { "打开 App 查看今天的课" in it && "虚构学员" !in it }
            failure.set(""); refresher.refresh(); renders.expect { "虚构学员" in it }
        }
        for (install in listOf(InstallState.VIEWER, InstallState.UNSELECTED)) {
            state.set(install); refresher.refresh()
            renders.expect { "打开 App 查看今天的课" in it && "虚构学员" !in it }
            state.set(InstallState.COACH); refresher.refresh(); renders.expect { "虚构学员" in it }
        }
        try {
            S1Runtime.beginRestore(); refresher.refresh()
            renders.expect { "打开 App 查看今天的课" in it && "虚构学员" !in it }
        } finally { S1Runtime.endRestore() }
        refresher.refresh(); renders.expect { "虚构学员" in it }
    }
}
