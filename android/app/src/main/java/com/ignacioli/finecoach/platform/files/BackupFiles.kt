package com.ignacioli.finecoach.platform.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import com.ignacioli.finecoach.R
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

/** No URI grants, document content or passwords are persisted by this port. */
interface BackupFiles {
    suspend fun create(name: String, content: ByteArray): Boolean
    suspend fun open(): ByteArray?
}

private const val MAX_CONTAINER_BYTES = 536879186
private const val MAX_ARCHIVE_CONTAINER_BYTES = 67_109_970

private fun readBounded(context: Context, uri: Uri, maxBytes: Int = MAX_CONTAINER_BYTES, allowFileScheme: Boolean = false): ByteArray {
    require(uri.scheme == "content" || (allowFileScheme && uri.scheme == "file")) { "Document provider required" }
    return checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(65536)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            check(output.size().toLong() + n <= maxBytes) { "Document exceeds limit" }
            output.write(buffer, 0, n)
        }
        output.toByteArray()
    }
}

internal fun archiveDocumentDisplayName(context: Context, uriString: String): String {
    val uri = Uri.parse(uriString)
    if (uri.scheme == "content") {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: context.getString(R.string.archive_default_filename)
}

internal fun readArchiveDocumentBytes(context: Context, uriString: String): ByteArray {
    val uri = Uri.parse(uriString)
    return readBounded(context, uri, maxBytes = MAX_ARCHIVE_CONTAINER_BYTES, allowFileScheme = true)
}

@Composable
internal fun rememberArchiveOpenDocumentLauncher(context: Context): suspend () -> SelectedArchiveFile? {
    var openResult by remember { mutableStateOf<CancellableContinuation<Uri?>?>(null) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        openResult?.takeIf { it.isActive }?.resume(uri); openResult = null
    }
    DisposableEffect(Unit) { onDispose { openResult?.cancel() } }
    return remember(context, open) {
        {
            val uri = suspendCancellableCoroutine<Uri?> { continuation ->
                check(openResult == null)
                openResult = continuation
                open.launch(arrayOf("*/*"))
            }
            uri?.let {
                val uriString = it.toString()
                val name = withContext(Dispatchers.IO) { archiveDocumentDisplayName(context, uriString) }
                SelectedArchiveFile(id = uriString, displayName = name)
            }
        }
    }
}

@Composable
fun rememberBackupFiles(context: Context): BackupFiles {
    var createResult by remember { mutableStateOf<CancellableContinuation<Uri?>?>(null) }
    var openResult by remember { mutableStateOf<CancellableContinuation<Uri?>?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        createResult?.takeIf { it.isActive }?.resume(uri); createResult = null
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        openResult?.takeIf { it.isActive }?.resume(uri); openResult = null
    }
    DisposableEffect(Unit) { onDispose { createResult?.cancel(); openResult?.cancel() } }
    return remember(context, create, open) { object : BackupFiles {
        override suspend fun create(name: String, content: ByteArray): Boolean {
            val uri = suspendCancellableCoroutine<Uri?> { continuation ->
                check(createResult == null && openResult == null)
                createResult = continuation; create.launch(name)
            } ?: return false
            require(uri.scheme == "content") { "Document provider required" }
            withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(content); it.flush() }
                // Report handoff only after close and a complete provider readback.
                check(readBounded(context, uri).contentEquals(content)) { "Document verification failed" }
            }
            return true
        }
        override suspend fun open(): ByteArray? {
            val uri = suspendCancellableCoroutine<Uri?> { continuation ->
                check(createResult == null && openResult == null)
                openResult = continuation; open.launch(arrayOf("*/*"))
            } ?: return null
            return withContext(Dispatchers.IO) { readBounded(context, uri) }
        }
    } }
}
