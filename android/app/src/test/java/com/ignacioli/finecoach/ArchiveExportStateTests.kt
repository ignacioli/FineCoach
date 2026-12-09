// fictional-data: synthetic export projection, passwords and document adapters only.
package com.ignacioli.finecoach

import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.features.archiveexport.*
import com.ignacioli.finecoach.platform.files.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36])
class ArchiveExportStateTests {
    private val cache get()=ApplicationProvider.getApplicationContext<Context>().cacheDir
    @Test fun groupAndMetricIntentAndDependencies() {
        val s=archiveFixture()
        s.toggle(ArchiveModule.trainingRecords)
        assertFalse(ArchiveModule.trends in s.effective); assertFalse(ArchiveModule.exerciseInfo in s.effective)
        assertTrue(ArchiveModule.trends in s.selection.selected)
        s.toggle(ArchiveModule.trainingRecords); assertTrue(ArchiveModule.trends in s.effective)
        s.toggleMetric("fictional-metric"); assertFalse(ArchiveModule.bodyData in s.effective)
        s.toggleGroup(2); assertTrue(ArchiveModule.bodyData in s.effective)
        s.toggleGroup(0); assertFalse(ArchiveModule.sex in s.effective)
        s.toggle(ArchiveModule.displayName); s.toggleGroup(0); assertTrue(ArchiveModule.sex in s.effective)
        s.expand(1); assertTrue(1 in s.expanded)
        s.showExclusions=true; assertTrue(s.showExclusions); s.leave()
    }
    @Test fun passwordPolicyCallsCodecOnlyAfterValidConfirmation() = runBlocking {
        var calls=0
        val s=archiveFixture { frames,password ->
            calls++
            assertTrue(frames.isNotEmpty())
            assertTrue(password=="fictional-password")
            com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec.encode(frames,password)
        }; s.preview(); s.continueFlow(); s.continueFlow()
        s.password="short"; s.confirmation="short"; s.generate()
        assertEquals(ArchiveExportStep.password,s.step)
        assertEquals(R.string.archive_export_error_password_short,s.passwordIssueRes)
        assertEquals(0,calls)
        s.password="fictional-password"; s.confirmation="fictional-different"; s.generate()
        assertEquals(ArchiveExportStep.password,s.step)
        assertEquals(R.string.archive_export_error_password_mismatch,s.passwordIssueRes)
        s.confirmation=s.password; s.generate()
        assertEquals(ArchiveExportOutcome.generated,s.outcome); assertEquals(1,calls)
        val files=File(cache,TempArchiveLease.DIRECTORY).walkTopDown().filter { it.isFile }.toList()
        assertTrue(files.isNotEmpty()); assertTrue(files.all { it.name.matches(Regex("FineCoach-(?:档案|Archive)-[0-9]{8}-[0-9]{4}\\.fcarchive")) })
        assertTrue(s.password.isEmpty() && s.confirmation.isEmpty())
        s.leave(); assertTrue(files.none { it.exists() })
    }
    @Test fun safCancellationAndSuccessAreDistinctAndOrphansAreCleaned() = runBlocking {
        val s=archiveFixture(); s.preview(); s.continueFlow(); s.continueFlow(); s.password="fictional-password"; s.confirmation=s.password; s.generate()
        val share=object:ArchiveExportFiles { override suspend fun share(files:List<File>):ArchiveExportHandoff = error("Unexpected share adapter") }
        for(result in listOf(false,true)) {
            val files=object:BackupFiles {
                override suspend fun create(name:String,content:ByteArray):Boolean { assertTrue(content.size>82); return result }
                override suspend fun open():ByteArray? = error("Unexpected read adapter")
            }
            s.deliver(cache,share,files)
            assertEquals(if(result) ArchiveExportOutcome.handedToSystem else ArchiveExportOutcome.cancelled,s.outcome)
            assertTrue(File(cache,TempArchiveLease.DIRECTORY).walkTopDown().none { it.isFile })
        }
        val orphan=TempArchiveLease(cache).write("FineCoach-档案-20260901-1200.fcarchive",byteArrayOf(1,2,3))
        val enOrphan=TempArchiveLease(cache).write("FineCoach-Archive-20260901-1200.fcarchive",byteArrayOf(1,2,3))
        TempArchiveLease.cleanupOrphans(cache); assertFalse(orphan.exists()); assertFalse(enOrphan.exists()); s.leave()
    }
    @Test fun backClearsPasswordsAndPreservesSnapshotUntilSelection() = runBlocking {
        val s=archiveFixture(); s.preview(); val preview=s.previewFrames
        s.continueFlow(); s.continueFlow(); s.password="fictional-password"; s.confirmation=s.password
        assertFalse(s.back()); assertTrue(s.password.isEmpty() && s.confirmation.isEmpty())
        assertTrue(s.previewFrames===preview); assertFalse(s.back()); assertFalse(s.back()); assertTrue(s.back())
        s.leave(); assertTrue(s.previewFrames.isEmpty())
    }
}
