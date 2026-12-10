package com.ignacioli.finecoach.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.designsystem.*

val LocalRestPermissionRequest = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun RestPermissionEntry() {
    val context = LocalContext.current
    val adapter = remember(context) { RestNotifications(context) }
    var dismissed by remember { mutableStateOf(false) }
    val request = LocalRestPermissionRequest.current
    LocalRestPermissionRevision.current
    if (!adapter.enabled() && !dismissed) Column(Modifier.fillMaxWidth().testTag("rest-permission-content")) {
        FcListRow(stringResource(R.string.rest_permission_off_state), Modifier.testTag("rest-permission-state"))
        if (adapter.needsRuntimePermission()) FcButton(stringResource(R.string.rest_permission_enable), Modifier.testTag("rest-permission-request")) { request() }
        else FcListRow(stringResource(R.string.rest_permission_system_disabled))
        FcSecondaryButton(stringResource(R.string.rest_permission_skip), Modifier.testTag("rest-permission-cancel")) { dismissed = true }
    }
}

val LocalRestPermissionRevision = staticCompositionLocalOf { 0 }
