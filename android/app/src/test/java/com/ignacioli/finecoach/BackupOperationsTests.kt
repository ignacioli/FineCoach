// fictional-data: isolated Room databases and checked-in public golden only.
package com.ignacioli.finecoach

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ignacioli.finecoach.backup.*
import com.ignacioli.finecoach.storage.*
import com.ignacioli.finecoach.storage.backup.*
import com.ignacioli.finecoach.core.interop.fcbk.*
import java.io.File
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36])
class BackupOperationsTests {
    @Test fun adapterReopensLiveGraphAfterCommittedRestoreAndCanExportIt() = scenario(false)
    @Test fun confirmedRestoreFinishesGraphBindingWhenCallerIsCancelled() = scenario(true)
    private fun scenario(cancelCaller: Boolean) = backupTest { context ->
        context.databaseList().filter { it == FineCoachDatabaseFactory.DATABASE_NAME || it.startsWith("restore-") }.forEach { context.deleteDatabase(it) }
        File(context.filesDir,"backup-generations").deleteRecursively()
        var current=FineCoachDatabaseFactory.create(context)
        S1Runtime.resetForTest()
        var paused=0; var resumed=0; var refreshed=false; var widgetRefreshes=0
        try { runBlocking {
            current.openHelper.writableDatabase
            val caller=Job()
            val operations=RoomBackupOperations(context,{ current },{ reopened ->
                current=reopened
                val graph=S1Runtime.replace(reopened,context)
                assertTrue(graph.database === reopened)
                refreshed=true
            },beforeRestore={ paused++; S1Runtime.beginRestore(); if(cancelCaller) caller.cancel() },afterRestore={ resumed++; S1Runtime.endRestore() }, widgets=com.ignacioli.finecoach.core.application.WidgetRefreshPort { assertFalse(S1Runtime.restoreInProgress); widgetRefreshes++ })
            val incoming=FcbkCodec.encode(goldenFrames(),password(),InteropRandom { n -> ByteArray(n) { it.toByte() } })
val outcome=runCatching { withContext(caller) { operations.restore(incoming,password()) } }
if(cancelCaller) assertTrue(outcome.exceptionOrNull() is CancellationException) else outcome.getOrThrow()
assertFalse(S1Runtime.restoreInProgress)
            assertEquals(1,widgetRefreshes); assertTrue(refreshed); assertEquals(1,paused); assertEquals(1,resumed)
            sameFrames(goldenFrames(),BackupInventoryMapper.collect(current))
            sameFrames(goldenFrames(),FcbkCodec.decode(operations.export(password()),password()))
        } } finally {
            current.close(); S1Runtime.resetForTest()
            context.databaseList().filter { it == FineCoachDatabaseFactory.DATABASE_NAME || it.startsWith("restore-") }.forEach { context.deleteDatabase(it) }
            File(context.filesDir,"backup-generations").deleteRecursively()
        }
    }
}
