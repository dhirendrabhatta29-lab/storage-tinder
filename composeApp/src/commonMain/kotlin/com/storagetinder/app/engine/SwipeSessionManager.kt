package com.storagetinder.app.engine

import com.storagetinder.app.model.AccessMode
import com.storagetinder.app.model.FolderSource
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.formatByteSize
import com.storagetinder.app.platform.PlatformMediaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class SwipeDirection {
    LEFT_TRASH,
    RIGHT_KEEP
}

private data class SwipeRecord(
    val item: MediaItem,
    val direction: SwipeDirection
)

data class SessionUiState(
    val currentDeck: List<MediaItem> = emptyList(),
    val prefetchQueue: List<MediaItem> = emptyList(),
    val stagingBin: List<MediaItem> = emptyList(),
    val keptCount: Int = 0,
    val remainingCount: Int = 0,
    val totalInSession: Int = 0,
    val canUndo: Boolean = false,
    val isLoading: Boolean = false,
    val isDeleting: Boolean = false,
    val accessMode: AccessMode = AccessMode.SELECTED_FOLDERS,
    val hasFullAccess: Boolean = false,
    val selectedFolders: List<FolderSource> = emptyList(),
    val supportsRootAccess: Boolean = false,
    val rootModeEnabled: Boolean = false,
    val rootAccessGranted: Boolean = false,
    val rememberFolders: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val autoPlayVideos: Boolean = true,
    val muteVideosByDefault: Boolean = false,
    val lastStatusMessage: String? = null
) {
    val stagedBytes: Long get() = stagingBin.sumOf { it.sizeBytes }
    val reviewedCount: Int get() = (totalInSession - remainingCount).coerceAtLeast(0)
    val currentItem: MediaItem? get() = currentDeck.firstOrNull()
}

