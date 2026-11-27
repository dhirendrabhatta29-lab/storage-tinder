package com.storagetinder.app.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.storagetinder.app.model.DeleteResult
import com.storagetinder.app.model.FolderSource
import com.storagetinder.app.model.MediaItem

enum class HapticKind {
    THRESHOLD_TICK,
    SWIPE_KEEP,
    SWIPE_TRASH,
    UI_TAP,
    DESTRUCTIVE_CONFIRM
}

expect class PlatformMediaRepository {
    val supportsRootAccess: Boolean
    val defaultRememberFolders: Boolean
    fun isRememberFoldersEnabled(): Boolean
    fun setRememberFoldersEnabled(enabled: Boolean)
    fun loadSavedFolders(): List<FolderSource>
    fun saveFolders(folders: List<FolderSource>)
    suspend fun hasFullStorageAccess(): Boolean
    suspend fun requestFullStorageAccess(): Boolean
    suspend fun checkAndRequestRootAccess(): Boolean
    fun setRootModeEnabled(enabled: Boolean)
    suspend fun pickFolder(): FolderSource?
    suspend fun scanFolders(folders: List<FolderSource>): List<MediaItem>
    suspend fun scanAllDeviceMedia(): List<MediaItem>
    suspend fun permanentlyDelete(items: List<MediaItem>): DeleteResult
    fun openExternally(item: MediaItem)
}

@Composable
expect fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme?

@Composable
expect fun rememberPlatformHaptics(): (HapticKind) -> Unit

@Composable
expect fun PlatformVideoPlayer(
    pathOrUri: String,
    isPlaying: Boolean,
    isMuted: Boolean,
    onOpenExternally: () -> Unit,
    modifier: Modifier = Modifier
)
