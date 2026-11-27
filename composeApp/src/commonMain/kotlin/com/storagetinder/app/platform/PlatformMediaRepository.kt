package com.storagetinder.app.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import com.storagetinder.app.model.DeleteResult
import com.storagetinder.app.model.FolderSource
import com.storagetinder.app.model.MediaItem

expect class PlatformMediaRepository {
    suspend fun hasFullStorageAccess(): Boolean
    suspend fun requestFullStorageAccess(): Boolean
    suspend fun pickFolder(): FolderSource?
    suspend fun scanFolders(folders: List<FolderSource>): List<MediaItem>
    suspend fun scanAllDeviceMedia(): List<MediaItem>
    suspend fun permanentlyDelete(items: List<MediaItem>): DeleteResult
    fun openExternally(item: MediaItem)
}

@Composable
expect fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme?
