package com.ignacioli.finecoach.storage.backup

import android.content.Context
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import java.io.File

object FileFlowJanitor {
    /** Startup-only entry point, before any restore flow starts. App wiring belongs to Phase 3b. */
    fun cleanup(context: Context) = synchronized(GenerationFiles.lock) {
        RestoreGenerationSwitcher.recover(context)
        val current = GenerationFiles.currentName(context)
        // Verify the selected generation before removing any orphan. Never create a missing store.
        if(current != FineCoachDatabaseFactory.DATABASE_NAME || context.getDatabasePath(current).exists()) {
            check(context.getDatabasePath(current).isFile) { "Current generation missing" }
            val db = FineCoachDatabaseFactory.openNamed(context, current)
            try { verifyDatabase(db) } finally { db.close() }
        }
        val directory = context.getDatabasePath(FineCoachDatabaseFactory.DATABASE_NAME).parentFile!!
        directory.listFiles()?.filter { GenerationFiles.validName(it.name) && it.name != FineCoachDatabaseFactory.DATABASE_NAME && it.name != current }
            ?.forEach { GenerationFiles.deleteGeneration(context, it.name) }
        listOf("current.tmp", "restore-intent.tmp").forEach { GenerationFiles.remove(File(GenerationFiles.directory(context), it)) }
        // Only this flow-owned private cache is eligible; unrelated cache files are preserved.
        val temporary = File(context.cacheDir, "backup-flow")
        if(temporary.exists()) check(temporary.deleteRecursively()) { "Temporary flow cleanup failed" }
    }
}
