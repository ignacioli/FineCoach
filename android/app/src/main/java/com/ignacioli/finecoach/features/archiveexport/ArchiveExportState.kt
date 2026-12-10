package com.ignacioli.finecoach.features.archiveexport

import androidx.annotation.StringRes
import androidx.compose.runtime.*
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.interop.fcbk.InteropFrame
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.platform.files.*
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.*

enum class ArchiveExportStep { selection, preview, warning, password, delivery }
enum class ArchiveExportOutcome { generated, handedToSystem, cancelled, failed }
class ArchiveExportState(val source: ArchiveSource, private val identity: () -> ArchiveIdentity,
    private val now: () -> Instant, private val zone: ZoneId, private val cache: File,
    private val encode: (List<InteropFrame>, String) -> ByteArray = { frames,password -> FcpaCodec.encode(frames,password) }) {
    var selection by mutableStateOf(ArchiveSelection()); private set
    var expanded by mutableStateOf(emptySet<Int>()); private set
    var showExclusions by mutableStateOf(false)
    var step by mutableStateOf(ArchiveExportStep.selection); private set
    var outcome by mutableStateOf<ArchiveExportOutcome?>(null); private set
    var password by mutableStateOf("")
    var confirmation by mutableStateOf("")
    @get:StringRes
    var passwordIssueRes by mutableStateOf<Int?>(null); private set
    var busy by mutableStateOf(false); private set
    private var snapshot: List<InteropFrame>? = null
    private var snapshotAt: Instant? = null
    private var encrypted: ByteArray? = null
    private var lease: TempArchiveLease? = null
    private var generatedFile: File? = null
    val groups = listOf(listOf(ArchiveModule.displayName,ArchiveModule.sex),listOf(ArchiveModule.trainingRecords,ArchiveModule.trends,ArchiveModule.summaries,ArchiveModule.exerciseInfo),listOf(ArchiveModule.bodyData))
    val effective get()=selection.effective(source)
    val previewFrames get()=snapshot.orEmpty()
    fun toggle(module: ArchiveModule) { if(step == ArchiveExportStep.selection && !busy) selection=selection.toggle(module) }
    fun toggleMetric(id: String) { if(step == ArchiveExportStep.selection && !busy) {
        val selected=if(ArchiveModule.bodyData in selection.selected) selection.metrics ?: source.bodyMetrics.map { it.identity }.toSet() else emptySet()
        selection=selection.copy(selected=selection.selected+ArchiveModule.bodyData,metrics=if(id in selected) selected-id else selected+id)
    } }
    fun expand(group: Int) { expanded=if(group in expanded) expanded-group else expanded+group }
    fun toggleGroup(group: Int) {
        val items=groups[group]
        val all=items.all { it in effective } && (group != 2 || source.bodyMetrics.all { selection.metrics == null || it.identity in selection.metrics!! }); items.forEach { if(all == (it in selection.selected)) selection=selection.toggle(it) }
        if(group == 2 && ArchiveModule.bodyData in selection.selected) selection=selection.copy(metrics=null)
    }
    suspend fun preview() {
        if(busy || effective.isEmpty() || step != ArchiveExportStep.selection) return
        busy=true
        try {
            val at=now()
            snapshot=withContext(Dispatchers.IO) { ArchiveProjection.frames(source,selection,identity(),at) }
            snapshotAt=at; step=ArchiveExportStep.preview
        } catch(cancelled: CancellationException) { throw cancelled
        } catch(_: Exception) { outcome=ArchiveExportOutcome.failed
        } finally { busy=false }
    }
    fun continueFlow() { if(!busy) step=when(step) { ArchiveExportStep.preview -> ArchiveExportStep.warning; ArchiveExportStep.warning -> ArchiveExportStep.password; else -> step } }
    fun back(): Boolean {
        if(busy) return false
        password=""; confirmation=""; passwordIssueRes=null
        step=when(step) { ArchiveExportStep.preview -> ArchiveExportStep.selection; ArchiveExportStep.warning -> ArchiveExportStep.preview; ArchiveExportStep.password -> ArchiveExportStep.warning; else -> return true }
        return false
    }
    suspend fun generate(locale: Locale = Locale.getDefault()) {
        if(busy || step != ArchiveExportStep.password) return
        val normalized=Normalizer.normalize(password,Normalizer.Form.NFC)
        val iterator=android.icu.text.BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(normalized); var count=0; iterator.first()
        while(iterator.next() != android.icu.text.BreakIterator.DONE) count++
        passwordIssueRes=when { count<8 -> R.string.archive_export_error_password_short; normalized != Normalizer.normalize(confirmation,Normalizer.Form.NFC) -> R.string.archive_export_error_password_mismatch; else -> null }
        if(passwordIssueRes != null) return
        busy=true
        try {
            val frames=checkNotNull(snapshot)
            encrypted=withContext(Dispatchers.Default) { encode(frames,normalized) }
            withContext(Dispatchers.IO) {
                val activeLease=TempArchiveLease(cache)
                lease=activeLease
                generatedFile=activeLease.write(ArchiveProjection.fileName(checkNotNull(snapshotAt),zone,locale),checkNotNull(encrypted))
            }
            outcome=ArchiveExportOutcome.generated; step=ArchiveExportStep.delivery
        } catch(cancelled: CancellationException) { withContext(NonCancellable+Dispatchers.IO) { lease?.close(); lease=null; generatedFile=null; encrypted?.fill(0); encrypted=null }; throw cancelled
        } catch(_: Exception) { lease?.close(); lease=null; generatedFile=null; encrypted?.fill(0); encrypted=null; passwordIssueRes=R.string.archive_export_error_generate_failed
        } finally { password=""; confirmation=""; busy=false }
    }
    suspend fun deliver(cache: File, share: ArchiveExportFiles, save: BackupFiles? = null, locale: Locale = Locale.getDefault()) {
        if(busy || step != ArchiveExportStep.delivery) return
        busy=true
        try {
            val bytes=checkNotNull(encrypted)
            val name=ArchiveProjection.fileName(checkNotNull(snapshotAt),zone,locale)
            val activeLease=lease ?: withContext(Dispatchers.IO) { TempArchiveLease(cache) }.also { lease=it }
            val handed=try {
                val file=generatedFile ?: withContext(Dispatchers.IO) { activeLease.write(name,bytes) }.also { generatedFile=it }
                if(save != null) save.create(name,bytes) else share.share(listOf(file)) == ArchiveExportHandoff.selected
            } finally {
                withContext(NonCancellable+Dispatchers.IO) { activeLease.close() }
                lease=null; generatedFile=null
            }
            outcome=if(handed) ArchiveExportOutcome.handedToSystem else ArchiveExportOutcome.cancelled
        } catch(cancelled: CancellationException) { throw cancelled
        } catch(_: Exception) { outcome=ArchiveExportOutcome.failed
        } finally { busy=false }
    }
    fun leave() { lease?.close(); lease=null; generatedFile=null; password=""; confirmation=""; encrypted?.fill(0); encrypted=null; snapshot=null; snapshotAt=null }
}
