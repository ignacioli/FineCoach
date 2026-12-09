package com.ignacioli.finecoach.features.share

import android.content.Context
import androidx.compose.runtime.*
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.reporting.*
import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.application.ExercisePreferenceRecord
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.training.CompletedSession
import com.ignacioli.finecoach.core.domain.progress.SessionGains
import com.ignacioli.finecoach.platform.files.*
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException

class ShareReportState(private val completed: CompletedSession, val gains: SessionGains,
    private val catalog: Map<StableExerciseID, ExerciseCatalogMetadata> = emptyMap(),
    private val preferences: Map<StableExerciseID, ExercisePreferenceRecord> = emptyMap()) {
    var selection by mutableStateOf(ShareReportSelection())
    var preview by mutableStateOf(false)
    var busy by mutableStateOf(false); private set
    var outcomeRes by mutableStateOf<Int?>(null); private set
    val outcome: String?
        get() = outcomeRes?.let { res ->
            when (res) {
                R.string.share_outcome_handed_off -> "Shared via system"
                else -> "Not sent · Retry"
            }
        }
    fun outcome(context: Context): String? = outcomeRes?.let(context::getString)
    val dto get() = dto(Locale.getDefault())
    fun dto(locale: Locale = Locale.getDefault()) = ShareReportPolicy.makeDTO(completed, selection, gains, catalog, locale, preferences)
    suspend fun share(cache: File, renderer: ShareReportRenderer, files: ShareReportFiles, locale: Locale = Locale.getDefault()) {
        if (busy) return
        busy = true; outcomeRes = null
        try {
            TempReportLease(cache).use { lease ->
                val pngs = renderer.render(dto(locale))
                val result = files.share(lease.write(pngs))
                outcomeRes = if (result == ShareReportHandoff.selected) R.string.share_outcome_handed_off else R.string.share_outcome_not_sent
            }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { outcomeRes = R.string.share_outcome_not_sent
        } finally { busy = false }
    }
}
fun interface ShareReportRenderer { suspend fun render(dto: ShareReportDTO): List<ByteArray> }
