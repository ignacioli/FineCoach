package com.ignacioli.finecoach.features.trends

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ignacioli.finecoach.core.application.ApplicationResult
import com.ignacioli.finecoach.core.application.ExerciseCatalogLoader
import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.application.ExercisePreferenceRecord
import com.ignacioli.finecoach.core.application.ProgressUseCases
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.common.StudentID
import com.ignacioli.finecoach.core.domain.training.CompletedSession
import com.ignacioli.finecoach.storage.repository.ExerciseRepository
import java.time.ZoneId
import java.util.Locale

class TrendsState(
    private val studentID: StudentID,
    private val progress: ProgressUseCases,
    private val zone: ZoneId,
    private val exercises: ExerciseRepository? = null,
) {
    var content by mutableStateOf<TrendsContent?>(null)
    var error by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var pickerOpen by mutableStateOf(false)
    private var sessions = emptyList<CompletedSession>()
    private var assisted = emptySet<StableExerciseID>()
    private var catalog = emptyMap<StableExerciseID, ExerciseCatalogMetadata>()
    private var preferences = emptyMap<StableExerciseID, ExercisePreferenceRecord>()
    private var selected: StableExerciseID? = null
    private var metric = TrendMetric.weight
    private var activeLocale = Locale.getDefault()
    private var activeContext: Context? = null

    suspend fun load() {
        busy = true
        exercises?.searchWithPreferences("", includeHidden = true)?.let {
            if (it is ApplicationResult.Success) {
                preferences = it.value.preferences
                catalog = exercises.browseMetadata
            }
        }
        when (val result = progress.load(studentID)) {
            is ApplicationResult.Failure -> error = true
            is ApplicationResult.Success -> {
                error = false
                sessions = result.value.completed
                assisted = result.value.assisted
                if (selected == null) selected = TrendsPresentation.options(sessions, assisted, catalog, preferences, activeLocale).firstOrNull()?.id
                publish()
            }
        }
        busy = false
    }

    fun setLocale(locale: Locale, context: Context? = null, resolvedCatalog: Map<StableExerciseID, ExerciseCatalogMetadata> = emptyMap()) {
        val nextCatalog = when {
            resolvedCatalog.isNotEmpty() -> resolvedCatalog
            catalog.isNotEmpty() -> catalog
            context != null -> ExerciseCatalogLoader(context.applicationContext.assets).cachedMetadata()
            else -> emptyMap()
        }
        if (activeLocale != locale || activeContext !== context || (nextCatalog.isNotEmpty() && nextCatalog != catalog)) {
            activeLocale = locale
            activeContext = context
            if (nextCatalog.isNotEmpty()) catalog = nextCatalog
            if (content != null) publish()
        }
    }

    fun selectMetric(index: Int) {
        val metrics = content?.metrics.orEmpty()
        metric = metrics.getOrNull(index) ?: return
        publish()
    }

    fun selectExercise(id: StableExerciseID) {
        selected = id
        pickerOpen = false
        val metrics = TrendMetric.options(id)
        if (metric !in metrics) metric = TrendMetric.weight
        publish()
    }

    private fun publish() {
        content = TrendsPresentation.content(sessions, assisted, zone, selected, metric, activeLocale, activeContext, catalog, preferences)
    }
}

object TrendsRoutes {
    const val PATTERN = "students/{studentID}/trends"
    fun open(studentID: StudentID) = "students/${studentID.value}/trends"
}
