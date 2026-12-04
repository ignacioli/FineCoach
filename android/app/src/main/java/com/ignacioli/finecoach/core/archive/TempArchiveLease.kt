package com.ignacioli.finecoach.core.archive

import java.io.File
import java.util.UUID

class TempArchiveLease(cache: File) : AutoCloseable {
    private val directory=File(File(cache,DIRECTORY),UUID.randomUUID().toString()).apply { check(mkdirs()) }
    fun write(name: String, bytes: ByteArray): File {
        require(Regex("FineCoach-档案-[0-9]{8}-[0-9]{4}\\.fcarchive").matches(name))
        return try {
            File(directory,name).also { file ->
                file.outputStream().use { it.write(bytes); it.fd.sync() }
                check(file.readBytes().contentEquals(bytes)) { "Archive verification failed" }
            }
        } catch(failure: Exception) { close(); throw failure }
    }
    override fun close() { if(directory.exists()) check(directory.deleteRecursively()) { "Archive cleanup failed" } }
    companion object {
        const val DIRECTORY="archive-export-flows"
        fun cleanupOrphans(cache: File) { val root=File(cache,DIRECTORY); if(root.exists()) check(root.deleteRecursively()) { "Archive cleanup failed" } }
    }
}
