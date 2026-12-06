package com.ignacioli.finecoach.core.archive

import com.ignacioli.finecoach.core.application.ArchiveOpenDestination
import com.ignacioli.finecoach.core.application.ArchiveOpenRouter
import com.ignacioli.finecoach.core.application.InstallState
import com.ignacioli.finecoach.core.application.InstallStateResolver
import com.ignacioli.finecoach.core.crypto.BackupKDF
import com.ignacioli.finecoach.core.interop.fcpa.FcpaCodec
import com.ignacioli.finecoach.core.interop.fcpa.FcpaError
import com.ignacioli.finecoach.core.interop.fcpa.FcpaException
import com.ignacioli.finecoach.platform.files.ArchiveFileReader
import com.ignacioli.finecoach.platform.files.SelectedArchiveFile
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

enum class ArchiveImportFailure {
    WRONG_PASSWORD_OR_CORRUPTED,
    INCOMPATIBLE_VERSION,
    INVALID_ARCHIVE,
    BLOCKED_BY_COACH_DATA,
    ALREADY_INSTALLED,
    INSTALL_STATE_UNAVAILABLE,
    INTERRUPTED,
    IMPORT_IN_PROGRESS,
}

enum class ArchiveReplaceFailure {
    NOT_NEWER,
    DIFFERENT_SOURCE,
    DIFFERENT_STUDENT,
    WRONG_PASSWORD_OR_CORRUPTED,
    INCOMPATIBLE_VERSION,
    INVALID_ARCHIVE,
    NOT_INSTALLED,
    INTERRUPTED,
    IMPORT_IN_PROGRESS,
    NO_PENDING_REPLACEMENT,
}

data class ArchiveImportSummary(
    val sourceLabel: String,
    val snapshotAtUTC: Instant,
    val modules: Set<ArchiveModule>,
)

data class ArchiveReplacementPreview(
    val current: ArchiveImportSummary,
    val candidate: ArchiveImportSummary,
)

sealed interface ArchiveImportOutcome {
    data class Imported(val summary: ArchiveImportSummary) : ArchiveImportOutcome
    data class Failed(val failure: ArchiveImportFailure) : ArchiveImportOutcome
    data object Blocked : ArchiveImportOutcome
    data object AlreadyInstalled : ArchiveImportOutcome
    data object Interrupted : ArchiveImportOutcome
}

sealed interface ArchiveReplacePrepareOutcome {
    data class Ready(val preview: ArchiveReplacementPreview) : ArchiveReplacePrepareOutcome
    data class Rejected(val failure: ArchiveReplaceFailure) : ArchiveReplacePrepareOutcome
}

sealed interface ArchiveReplaceCommitOutcome {
    data class Replaced(val summary: ArchiveImportSummary) : ArchiveReplaceCommitOutcome
    data class Rejected(val failure: ArchiveReplaceFailure) : ArchiveReplaceCommitOutcome
}

/**
 * First-import and replacement orchestration (fcpa-v1 §7).
 * Fail-closed order: install state check (Coach install never reads file content) ->
 * bounded read -> in-memory FCPA decode + integrity -> atomic commit via ArchiveSnapshotStore.
 */
