package com.ignacioli.finecoach.storage.backup

import android.content.Context
import com.ignacioli.finecoach.storage.FineCoachDatabase
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory

class RestoreGenerationSwitcher(private val context: Context) {
    /** Returns the reopened live Room handle only after commit. Previous file remains intact. */
    fun switch(current: FineCoachDatabase, candidate: CandidateDatabase): FineCoachDatabase = synchronized(GenerationFiles.lock) {
        recover(context)
        check(GenerationFiles.currentName(context) == candidate.previousName) { "Live generation changed" }
        check(GenerationFiles.validName(candidate.name) && candidate.name != candidate.previousName)
        val checked = FineCoachDatabaseFactory.openNamed(context, candidate.name)
        try { verifyDatabase(checked, candidate.counts) } finally { checked.close() }
        GenerationFiles.atomicWrite(GenerationFiles.intent(context), candidate.previousName + "\n" + candidate.name)
        var reopened: FineCoachDatabase? = null
        try {
            GenerationFiles.atomicWrite(GenerationFiles.pointer(context), candidate.name)
            reopened = FineCoachDatabaseFactory.openNamed(context, candidate.name)
            verifyDatabase(reopened, candidate.counts)
            GenerationFiles.clearIntent(context)
            current.close()
            reopened
        } catch (error: Exception) {
            reopened?.close()
            // If rollback cannot be durably written, leave journal and both databases for recovery.
            GenerationFiles.atomicWrite(GenerationFiles.pointer(context), candidate.previousName)
            GenerationFiles.clearIntent(context)
            throw error
        }
    }

    companion object {
        /** Called by the factory before resolving a pointer; interrupted switches fail closed. */
        internal fun recover(context: Context) = synchronized(GenerationFiles.lock) {
            val journal = GenerationFiles.intent(context)
            if(!journal.exists()) return@synchronized
            val pair = journal.readText().split('\n')
            check(pair.size == 2 && pair.all(GenerationFiles::validName) && pair[0] != pair[1]) { "Invalid restore intent" }
            val pointer = GenerationFiles.currentName(context)
            check(pointer in pair) { "Restore pointer does not match intent" }
            if(pointer == pair[0]) check(context.getDatabasePath(pointer).isFile) { "Previous generation missing" }
            if(pointer == pair[1]) {
                var opened: FineCoachDatabase? = null
                try {
                    check(context.getDatabasePath(pointer).isFile) { "Selected generation missing" }
                    opened = FineCoachDatabaseFactory.openNamed(context, pointer)
                    verifyDatabase(opened)
                } catch (_: Exception) {
                    check(context.getDatabasePath(pair[0]).isFile) { "Previous generation missing" }
                    val old = FineCoachDatabaseFactory.openNamed(context, pair[0])
                    try {
                        old.openHelper.writableDatabase.query("PRAGMA quick_check").use { check(it.moveToFirst() && it.getString(0) == "ok") { "Previous database unavailable" } }
                    } finally { old.close() }
                    GenerationFiles.atomicWrite(GenerationFiles.pointer(context), pair[0])
                } finally { opened?.close() }
            }
            GenerationFiles.clearIntent(context)
        }
    }
}
