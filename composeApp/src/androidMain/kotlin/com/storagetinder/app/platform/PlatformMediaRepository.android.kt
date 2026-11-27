package com.storagetinder.app.platform

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
import java.io.File
import java.nio.file.Paths

actual class PlatformMediaRepository(
    private val activity: ComponentActivity
) {
    actual val supportsRootAccess: Boolean = true
    actual val defaultRememberFolders: Boolean = true

    private val prefs by lazy {
        activity.getSharedPreferences("storage_tinder_prefs", Context.MODE_PRIVATE)
    }

    actual fun isRememberFoldersEnabled(): Boolean =
        prefs.getBoolean("remember_folders", defaultRememberFolders)

    actual fun setRememberFoldersEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("remember_folders", enabled).apply()
    }

    actual fun loadSavedFolders(): List<FolderSource> {
        val raw = prefs.getString("saved_folders", null) ?: return emptyList()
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
        prefs.edit().putString("saved_folders", encoded).apply()
    }

    @Volatile
    private var rootModeEnabled: Boolean = false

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

    actual suspend fun checkAndRequestRootAccess(): Boolean = withContext(Dispatchers.IO) {
        try {
            val proc = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            code == 0 && out.contains("uid=0")
        } catch (_: Throwable) {
            false
        }
    }

    actual fun setRootModeEnabled(enabled: Boolean) {
        rootModeEnabled = enabled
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
            if (!hasMediaPermissions() && !rootModeEnabled) {
                return@withContext emptyList()
            }
            val collected = mutableListOf<MediaItem>()
            if (hasMediaPermissions()) {
                collected += queryMediaStore(
                    collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    type = MediaType.IMAGE
                )
                collected += queryMediaStore(
                    collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    type = MediaType.VIDEO
                )
            }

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

            // Root-powered scan of Android/media (WhatsApp, Telegram, etc.) & protected folders
            if (rootModeEnabled) {
                collected += scanProtectedFoldersViaRoot(collected)
            }

            collected.distinctBy { it.id }
        }

    private fun scanProtectedFoldersViaRoot(existing: List<MediaItem>): List<MediaItem> {
        val extras = mutableListOf<MediaItem>()
        try {
            val cmd = "find /storage/emulated/0/Android/media -type f 2>/dev/null"
            val proc = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
            val lines = proc.inputStream.bufferedReader().readLines()
            proc.waitFor()
            val existingKeys = existing.map { "${it.name}:${it.sizeBytes}" }.toHashSet()

            for (rawPath in lines) {
                val path = rawPath.trim()
                if (path.isEmpty()) continue
                val nioPath = runCatching { Paths.get(path) }.getOrNull() ?: continue
                if (!MediaFileMetadataHelper.isSupportedMediaFile(nioPath)) continue
                val file = File(path)
                val name = file.name
                val size = if (file.exists()) file.length() else 0L
                val key = "$name:$size"
                if (key in existingKeys) continue
                existingKeys += key
                val kind = MediaFileMetadataHelper.detectMediaKind(nioPath)
                extras += MediaItem(
                    id = path,
                    name = name,
                    pathOrUri = path,
                    folderName = file.parentFile?.name ?: "Protected",
                    type = if (kind == MediaFileMetadataHelper.KIND_VIDEO) MediaType.VIDEO else MediaType.IMAGE,
                    sizeBytes = size,
                    dateModifiedMs = if (file.exists()) file.lastModified() else 0L
                )
            }
        } catch (_: Throwable) {
        }
        return extras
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

    private fun resolveFilePath(item: MediaItem): String? {
        if (!item.pathOrUri.startsWith("content://")) return item.pathOrUri
        return try {
            val uri = Uri.parse(item.pathOrUri)
            activity.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (col >= 0) cursor.getString(col) else null
                } else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    actual suspend fun permanentlyDelete(items: List<MediaItem>): DeleteResult {
        if (items.isEmpty()) {
            return DeleteResult(0, 0, 0L, "Nothing to delete.")
        }

        var deletedCount = 0
        var failedCount = 0
        var freedBytes = 0L
        val failedIds = mutableSetOf<String>()
        var remainingItems = items

        // If Root Mode is active, perform silent direct batch deletion via su
        if (rootModeEnabled) {
            val resolvedPairs = items.map { it to resolveFilePath(it) }
            val rootTargets = resolvedPairs.filter { it.second != null }
            val unresolved = resolvedPairs.filter { it.second == null }.map { it.first }

            if (rootTargets.isNotEmpty()) {
                val rootOutcome = withContext(Dispatchers.IO) {
                    var okCount = 0
                    var bytes = 0L
                    val failedRoot = mutableListOf<MediaItem>()
                    // Delete in chunks to stay well under shell ARG_MAX
                    rootTargets.chunked(25).forEach { chunk ->
                        val quoted = chunk.joinToString(" ") { pair ->
                            "'" + pair.second!!.replace("'", "'\\''") + "'"
                        }
                        val proc = ProcessBuilder("su", "-c", "rm -f $quoted").start()
                        val code = proc.waitFor()
                        if (code == 0) {
                            chunk.forEach { (item, path) ->
                                // Also clean MediaStore index if it was a content:// URI
                                if (item.pathOrUri.startsWith("content://")) {
                                    runCatching {
                                        activity.contentResolver.delete(Uri.parse(item.pathOrUri), null, null)
                                    }
                                }
                                if (!File(path!!).exists()) {
                                    okCount++
                                    bytes += item.sizeBytes
                                } else {
                                    failedRoot += item
                                }
                            }
                        } else {
                            failedRoot += chunk.map { it.first }
                        }
                    }
                    Triple(okCount, bytes, failedRoot)
                }
                deletedCount += rootOutcome.first
                freedBytes += rootOutcome.second
                remainingItems = unresolved + rootOutcome.third
            }
            if (remainingItems.isEmpty()) {
                return DeleteResult(
                    deletedCount = deletedCount,
                    failedCount = 0,
                    freedBytes = freedBytes,
                    message = "Root deleted $deletedCount item(s) silently (${formatByteSize(freedBytes)} freed)."
                )
            }
        }

        val fileItems = remainingItems.filter { !it.pathOrUri.startsWith("content://") }
        val contentItems = remainingItems.filter { it.pathOrUri.startsWith("content://") }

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

@Composable
actual fun rememberPlatformHaptics(): (HapticKind) -> Unit {
    val context = LocalContext.current
    val view = LocalView.current
    val vibrator = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    }

    return remember(vibrator, view) {
        { kind ->
            val didVibrate = try {
                if (vibrator != null && vibrator.hasVibrator()) {
                    val effect = buildTactileEffect(vibrator, kind)
                    vibrator.vibrate(effect)
                    true
                } else {
                    false
                }
            } catch (_: Throwable) {
                false
            }
            if (!didVibrate) {
                val constant = when (kind) {
                    HapticKind.THRESHOLD_TICK -> HapticFeedbackConstants.CLOCK_TICK
                    HapticKind.SWIPE_KEEP -> HapticFeedbackConstants.CONTEXT_CLICK
                    HapticKind.SWIPE_TRASH -> HapticFeedbackConstants.LONG_PRESS
                }
                view.performHapticFeedback(constant)
            }
        }
    }
}

private fun buildTactileEffect(vibrator: Vibrator, kind: HapticKind): VibrationEffect {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        vibrator.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
            VibrationEffect.Composition.PRIMITIVE_TICK,
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_THUD
        )
    ) {
        val builder = VibrationEffect.startComposition()
        when (kind) {
            HapticKind.THRESHOLD_TICK -> {
                builder.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.60f)
            }
            HapticKind.SWIPE_KEEP -> {
                builder
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 26)
            }
            HapticKind.SWIPE_TRASH -> {
                builder
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.78f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 22)
            }
        }
        return builder.compose()
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        vibrator.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_TICK,
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
        )
    ) {
        val builder = VibrationEffect.startComposition()
        when (kind) {
            HapticKind.THRESHOLD_TICK -> {
                builder.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.50f)
            }
            HapticKind.SWIPE_KEEP -> {
                builder
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 26)
            }
            HapticKind.SWIPE_TRASH -> {
                builder
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.80f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 1.0f, 20)
            }
        }
        return builder.compose()
    }

    // Amplitude-tuned waveform fallback (API 26+)
    return when (kind) {
        HapticKind.THRESHOLD_TICK ->
            VibrationEffect.createWaveform(longArrayOf(0, 12), intArrayOf(0, 95), -1)
        HapticKind.SWIPE_KEEP ->
            VibrationEffect.createWaveform(longArrayOf(0, 14, 24, 20), intArrayOf(0, 130, 0, 235), -1)
        HapticKind.SWIPE_TRASH ->
            VibrationEffect.createWaveform(longArrayOf(0, 22, 18, 38), intArrayOf(0, 175, 0, 255), -1)
    }
}
