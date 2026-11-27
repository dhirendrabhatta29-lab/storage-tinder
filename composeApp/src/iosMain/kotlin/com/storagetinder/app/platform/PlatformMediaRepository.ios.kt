package com.storagetinder.app.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import com.storagetinder.app.model.DeleteResult
import com.storagetinder.app.model.FolderSource
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.MediaType
import com.storagetinder.app.model.formatByteSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.muted
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVKit.AVPlayerViewController
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Photos.PHAsset
import platform.Photos.PHAssetChangeRequest
import platform.Photos.PHAssetMediaTypeImage
import platform.Photos.PHAssetMediaTypeVideo
import platform.Photos.PHAssetResource
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHFetchOptions
import platform.Photos.PHPhotoLibrary
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import kotlin.coroutines.resume

actual class PlatformMediaRepository {

    actual val supportsRootAccess: Boolean = false
    actual val defaultRememberFolders: Boolean = true

    actual fun isRememberFoldersEnabled(): Boolean {
        val defaults = NSUserDefaults.standardUserDefaults
        return if (defaults.objectForKey("remember_folders") == null) {
            defaultRememberFolders
        } else {
            defaults.boolForKey("remember_folders")
        }
    }

    actual fun setRememberFoldersEnabled(enabled: Boolean) {
        NSUserDefaults.standardUserDefaults.setBool(enabled, forKey = "remember_folders")
    }

    actual fun loadSavedFolders(): List<FolderSource> {
        val raw = NSUserDefaults.standardUserDefaults.stringForKey("saved_folders") ?: return emptyList()
        return raw.lines()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size >= 3) {
                    FolderSource(id = parts[0], name = parts[1], pathOrUri = parts[2])
                } else null
            }
    }

    actual fun saveFolders(folders: List<FolderSource>) {
        val encoded = folders.joinToString("\n") { f ->
            "${f.id.replace('\t', ' ')}\t${f.name.replace('\t', ' ')}\t${f.pathOrUri.replace('\t', ' ')}"
        }
        NSUserDefaults.standardUserDefaults.setObject(encoded, forKey = "saved_folders")
    }

    actual suspend fun hasFullStorageAccess(): Boolean {
        val status = PHPhotoLibrary.authorizationStatus()
        return status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited
    }

    actual suspend fun requestFullStorageAccess(): Boolean =
        suspendCancellableCoroutine { cont ->
            PHPhotoLibrary.requestAuthorization { status ->
                cont.resume(
                    status == PHAuthorizationStatusAuthorized ||
                        status == PHAuthorizationStatusLimited
                )
            }
        }

    actual suspend fun checkAndRequestRootAccess(): Boolean = false

    actual fun setRootModeEnabled(enabled: Boolean) {
        // Not applicable on iOS
    }

    actual suspend fun pickFolder(): FolderSource? = null

    @OptIn(ExperimentalForeignApi::class)
    actual suspend fun scanFolders(folders: List<FolderSource>): List<MediaItem> =
        withContext(Dispatchers.Default) {
            val fileManager = NSFileManager.defaultManager
            val items = mutableListOf<MediaItem>()
            for (folder in folders) {
                val url = NSURL.fileURLWithPath(folder.pathOrUri)
                val entries = fileManager.contentsOfDirectoryAtURL(
                    url,
                    includingPropertiesForKeys = null,
                    options = 0u,
                    error = null
                ) ?: continue
                for (entry in entries) {
                    val fileUrl = entry as? NSURL ?: continue
                    val path = fileUrl.path ?: continue
                    val ext = fileUrl.pathExtension?.lowercase() ?: ""
                    val type = when (ext) {
                        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif" -> MediaType.IMAGE
                        "mp4", "mov", "m4v" -> MediaType.VIDEO
                        else -> continue
                    }
                    val attrs = fileManager.attributesOfItemAtPath(path, error = null)
                    val size = (attrs?.get(NSFileSize) as? Number)?.toLong() ?: 0L
                    items += MediaItem(
                        id = path,
                        name = fileUrl.lastPathComponent ?: path,
                        pathOrUri = path,
                        folderName = folder.name,
                        type = type,
                        sizeBytes = size,
                        dateModifiedMs = 0L
                    )
                }
            }
            items
        }

    actual suspend fun scanAllDeviceMedia(): List<MediaItem> =
        withContext(Dispatchers.Default) {
            if (!hasFullStorageAccess()) return@withContext emptyList()
            val options = PHFetchOptions()
            val fetchResult = PHAsset.fetchAssetsWithOptions(options)
            val count = fetchResult.count.toInt()
            val items = ArrayList<MediaItem>(count)
            for (i in 0 until count) {
                val asset = fetchResult.objectAtIndex(i.toULong()) as? PHAsset ?: continue
                val mediaType = when (asset.mediaType) {
                    PHAssetMediaTypeVideo -> MediaType.VIDEO
                    PHAssetMediaTypeImage -> MediaType.IMAGE
                    else -> continue
                }
                val resources = PHAssetResource.assetResourcesForAsset(asset)
                val primary = resources.firstOrNull() as? PHAssetResource
                val name = primary?.originalFilename ?: asset.localIdentifier
                items += MediaItem(
                    id = asset.localIdentifier,
                    name = name,
                    pathOrUri = asset.localIdentifier,
                    folderName = "Photos Library",
                    type = mediaType,
                    sizeBytes = 0L,
                    dateModifiedMs = 0L
                )
            }
            items
        }

    @OptIn(ExperimentalForeignApi::class)
    actual suspend fun permanentlyDelete(items: List<MediaItem>): DeleteResult =
        suspendCancellableCoroutine { cont ->
            if (items.isEmpty()) {
                cont.resume(DeleteResult(0, 0, 0L, "Nothing to delete."))
                return@suspendCancellableCoroutine
            }
            val ids = items.map { it.id }
            val assets = PHAsset.fetchAssetsWithLocalIdentifiers(ids, options = null)
            PHPhotoLibrary.sharedPhotoLibrary().performChanges(
                changeBlock = {
                    PHAssetChangeRequest.deleteAssets(assets)
                },
                completionHandler = { success, _ ->
                    if (success) {
                        val freed = items.sumOf { it.sizeBytes }
                        cont.resume(
                            DeleteResult(
                                deletedCount = items.size,
                                failedCount = 0,
                                freedBytes = freed,
                                message = "Permanently deleted ${items.size} item(s) (${formatByteSize(freed)} freed)."
                            )
                        )
                    } else {
                        cont.resume(
                            DeleteResult(
                                deletedCount = 0,
                                failedCount = items.size,
                                freedBytes = 0L,
                                message = "Deletion was cancelled or denied by iOS Photos.",
                                failedIds = items.map { it.id }.toSet()
                            )
                        )
                    }
                }
            )
        }

    actual fun openExternally(item: MediaItem) {
        // Handled inline
    }
}

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? = null

