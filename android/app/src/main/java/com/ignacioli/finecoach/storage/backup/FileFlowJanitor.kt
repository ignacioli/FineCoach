package com.ignacioli.finecoach.storage.backup

import android.content.Context
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import java.io.File

object FileFlowJanitor {
    /** Startup-only entry point, before any restore flow starts. App wiring belongs to Phase 3b. */
    fun cleanup(context: Context) = synchronized(GenerationFiles.lock) {
        com.ignacioli.finecoach.core.reporting.TempReportLease.cleanupOrphans(context.cacheDir)
        com.ignacioli.finecoach.core.archive.TempArchiveLease.cleanupOrphans(context.cacheDir)
        com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore.defaultStore(context).runStartupJanitor()
        // A legacy/first install has no pointer. Do not infer ownership of any orphan there.
        if (!GenerationFiles.pointer(context).isFile) return@synchronized
        val kept = mutableSetOf(GenerationFiles.currentName(context), FineCoachDatabaseFactory.DATABASE_NAME)
        val intent = GenerationFiles.intent(context)
        if (intent.exists()) {
            val pair = intent.readText().split('\n')
            check(pair.size == 2 && pair.all(GenerationFiles::validName)) { "Invalid restore intent" }
            kept += pair.first()
        }
        RestoreGenerationSwitcher.recover(context)
        val current = GenerationFiles.currentName(context)
        kept += current
        // Verify the selected generation before removing any orphan. Never create a missing store.
        run {
            check(context.getDatabasePath(current).isFile) { "Current generation missing" }
            val db = FineCoachDatabaseFactory.openNamed(context, current)
            try { verifyDatabase(db) } finally { db.close() }
        }
        val directory = context.getDatabasePath(FineCoachDatabaseFactory.DATABASE_NAME).parentFile!!
        val suffixes = listOf("-wal", "-shm", "-journal")
        val candidates = directory.listFiles().orEmpty().map { file ->
            suffixes.firstOrNull { file.name.endsWith(it) }?.let { file.name.removeSuffix(it) } ?: file.name
        }.filter { GenerationFiles.validName(it) && it !in kept }.toSet()
        for (name in candidates) {
            if (File(directory, name).exists()) GenerationFiles.deleteGeneration(context, name)
            suffixes.forEach { GenerationFiles.remove(File(directory, name + it)) }
        }
        listOf("current.tmp", "restore-intent.tmp").forEach { GenerationFiles.remove(File(GenerationFiles.directory(context), it)) }
        // Only this flow-owned private cache is eligible; unrelated cache files are preserved.
        val temporary = File(context.cacheDir, "backup-flow")
        if(temporary.exists()) check(temporary.deleteRecursively()) { "Temporary flow cleanup failed" }
    }
}
