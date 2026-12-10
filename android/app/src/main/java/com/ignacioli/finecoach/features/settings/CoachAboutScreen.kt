package com.ignacioli.finecoach.features.settings

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.BuildConfig
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.ExerciseCatalogLoader
import com.ignacioli.finecoach.core.application.LoadedExerciseCatalog
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcHubRow
import com.ignacioli.finecoach.designsystem.FcLabelValueText
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcPageSecondary
import com.ignacioli.finecoach.designsystem.FcRowMode
import com.ignacioli.finecoach.designsystem.FcSectionLabel
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcText
import com.ignacioli.finecoach.designsystem.FcTypography
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object CoachAboutLinks {
    const val SOURCE_CODE_SUBTITLE = "github.com/ignacioli/FineCoach"
    const val SOURCE_CODE_URL = "https://github.com/ignacioli/FineCoach"
    const val PROVENANCE_URL =
        "https://github.com/ignacioli/FineCoach/blob/main/android/app/src/main/assets/exercises/provenance.json"
    const val CC_BY_SA_4_TITLE = "CC BY-SA 4.0"
    const val CC_BY_SA_4_URL = "https://creativecommons.org/licenses/by-sa/4.0/"
    const val CC_BY_SA_3_TITLE = "CC BY-SA 3.0"
    const val CC_BY_SA_3_URL = "https://creativecommons.org/licenses/by-sa/3.0/"
    const val FONT_LICENSE_TEXT = "Noto Sans SC · SIL Open Font License 1.1"
}

internal fun openExternalUrl(uriHandler: UriHandler, url: String): Boolean = try {
    uriHandler.openUri(url)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
} catch (_: IllegalArgumentException) {
    false
}

/** Canonical display spelling only; provenance records remain unchanged. */
internal object ExerciseLicensePresentation {
    fun displayName(raw: String): String = when (raw) {
        "CC-BY-SA 4", "CC-BY-SA 4.0", "CC-BY-SA-4.0" -> "CC BY-SA 4.0"
        "CC-BY-SA 3", "CC-BY-SA 3.0", "CC-BY-SA-3.0" -> "CC BY-SA 3.0"
        "CC0", "CC0-1.0" -> "CC0 1.0"
        else -> raw
    }

    fun uniqueNames(names: List<String>): List<String> = names.map(::displayName).distinct()
}

data class CoachAboutSource(
    val id: String,
    val count: Int,
    val licenses: List<String>,
) {
    companion object {
        fun rows(catalog: LoadedExerciseCatalog): List<CoachAboutSource> {
            val grouped = linkedMapOf<String, MutableList<String>>()
            for (exercise in catalog.records) {
                val record = catalog.provenance[exercise.provenanceRef]
                    ?: error("Missing provenance record for ${exercise.provenanceRef}")
                val source = record.sourceIdentifier.substringBefore(':')
                grouped.getOrPut(source) { mutableListOf() }.add(record.licenseIdentifier)
            }
            return grouped.map { (source, licenses) ->
                CoachAboutSource(
                    id = source,
                    count = licenses.size,
                    licenses = ExerciseLicensePresentation.uniqueNames(licenses).sorted(),
                )
            }.sortedWith(compareByDescending<CoachAboutSource> { it.count }.thenBy { it.id })
        }
    }
}

