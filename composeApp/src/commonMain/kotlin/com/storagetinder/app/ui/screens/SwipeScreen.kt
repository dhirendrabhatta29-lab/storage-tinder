package com.storagetinder.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.storagetinder.app.engine.SessionUiState
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.formatByteSize
import com.storagetinder.app.ui.components.SwipeCardDeck
import com.storagetinder.app.ui.theme.LocalExtendedColors

@Composable
fun SwipeScreen(
    state: SessionUiState,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    onOpenExternally: (MediaItem) -> Unit,
    onGoToSources: () -> Unit,
    onGoToBin: () -> Unit,
    onReshuffle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Session telemetry strip
        if (state.totalInSession > 0) {
            val progress = state.reviewedCount.toFloat() / state.totalInSession.coerceAtLeast(1)
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
            ) {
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
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
            Spacer(Modifier.height(14.dp))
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
                    Column(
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

                state.currentDeck.isNotEmpty() -> {
                    SwipeCardDeck(
                        deck = state.currentDeck,
                        onSwipeLeft = onSwipeLeft,
                        onSwipeRight = onSwipeRight,
                        onOpenExternally = onOpenExternally,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 12.dp)
                    )
                }

                state.totalInSession > 0 -> {
                    // End-of-session Metro summary tile
                    SessionCompleteTile(
                        keptCount = state.keptCount,
                        binCount = state.stagingBin.size,
                        stagedBytes = state.stagedBytes,
                        onGoToBin = onGoToBin,
                        onGoToSources = onGoToSources
                    )
                }

                else -> {
                    // Initial empty state
                    EmptyQueueTile(
                        onGoToSources = onGoToSources,
                        onReshuffle = onReshuffle
                    )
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
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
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
                            contentColor = MaterialTheme.colorScheme.onPrimary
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
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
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
