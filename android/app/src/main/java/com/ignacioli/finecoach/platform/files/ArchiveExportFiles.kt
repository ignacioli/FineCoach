package com.ignacioli.finecoach.platform.files

import android.app.PendingIntent
import android.content.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.ignacioli.finecoach.R
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

enum class ArchiveExportHandoff { selected, cancelled }
interface ArchiveExportFiles { suspend fun share(files: List<File>): ArchiveExportHandoff }

/** Chooser selection means system handoff only, never delivery to a recipient. */
@Composable
fun rememberArchiveExportFiles(context: Context): ArchiveExportFiles {
    val action = remember { "${context.packageName}.ARCHIVE_CHOICE.${UUID.randomUUID()}" }
    var chosen by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<kotlinx.coroutines.CancellableContinuation<ArchiveExportHandoff>?>(null) }
    DisposableEffect(context, action) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { if (intent.action == action) chosen = true }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver); pending?.cancel(); pending = null }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        pending?.let { continuation -> if (continuation.isActive) continuation.resume(if (chosen) ArchiveExportHandoff.selected else ArchiveExportHandoff.cancelled) }
        pending = null
    }
    return remember(context, launcher) { object : ArchiveExportFiles {
        override suspend fun share(files: List<File>): ArchiveExportHandoff {
            require(files.isNotEmpty()); check(pending == null)
            val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.reports", it) })
            val send = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
                type = "application/octet-stream"
                if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.single()) else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = ClipData.newRawUri(context.getString(R.string.archive_export_clip_label), uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val callback = PendingIntent.getBroadcast(context, 0, Intent(action).setPackage(context.packageName),
                PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_MUTABLE)
            try {
                return suspendCancellableCoroutine { continuation ->
                    chosen = false; pending = continuation
                    continuation.invokeOnCancellation { pending = null }
                    try { launcher.launch(Intent.createChooser(send, context.getString(R.string.archive_export_chooser_title), callback.intentSender)) }
                    catch (failure: Exception) { pending = null; continuation.resumeWith(Result.failure(failure)) }
                }
            } finally { callback.cancel() }
        }
    } }
}
