package com.ignacioli.finecoach.storage.backup

import android.content.Context
import com.ignacioli.finecoach.storage.FineCoachDatabaseFactory
import java.io.File
import java.io.FileOutputStream
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.UUID

internal object GenerationFiles {
    val lock = Any()
    private val generation = Regex("restore-[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.db")
    fun validName(name: String) = name == FineCoachDatabaseFactory.DATABASE_NAME || generation.matches(name)
    fun newName() = "restore-${UUID.randomUUID()}.db"
    fun directory(context: Context): File = File(context.applicationContext.filesDir, "backup-generations").also {
        check(it.isDirectory || it.mkdirs()) { "Generation directory unavailable" }
    }
    fun pointer(context: Context) = File(directory(context), "current")
    fun intent(context: Context) = File(directory(context), "restore-intent")
    fun currentName(context: Context): String {
        val file = pointer(context)
        return if(!file.exists()) FineCoachDatabaseFactory.DATABASE_NAME else file.readText().also { check(validName(it)) { "Invalid generation pointer" } }
    }
    fun syncDirectory(file: File) { FileChannel.open(file.toPath(), StandardOpenOption.READ).use { it.force(true) } }
    fun atomicWrite(file: File, value: String) {
        val temp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(temp).use { it.write(value.toByteArray(Charsets.UTF_8)); it.fd.sync() }
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        syncDirectory(file.parentFile!!)
    }
    fun remove(file: File) { if(file.exists()) check(file.delete()) { "Generation cleanup failed" } }
    fun clearIntent(context: Context) { remove(intent(context)); syncDirectory(directory(context)) }
    fun deleteGeneration(context: Context, name: String) {
        check(generation.matches(name) && name != currentName(context)) { "Cannot remove current generation" }
        check(context.deleteDatabase(name)) { "Candidate cleanup failed" }
    }
}
