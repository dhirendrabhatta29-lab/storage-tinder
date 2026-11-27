package com.storagetinder.app.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import com.storagetinder.app.model.DeleteResult
import com.storagetinder.app.model.FolderSource
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.MediaType
import com.storagetinder.app.model.formatByteSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSURL
import platform.Photos.PHAsset
import platform.Photos.PHAssetChangeRequest
import platform.Photos.PHAssetMediaTypeImage
import platform.Photos.PHAssetMediaTypeVideo
import platform.Photos.PHAssetResource
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHFetchOptions
import platform.Photos.PHPhotoLibrary
import kotlin.coroutines.resume

actual class PlatformMediaRepository {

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
        // iOS preview handled inline
    }
}

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? = null
