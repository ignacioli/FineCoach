package com.ignacioli.finecoach.core.application

import android.content.res.AssetManager
import com.ignacioli.finecoach.core.domain.common.*
import com.ignacioli.finecoach.core.domain.training.parseDomainName
import org.json.JSONObject
import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import java.util.WeakHashMap

private val COMBINING_MARKS_REGEX = Regex("\\p{M}+")

internal fun foldExerciseSearchText(value: String): String {
    if (value.isEmpty()) return ""
    val nfd = Normalizer.normalize(value, Normalizer.Form.NFD)
    return COMBINING_MARKS_REGEX.replace(nfd, "").lowercase(Locale.ROOT)
}

/** All attribution and license text is bundled; these identifiers are never fetched. */
data class ExerciseProvenance(
    val recordID: String,
    val sourceIdentifier: String,
    val authorOrOwner: String,
    val licenseIdentifier: String,
    val licenseText: String,
    val attributionRequirement: String,
    val contentVersion: String,
    val reviewDate: String,
    val reviewerEvidence: String,
)

data class ExerciseCatalogMetadata(
    val primaryMuscleGroup: String,
    val equipmentClass: String,
    val secondaryMuscleGroups: List<String>,
    val isUnilateralByDefault: Boolean,
    val englishName: String = "",
    val sourceEnglishName: String = "",
    val canonicalName: String = "",
) {
    internal val normalizedEnglishConflictKey: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (englishName.isBlank()) ""
        else Normalizer.normalize(englishName.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)
    }

    internal val searchTerms: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val part = BodyPart.fromLabel(primaryMuscleGroup)
        val equip = EquipmentClass.fromLabel(equipmentClass)
        listOfNotNull(
            englishName,
            sourceEnglishName,
            primaryMuscleGroup,
            part?.zhLabel,
            part?.enLabel,
            equipmentClass,
            equip?.zhLabel,
            equip?.enLabel,
        ).map { foldExerciseSearchText(it).trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun localizedName(canonicalChineseName: String, locale: Locale = Locale.getDefault()): String =
        if (isSimplifiedChineseLocale(locale) || englishName.isBlank()) canonicalChineseName else englishName
}

data class LoadedExerciseCatalog internal constructor(
    val records: List<ExerciseRecord>,
    val provenance: Map<String, ExerciseProvenance>,
    val metadata: Map<StableExerciseID, ExerciseCatalogMetadata>,
)

