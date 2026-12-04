package com.ignacioli.finecoach.features.share

import androidx.compose.runtime.*
import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.training.CompletedSession
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.platform.files.*
import java.io.File
import kotlinx.coroutines.CancellationException

class ShareReportState(private val completed: CompletedSession, val gains: SessionGains,
    private val catalog: Map<StableExerciseID, ExerciseCatalogMetadata> = emptyMap()) {
    var selection by mutableStateOf(ShareReportSelection())
    var preview by mutableStateOf(false)
    var busy by mutableStateOf(false); private set
    var outcome by mutableStateOf<String?>(null); private set
    val dto get() = ShareReportPolicy.makeDTO(completed, selection, gains, catalog)
    suspend fun share(cache: File, renderer: ShareReportRenderer, files: ShareReportFiles) {
        if (busy) return
        busy = true; outcome = null
        try {
            TempReportLease(cache).use { lease ->
                val pngs = renderer.render(dto)
                val result = files.share(lease.write(pngs))
                outcome = if (result == ShareReportHandoff.selected) "已交给系统分享" else "未发送 · 重试"
            }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { outcome = "未发送 · 重试"
        } finally { busy = false }
    }
}
fun interface ShareReportRenderer { suspend fun render(dto: ShareReportDTO): List<ByteArray> }
