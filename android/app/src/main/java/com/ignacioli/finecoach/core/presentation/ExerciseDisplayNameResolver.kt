package com.ignacioli.finecoach.core.presentation

import com.ignacioli.finecoach.core.application.ExerciseCatalogMetadata
import com.ignacioli.finecoach.core.application.ExercisePreferenceRecord
import com.ignacioli.finecoach.core.application.ExerciseRecord
import com.ignacioli.finecoach.core.domain.common.ExerciseKind
import com.ignacioli.finecoach.core.domain.common.ExerciseSourceKind
import com.ignacioli.finecoach.core.domain.common.StableExerciseID
import com.ignacioli.finecoach.core.domain.common.isSimplifiedChineseLocale
import java.util.Locale

/** Resolves visible exercise names by `alias > built-in locale name > snapshot/canonical` priority. */
object ExerciseDisplayNameResolver {
    fun resolve(
        alias: String?,
        sourceKind: ExerciseSourceKind?,
        sourceID: StableExerciseID?,
        snapshotOrCanonicalName: String,
        metadata: Map<StableExerciseID, ExerciseCatalogMetadata>,
        locale: Locale = Locale.getDefault(),
    ): String {
        if (sourceKind != ExerciseSourceKind.sessionOnly) {
            alias?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        val isBuiltIn = sourceKind == ExerciseSourceKind.builtIn ||
            (sourceKind == null && sourceID != null && sourceID in metadata)
        if (isBuiltIn && sourceID != null) {
            val facet = metadata[sourceID]
            if (facet != null) {
                return if (isSimplifiedChineseLocale(locale)) {
                    val trimmed = snapshotOrCanonicalName.trim()
                    val isEnglishSnapshot = snapshotOrCanonicalName.isBlank() ||
                        trimmed.equals(facet.englishName, ignoreCase = true) ||
                        (facet.sourceEnglishName.isNotEmpty() && trimmed.equals(facet.sourceEnglishName, ignoreCase = true))
                    if (isEnglishSnapshot) facet.canonicalName.ifBlank { snapshotOrCanonicalName } else snapshotOrCanonicalName
                } else {
                    facet.englishName.ifBlank { snapshotOrCanonicalName }
                }
            }
        }
        return snapshotOrCanonicalName
    }

    fun resolve(
        sourceKind: ExerciseSourceKind?,
        sourceID: StableExerciseID?,
        snapshotOrCanonicalName: String,
        metadata: Map<StableExerciseID, ExerciseCatalogMetadata>,
        preferences: Map<StableExerciseID, ExercisePreferenceRecord> = emptyMap(),
        locale: Locale = Locale.getDefault(),
    ): String = resolve(
        alias = sourceID?.takeIf { sourceKind != ExerciseSourceKind.sessionOnly }?.let { preferences[it]?.alias },
        sourceKind = sourceKind,
        sourceID = sourceID,
        snapshotOrCanonicalName = snapshotOrCanonicalName,
        metadata = metadata,
        locale = locale,
    )

    fun resolve(
        record: ExerciseRecord,
        metadata: Map<StableExerciseID, ExerciseCatalogMetadata>,
        preferences: Map<StableExerciseID, ExercisePreferenceRecord> = emptyMap(),
        locale: Locale = Locale.getDefault(),
    ): String = resolve(
        sourceKind = if (record.kind == ExerciseKind.builtIn) ExerciseSourceKind.builtIn else ExerciseSourceKind.custom,
        sourceID = record.exerciseID,
        snapshotOrCanonicalName = record.canonicalName,
        metadata = metadata,
        preferences = preferences,
        locale = locale,
    )
}
