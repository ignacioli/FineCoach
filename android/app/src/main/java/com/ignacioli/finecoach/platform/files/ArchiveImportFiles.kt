package com.ignacioli.finecoach.platform.files

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SelectedArchiveFile(
    val id: String,
    val displayName: String,
)

interface ArchiveFileReader {
    suspend fun read(file: SelectedArchiveFile): ByteArray
}

interface ArchiveImportFiles : ArchiveFileReader {
    suspend fun pick(): SelectedArchiveFile?
    suspend fun describeExternal(uriString: String): SelectedArchiveFile
}

@Composable
fun rememberArchiveImportFiles(context: Context): ArchiveImportFiles {
    val launcher = rememberArchiveOpenDocumentLauncher(context)
    return remember(context, launcher) {
        object : ArchiveImportFiles {
            override suspend fun pick(): SelectedArchiveFile? = launcher()

            override suspend fun describeExternal(uriString: String): SelectedArchiveFile =
                withContext(Dispatchers.IO) {
                    SelectedArchiveFile(
                        id = uriString,
                        displayName = archiveDocumentDisplayName(context, uriString),
                    )
                }

            override suspend fun read(file: SelectedArchiveFile): ByteArray =
                withContext(Dispatchers.IO) {
                    readArchiveDocumentBytes(context, file.id)
                }
        }
    }
}
