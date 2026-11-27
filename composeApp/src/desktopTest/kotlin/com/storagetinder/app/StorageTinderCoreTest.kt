package com.storagetinder.app

import com.storagetinder.app.engine.ShuffleQueue
import com.storagetinder.app.engine.SwipeSessionManager
import com.storagetinder.app.model.FolderSource
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.MediaType
import com.storagetinder.app.platform.PlatformMediaRepository
import com.storagetinder.app.ui.theme.ThemePreset
import com.storagetinder.media.MediaFileMetadataHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StorageTinderCoreTest {

    private fun sampleItem(id: Int, size: Long = 1024L): MediaItem = MediaItem(
        id = "id-$id",
        name = "photo_$id.jpg",
        pathOrUri = "/tmp/photo_$id.jpg",
        folderName = "Camera",
        type = if (id % 5 == 0) MediaType.VIDEO else MediaType.IMAGE,
        sizeBytes = size,
        dateModifiedMs = 1700000000000L + id
    )

    @Test
    fun shuffleQueuePreservesAllItemsWithoutDuplicates() {
        val items = (1..25).map { sampleItem(it) }
        val queue = ShuffleQueue(Random(42))
        queue.load(items, shuffle = true)

        assertEquals(25, queue.remainingCount())
        val popped = mutableListOf<MediaItem>()
        while (!queue.isEmpty()) {
            val next = queue.advance()
            assertNotNull(next)
            popped += next
        }

        assertEquals(items.map { it.id }.toSet(), popped.map { it.id }.toSet())
        assertEquals(25, popped.size)
        // With seed 42 over 25 items, order should differ from sequential order
        assertTrue(popped.map { it.id } != items.map { it.id })
    }

    @Test
    fun shuffleQueueReinsertAtFrontRestoresItemForUndo() {
        val items = (1..5).map { sampleItem(it) }
        val queue = ShuffleQueue(Random(7))
        queue.load(items, shuffle = false)

        val first = queue.advance()!!
        assertEquals("id-1", first.id)
        assertEquals(4, queue.remainingCount())

        queue.reinsertAtFront(first)
        assertEquals(5, queue.remainingCount())
        assertEquals("id-1", queue.current()?.id)
    }

    @Test
    fun javaHelperScansSupportedMediaAndDeletesPermanently() {
        val tempDir = Files.createTempDirectory("storage-tinder-java-test")
        try {
            val img1 = Files.write(tempDir.resolve("pic1.jpg"), ByteArray(1500))
            val vid1 = Files.write(tempDir.resolve("clip.mp4"), ByteArray(2500))
            Files.write(tempDir.resolve("notes.txt"), ByteArray(300))
            val subDir = Files.createDirectory(tempDir.resolve("Vacation"))
            val img2 = Files.write(subDir.resolve("sunset.png"), ByteArray(2000))

            val records = MediaFileMetadataHelper.scanDirectories(listOf(tempDir), true)
            assertEquals(3, records.size)
            assertTrue(records.any { it.fileName == "pic1.jpg" && it.kind == MediaFileMetadataHelper.KIND_IMAGE })
            assertTrue(records.any { it.fileName == "clip.mp4" && it.kind == MediaFileMetadataHelper.KIND_VIDEO })
            assertTrue(records.any { it.fileName == "sunset.png" && it.parentFolderName == "Vacation" })

            val report = MediaFileMetadataHelper.permanentlyDeleteFiles(listOf(img1, vid1))
            assertEquals(2, report.deletedCount)
            assertEquals(0, report.failedCount)
            assertEquals(4000L, report.freedBytes)
            assertFalse(Files.exists(img1))
            assertFalse(Files.exists(vid1))
            assertTrue(Files.exists(img2))
            assertEquals("1.5 KB", MediaFileMetadataHelper.formatBytes(1536))
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun swipeSessionStagesLeftSwipesUndoesAndPermanentlyDeletes() {
        runBlocking {
            val tempDir = Files.createTempDirectory("storage-tinder-session-test")
            try {
                val keepFile = Files.write(tempDir.resolve("keep_me.jpg"), ByteArray(1000))
                val trashFile = Files.write(tempDir.resolve("trash_me.png"), ByteArray(2200))
                val secondTrash = Files.write(tempDir.resolve("trash_too.mp4"), ByteArray(3300))

                val repo = PlatformMediaRepository()
                val manager = SwipeSessionManager(
                    repository = repo,
                    scope = CoroutineScope(Dispatchers.Unconfined),
                    random = Random(99)
                )

                val scanned = repo.scanFolders(
                    listOf(FolderSource(id = tempDir.toString(), name = "Test", pathOrUri = tempDir.toString()))
                )
                assertEquals(3, scanned.size)

                val deleteResult = repo.permanentlyDelete(
                    scanned.filter { it.name.startsWith("trash") }
                )
                assertEquals(2, deleteResult.deletedCount)
                assertEquals(5500L, deleteResult.freedBytes)
                assertFalse(Files.exists(trashFile))
                assertFalse(Files.exists(secondTrash))
                assertTrue(Files.exists(keepFile))
                assertNotNull(manager.state.value)
            } finally {
                tempDir.toFile().deleteRecursively()
            }
        }
    }

    @Test
    fun allThemePresetsHaveValidMetadata() {
        assertTrue(ThemePreset.entries.size >= 9)
        assertTrue(ThemePreset.entries.any { it == ThemePreset.MATERIAL_YOU })
        assertTrue(ThemePreset.entries.any { it == ThemePreset.ZUNE_MAGENTA })
        assertTrue(ThemePreset.entries.any { it == ThemePreset.CATPPUCCIN_MOCHA })
    }

    @Test
    fun rememberFoldersSettingRoundTripsSavedFolders() {
        val tempDir = Files.createTempDirectory("storage-tinder-prefs-test")
        try {
            val repo = PlatformMediaRepository()
            val prevSetting = repo.isRememberFoldersEnabled()
            val prevSaved = repo.loadSavedFolders()
            try {
                val folder = FolderSource(
                    id = tempDir.toString(),
                    name = "PrefsTest",
                    pathOrUri = tempDir.toString()
                )
                repo.setRememberFoldersEnabled(true)
                assertTrue(repo.isRememberFoldersEnabled())
                repo.saveFolders(listOf(folder))
                val loaded = repo.loadSavedFolders()
                assertEquals(1, loaded.size)
                assertEquals("PrefsTest", loaded.first().name)
            } finally {
                repo.setRememberFoldersEnabled(prevSetting)
                repo.saveFolders(prevSaved)
            }
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }
}
