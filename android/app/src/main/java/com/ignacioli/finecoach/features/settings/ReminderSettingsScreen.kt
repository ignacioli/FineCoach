package com.ignacioli.finecoach.features.settings

import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.BuildConfig
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.designsystem.*
import kotlinx.coroutines.launch
import java.util.Locale

/** Reads system permission; it never requests permission or changes appointment defaults. */
class ReminderSettingsState(private val readStatus: suspend () -> Status) {
    enum class Status { enabled, notRequested, denied }
    var status by mutableStateOf<Status?>(null); private set
    @get:StringRes var errorRes: Int? by mutableStateOf(null); private set
    val error: String? get() = errorRes?.let(::settingsErrorFallback)
    fun error(context: Context): String? = errorRes?.let(context::getString)
    suspend fun refresh() {
        try { status = readStatus(); errorRes = null }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { errorRes = R.string.settings_error_read_notifications }
    }
    fun dismissError() { errorRes = null }
    fun openSettings(open: () -> Boolean) { if (!open()) errorRes = R.string.settings_error_open_system_settings }
}

private fun settingsErrorFallback(@StringRes resId: Int): String = when (resId) {
    R.string.settings_error_read_notifications -> "Couldn't read notification settings. Try again."
    else -> "Couldn't open system settings. Try again."
}

internal suspend fun readReminderSettingsStatus(
    enabled: () -> Boolean,
    permissionRequested: suspend () -> Boolean,
): ReminderSettingsState.Status = when {
    enabled() -> ReminderSettingsState.Status.enabled
    android.os.Build.VERSION.SDK_INT < 33 || permissionRequested() -> ReminderSettingsState.Status.denied
    else -> ReminderSettingsState.Status.notRequested
}

fun openNotificationSettings(context: Context): Boolean = try {
    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }

@Composable
fun ReminderSettingsWithBackup(
    state: ReminderSettingsState,
    onBack: () -> Unit,
    onBackup: (() -> Unit)? = null,
    onAbout: () -> Unit = {},
    onOpenSettings: () -> Boolean,
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(state) { state.refresh() }
    FcPlatformShell(onBack) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).testTag("settings-content")) {
            FcPageHeader(stringResource(R.string.nav_settings),onBack=onBack,tag="settings")
            Spacer(Modifier.height(FcSpacing.space4))
            FcListRowDivider()
            val denied=state.status==ReminderSettingsState.Status.denied
            FcHubRow(stringResource(R.string.settings_notifications),painterResource(R.drawable.ic_ms_notifications),Modifier.testTag("settings-notifications"),
                subtitle=when(state.status) {
                    ReminderSettingsState.Status.enabled -> stringResource(R.string.settings_notifications_enabled)
                    ReminderSettingsState.Status.notRequested -> stringResource(R.string.settings_notifications_not_requested)
                    else -> null
                },
                mode=FcRowMode.Action { state.openSettings(onOpenSettings) },
                subtitleContent=if(denied) ({ FcStatusLabel(FcStatus.PermissionDenied,painterResource(R.drawable.ic_ms_info_i)) }) else null,
                trailingContent=if(denied) ({ FcText(stringResource(R.string.settings_open_system_settings),style=FcTypography.style("callout",600),color=FcColors.actionPrimary) }) else null)
            FcListRowDivider()
            onBackup?.let { action ->
                FcHubRow(stringResource(R.string.settings_backup_restore), backupEntryIcon(), Modifier.testTag("settings-backup"),
                    mode=FcRowMode.Action(action))
                FcListRowDivider()
            }
            val versionText = stringResource(
                R.string.settings_about_version_format,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
            )
            FcHubRow(
                title = stringResource(R.string.settings_about),
                icon = painterResource(R.drawable.ic_ms_info),
                modifier = Modifier.testTag("settings-about"),
                subtitle = versionText,
                mode = FcRowMode.Action(onAbout),
            )
            FcListRowDivider()
            FcHubRow(
                title = stringResource(R.string.settings_source_code),
                icon = sourceCodeEntryIcon(),
                modifier = Modifier.testTag("settings-source-code"),
                subtitle = CoachAboutLinks.SOURCE_CODE_SUBTITLE,
                mode = FcRowMode.Action { openExternalUrl(uriHandler, CoachAboutLinks.SOURCE_CODE_URL) },
            )
            FcListRowDivider()
            state.errorRes?.let { FcText(stringResource(it),Modifier.testTag("settings-error"),style=FcTypography.caption,color=FcColors.statusDestructive)
                FcButton(stringResource(R.string.common_retry),Modifier.testTag("settings-retry")) { scope.launch { state.refresh() } } }
            Spacer(Modifier.height(FcSpacing.space6))
            FcSectionLabel(stringResource(R.string.settings_system_entry_title), Modifier.testTag("settings-system-entry-title"))
            Spacer(Modifier.height(FcSpacing.space2))
            FcText(
                stringResource(R.string.settings_system_entry_note),
                Modifier.fillMaxWidth().testTag("settings-system-entry-note"),
                style = FcTypography.style("callout", 400), color = FcColors.textPrimary,
            )
            Spacer(Modifier.height(FcSpacing.space6))
        }
    }
}

@Composable
internal fun SavedReminderReadError(state: ReminderSettingsState, onRetry: () -> Unit) {
    state.errorRes?.let { errorRes ->
        FcConfirmationDialog(stringResource(R.string.settings_saved_appointment_title), stringResource(errorRes), stringResource(R.string.common_retry), onRetry, state::dismissError,
            cancelTitle = stringResource(R.string.common_done), tag = "saved-reminder-error")
    }
}

@Composable
fun ReminderSettingsScreen(state: ReminderSettingsState, onBack: () -> Unit, onOpenSettings: () -> Boolean) =
    ReminderSettingsWithBackup(state, onBack, onOpenSettings=onOpenSettings)
