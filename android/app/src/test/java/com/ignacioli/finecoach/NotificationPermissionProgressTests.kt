// fictional-data: synthetic process identities and permission results only.
package com.ignacioli.finecoach

import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.features.settings.ReminderSettingsState
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN")
class NotificationPermissionProgressTests {
    private var previousLocale: Locale? = null
    @Before fun lockChineseLocale() { previousLocale = Locale.getDefault(); Locale.setDefault(Locale.SIMPLIFIED_CHINESE) }
    @After fun restoreLocale() { previousLocale?.let(Locale::setDefault) }
    @Test fun rotationKeepsRequestAndLateResultInSameRevisionDomain() {
        val original = NotificationPermissionProgress("fictional-process")
        original.complete(); original.begin()
        val saved = Bundle().also(original::save)
        val recreated = NotificationPermissionProgress("fictional-process").also { it.restore(saved) }
        assertTrue(recreated.inFlight); assertEquals(original.revision, recreated.revision)
        recreated.complete()
        assertFalse(recreated.inFlight); assertEquals(original.revision + 1, recreated.revision)
    }
    @Test fun processDeathDropsLostRequestButPreservesRevisionForCurrentStateRead() {
        val original = NotificationPermissionProgress("fictional-old-process")
        original.complete(); original.begin()
        val recreated = NotificationPermissionProgress("fictional-new-process").also { it.restore(Bundle().also(original::save)) }
        assertFalse(recreated.inFlight); assertEquals(1, recreated.revision)
    }
    @Test fun failedPostSaveReadUsesSettingsFailureAndRetry() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var fail = true
        val state = ReminderSettingsState { if (fail) throw IllegalStateException("fictional read failure") else ReminderSettingsState.Status.denied }
        state.refresh()
        assertEquals("读取通知设置失败，请重试。", state.error(context)); assertNull(state.status)
        fail = false; state.refresh()
        assertNull(state.error(context)); assertEquals(ReminderSettingsState.Status.denied, state.status)
    }
}
