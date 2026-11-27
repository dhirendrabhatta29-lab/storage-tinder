package com.storagetinder.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.storagetinder.app.engine.SessionUiState
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.MediaType
import com.storagetinder.app.model.formatByteSize
import com.storagetinder.app.platform.HapticKind
import com.storagetinder.app.ui.components.LiquidGlassPanel
import com.storagetinder.app.ui.components.SwipeCardDeck
import com.storagetinder.app.ui.theme.LocalExtendedColors

@Composable
fun SwipeScreen(
    state: SessionUiState,
    onHaptic: (HapticKind) -> Unit,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    onOpenExternally: (MediaItem) -> Unit,
    onGoToSources: () -> Unit,
    onGoToBin: () -> Unit,
    onReshuffle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current
    val platformContext = LocalPlatformContext.current
    val currentItem = state.currentItem

    // Pre-decode upcoming images into Coil RAM cache so next cards appear with zero lag
    LaunchedEffect(state.prefetchQueue) {
        val loader = SingletonImageLoader.get(platformContext)
        state.prefetchQueue
            .drop(1)
            .take(5)
            .filter { it.type == MediaType.IMAGE }
            .forEach { upcoming ->
                val request = ImageRequest.Builder(platformContext)
                    .data(upcoming.pathOrUri)
                    .size(1200, 1600)
                    .memoryCacheKey(upcoming.id)
                    .build()
                loader.enqueue(request)
            }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Blurred ambient backdrop masking everything behind the single active card
        if (currentItem != null && currentItem.type == MediaType.IMAGE) {
            AsyncImage(
                model = ImageRequest.Builder(platformContext)
                    .data(currentItem.pathOrUri)
                    .size(480, 640)
                    .memoryCacheKey("${currentItem.id}_bg")
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(42.dp)
                    .alpha(0.38f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.56f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.totalInSession > 0) {
                val progress = state.reviewedCount.toFloat() / state.totalInSession.coerceAtLeast(1)
                LiquidGlassPanel(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${state.reviewedCount} / ${state.totalInSession} REVIEWED · SHUFFLED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "BIN: ${state.stagingBin.size} (${formatByteSize(state.stagedBytes)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.stagingBin.isNotEmpty()) {
                                    extended.trashAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    state.isLoading -> {
                        LiquidGlassPanel(shape = MaterialTheme.shapes.medium) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "SHUFFLING MEDIA QUEUE...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    currentItem != null -> {
                        SwipeCardDeck(
                            currentItem = currentItem,
                            hapticsEnabled = state.hapticsEnabled,
                            autoPlayVideos = state.autoPlayVideos,
                            muteVideosByDefault = state.muteVideosByDefault,
                            onHaptic = onHaptic,
                            onSwipeLeft = onSwipeLeft,
                            onSwipeRight = onSwipeRight,
                            onOpenExternally = onOpenExternally,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 10.dp)
                        )
                    }

                    state.totalInSession > 0 -> {
                        SessionCompleteTile(
                            keptCount = state.keptCount,
                            binCount = state.stagingBin.size,
                            stagedBytes = state.stagedBytes,
                            onGoToBin = onGoToBin,
                            onGoToSources = onGoToSources
                        )
                    }

                    else -> {
                        EmptyQueueTile(
                            onGoToSources = onGoToSources,
                            onReshuffle = onReshuffle
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionCompleteTile(
    keptCount: Int,
    binCount: Int,
    stagedBytes: Long,
    onGoToBin: () -> Unit,
    onGoToSources: () -> Unit
) {
    val extended = LocalExtendedColors.current
    LiquidGlassPanel(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        accentBorder = MaterialTheme.colorScheme.primary
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "SESSION COMPLETE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "all caught up",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Kept $keptCount item(s). Staged $binCount item(s) (${formatByteSize(stagedBytes)}) in the temporary recycle bin.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (binCount > 0) {
                    Button(
                        onClick = onGoToBin,
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extended.trashAccent,
                            contentColor = Color.White
                        )
                    ) {
                        Text("REVIEW BIN ($binCount)", style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedButton(
                    onClick = onGoToSources,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("PICK FOLDERS", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun EmptyQueueTile(
    onGoToSources: () -> Unit,
    onReshuffle: () -> Unit
) {
    LiquidGlassPanel(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "NO MEDIA LOADED",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "choose your folders",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Add specific folders or grant full file access so Storage Tinder can shuffle images and videos from across your device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onGoToSources,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("OPEN SOURCES", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = onReshuffle,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text("RESHUFFLE", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
