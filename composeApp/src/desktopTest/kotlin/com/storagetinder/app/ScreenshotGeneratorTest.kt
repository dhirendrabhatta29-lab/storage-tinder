package com.storagetinder.app

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.storagetinder.app.engine.SwipeSessionManager
import com.storagetinder.app.model.FolderSource
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.MediaType
import com.storagetinder.app.platform.PlatformMediaRepository
import com.storagetinder.app.ui.MetroPivot
import com.storagetinder.app.ui.StorageTinderApp
import com.storagetinder.app.ui.theme.ThemePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

class ScreenshotGeneratorTest {

    @Test
    fun generateDocumentationScreenshots() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").exists() }
            ?: error("Could not locate repository root")
        val outDir = File(repoRoot, "docs/screenshots").apply { mkdirs() }

        val tempDir = Files.createTempDirectory("storage-tinder-shots").toFile()
        try {
            val sampleSpecs = listOf(
                Triple("neon_tokyo_alley.png", Color(0xEC, 0x00, 0x8C), Color(0x14, 0x18, 0x52)),
                Triple("sunset_over_lake.png", Color(0xF1, 0x5A, 0x24), Color(0x28, 0x18, 0x3B)),
                Triple("mountain_ridge_raw.png", Color(0x00, 0xAB, 0xA9), Color(0x10, 0x25, 0x42)),
                Triple("coffee_desk_setup.png", Color(0xCB, 0xA6, 0xF7), Color(0x1E, 0x1E, 0x2E)),
                Triple("blurry_pocket_shot.png", Color(0x6B, 0x5B, 0x53), Color(0x22, 0x22, 0x22)),
                Triple("duplicate_receipt.png", Color(0x88, 0xC0, 0xD0), Color(0x2E, 0x34, 0x40))
            )

            val mediaItems = sampleSpecs.mapIndexed { idx, (name, c1, c2) ->
                val imgFile = File(tempDir, name)
                createArtworkPng(imgFile, name.substringBeforeLast('.').replace('_', ' ').uppercase(), c1, c2, idx)
                MediaItem(
                    id = imgFile.absolutePath,
                    name = name,
                    pathOrUri = imgFile.absolutePath,
                    folderName = if (idx < 3) "Camera" else "Downloads",
                    type = MediaType.IMAGE,
                    sizeBytes = (1_450_000L + idx * 780_000L),
                    dateModifiedMs = 1730000000000L + idx * 1000L
                )
            } + MediaItem(
                id = File(tempDir, "city_hyperlapse.mp4").absolutePath,
                name = "city_hyperlapse.mp4",
                pathOrUri = File(tempDir, "city_hyperlapse.mp4").absolutePath,
                folderName = "Camera",
                type = MediaType.VIDEO,
                sizeBytes = 24_800_000L,
                dateModifiedMs = 1730000090000L
            )

            val folders = listOf(
                FolderSource("f1", "Camera", File(tempDir, "Camera").absolutePath, 142),
                FolderSource("f2", "Downloads", File(tempDir, "Downloads").absolutePath, 58),
                FolderSource("f3", "Screenshots", File(tempDir, "Screenshots").absolutePath, 34)
            )

            // 1. Swipe deck in Zune Magenta
            val mgr1 = SwipeSessionManager(PlatformMediaRepository(), CoroutineScope(Dispatchers.Default))
            mgr1.loadPreviewSession(folders, mediaItems, shuffle = false)
            mgr1.swipeRight()
            mgr1.swipeLeft()
            renderSceneToPng(File(outDir, "01-swipe-deck-zune.png")) {
                StorageTinderApp(
                    sessionManager = mgr1,
                    initialPivot = MetroPivot.SWIPE,
                    initialThemePreset = ThemePreset.ZUNE_MAGENTA
                )
            }

            // 2. Sources pivot in Metro Cobalt
            val mgr2 = SwipeSessionManager(PlatformMediaRepository(), CoroutineScope(Dispatchers.Default))
            mgr2.loadPreviewSession(folders, mediaItems, shuffle = false)
            renderSceneToPng(File(outDir, "02-sources-metro-cobalt.png")) {
                StorageTinderApp(
                    sessionManager = mgr2,
                    initialPivot = MetroPivot.SOURCES,
                    initialThemePreset = ThemePreset.METRO_COBALT
                )
            }

            // 3. Staging Recycle Bin in Catppuccin Mocha
            val mgr3 = SwipeSessionManager(PlatformMediaRepository(), CoroutineScope(Dispatchers.Default))
            mgr3.loadPreviewSession(folders, mediaItems, shuffle = false)
            mgr3.swipeLeft()
            mgr3.swipeLeft()
            mgr3.swipeLeft()
            renderSceneToPng(File(outDir, "03-staging-bin-catppuccin.png")) {
                StorageTinderApp(
                    sessionManager = mgr3,
                    initialPivot = MetroPivot.BIN,
                    initialThemePreset = ThemePreset.CATPPUCCIN_MOCHA
                )
            }

            // 4. Themes gallery
            val mgr4 = SwipeSessionManager(PlatformMediaRepository(), CoroutineScope(Dispatchers.Default))
            mgr4.loadPreviewSession(folders, mediaItems, shuffle = false)
            renderSceneToPng(File(outDir, "04-themes-gallery.png")) {
                StorageTinderApp(
                    sessionManager = mgr4,
                    initialPivot = MetroPivot.THEMES,
                    initialThemePreset = ThemePreset.MATERIAL_YOU
                )
            }

            // 5. Swipe deck in Nord Linux Rice
            val mgr5 = SwipeSessionManager(PlatformMediaRepository(), CoroutineScope(Dispatchers.Default))
            mgr5.loadPreviewSession(folders, mediaItems.drop(1), shuffle = false)
            mgr5.swipeRight()
            renderSceneToPng(File(outDir, "05-swipe-deck-nord.png")) {
                StorageTinderApp(
                    sessionManager = mgr5,
                    initialPivot = MetroPivot.SWIPE,
                    initialThemePreset = ThemePreset.NORD
                )
            }

            val expected = listOf(
                "01-swipe-deck-zune.png",
                "02-sources-metro-cobalt.png",
                "03-staging-bin-catppuccin.png",
                "04-themes-gallery.png",
                "05-swipe-deck-nord.png"
            )
            expected.forEach { fileName ->
                val f = File(outDir, fileName)
                assertTrue(f.exists() && f.length() > 15_000L, "Missing or empty screenshot: ${f.absolutePath}")
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun renderSceneToPng(
        outputFile: File,
        content: @androidx.compose.runtime.Composable () -> Unit
    ) {
        val scene = ImageComposeScene(
            width = 1080,
            height = 760,
            density = Density(1f),
            content = content
        )
        try {
            var nano = 0L
            // Pump multiple frames so Coil 3 finishes decoding local PNGs on IO threads
            repeat(18) {
                scene.render(nano)
                Thread.sleep(60)
                nano += 60_000_000L
            }
            val image = scene.render(nano)
            val data = image.encodeToData(EncodedImageFormat.PNG)
                ?: error("Failed to encode PNG for ${outputFile.name}")
            outputFile.writeBytes(data.bytes)
        } finally {
            scene.close()
        }
    }

    private fun createArtworkPng(
        target: File,
        label: String,
        primary: Color,
        secondary: Color,
        seed: Int
    ) {
        val w = 900
        val h = 1100
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

        g.paint = GradientPaint(0f, 0f, primary, w.toFloat(), h.toFloat(), secondary)
        g.fillRect(0, 0, w, h)

        // Geometric horizon & sun/orb for photographic depth
        g.color = Color(255, 255, 255, 42)
        g.fillOval(140 + (seed * 45) % 240, 150, 420, 420)
        g.color = Color(255, 255, 255, 28)
        g.fillPolygon(
            intArrayOf(0, 320, 620, w, w, 0),
            intArrayOf(780, 520, 660, 480, h, h),
            6
        )
        g.color = Color(0, 0, 0, 75)
        g.fillPolygon(
            intArrayOf(0, 260, 560, w, w, 0),
            intArrayOf(860, 640, 760, 620, h, h),
            6
        )

        g.color = Color(255, 255, 255, 210)
        g.font = Font("SansSerif", Font.BOLD, 34)
        g.drawString(label, 54, 110)

        g.dispose()
        ImageIO.write(img, "png", target)
    }
}