class ArchiveImportUseCases(
    private val store: ArchiveSnapshotStore,
    private val resolver: InstallStateResolver,
    private val reader: ArchiveFileReader,
    private val widgets: com.ignacioli.finecoach.core.application.WidgetRefreshPort = com.ignacioli.finecoach.core.application.WidgetRefreshPort.None,
) {
    private val gate = Mutex()
    private var pendingReplacement: ArchiveSnapshot? = null

    suspend fun openDestination(): ArchiveOpenDestination = ArchiveOpenRouter.destination(resolver.resolve())

    suspend fun importArchive(file: SelectedArchiveFile, rawPassword: String): ArchiveImportOutcome {
        if (!gate.tryLock()) return ArchiveImportOutcome.Failed(ArchiveImportFailure.IMPORT_IN_PROGRESS)
        return try {
            val state = try {
                resolver.resolve()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                return ArchiveImportOutcome.Failed(ArchiveImportFailure.INSTALL_STATE_UNAVAILABLE)
            }
            when (state) {
                InstallState.UNSELECTED -> Unit
                InstallState.COACH -> return ArchiveImportOutcome.Blocked
                InstallState.VIEWER -> return ArchiveImportOutcome.AlreadyInstalled
            }
            if (BackupKDF.normalizedPasswordUTF8(rawPassword).isEmpty()) {
                return ArchiveImportOutcome.Failed(ArchiveImportFailure.WRONG_PASSWORD_OR_CORRUPTED)
            }
            val snapshot = when (val decoded = readAndDecode(file, rawPassword)) {
                is DecodeResult.Success -> decoded.snapshot
                is DecodeResult.Error -> return ArchiveImportOutcome.Failed(decoded.failure)
            }
            try {
                withContext(Dispatchers.IO) { store.commit(snapshot) }
                widgets.refresh()
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) { runCatching { store.runStartupJanitor() } }
                throw cancelled
            } catch (_: Throwable) {
                withContext(Dispatchers.IO) { runCatching { store.runStartupJanitor() } }
                return ArchiveImportOutcome.Interrupted
            }
            ArchiveImportOutcome.Imported(summary(snapshot.manifest))
        } finally {
            gate.unlock()
        }
    }

    suspend fun prepareReplacement(file: SelectedArchiveFile, rawPassword: String): ArchiveReplacePrepareOutcome {
        if (!gate.tryLock()) return ArchiveReplacePrepareOutcome.Rejected(ArchiveReplaceFailure.IMPORT_IN_PROGRESS)
        return try {
            pendingReplacement = null
            val current = withContext(Dispatchers.IO) { runCatching { store.load() }.getOrNull() }
                ?: return ArchiveReplacePrepareOutcome.Rejected(ArchiveReplaceFailure.NOT_INSTALLED)
            if (BackupKDF.normalizedPasswordUTF8(rawPassword).isEmpty()) {
                return ArchiveReplacePrepareOutcome.Rejected(ArchiveReplaceFailure.WRONG_PASSWORD_OR_CORRUPTED)
            }
            val candidate = when (val decoded = readAndDecode(file, rawPassword)) {
                is DecodeResult.Success -> decoded.snapshot
                is DecodeResult.Error -> return ArchiveReplacePrepareOutcome.Rejected(replaceFailure(decoded.failure))
            }
            val decisionError = replacementFailure(current.manifest, candidate.manifest)
            if (decisionError != null) {
                return ArchiveReplacePrepareOutcome.Rejected(decisionError)
            }
            pendingReplacement = candidate
            ArchiveReplacePrepareOutcome.Ready(
                ArchiveReplacementPreview(
                    current = summary(current.manifest),
                    candidate = summary(candidate.manifest),
                ),
            )
        } finally {
            gate.unlock()
        }
    }

    suspend fun confirmReplacement(): ArchiveReplaceCommitOutcome {
        if (!gate.tryLock()) return ArchiveReplaceCommitOutcome.Rejected(ArchiveReplaceFailure.IMPORT_IN_PROGRESS)
        return try {
            val candidate = pendingReplacement
                ?: return ArchiveReplaceCommitOutcome.Rejected(ArchiveReplaceFailure.NO_PENDING_REPLACEMENT)
            val current = withContext(Dispatchers.IO) { runCatching { store.load() }.getOrNull() }
                ?: run {
                    pendingReplacement = null
                    return ArchiveReplaceCommitOutcome.Rejected(ArchiveReplaceFailure.NOT_INSTALLED)
                }
            val decisionError = replacementFailure(current.manifest, candidate.manifest)
            if (decisionError != null) {
                pendingReplacement = null
                return ArchiveReplaceCommitOutcome.Rejected(decisionError)
            }
            try {
                withContext(Dispatchers.IO) { store.commit(candidate) }
                widgets.refresh()
            } catch (cancelled: CancellationException) {
                pendingReplacement = null
                withContext(NonCancellable + Dispatchers.IO) { runCatching { store.runStartupJanitor() } }
                throw cancelled
            } catch (_: Throwable) {
                pendingReplacement = null
                withContext(Dispatchers.IO) { runCatching { store.runStartupJanitor() } }
                return ArchiveReplaceCommitOutcome.Rejected(ArchiveReplaceFailure.INTERRUPTED)
            }
            pendingReplacement = null
            ArchiveReplaceCommitOutcome.Replaced(summary(candidate.manifest))
        } finally {
            gate.unlock()
        }
    }

    fun cancelReplacement() {
        pendingReplacement = null
    }

    private sealed interface DecodeResult {
        data class Success(val snapshot: ArchiveSnapshot) : DecodeResult
        data class Error(val failure: ArchiveImportFailure) : DecodeResult
    }

    private suspend fun readAndDecode(file: SelectedArchiveFile, rawPassword: String): DecodeResult {
        val bytes = try {
            withContext(Dispatchers.IO) { reader.read(file) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            return DecodeResult.Error(ArchiveImportFailure.INVALID_ARCHIVE)
        }
        return try {
            val snapshot = withContext(Dispatchers.Default) {
                ArchiveSnapshot.fromFrames(FcpaCodec.decode(bytes, rawPassword))
            }
            DecodeResult.Success(snapshot)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: FcpaException) {
            DecodeResult.Error(
                when (e.code) {
                    FcpaError.WRONG_PASSWORD_OR_CORRUPTED -> ArchiveImportFailure.WRONG_PASSWORD_OR_CORRUPTED
                    FcpaError.INCOMPATIBLE_VERSION -> ArchiveImportFailure.INCOMPATIBLE_VERSION
                    FcpaError.NOT_AN_ARCHIVE, FcpaError.INVALID_ARCHIVE -> ArchiveImportFailure.INVALID_ARCHIVE
                },
            )
        } catch (_: Throwable) {
            DecodeResult.Error(ArchiveImportFailure.INVALID_ARCHIVE)
        } finally {
            bytes.fill(0)
        }
    }

    private fun replacementFailure(current: ArchiveManifest, candidate: ArchiveManifest): ArchiveReplaceFailure? =
        when (ArchiveReplacementPolicy.evaluate(current, candidate)) {
            ArchiveReplacementDecision.ACCEPT -> null
            ArchiveReplacementDecision.DIFFERENT_SOURCE -> ArchiveReplaceFailure.DIFFERENT_SOURCE
            ArchiveReplacementDecision.DIFFERENT_STUDENT -> ArchiveReplaceFailure.DIFFERENT_STUDENT
            ArchiveReplacementDecision.NOT_NEWER -> ArchiveReplaceFailure.NOT_NEWER
        }

    private fun replaceFailure(failure: ArchiveImportFailure): ArchiveReplaceFailure = when (failure) {
        ArchiveImportFailure.WRONG_PASSWORD_OR_CORRUPTED -> ArchiveReplaceFailure.WRONG_PASSWORD_OR_CORRUPTED
        ArchiveImportFailure.INCOMPATIBLE_VERSION -> ArchiveReplaceFailure.INCOMPATIBLE_VERSION
        ArchiveImportFailure.INTERRUPTED -> ArchiveReplaceFailure.INTERRUPTED
        ArchiveImportFailure.INVALID_ARCHIVE,
        ArchiveImportFailure.BLOCKED_BY_COACH_DATA,
        ArchiveImportFailure.ALREADY_INSTALLED,
        ArchiveImportFailure.INSTALL_STATE_UNAVAILABLE,
        ArchiveImportFailure.IMPORT_IN_PROGRESS -> ArchiveReplaceFailure.INVALID_ARCHIVE
    }

    companion object {
        fun summary(manifest: ArchiveManifest): ArchiveImportSummary = ArchiveImportSummary(
            sourceLabel = ArchiveSnapshot.shortSourceLabel(manifest.sourceID),
            snapshotAtUTC = manifest.snapshotAtUTC,
            modules = manifest.modules,
        )
    }
}
