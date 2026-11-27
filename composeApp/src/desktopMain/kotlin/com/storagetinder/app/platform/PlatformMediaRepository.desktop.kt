package com.storagetinder.app.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import com.storagetinder.app.model.DeleteResult
import com.storagetinder.app.model.FolderSource
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.MediaType
import com.storagetinder.app.model.formatByteSize
import com.storagetinder.media.MediaFileMetadataHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.nio.file.Path
import java.nio.file.Paths
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlin.coroutines.resume

actual class PlatformMediaRepository {

    actual suspend fun hasFullStorageAccess(): Boolean = true

    actual suspend fun requestFullStorageAccess(): Boolean = true

    actual suspend fun pickFolder(): FolderSource? = suspendCancellableCoroutine { cont ->
        SwingUtilities.invokeLater {
            try {
                val chooser = JFileChooser().apply {
                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                    dialogTitle = "Select Media Folder for Storage Tinder"
                    isAcceptAllFileFilterUsed = false
                }
                val result = chooser.showOpenDialog(null)
                if (result == JFileChooser.APPROVE_OPTION && chooser.selectedFile != null) {
                    val dir = chooser.selectedFile
                    cont.resume(
                        FolderSource(
                            id = dir.absolutePath,
                            name = dir.name.ifBlank { dir.absolutePath },
                            pathOrUri = dir.absolutePath
                        )
                    )
                } else {
                    cont.resume(null)
                }
            } catch (_: Throwable) {
                cont.resume(null)
            }
        }
    }

    actual suspend fun scanFolders(folders: List<FolderSource>): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val roots = folders.map { Paths.get(it.pathOrUri) }
            scanPaths(roots)
        }

    actual suspend fun scanAllDeviceMedia(): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val home = System.getProperty("user.home") ?: return@withContext emptyList()
            val candidateNames = listOf("Pictures", "Videos", "Movies", "Downloads", "Desktop")
            val roots = candidateNames
                .map { Paths.get(home, it) }
                .filter { it.toFile().exists() && it.toFile().isDirectory }
            scanPaths(roots)
        }

    private fun scanPaths(roots: List<Path>): List<MediaItem> {
        val records = MediaFileMetadataHelper.scanDirectories(roots, true)
        return records.map { rec ->
            MediaItem(
                id = rec.path,
                name = rec.fileName,
                pathOrUri = rec.path,
                folderName = rec.parentFolderName,
                type = if (rec.kind == MediaFileMetadataHelper.KIND_VIDEO) MediaType.VIDEO else MediaType.IMAGE,
                sizeBytes = rec.sizeBytes,
                dateModifiedMs = rec.lastModifiedEpochMs
            )
        }
    }

    actual suspend fun permanentlyDelete(items: List<MediaItem>): DeleteResult =
        withContext(Dispatchers.IO) {
            if (items.isEmpty()) {
                return@withContext DeleteResult(0, 0, 0L, "Nothing to delete.")
            }
            val paths = items.map { Paths.get(it.pathOrUri) }
            val report = MediaFileMetadataHelper.permanentlyDeleteFiles(paths)
            val failedSet = report.failedPaths.toSet()
            val failedIds = items.filter { it.pathOrUri in failedSet }.map { it.id }.toSet()
            DeleteResult(
                deletedCount = report.deletedCount,
                failedCount = report.failedCount,
                freedBytes = report.freedBytes,
                message = if (report.deletedCount > 0) {
                    "Permanently deleted ${report.deletedCount} file(s) (${formatByteSize(report.freedBytes)} freed)."
                } else {
                    "Could not delete selected files."
                },
                failedIds = failedIds
            )
        }

    actual fun openExternally(item: MediaItem) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(File(item.pathOrUri))
            }
        } catch (_: Throwable) {
        }
    }
}

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? = null