class SwipeSessionManager(
    private val repository: PlatformMediaRepository,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main),
    random: Random = Random.Default
) {
    private val queue = ShuffleQueue(random)
    private val undoStack = ArrayDeque<SwipeRecord>()
    private var hasInitialized = false

    private val _state = MutableStateFlow(
        SessionUiState(
            supportsRootAccess = repository.supportsRootAccess,
            rememberFolders = repository.isRememberFoldersEnabled()
        )
    )
    val state: StateFlow<SessionUiState> = _state.asStateFlow()

    fun initializeSession() {
        refreshAccessState()
        if (hasInitialized) return
        hasInitialized = true
        val remember = repository.isRememberFoldersEnabled()
        _state.update { it.copy(rememberFolders = remember) }
        if (remember) {
            val saved = repository.loadSavedFolders()
            if (saved.isNotEmpty()) {
                _state.update {
                    it.copy(
                        selectedFolders = saved,
                        accessMode = AccessMode.SELECTED_FOLDERS
                    )
                }
                loadFromSelectedFolders()
            }
        }
    }

    fun toggleRememberFolders(enabled: Boolean) {
        repository.setRememberFoldersEnabled(enabled)
        if (enabled) {
            repository.saveFolders(_state.value.selectedFolders)
        } else {
            repository.saveFolders(emptyList())
        }
        _state.update {
            it.copy(
                rememberFolders = enabled,
                lastStatusMessage = if (enabled) {
                    "Attached folders will stay saved across restarts."
                } else {
                    "Cleared saved folders. Folders will reset on next launch."
                }
            )
        }
    }

    fun refreshAccessState() {
        scope.launch {
            val granted = repository.hasFullStorageAccess()
            _state.update {
                it.copy(
                    hasFullAccess = granted,
                    supportsRootAccess = repository.supportsRootAccess
                )
            }
        }
    }

    fun toggleRootMode(enabled: Boolean) {
        if (!repository.supportsRootAccess) return
        if (!enabled) {
            repository.setRootModeEnabled(false)
            _state.update {
                it.copy(
                    rootModeEnabled = false,
                    lastStatusMessage = "Root mode disabled. Using standard Android storage APIs."
                )
            }
            return
        }
        scope.launch {
            val granted = repository.checkAndRequestRootAccess()
            repository.setRootModeEnabled(granted)
            _state.update {
                it.copy(
                    rootAccessGranted = granted,
                    rootModeEnabled = granted,
                    lastStatusMessage = if (granted) {
                        "Root access granted (uid=0). Silent batch delete & hidden folder scanning enabled."
                    } else {
                        "Root access denied or su binary not available on this device."
                    }
                )
            }
        }
    }

    fun toggleHaptics(enabled: Boolean) {
        _state.update { it.copy(hapticsEnabled = enabled) }
    }

    fun toggleAutoPlayVideos(enabled: Boolean) {
        _state.update { it.copy(autoPlayVideos = enabled) }
    }

    fun toggleMuteVideosByDefault(enabled: Boolean) {
        _state.update { it.copy(muteVideosByDefault = enabled) }
    }

    fun requestFullAccessAndScan() {
        scope.launch {
            _state.update { it.copy(isLoading = true, lastStatusMessage = null) }
            val granted = repository.requestFullStorageAccess()
            if (!granted) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        hasFullAccess = false,
                        lastStatusMessage = "Full file access permission was not granted yet."
                    )
                }
                return@launch
            }
            val items = repository.scanAllDeviceMedia()
            startShuffledSession(
                items = items,
                mode = AccessMode.FULL_DEVICE,
                hasFullAccess = true,
                statusMessage = if (items.isEmpty()) {
                    "No images or videos found across accessible storage."
                } else {
                    "Shuffled ${items.size} media items from full storage."
                }
            )
        }
    }

    fun pickAndAddFolder() {
        scope.launch {
            val picked = repository.pickFolder() ?: return@launch
            val currentFolders = _state.value.selectedFolders
            if (currentFolders.any { it.pathOrUri == picked.pathOrUri }) {
                _state.update { it.copy(lastStatusMessage = "Folder '${picked.name}' is already added.") }
                return@launch
            }
            val updated = currentFolders + picked
            if (_state.value.rememberFolders) {
                repository.saveFolders(updated)
            }
            _state.update {
                it.copy(
                    selectedFolders = updated,
                    accessMode = AccessMode.SELECTED_FOLDERS,
                    lastStatusMessage = "Added folder '${picked.name}'."
                )
            }
            loadFromSelectedFolders()
        }
    }

    fun removeFolder(folder: FolderSource) {
        val updated = _state.value.selectedFolders.filterNot { it.id == folder.id }
        if (_state.value.rememberFolders) {
            repository.saveFolders(updated)
        }
        _state.update {
            it.copy(
                selectedFolders = updated,
                lastStatusMessage = "Removed '${folder.name}'."
            )
        }
        if (updated.isEmpty()) {
            queue.load(emptyList())
            undoStack.clear()
            _state.update {
                it.copy(
                    currentDeck = emptyList(),
                    prefetchQueue = emptyList(),
                    remainingCount = 0,
                    totalInSession = 0,
                    keptCount = 0,
                    canUndo = false
                )
            }
        } else {
            loadFromSelectedFolders()
        }
    }

    fun loadFromSelectedFolders() {
        val folders = _state.value.selectedFolders
        if (folders.isEmpty()) {
            _state.update {
                it.copy(lastStatusMessage = "Pick at least one folder or enable Full Device Access.")
            }
            return
        }
        scope.launch {
            _state.update { it.copy(isLoading = true, lastStatusMessage = null) }
            val items = repository.scanFolders(folders)
            startShuffledSession(
                items = items,
                mode = AccessMode.SELECTED_FOLDERS,
                hasFullAccess = repository.hasFullStorageAccess(),
                statusMessage = if (items.isEmpty()) {
                    "No images or videos found in the selected folders."
                } else {
                    "Shuffled ${items.size} items from ${folders.size} folder(s)."
                }
            )
        }
    }

    fun loadFullDeviceMedia() {
        scope.launch {
            _state.update { it.copy(isLoading = true, lastStatusMessage = null) }
            val hasAccess = repository.hasFullStorageAccess()
            val items = repository.scanAllDeviceMedia()
            startShuffledSession(
                items = items,
                mode = AccessMode.FULL_DEVICE,
                hasFullAccess = hasAccess,
                statusMessage = if (items.isEmpty()) {
                    "No images or videos found."
                } else {
                    "Shuffled ${items.size} media items across device."
                }
            )
        }
    }

    fun loadPreviewSession(
        folders: List<FolderSource>,
        items: List<MediaItem>,
        shuffle: Boolean = false
    ) {
        queue.load(items, shuffle = shuffle)
        undoStack.clear()
        _state.update {
            it.copy(
                selectedFolders = folders,
                currentDeck = queue.peekNext(1),
                prefetchQueue = queue.peekNext(6),
                stagingBin = emptyList(),
                keptCount = 0,
                remainingCount = queue.remainingCount(),
                totalInSession = items.size,
                canUndo = false,
                isLoading = false,
                accessMode = AccessMode.SELECTED_FOLDERS,
                hasFullAccess = true,
                lastStatusMessage = null
            )
        }
    }

    private fun startShuffledSession(
        items: List<MediaItem>,
        mode: AccessMode,
        hasFullAccess: Boolean,
        statusMessage: String
    ) {
        val stagedIds = _state.value.stagingBin.map { it.id }.toSet()
        val activeItems = items.filterNot { it.id in stagedIds }
        queue.load(activeItems, shuffle = true)
        undoStack.clear()
        _state.update {
            it.copy(
                currentDeck = queue.peekNext(1),
                prefetchQueue = queue.peekNext(6),
                keptCount = 0,
                remainingCount = queue.remainingCount(),
                totalInSession = activeItems.size,
                canUndo = false,
                isLoading = false,
                accessMode = mode,
                hasFullAccess = hasFullAccess,
                lastStatusMessage = statusMessage
            )
        }
    }

    fun swipeRight() {
        val top = queue.advance() ?: return
        undoStack.addLast(SwipeRecord(top, SwipeDirection.RIGHT_KEEP))
        _state.update {
            it.copy(
                currentDeck = queue.peekNext(1),
                prefetchQueue = queue.peekNext(6),
                keptCount = it.keptCount + 1,
                remainingCount = queue.remainingCount(),
                canUndo = undoStack.isNotEmpty(),
                lastStatusMessage = null
            )
        }
    }

    fun swipeLeft() {
        val top = queue.advance() ?: return
        undoStack.addLast(SwipeRecord(top, SwipeDirection.LEFT_TRASH))
        _state.update {
            it.copy(
                currentDeck = queue.peekNext(1),
                prefetchQueue = queue.peekNext(6),
                stagingBin = it.stagingBin + top,
                remainingCount = queue.remainingCount(),
                canUndo = undoStack.isNotEmpty(),
                lastStatusMessage = null
            )
        }
    }

    fun undoLastSwipe() {
        if (undoStack.isEmpty()) return
        val last = undoStack.removeLast()
        queue.reinsertAtFront(last.item)
        _state.update { current ->
            val updatedBin = if (last.direction == SwipeDirection.LEFT_TRASH) {
                current.stagingBin.filterNot { it.id == last.item.id }
            } else {
                current.stagingBin
            }
            val updatedKept = if (last.direction == SwipeDirection.RIGHT_KEEP) {
                (current.keptCount - 1).coerceAtLeast(0)
            } else {
                current.keptCount
            }
            current.copy(
                currentDeck = queue.peekNext(1),
                prefetchQueue = queue.peekNext(6),
                stagingBin = updatedBin,
                keptCount = updatedKept,
                remainingCount = queue.remainingCount(),
                canUndo = undoStack.isNotEmpty(),
                lastStatusMessage = "Restored '${last.item.name}' to deck."
            )
        }
    }

    fun restoreFromBin(item: MediaItem) {
        val wasInBin = _state.value.stagingBin.any { it.id == item.id }
        if (!wasInBin) return
        queue.reinsertAtFront(item)
        _state.update {
            it.copy(
                currentDeck = queue.peekNext(1),
                prefetchQueue = queue.peekNext(6),
                stagingBin = it.stagingBin.filterNot { binned -> binned.id == item.id },
                remainingCount = queue.remainingCount(),
                lastStatusMessage = "Restored '${item.name}' back to deck."
            )
        }
    }

    fun restoreAllFromBin() {
        val binItems = _state.value.stagingBin
        if (binItems.isEmpty()) return
        queue.reinsertManyAndShuffle(binItems)
        _state.update {
            it.copy(
                currentDeck = queue.peekNext(1),
                prefetchQueue = queue.peekNext(6),
                stagingBin = emptyList(),
                remainingCount = queue.remainingCount(),
                lastStatusMessage = "Restored ${binItems.size} item(s) and reshuffled."
            )
        }
    }

    fun reshuffleDeck() {
        if (queue.remainingCount() <= 1) return
        queue.reshuffleRemaining()
        _state.update {
            it.copy(
                currentDeck = queue.peekNext(1),
                prefetchQueue = queue.peekNext(6),
                lastStatusMessage = "Reshuffled ${queue.remainingCount()} remaining items."
            )
        }
    }

    fun emptyBinPermanently() {
        val targets = _state.value.stagingBin
        if (targets.isEmpty() || _state.value.isDeleting) return
        scope.launch {
            _state.update { it.copy(isDeleting = true, lastStatusMessage = null) }
            val result = repository.permanentlyDelete(targets)
            val remainingFailed = targets.filter { it.id in result.failedIds }
            _state.update {
                it.copy(
                    stagingBin = remainingFailed,
                    isDeleting = false,
                    lastStatusMessage = if (result.deletedCount > 0) {
                        "Permanently deleted ${result.deletedCount} item(s) (${formatByteSize(result.freedBytes)} freed)."
                    } else {
                        result.message
                    }
                )
            }
        }
    }

    fun openExternally(item: MediaItem) {
        repository.openExternally(item)
    }

    fun clearStatusMessage() {
        _state.update { it.copy(lastStatusMessage = null) }
    }
}