/** Coach-mode About screen (D6, aligned with iOS CoachAboutView). */
@Composable
fun CoachAboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    loadSources: (suspend () -> List<CoachAboutSource>)? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val codeIcon = sourceCodeEntryIcon()
    val fontIcon = fontLicenseEntryIcon()
    var sources by remember { mutableStateOf<List<CoachAboutSource>>(emptyList()) }
    var catalogUnavailable by remember { mutableStateOf(false) }

    LaunchedEffect(loadSources, context) {
        catalogUnavailable = false
        try {
            sources = if (loadSources != null) {
                loadSources()
            } else {
                withContext(Dispatchers.IO) {
                    CoachAboutSource.rows(ExerciseCatalogLoader(context.assets).load(Instant.now()))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            sources = emptyList()
            catalogUnavailable = true
        }
    }

    val versionText = stringResource(
        R.string.settings_about_version_format,
        BuildConfig.VERSION_NAME,
        BuildConfig.VERSION_CODE,
    )

    FcPageSecondary(
        title = stringResource(R.string.settings_about),
        onBack = onBack,
        modifier = modifier.testTag("about-root"),
        tag = "about",
    ) {
        Column(
            Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = FcSpacing.space4, bottom = FcSpacing.space6)
                .testTag("about-content"),
            verticalArrangement = Arrangement.spacedBy(FcSpacing.space4),
        ) {
            FcLabelValueText(
                label = stringResource(R.string.about_version),
                value = versionText,
                modifier = Modifier.testTag("about-version"),
            )

            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
            ) {
                FcSectionLabel(
                    stringResource(R.string.about_sources),
                    Modifier.testTag("about-sources-title"),
                )
                Column(Modifier.fillMaxWidth()) {
                    FcListRowDivider()
                    sources.forEach { source ->
                        val sourceName = if (source.id == "finecoach-built") {
                            stringResource(R.string.about_source_built)
                        } else {
                            source.id
                        }
                        val rowTitle = pluralStringResource(
                            R.plurals.about_source_format,
                            source.count,
                            sourceName,
                            source.count,
                            source.licenses.joinToString(" / "),
                        )
                        FcHubRow(
                            title = rowTitle,
                            icon = painterResource(R.drawable.ic_ms_menu_book),
                            modifier = Modifier.testTag("about-source-${source.id}"),
                            mode = FcRowMode.Informational,
                        )
                        FcListRowDivider()
                    }
                }
                if (catalogUnavailable) {
                    FcText(
                        stringResource(R.string.about_sources_unavailable),
                        Modifier.fillMaxWidth().testTag("about-sources-unavailable"),
                        style = FcTypography.caption,
                        color = FcColors.textSecondary,
                    )
                }
                FcText(
                    stringResource(R.string.about_translation),
                    Modifier.fillMaxWidth().testTag("about-translation"),
                    style = FcTypography.caption,
                    color = FcColors.textSecondary,
                )
            }

            Column(Modifier.fillMaxWidth()) {
                FcListRowDivider()
                FcHubRow(
                    title = stringResource(R.string.about_provenance),
                    icon = codeIcon,
                    modifier = Modifier.testTag("about-provenance"),
                    mode = FcRowMode.Action { openExternalUrl(uriHandler, CoachAboutLinks.PROVENANCE_URL) },
                )
                FcListRowDivider()
                FcHubRow(
                    title = CoachAboutLinks.CC_BY_SA_4_TITLE,
                    icon = codeIcon,
                    modifier = Modifier.testTag("about-cc-by-sa-4"),
                    mode = FcRowMode.Action { openExternalUrl(uriHandler, CoachAboutLinks.CC_BY_SA_4_URL) },
                )
                FcListRowDivider()
                FcHubRow(
                    title = CoachAboutLinks.CC_BY_SA_3_TITLE,
                    icon = codeIcon,
                    modifier = Modifier.testTag("about-cc-by-sa-3"),
                    mode = FcRowMode.Action { openExternalUrl(uriHandler, CoachAboutLinks.CC_BY_SA_3_URL) },
                )
                FcListRowDivider()
            }

            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(FcSpacing.space2),
            ) {
                FcSectionLabel(
                    stringResource(R.string.about_fonts),
                    Modifier.testTag("about-fonts-title"),
                )
                FcHubRow(
                    title = CoachAboutLinks.FONT_LICENSE_TEXT,
                    icon = fontIcon,
                    modifier = Modifier.testTag("about-font"),
                    mode = FcRowMode.Informational,
                )
            }
        }
    }
}
