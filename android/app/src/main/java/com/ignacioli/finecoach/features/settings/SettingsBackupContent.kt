package com.ignacioli.finecoach.features.settings

import androidx.compose.runtime.Composable
import com.ignacioli.finecoach.features.backup.*
import kotlinx.coroutines.CoroutineScope

@Composable
fun SettingsBackupContent(
    showBackup: Boolean,
    backup: BackupState,
    settings: ReminderSettingsState,
    onBack: () -> Unit,
    onOpenBackup: () -> Unit,
    onCloseBackup: () -> Unit,
    operationScope: CoroutineScope,
    showAbout: Boolean = false,
    onOpenAbout: () -> Unit = {},
    onCloseAbout: () -> Unit = {},
    onOpenSettings: () -> Boolean,
) {
    when {
        showBackup -> BackupScreen(backup, onCloseBackup, operationScope)
        showAbout -> CoachAboutScreen(onBack = onCloseAbout)
        else -> ReminderSettingsWithBackup(
            state = settings,
            onBack = onBack,
            onBackup = onOpenBackup,
            onAbout = onOpenAbout,
            onOpenSettings = onOpenSettings,
        )
    }
}
