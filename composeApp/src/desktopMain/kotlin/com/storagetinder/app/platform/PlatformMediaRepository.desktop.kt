package com.storagetinder.app.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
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
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Properties
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlin.coroutines.resume

actual class PlatformMediaRepository {

    actual val supportsRootAccess: Boolean = false
    actual val defaultRememberFolders: Boolean = false

    private val prefsFile: File by lazy {
        val home = System.getProperty("user.home") ?: "."
        File(File(home, ".storage-tinder"), "prefs.properties")
    }

    private fun loadProps(): Properties {
        val props = Properties()
        if (prefsFile.exists()) {
            runCatching { prefsFile.inputStream().use { props.load(it) } }
        }
        return props
    }

    private fun saveProps(props: Properties) {
        runCatching {
            prefsFile.parentFile?.mkdirs()
            prefsFile.outputStream().use { props.store(it, "Storage Tinder Preferences") }
        }
    }

    actual fun isRememberFoldersEnabled(): Boolean {
        val raw = loadProps().getProperty("remember_folders")
        return raw?.toBooleanStrictOrNull() ?: defaultRememberFolders
    }

    actual fun setRememberFoldersEnabled(enabled: Boolean) {
        val props = loadProps()
        props.setProperty("remember_folders", enabled.toString())
        saveProps(props)
    }

    actual fun loadSavedFolders(): List<FolderSource> {
        val raw = loadProps().getProperty("saved_folders") ?: return emptyList()
        return raw.lines()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size >= 3) {
                    FolderSource(id = parts[0], name = parts[1], pathOrUri = parts[2])
                } else null
            }
            .filter { Files.isDirectory(Paths.get(it.pathOrUri)) }
    }

    actual fun saveFolders(folders: List<FolderSource>) {
        val props = loadProps()
        val encoded = folders.joinToString("\n") { f ->
            "${f.id.replace('\t', ' ')}\t${f.name.replace('\t', ' ')}\t${f.pathOrUri.replace('\t', ' ')}"
        }
        props.setProperty("saved_folders", encoded)
        saveProps(props)
    }

    actual suspend fun hasFullStorageAccess(): Boolean = true

    actual suspend fun requestFullStorageAccess(): Boolean = true

    actual suspend fun checkAndRequestRootAccess(): Boolean = false

    actual fun setRootModeEnabled(enabled: Boolean) {
        // Not applicable on Desktop
    }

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

@Composable
actual fun rememberPlatformHaptics(): (HapticKind) -> Unit = { }

@Composable
actual fun PlatformVideoPlayer(
    pathOrUri: String,
    isPlaying: Boolean,
    isMuted: Boolean,
    onOpenExternally: () -> Unit,
    modifier: Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.surface
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Videocam,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Text(
                text = "VIDEO CLIP",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Button(
                onClick = onOpenExternally,
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = "OPEN IN PLAYER",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
