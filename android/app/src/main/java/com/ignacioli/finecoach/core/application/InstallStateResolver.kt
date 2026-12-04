package com.ignacioli.finecoach.core.application

import com.ignacioli.finecoach.core.archive.ArchiveSnapshotStore

/** Derived on startup, never persisted (FR-009). */
enum class InstallState {
    VIEWER,
    COACH,
    UNSELECTED,
}

enum class ArchiveOpenDestination {
    IMPORT_PREFILLED,
    REPLACE_PREFILLED,
    BLOCKED,
}

object ArchiveOpenRouter {
    fun destination(state: InstallState): ArchiveOpenDestination = when (state) {
        InstallState.UNSELECTED -> ArchiveOpenDestination.IMPORT_PREFILLED
        InstallState.VIEWER -> ArchiveOpenDestination.REPLACE_PREFILLED
        InstallState.COACH -> ArchiveOpenDestination.BLOCKED
    }
}

/** Resolves install state in strict order: viewer -> coach -> unselected, failing closed on errors. */
class InstallStateResolver(
    private val store: ArchiveSnapshotStore,
    private val probe: CoachInstallProbe,
) {
    suspend fun resolve(): InstallState {
        var viewerLoadError: Throwable? = null
        val hasViewerArchive = try {
            store.load() != null
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            viewerLoadError = error
            false
        }
        if (hasViewerArchive) {
            return InstallState.VIEWER
        }
        val snapshot = probe.read()
        if (snapshot.onboardingCompleted || snapshot.hasWorkData) {
            return InstallState.COACH
        }
        viewerLoadError?.let { throw it }
        return InstallState.UNSELECTED
    }
}
