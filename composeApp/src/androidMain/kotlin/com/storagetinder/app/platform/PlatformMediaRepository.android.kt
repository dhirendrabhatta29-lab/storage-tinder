package com.storagetinder.app.platform

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.storagetinder.app.model.DeleteResult
import com.storagetinder.app.model.FolderSource
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.MediaType
import com.storagetinder.app.model.formatByteSize
import com.storagetinder.media.MediaFileMetadataHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Paths

actual class PlatformMediaRepository(
    private val activity: ComponentActivity
) {
    private var folderPickerDeferred: CompletableDeferred<Uri?>? = null
    private var permissionDeferred: CompletableDeferred<Boolean>? = null
    private var manageStorageDeferred: CompletableDeferred<Boolean>? = null
    private var deleteRequestDeferred: CompletableDeferred<Boolean>? = null

    private val openTreeLauncher: ActivityResultLauncher<Uri?> =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                try {
                    activity.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                }
            }
            folderPickerDeferred?.complete(uri)
            folderPickerDeferred = null
        }

    private val requestPermissionsLauncher: ActivityResultLauncher<Array<String>> =
        activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val anyGranted = results.values.any { it }
            permissionDeferred?.complete(anyGranted)
            permissionDeferred = null
        }

    private val manageAllFilesLauncher: ActivityResultLauncher<Intent> =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                true
            }
            manageStorageDeferred?.complete(granted)
            manageStorageDeferred = null
        }

    private val deleteIntentSenderLauncher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            deleteRequestDeferred?.complete(result.resultCode == Activity.RESULT_OK)
            deleteRequestDeferred = null
        }

    actual suspend fun hasFullStorageAccess(): Boolean {
        val hasMediaPerms = hasMediaPermissions()
        val hasAllFiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            hasMediaPerms
        }
        return hasMediaPerms && hasAllFiles
    }

    private fun hasMediaPermissions(): Boolean {
        return requiredMediaPermissions().all { perm ->
            ContextCompat.checkSelfPermission(activity, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requiredMediaPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    actual suspend fun requestFullStorageAccess(): Boolean {
        if (!hasMediaPermissions()) {
            val deferred = CompletableDeferred<Boolean>()
            permissionDeferred = deferred
            requestPermissionsLauncher.launch(requiredMediaPermissions())
            val mediaGranted = deferred.await()
            if (!mediaGranted && !hasMediaPermissions()) {
                return false
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            val deferred = CompletableDeferred<Boolean>()
            manageStorageDeferred = deferred
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${activity.packageName}")
            }
            try {
                manageAllFilesLauncher.launch(intent)
                return deferred.await()
            } catch (_: Throwable) {
                manageStorageDeferred = null
                return hasMediaPermissions()
            }
        }

        return hasMediaPermissions()
    }

    actual suspend fun pickFolder(): FolderSource? {
        val deferred = CompletableDeferred<Uri?>()
        folderPickerDeferred = deferred
        openTreeLauncher.launch(null)
        val uri = deferred.await() ?: return null
        val docId = DocumentsContract.getTreeDocumentId(uri)
        val displayName = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { docId }
        return FolderSource(
            id = uri.toString(),
            name = displayName,
            pathOrUri = uri.toString()
        )
    }

    actual suspend fun scanFolders(folders: List<FolderSource>): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<MediaItem>()
            for (folder in folders) {
                val treeUri = Uri.parse(folder.pathOrUri)
                if (treeUri.scheme == "content") {
                    items += scanDocumentTree(treeUri, folder.name)
                } else {
                    val path = Paths.get(folder.pathOrUri)
                    val records = MediaFileMetadataHelper.scanDirectories(listOf(path), true)
                    items += records.map { rec ->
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
            }
            items.distinctBy { it.id }
        }

    private fun scanDocumentTree(treeUri: Uri, rootName: String): List<MediaItem> {
        val results = mutableListOf<MediaItem>()
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(rootDocId to rootName)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        while (queue.isNotEmpty()) {
            val (parentDocId, folderLabel) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            activity.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idCol) ?: continue
                    val name = cursor.getString(nameCol) ?: "Media"
                    val mime = cursor.getString(mimeCol) ?: ""
                    val size = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol)
                    val modified = if (cursor.isNull(modCol)) 0L else cursor.getLong(modCol)

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (!name.startsWith(".")) {
                            queue.add(docId to name)
                        }
                    } else if (mime.startsWith("image/") || mime.startsWith("video/")) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        results += MediaItem(
                            id = docUri.toString(),
                            name = name,
                            pathOrUri = docUri.toString(),
                            folderName = folderLabel,
                            type = if (mime.startsWith("video/")) MediaType.VIDEO else MediaType.IMAGE,
                            sizeBytes = size,
                            dateModifiedMs = modified
                        )
                    }
                }
            }
        }
        return results
    }

    actual suspend fun scanAllDeviceMedia(): List<MediaItem> =
        withContext(Dispatchers.IO) {
            if (!hasMediaPermissions()) {
                return@withContext emptyList()
            }
            val collected = mutableListOf<MediaItem>()
            collected += queryMediaStore(
                collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                type = MediaType.IMAGE
            )
            collected += queryMediaStore(
                collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                type = MediaType.VIDEO
            )

            // If full external storage access is granted, also scan arbitrary folders like Download
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
                val extRoot = Environment.getExternalStorageDirectory()
                if (extRoot != null && extRoot.exists()) {
                    val seenPaths = collected.map { it.pathOrUri }.toSet()
                    val records = MediaFileMetadataHelper.scanDirectories(listOf(extRoot.toPath()), true)
                    for (rec in records) {
                        if (rec.path !in seenPaths && collected.none { it.name == rec.fileName && it.sizeBytes == rec.sizeBytes }) {
                            collected += MediaItem(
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
                }
            }
            collected.distinctBy { it.id }
        }

    private fun queryMediaStore(collectionUri: Uri, type: MediaType): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )
        activity.contentResolver.query(
            collectionUri,
            projection,
            null,
            null,
            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val modCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val contentUri = ContentUris.withAppendedId(collectionUri, id)
                val name = cursor.getString(nameCol) ?: "Media_$id"
                val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "Device" else "Device"
                val size = cursor.getLong(sizeCol)
                val modSec = cursor.getLong(modCol)
                items += MediaItem(
                    id = contentUri.toString(),
                    name = name,
                    pathOrUri = contentUri.toString(),
                    folderName = bucket,
                    type = type,
                    sizeBytes = size,
                    dateModifiedMs = modSec * 1000L
                )
            }
        }
        return items
    }

    actual suspend fun permanentlyDelete(items: List<MediaItem>): DeleteResult {
        if (items.isEmpty()) {
            return DeleteResult(0, 0, 0L, "Nothing to delete.")
        }

        val fileItems = items.filter { !it.pathOrUri.startsWith("content://") }
        val contentItems = items.filter { it.pathOrUri.startsWith("content://") }

        var deletedCount = 0
        var failedCount = 0
        var freedBytes = 0L
        val failedIds = mutableSetOf<String>()

        if (fileItems.isNotEmpty()) {
            val report = withContext(Dispatchers.IO) {
                MediaFileMetadataHelper.permanentlyDeleteFiles(
                    fileItems.map { Paths.get(it.pathOrUri) }
                )
            }
            deletedCount += report.deletedCount
            failedCount += report.failedCount
            freedBytes += report.freedBytes
            val failedSet = report.failedPaths.toSet()
            failedIds += fileItems.filter { it.pathOrUri in failedSet }.map { it.id }
        }

        if (contentItems.isNotEmpty()) {
            val docTreeItems = contentItems.filter {
                DocumentsContract.isDocumentUri(activity, Uri.parse(it.pathOrUri))
            }
            val mediaStoreItems = contentItems - docTreeItems.toSet()

            for (docItem in docTreeItems) {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        DocumentsContract.deleteDocument(
                            activity.contentResolver,
                            Uri.parse(docItem.pathOrUri)
                        )
                    } catch (_: Throwable) {
                        false
                    }
                }
                if (ok) {
                    deletedCount++
                    freedBytes += docItem.sizeBytes
                } else {
                    failedCount++
                    failedIds += docItem.id
                }
            }

            if (mediaStoreItems.isNotEmpty()) {
                val uris = mediaStoreItems.map { Uri.parse(it.pathOrUri) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val deferred = CompletableDeferred<Boolean>()
                    deleteRequestDeferred = deferred
                    try {
                        val pendingIntent = MediaStore.createDeleteRequest(
                            activity.contentResolver,
                            uris
                        )
                        deleteIntentSenderLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                        val approved = deferred.await()
                        if (approved) {
                            deletedCount += mediaStoreItems.size
                            freedBytes += mediaStoreItems.sumOf { it.sizeBytes }
                        } else {
                            failedCount += mediaStoreItems.size
                            failedIds += mediaStoreItems.map { it.id }
                        }
                    } catch (_: Throwable) {
                        deleteRequestDeferred = null
                        failedCount += mediaStoreItems.size
                        failedIds += mediaStoreItems.map { it.id }
                    }
                } else {
                    for (item in mediaStoreItems) {
                        val rows = withContext(Dispatchers.IO) {
                            try {
                                activity.contentResolver.delete(Uri.parse(item.pathOrUri), null, null)
                            } catch (_: Throwable) {
                                0
                            }
                        }
                        if (rows > 0) {
                            deletedCount++
                            freedBytes += item.sizeBytes
                        } else {
                            failedCount++
                            failedIds += item.id
                        }
                    }
                }
            }
        }

        return DeleteResult(
            deletedCount = deletedCount,
            failedCount = failedCount,
            freedBytes = freedBytes,
            message = if (deletedCount > 0) {
                "Permanently deleted $deletedCount item(s) (${formatByteSize(freedBytes)} freed)."
            } else {
                "Deletion cancelled or failed."
            },
            failedIds = failedIds
        )
    }

    actual fun openExternally(item: MediaItem) {
        try {
            val uri = if (item.pathOrUri.startsWith("content://")) {
                Uri.parse(item.pathOrUri)
            } else {
                Uri.parse("file://${item.pathOrUri}")
            }
            val mime = if (item.type == MediaType.VIDEO) "video/*" else "image/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(intent)
        } catch (_: Throwable) {
        }
    }
}

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}