@Composable
actual fun rememberPlatformHaptics(): (HapticKind) -> Unit {
    return remember {
        { kind ->
            val style = when (kind) {
                HapticKind.THRESHOLD_TICK, HapticKind.UI_TAP -> UIImpactFeedbackStyle.UIImpactFeedbackStyleLight
                HapticKind.SWIPE_KEEP -> UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium
                HapticKind.SWIPE_TRASH, HapticKind.DESTRUCTIVE_CONFIRM -> UIImpactFeedbackStyle.UIImpactFeedbackStyleHeavy
            }
            val generator = UIImpactFeedbackGenerator(style = style)
            generator.prepare()
            generator.impactOccurred()
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformVideoPlayer(
    pathOrUri: String,
    isPlaying: Boolean,
    isMuted: Boolean,
    onOpenExternally: () -> Unit,
    modifier: Modifier
) {
    if (!pathOrUri.startsWith("/") && !pathOrUri.startsWith("file://")) {
        Box(
            modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "VIDEO ASSET",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        return
    }

    val url = remember(pathOrUri) {
        if (pathOrUri.startsWith("file://")) NSURL.URLWithString(pathOrUri)!! else NSURL.fileURLWithPath(pathOrUri)
    }
    val player = remember(pathOrUri) { AVPlayer(uRL = url) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) player.play() else player.pause()
    }
    LaunchedEffect(isMuted) {
        player.muted = isMuted
    }
    DisposableEffect(pathOrUri) {
        onDispose { player.pause() }
    }

    UIKitView(
        factory = {
            AVPlayerViewController().apply {
                this.player = player
                this.showsPlaybackControls = false
            }.view
        },
        modifier = modifier.fillMaxSize()
    )
}