class ExerciseCatalogLoader internal constructor(
    private val assets: AssetManager,
    private val cache: ExerciseCatalogCache,
    private val readText: () -> String,
    private val readLocalizationsText: () -> String,
) {
    internal constructor(
        assets: AssetManager,
        cache: ExerciseCatalogCache,
        readText: () -> String,
    ) : this(
        assets,
        cache,
        readText,
        { assets.open(LOCALIZATIONS_PATH).bufferedReader().use { it.readText() } },
    )

    constructor(assets: AssetManager) : this(
        assets,
        processCache,
        { assets.open(CATALOG_PATH).bufferedReader().use { it.readText() } },
        { assets.open(LOCALIZATIONS_PATH).bufferedReader().use { it.readText() } },
    )

    fun load(now: Instant): LoadedExerciseCatalog = cache.load(assets, now) {
        decode(readText(), now, readLocalizationsText()).also {
            require(assets.open(LICENSE_PATH).use { stream -> stream.read() } != -1)
        }
    }

    fun cachedMetadata(): Map<StableExerciseID, ExerciseCatalogMetadata> = cache.metadata(assets)

    companion object {
        private val processCache = ExerciseCatalogCache()
        const val CATALOG_PATH = "exercises/provenance.json"
        const val LOCALIZATIONS_PATH = "exercises/exercise-localizations.json"
        const val LICENSE_PATH = "exercises/licenses/SOURCES.md"
        private val muscles = BodyPart.entries.map { it.zhLabel }.toSet()
        private val equipment = EquipmentClass.entries.map { it.zhLabel }.toSet()

        internal fun decode(
            text: String,
            now: Instant,
            localizationsText: String? = null,
        ): LoadedExerciseCatalog {
            val root = JSONObject(text)
            fun required(objectValue: JSONObject, key: String): String = objectValue.getString(key).also {
                require(it.isNotBlank())
            }
            val version = required(root, "metadataVersion")
            val manifest = root.getJSONObject("provenance")
            required(manifest, "catalogID")
            require(required(manifest, "contentVersion") == version)
            require(!manifest.getBoolean("isFictionalPlaceholder"))
            val sources = manifest.getJSONArray("records")
            val provenance = linkedMapOf<String, ExerciseProvenance>()
            for (index in 0 until sources.length()) {
                val source = sources.getJSONObject(index)
                require(source.getBoolean("redistributionAllowed"))
                val id = required(source, "recordID")
                val record = ExerciseProvenance(id, required(source, "sourceIdentifier"),
                    required(source, "authorOrOwner"), required(source, "licenseIdentifier"),
                    required(source, "licenseText"), required(source, "attributionRequirement"),
                    required(source, "contentVersion"), required(source, "reviewDate"), required(source, "reviewerEvidence"))
                require(record.contentVersion == version && provenance.put(id, record) == null)
            }
            val rows = root.getJSONArray("exercises")
            require(rows.length() > 0 && rows.length() == provenance.size)
            val metadata = linkedMapOf<StableExerciseID, ExerciseCatalogMetadata>()
            val names = mutableSetOf<String>()
            val refs = mutableSetOf<String>()
            val records = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val id = StableExerciseID.parse(row.getString("id"))
                val name = parseDomainName(row.getString("canonicalName"), "canonicalName").value
                val ref = row.getString("provenanceRef")
                require(names.add(name) && refs.add(ref) && ref in provenance)
                val secondary = row.optJSONArray("secondaryMuscleGroups")
                val parts = if (secondary == null) emptyList() else (0 until secondary.length()).map { secondary.getString(it) }
                val sourceEnglishName = if (row.isNull("sourceEnglishName")) "" else row.optString("sourceEnglishName", "")
                val facet = ExerciseCatalogMetadata(
                    primaryMuscleGroup = row.getString("primaryMuscleGroup"),
                    equipmentClass = row.getString("equipmentClass"),
                    secondaryMuscleGroups = parts,
                    isUnilateralByDefault = row.optBoolean("unilateral", false),
                    sourceEnglishName = sourceEnglishName,
                    canonicalName = name,
                )
                require(facet.primaryMuscleGroup in muscles && facet.equipmentClass in equipment && parts.all { it in muscles })
                require(metadata.put(id, facet) == null)
                ExerciseRecord(id, ExerciseKind.builtIn, name, RecordMode.parse(row.getString("recordMode")), version,
                    ExerciseLifecycle.active, row.optBoolean("retired", false), ref, now, now)
            }
            if (localizationsText != null) {
                val activeIDs = records.filter { !it.isRetired }.mapTo(mutableSetOf()) { it.exerciseID }
                val localized = decodeLocalizations(localizationsText, version, metadata.keys, activeIDs)
                for (id in metadata.keys.toList()) {
                    metadata[id] = metadata.getValue(id).copy(englishName = localized.getValue(id))
                }
            }
            return LoadedExerciseCatalog(records, provenance.toMap(), metadata.toMap())
        }

        internal fun decodeLocalizations(
            localizationsText: String,
            expectedVersion: String,
            expectedIDs: Set<StableExerciseID>,
            activeIDs: Set<StableExerciseID>,
        ): Map<StableExerciseID, String> {
            val root = JSONObject(localizationsText)
            val version = root.getString("metadataVersion")
            require(version == expectedVersion) { "Localization metadataVersion mismatch" }
            val locales = root.getJSONArray("locales")
            require((0 until locales.length()).any { locales.getString(it) == "en" }) {
                "Localization locales must include en"
            }
            val entries = root.getJSONArray("entries")
            require(entries.length() == expectedIDs.size) { "Localization entry count mismatch" }
            val localized = linkedMapOf<StableExerciseID, String>()
            for (index in 0 until entries.length()) {
                val entry = entries.getJSONObject(index)
                val id = StableExerciseID.parse(entry.getString("id"))
                require(id in expectedIDs) { "Unknown localization exercise id" }
                val rawEn = entry.getString("en")
                val normalizedEn = NormalizedName.parse(rawEn).value
                require(rawEn == normalizedEn) { "Localization en must be trimmed and NFC-normalized" }
                require(localized.put(id, normalizedEn) == null) { "Duplicate localization exercise id" }
            }
            require(localized.size == expectedIDs.size) { "Missing localization exercise id" }
            val activeLower = activeIDs.mapTo(mutableSetOf()) { id ->
                localized.getValue(id).trim().lowercase(Locale.ROOT)
            }
            require(activeLower.size == activeIDs.size) { "Duplicate active English exercise names" }
            return localized.toMap()
        }
    }
}

/** AssetManager identifies an immutable packaged asset set; failed reads never populate the cache. */
internal class ExerciseCatalogCache {
    private val catalogs = WeakHashMap<AssetManager, LoadedExerciseCatalog>()

    @Synchronized
    fun load(assets: AssetManager, now: Instant, read: () -> LoadedExerciseCatalog): LoadedExerciseCatalog {
        val catalog = synchronized(catalogs) { catalogs[assets] }
            ?: read().also { synchronized(catalogs) { catalogs[assets] = it } }
        // Timestamps belong to the caller's synchronization, not the first process cache fill.
        return catalog.copy(records = catalog.records.map { it.copy(createdAtUTC = now, updatedAtUTC = now) })
    }

    fun metadata(assets: AssetManager): Map<StableExerciseID, ExerciseCatalogMetadata> =
        synchronized(catalogs) { catalogs[assets]?.metadata ?: emptyMap() }
}
