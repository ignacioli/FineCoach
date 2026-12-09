package com.ignacioli.finecoach.core.archive

import com.ignacioli.finecoach.core.presentation.LocaleDateFormatting
import java.io.File
import java.util.UUID

class TempArchiveLease(cache: File) : AutoCloseable {
    private val directory=File(File(cache,DIRECTORY),UUID.randomUUID().toString()).apply { check(mkdirs()) }
    fun write(name: String, bytes: ByteArray): File {
        require(ARCHIVE_NAME_REGEX.matches(name))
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
        private val ARCHIVE_NAME_REGEX = Regex(
            "(?:${LocaleDateFormatting.archiveFilePrefixes.joinToString("|", transform = Regex::escape)})[0-9]{8}-[0-9]{4}\\.fcarchive",
        )
        fun cleanupOrphans(cache: File) { val root=File(cache,DIRECTORY); if(root.exists()) check(root.deleteRecursively()) { "Archive cleanup failed" } }
    }
}
