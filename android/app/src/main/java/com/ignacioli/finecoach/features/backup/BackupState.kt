package com.ignacioli.finecoach.features.backup

import androidx.compose.runtime.*
import com.ignacioli.finecoach.core.interop.fcbk.FcbkException
import com.ignacioli.finecoach.core.interop.fcbk.FcbkError
import com.ignacioli.finecoach.platform.files.BackupFiles
import com.ignacioli.finecoach.storage.backup.BackupOperations
import kotlinx.coroutines.CancellationException
import java.text.Normalizer
import java.util.UUID

class BackupState(private val files: BackupFiles, private val operations: BackupOperations,
                  private val newID: () -> UUID = UUID::randomUUID) {
    var password by mutableStateOf("")
    var confirmation by mutableStateOf("")
    var restorePassword by mutableStateOf("")
    var busy by mutableStateOf(false); private set
    var confirming by mutableStateOf(false); private set
    var exportResult by mutableStateOf<String?>(null); private set
    var exportError by mutableStateOf<String?>(null); private set
    var restoreResult by mutableStateOf<String?>(null); private set
    var restoreError by mutableStateOf<String?>(null); private set
    private var selected: ByteArray? = null
    fun clearPasswords() { password = ""; confirmation = ""; restorePassword = "" }
    fun leave() { if(!busy) { clearPasswords(); selected?.fill(0); selected = null; confirming = false } }
    suspend fun export() {
        if(busy) return
        exportResult = null; exportError = null
        val normalized = Normalizer.normalize(password, Normalizer.Form.NFC)
        val iterator = android.icu.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT)
        iterator.setText(normalized); var count = 0; iterator.first()
        while(iterator.next() != android.icu.text.BreakIterator.DONE) count++
        if(count < 8) { exportError = "口令至少需要 8 个字符。"; return }
        if(normalized != Normalizer.normalize(confirmation, Normalizer.Form.NFC)) { exportError = "两次输入的口令不一致。"; return }
        busy = true
        try {
            val content = operations.export(normalized)
            try { if(files.create("FineCoach-Backup-${newID()}.fcbackup", content)) exportResult = "已交给系统文件" }
            finally { content.fill(0) }
        } catch(e: CancellationException) { throw e }
        catch (_: Exception) { exportError = "没有完成备份，请重试。" }
        finally { password = ""; confirmation = ""; busy = false }
    }
    suspend fun pick() {
        if(busy) return
        restoreError = null; restoreResult = null; busy = true
        try {
            val content = files.open() ?: return
            if(content.size < 4 || !content.copyOfRange(0, 4).contentEquals(byteArrayOf(70,67,66,75))) {
                content.fill(0); selected = null
                restoreError = "这不是精练教练备份文件，当前数据未改变。"
            } else { selected?.fill(0); selected = content }
        } catch(e: CancellationException) { throw e }
        catch (_: Exception) { restoreError = "文件无法读取，当前数据未改变。" }
        finally { busy = false }
    }
    fun requestRestore() { if(!busy) confirming = true }
    fun cancelRestore() { confirming = false }
    suspend fun confirmRestore() {
        if(!confirming || busy) return
        confirming = false; restoreError = null; restoreResult = null
        val content = selected
        if(content == null) { restoreError = "请先选择备份文件，当前数据未改变。"; return }
        busy = true
        try { operations.restore(content, restorePassword); restoreResult = "恢复完成" }
        catch(e: CancellationException) { throw e }
        catch(e: FcbkException) { restoreError = when(e.code) {
            FcbkError.AUTHENTICATION_FAILED -> "文件损坏或口令错误，当前数据未改变。"
            FcbkError.INCOMPATIBLE_PAYLOAD_VERSION -> "该备份来自旧版本，无法恢复。"
            FcbkError.LIMIT_EXCEEDED -> "本地空间或文件大小超出上限。"
            else -> "备份文件无法读取，当前数据未改变。"
        } }
        catch (_: Exception) { restoreError = "当前无法完成恢复，请重新打开后核对数据。" }
        finally { restorePassword = ""; busy = false }
    }
}
