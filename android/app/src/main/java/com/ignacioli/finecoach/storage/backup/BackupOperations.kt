package com.ignacioli.finecoach.storage.backup

import android.content.Context
import com.ignacioli.finecoach.core.interop.fcbk.*
import com.ignacioli.finecoach.storage.FineCoachDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable

interface BackupOperations {
    suspend fun export(password: String): ByteArray
    suspend fun restore(content: ByteArray, password: String)
}

class RoomBackupOperations(
    private val context: Context,
    private val current: () -> FineCoachDatabase,
    private val onReopened: suspend (FineCoachDatabase) -> Unit,
    private val beforeRestore: suspend () -> Unit = {},
    private val afterRestore: () -> Unit = {},
    private val widgets: com.ignacioli.finecoach.core.application.WidgetRefreshPort = com.ignacioli.finecoach.core.application.WidgetRefreshPort.None,
) : BackupOperations {
    override suspend fun export(password: String): ByteArray = withContext(Dispatchers.IO) {
        val db = current()
        val first = BackupInventoryMapper.collect(db)
        val encoded = FcbkCodec.encode(first, password)
        val last = BackupInventoryMapper.collect(db)
        check(db === current() && FcbkCodec.plaintext(first).contentEquals(FcbkCodec.plaintext(last))) { "Live data changed" }
        encoded
    }
    override suspend fun restore(content: ByteArray, password: String) {
        // Once confirmed, keep commit and graph binding together even if an Activity is recreated.
        withContext(NonCancellable) { try {
            beforeRestore()
            val opened = withContext(Dispatchers.IO) {
                val db = current()
                val candidate = CandidateDatabaseBuilder(context).build(content, password, db)
                RestoreGenerationSwitcher(context).switch(db, candidate)
            }
            onReopened(opened)
        } finally { afterRestore() }
        widgets.refresh()
        }
    }
}
