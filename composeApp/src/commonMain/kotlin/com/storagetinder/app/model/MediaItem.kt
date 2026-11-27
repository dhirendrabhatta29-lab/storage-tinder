package com.storagetinder.app.model

enum class MediaType {
    IMAGE,
    VIDEO
}

data class MediaItem(
    val id: String,
    val name: String,
    val pathOrUri: String,
    val folderName: String,
    val type: MediaType,
    val sizeBytes: Long,
    val dateModifiedMs: Long
)

data class FolderSource(
    val id: String,
    val name: String,
    val pathOrUri: String,
    val itemCount: Int = 0
)

data class DeleteResult(
    val deletedCount: Int,
    val failedCount: Int,
    val freedBytes: Long,
    val message: String,
    val failedIds: Set<String> = emptySet()
)

enum class AccessMode {
    SELECTED_FOLDERS,
    FULL_DEVICE
}

fun formatByteSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${((kb * 10).toLong() / 10.0)} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${((mb * 10).toLong() / 10.0)} MB"
    val gb = mb / 1024.0
    return "${((gb * 100).toLong() / 100.0)} GB"
}
