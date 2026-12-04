package com.ignacioli.finecoach.core.reporting

import java.io.File
import java.util.UUID

/** Flow-owned cache; generated names contain no report content. */
class TempReportLease(cache: File) : AutoCloseable {
    private val directory = File(File(cache, DIRECTORY), UUID.randomUUID().toString()).apply { check(mkdirs()) }
    fun write(pngs: List<ByteArray>): List<File> = try {
        require(pngs.isNotEmpty())
        pngs.mapIndexed { index, bytes ->
            require(bytes.size >= 8 && bytes.take(8) == listOf(137,80,78,71,13,10,26,10).map { it.toByte() })
            File(directory, "report-${index + 1}.png").also { file ->
                file.outputStream().use { it.write(bytes); it.fd.sync() }
                check(file.readBytes().contentEquals(bytes)) { "Report verification failed" }
            }
        }
    } catch (failure: Exception) { close(); throw failure }
    override fun close() { if (directory.exists()) check(directory.deleteRecursively()) { "Report cleanup failed" } }
    companion object {
        const val DIRECTORY = "share-report-flows"
        fun cleanupOrphans(cache: File) {
            val root = File(cache, DIRECTORY)
            if (root.exists()) check(root.deleteRecursively()) { "Report cleanup failed" }
        }
    }
}
