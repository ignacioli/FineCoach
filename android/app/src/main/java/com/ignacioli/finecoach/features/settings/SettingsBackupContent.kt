package com.ignacioli.finecoach.features.settings

import androidx.compose.runtime.Composable
import com.ignacioli.finecoach.features.backup.*
import kotlinx.coroutines.CoroutineScope

@Composable
fun SettingsBackupContent(showBackup: Boolean, backup: BackupState, settings: ReminderSettingsState,
    onBack: () -> Unit, onOpenBackup: () -> Unit, onCloseBackup: () -> Unit, operationScope: CoroutineScope,
    onOpenSettings: () -> Boolean) {
    if(showBackup) BackupScreen(backup,onCloseBackup,operationScope)
    else ReminderSettingsWithBackup(settings,onBack,onBackup=onOpenBackup,onOpenSettings=onOpenSettings)
}
