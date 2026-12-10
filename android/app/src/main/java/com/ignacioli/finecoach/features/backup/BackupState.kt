package com.ignacioli.finecoach.features.backup

import androidx.annotation.StringRes
import androidx.compose.runtime.*
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.interop.fcbk.FcbkException
import com.ignacioli.finecoach.core.interop.fcbk.FcbkError
import com.ignacioli.finecoach.platform.files.BackupFiles
import com.ignacioli.finecoach.storage.backup.BackupOperations
import kotlinx.coroutines.CancellationException
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

class BackupState(private val files: BackupFiles, private val operations: BackupOperations,
                  private val newID: () -> UUID = UUID::randomUUID) {
    var password by mutableStateOf("")
    var confirmation by mutableStateOf("")
    var restorePassword by mutableStateOf("")
    var busy by mutableStateOf(false); private set
    var confirming by mutableStateOf(false); private set
    @get:StringRes var exportResultRes by mutableStateOf<Int?>(null); private set
    @get:StringRes var exportErrorRes by mutableStateOf<Int?>(null); private set
    @get:StringRes var restoreResultRes by mutableStateOf<Int?>(null); private set
    @get:StringRes var restoreErrorRes by mutableStateOf<Int?>(null); private set
    val exportResult: String? get() = exportResultRes?.let(::backupMessageFallback)
    val exportError: String? get() = exportErrorRes?.let(::backupMessageFallback)
    val restoreResult: String? get() = restoreResultRes?.let(::backupMessageFallback)
    val restoreError: String? get() = restoreErrorRes?.let(::backupMessageFallback)
    fun exportResult(context: android.content.Context): String? = exportResultRes?.let(context::getString)
    fun restoreResult(context: android.content.Context): String? = restoreResultRes?.let(context::getString)
    fun restoreError(context: android.content.Context): String? = restoreErrorRes?.let(context::getString)
    private var selected: ByteArray? = null
    fun clearPasswords() { password = ""; confirmation = ""; restorePassword = "" }
    fun leave() { if(!busy) { clearPasswords(); selected?.fill(0); selected = null; confirming = false } }
    suspend fun export() {
        if(busy) return
        exportResultRes = null; exportErrorRes = null
        val normalized = Normalizer.normalize(password, Normalizer.Form.NFC)
        val iterator = android.icu.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT)
        iterator.setText(normalized); var count = 0; iterator.first()
        while(iterator.next() != android.icu.text.BreakIterator.DONE) count++
        if(count < 8) { exportErrorRes = R.string.backup_error_passphrase_short; return }
        if(normalized != Normalizer.normalize(confirmation, Normalizer.Form.NFC)) { exportErrorRes = R.string.backup_error_passphrase_mismatch; return }
        busy = true
        try {
            val content = operations.export(normalized)
            try { if(files.create("FineCoach-Backup-${newID()}.fcbackup", content)) exportResultRes = R.string.backup_export_success_title }
            finally { content.fill(0) }
        } catch(e: CancellationException) { throw e }
        catch (_: Exception) { exportErrorRes = R.string.backup_error_export_failed }
        finally { password = ""; confirmation = ""; busy = false }
    }
    suspend fun pick() {
        if(busy) return
        restoreErrorRes = null; restoreResultRes = null; busy = true
        try {
            val content = files.open() ?: return
            if(content.size < 4 || !content.copyOfRange(0, 4).contentEquals(byteArrayOf(70,67,66,75))) {
                content.fill(0); selected = null
                restoreErrorRes = R.string.backup_error_not_finecoach_file
            } else { selected?.fill(0); selected = content }
        } catch(e: CancellationException) { throw e }
        catch (_: Exception) { restoreErrorRes = R.string.backup_error_read_failed }
        finally { busy = false }
    }
    fun requestRestore() { if(!busy) confirming = true }
    fun cancelRestore() { confirming = false }
    suspend fun confirmRestore() {
        if(!confirming || busy) return
        confirming = false; restoreErrorRes = null; restoreResultRes = null
        val content = selected
        if(content == null) { restoreErrorRes = R.string.backup_error_no_file_selected; return }
        busy = true
        try { operations.restore(content, restorePassword); restoreResultRes = R.string.backup_restore_success_title }
        catch(e: CancellationException) { throw e }
        catch(e: FcbkException) { restoreErrorRes = when(e.code) {
            FcbkError.AUTHENTICATION_FAILED -> R.string.backup_error_auth_failed
            FcbkError.INCOMPATIBLE_PAYLOAD_VERSION -> R.string.backup_error_incompatible_version
            FcbkError.LIMIT_EXCEEDED -> R.string.backup_error_limit_exceeded
            else -> R.string.backup_error_corrupted
        } }
        catch (_: Exception) { restoreErrorRes = R.string.backup_error_restore_generic }
        finally { restorePassword = ""; busy = false }
    }
}

private fun backupMessageFallback(@StringRes resId: Int): String = when (resId) {
    R.string.backup_error_passphrase_short -> "Passphrase must be at least 8 characters."
    R.string.backup_error_passphrase_mismatch -> "Passphrases don't match."
    R.string.backup_export_success_title -> "Saved through the system"
    R.string.backup_error_export_failed -> "Backup failed. Try again."
    R.string.backup_error_not_finecoach_file -> "Not a FineCoach backup file. Local data wasn't changed."
    R.string.backup_error_read_failed -> "Couldn't read file. Local data wasn't changed."
    R.string.backup_error_no_file_selected -> "Select a backup file first. Local data wasn't changed."
    R.string.backup_restore_success_title -> "Restore Complete"
    R.string.backup_error_auth_failed -> "Corrupted file or wrong passphrase. Local data wasn't changed."
    R.string.backup_error_incompatible_version -> "This backup is from an older version and can't be restored."
    R.string.backup_error_limit_exceeded -> "Not enough storage space or file exceeds size limit."
    R.string.backup_error_corrupted -> "Couldn't read backup file. Local data wasn't changed."
    else -> "Couldn't complete restore. Reopen the app and check your data."
}
