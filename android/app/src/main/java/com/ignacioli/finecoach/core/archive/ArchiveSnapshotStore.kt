package com.ignacioli.finecoach.core.archive

import android.content.Context
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

enum class ArchiveSnapshotStoreError {
    SNAPSHOT_UNREADABLE,
    INCOMPATIBLE_SNAPSHOT_SCHEMA,
    NO_ARCHIVE,
}

class ArchiveSnapshotStoreException(val error: ArchiveSnapshotStoreError) : Exception(error.name)

data class ArchiveDisplaySettings(
    val weightUnit: String = "kg",
    val lengthUnit: String = "cm",
    val density: String = "standard",
) {
    companion object {
        val DEFAULTS = ArchiveDisplaySettings()
    }
}

private data class ArchiveSnapshotPointer(
    val generation: UUID,
    val snapshotSchemaVersion: Int,
)

/**
 * Viewer-mode storage under `<filesDir>/archive-viewer/`:
 *   current.json                    pointer, replaced atomically
 *   generations/<uuid>/snapshot.bin validated snapshot, fsynced before pointer moves
 *   display-settings.json           local display preferences
 *   staging/                        transient import/replace scratch space
 */
class ArchiveSnapshotStore(
    private val rootDir: File,
    private val afterGenerationWritten: () -> Unit = {},
    private val afterPointerRemoved: () -> Unit = {},
) {
    private val lock = Any()

    private val pointerFile: File get() = File(rootDir, "current.json")
    private val generationsDir: File get() = File(rootDir, "generations")
    private val displaySettingsFile: File get() = File(rootDir, "display-settings.json")
    val stagingDir: File get() = File(rootDir, "staging")

    private fun generationDir(generation: UUID): File = File(generationsDir, generation.toString())
    private fun snapshotFile(generation: UUID): File = File(generationDir(generation), "snapshot.bin")

    fun load(): ArchiveSnapshot? = synchronized(lock) {
        val pointer = readPointer() ?: return null
        val file = snapshotFile(pointer.generation)
        val bytes = try {
            if (!file.isFile) throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
            file.readBytes()
        } catch (e: ArchiveSnapshotStoreException) {
            throw e
        } catch (_: Exception) {
            throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
        }
        return try {
            if (bytes.size < 12) throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
            val header = ByteBuffer.wrap(bytes, 0, 12)
            val storedSchema = header.getInt(0)
            val recordCount = header.getLong(4)
            if (storedSchema != pointer.snapshotSchemaVersion) {
                throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
            }
            val payload = bytes.copyOfRange(12, bytes.size)
            val frames = FcpaCodec.decodePayload(payload, recordCount)
            ArchiveSnapshot.fromFrames(frames)
        } catch (e: ArchiveSnapshotStoreException) {
            throw e
        } catch (_: Exception) {
            throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
        } finally {
            bytes.fill(0)
        }
    }

    fun commit(snapshot: ArchiveSnapshot) = synchronized(lock) {
        snapshot.validateIntegrity()
        val previous = try {
            readPointer()
        } catch (_: Exception) {
            null
        }
        check(rootDir.exists() || rootDir.mkdirs()) { "Cannot prepare archive store directory" }
        check(generationsDir.exists() || generationsDir.mkdirs()) { "Cannot prepare archive generations directory" }

        val generation = UUID.randomUUID()
        val genDir = generationDir(generation)
        val payload = FcpaCodec.plaintext(snapshot.frames)
        val encoded = ByteArray(12 + payload.size)
        try {
            ByteBuffer.wrap(encoded, 0, 12)
                .putInt(CURRENT_SNAPSHOT_SCHEMA_VERSION)
                .putLong(snapshot.frames.size.toLong())
            System.arraycopy(payload, 0, encoded, 12, payload.size)
            try {
                check(genDir.exists() || genDir.mkdirs()) { "Cannot prepare generation directory" }
                writeSynchronized(encoded, snapshotFile(generation))
            } catch (error: Exception) {
                genDir.deleteRecursively()
                throw error
            }
            afterGenerationWritten()
            try {
                writePointer(ArchiveSnapshotPointer(generation, CURRENT_SNAPSHOT_SCHEMA_VERSION))
            } catch (error: Exception) {
                genDir.deleteRecursively()
                throw error
            }
        } finally {
            payload.fill(0)
            encoded.fill(0)
        }

        if (previous != null && previous.generation != generation) {
            generationDir(previous.generation).deleteRecursively()
        }
    }

    fun deleteAll() = synchronized(lock) {
        if (pointerFile.exists()) {
            check(pointerFile.delete()) { "Failed to remove archive pointer" }
        }
        afterPointerRemoved()
        removeIfPresent(generationsDir)
        removeIfPresent(stagingDir)
        removeIfPresent(displaySettingsFile)
    }

    fun runStartupJanitor() = synchronized(lock) {
        if (!rootDir.exists()) return
        removeIfPresent(stagingDir)
        if (pointerFile.exists()) {
            val pointer = try {
                readPointer()
            } catch (_: Exception) {
                // Unreadable or newer-schema pointer: keep all generations untouched.
                return
            } ?: return
            if (generationsDir.isDirectory) {
                generationsDir.listFiles().orEmpty().forEach { entry ->
                    val parsed = try {
                        UUID.fromString(entry.name)
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                    if (parsed != pointer.generation) {
                        entry.deleteRecursively()
                    }
                }
            }
        } else {
            removeIfPresent(generationsDir)
            removeIfPresent(displaySettingsFile)
        }
    }

    fun readDisplaySettings(): ArchiveDisplaySettings = synchronized(lock) {
        if (!displaySettingsFile.isFile) return ArchiveDisplaySettings.DEFAULTS
        return try {
            val obj = CanonicalJsonDecoder.decode(displaySettingsFile.readBytes(), CanonicalJsonProfile.FCPA) as JsonObject
            ArchiveDisplaySettings(
                weightUnit = (obj["weightUnit"] as? JsonString)?.value?.takeIf { it in setOf("kg", "lb") }
                    ?: ArchiveDisplaySettings.DEFAULTS.weightUnit,
                lengthUnit = (obj["lengthUnit"] as? JsonString)?.value?.takeIf { it in setOf("cm", "in") }
                    ?: ArchiveDisplaySettings.DEFAULTS.lengthUnit,
                density = (obj["density"] as? JsonString)?.value?.takeIf { it in setOf("standard", "compact") }
                    ?: ArchiveDisplaySettings.DEFAULTS.density,
            )
        } catch (_: Exception) {
            ArchiveDisplaySettings.DEFAULTS
        }
    }

    fun writeDisplaySettings(settings: ArchiveDisplaySettings) = synchronized(lock) {
        if (readPointer() == null) throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.NO_ARCHIVE)
        check(rootDir.exists() || rootDir.mkdirs()) { "Cannot prepare archive store directory" }
        val json = JsonObject.fromMap(
            mapOf(
                "weightUnit" to JsonString(settings.weightUnit),
                "lengthUnit" to JsonString(settings.lengthUnit),
                "density" to JsonString(settings.density),
            ),
        )
        atomicReplace(CanonicalJsonEncoder.encodeToUtf8Bytes(json, CanonicalJsonProfile.FCPA), displaySettingsFile)
    }

    private fun readPointer(): ArchiveSnapshotPointer? {
        if (!pointerFile.exists()) return null
        val obj = try {
            CanonicalJsonDecoder.decode(pointerFile.readBytes(), CanonicalJsonProfile.FCPA) as JsonObject
        } catch (_: Exception) {
            throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
        }
        val genRaw = (obj["generation"] as? JsonString)?.value
            ?: throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
        val generation = try {
            UUID.fromString(genRaw)
        } catch (_: IllegalArgumentException) {
            throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
        }
        val schemaVersion = try {
            obj.requireInt("snapshotSchemaVersion")
        } catch (_: Exception) {
            throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
        }
        if (schemaVersion > CURRENT_SNAPSHOT_SCHEMA_VERSION) {
            throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.INCOMPATIBLE_SNAPSHOT_SCHEMA)
        }
        if (schemaVersion != CURRENT_SNAPSHOT_SCHEMA_VERSION) {
            throw ArchiveSnapshotStoreException(ArchiveSnapshotStoreError.SNAPSHOT_UNREADABLE)
        }
        return ArchiveSnapshotPointer(generation, schemaVersion)
    }

    private fun writePointer(pointer: ArchiveSnapshotPointer) {
        val json = JsonObject.fromMap(
            mapOf(
                "generation" to JsonString(pointer.generation.toString()),
                "snapshotSchemaVersion" to JsonNumber.of(pointer.snapshotSchemaVersion),
            ),
        )
        atomicReplace(CanonicalJsonEncoder.encodeToUtf8Bytes(json, CanonicalJsonProfile.FCPA), pointerFile)
    }

    private fun atomicReplace(bytes: ByteArray, target: File) {
        val temp = File(rootDir, "${target.name}.tmp")
        try {
            writeSynchronized(bytes, temp)
            try {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (error: Exception) {
            temp.delete()
            throw error
        }
    }

    private fun writeSynchronized(bytes: ByteArray, target: File) {
        FileOutputStream(target, false).use { stream ->
            stream.write(bytes)
            stream.flush()
            stream.fd.sync()
        }
        check(target.readBytes().contentEquals(bytes)) { "Archive store readback verification failed" }
    }

    private fun removeIfPresent(file: File) {
        if (file.exists()) {
            check(file.deleteRecursively()) { "Failed to remove ${file.name}" }
        }
    }

    companion object {
        const val CURRENT_SNAPSHOT_SCHEMA_VERSION = 1
        const val DIRECTORY_NAME = "archive-viewer"

        fun defaultRootDir(context: Context): File = File(context.applicationContext.filesDir, DIRECTORY_NAME)

        fun defaultStore(context: Context): ArchiveSnapshotStore = ArchiveSnapshotStore(defaultRootDir(context))
    }
}
