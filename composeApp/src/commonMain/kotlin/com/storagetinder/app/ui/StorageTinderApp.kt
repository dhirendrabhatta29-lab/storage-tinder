package com.storagetinder.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.storagetinder.app.engine.SwipeSessionManager
import com.storagetinder.app.ui.screens.SourcesScreen
import com.storagetinder.app.ui.screens.StagingBinScreen
import com.storagetinder.app.ui.screens.SwipeScreen
import com.storagetinder.app.ui.screens.ThemesScreen
import com.storagetinder.app.ui.theme.LocalExtendedColors
import com.storagetinder.app.ui.theme.StorageTinderTheme
import com.storagetinder.app.ui.theme.ThemePreset

enum class MetroPivot {
    SWIPE,
    SOURCES,
    BIN,
    THEMES
}

@Composable
fun StorageTinderApp(
    sessionManager: SwipeSessionManager,
    initialPivot: MetroPivot = MetroPivot.SWIPE,
    initialThemePreset: ThemePreset = ThemePreset.ZUNE_MAGENTA,
    initialDarkTheme: Boolean = true
) {
    val state by sessionManager.state.collectAsState()
    var activePivot by remember { mutableStateOf(initialPivot) }
    var themePreset by remember { mutableStateOf(initialThemePreset) }
    var darkTheme by remember { mutableStateOf(initialDarkTheme) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        sessionManager.refreshAccessState()
    }

    LaunchedEffect(state.lastStatusMessage) {
        val msg = state.lastStatusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            sessionManager.clearStatusMessage()
        }
    }

    StorageTinderTheme(preset = themePreset, darkTheme = darkTheme) {
        val extended = LocalExtendedColors.current

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                MetroPivotHeader(
                    activePivot = activePivot,
                    binCount = state.stagingBin.size,
                    eyebrowColor = extended.eyebrowColor,
                    onSelectPivot = { activePivot = it },
                    modifier = Modifier.statusBarsPadding()
                )
            },
            bottomBar = {
                MetroApplicationBar(
                    activePivot = activePivot,
                    canSwipe = state.currentDeck.isNotEmpty(),
                    canUndo = state.canUndo,
                    canReshuffle = state.remainingCount > 1,
                    binCount = state.stagingBin.size,
                    keepColor = extended.keepAccent,
                    trashColor = extended.trashAccent,
                    onUndo = { sessionManager.undoLastSwipe() },
                    onTrash = { sessionManager.swipeLeft() },
                    onReshuffle = { sessionManager.reshuffleDeck() },
                    onKeep = { sessionManager.swipeRight() },
                    onOpenBin = { activePivot = MetroPivot.BIN },
                    modifier = Modifier.navigationBarsPadding()
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Crossfade(targetState = activePivot, label = "metro-pivot") { pivot ->
                    when (pivot) {
                        MetroPivot.SWIPE -> SwipeScreen(
                            state = state,
                            onSwipeLeft = { sessionManager.swipeLeft() },
                            onSwipeRight = { sessionManager.swipeRight() },
                            onOpenExternally = { sessionManager.openExternally(it) },
                            onGoToSources = { activePivot = MetroPivot.SOURCES },
                            onGoToBin = { activePivot = MetroPivot.BIN },
                            onReshuffle = { sessionManager.reshuffleDeck() }
                        )

                        MetroPivot.SOURCES -> SourcesScreen(
                            state = state,
                            onRequestFullAccess = {
                                sessionManager.requestFullAccessAndScan()
                                activePivot = MetroPivot.SWIPE
                            },
                            onPickFolder = { sessionManager.pickAndAddFolder() },
                            onRemoveFolder = { sessionManager.removeFolder(it) },
                            onStartSelectedSession = {
                                sessionManager.loadFromSelectedFolders()
                                activePivot = MetroPivot.SWIPE
                            }
                        )

                        MetroPivot.BIN -> StagingBinScreen(
                            state = state,
                            onRestoreItem = { sessionManager.restoreFromBin(it) },
                            onRestoreAll = { sessionManager.restoreAllFromBin() },
                            onDeletePermanently = { sessionManager.emptyBinPermanently() }
                        )

                        MetroPivot.THEMES -> ThemesScreen(
                            selectedPreset = themePreset,
                            darkTheme = darkTheme,
                            onSelectPreset = { themePreset = it },
                            onToggleDarkTheme = { darkTheme = it }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetroPivotHeader(
    activePivot: MetroPivot,
    binCount: Int,
    eyebrowColor: Color,
    onSelectPivot: (MetroPivot) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp)
    ) {
        Text(
            text = "STORAGE TINDER // ZUNE METRO",
            style = MaterialTheme.typography.labelSmall,
            color = eyebrowColor
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            PivotItem(
                label = "swipe",
                selected = activePivot == MetroPivot.SWIPE,
                onClick = { onSelectPivot(MetroPivot.SWIPE) }
            )
            PivotItem(
                label = "sources",
                selected = activePivot == MetroPivot.SOURCES,
                onClick = { onSelectPivot(MetroPivot.SOURCES) }
            )
            PivotItem(
                label = if (binCount > 0) "bin ($binCount)" else "bin",
                selected = activePivot == MetroPivot.BIN,
                onClick = { onSelectPivot(MetroPivot.BIN) }
            )
            PivotItem(
                label = "themes",
                selected = activePivot == MetroPivot.THEMES,
                onClick = { onSelectPivot(MetroPivot.THEMES) }
            )
        }
    }
}

@Composable
private fun PivotItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .alpha(if (selected) 1f else 0.36f)
    ) {
        Text(
            text = label,
            fontSize = 34.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = (-1.0).sp,
            color = MaterialTheme.colorScheme.onBackground
        )
        Box(
            modifier = Modifier
                .height(3.dp)
                .fillMaxWidth()
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
        )
    }
}

@Composable
private fun MetroApplicationBar(
    activePivot: MetroPivot,
    canSwipe: Boolean,
    canUndo: Boolean,
    canReshuffle: Boolean,
    binCount: Int,
    keepColor: Color,
    trashColor: Color,
    onUndo: () -> Unit,
    onTrash: () -> Unit,
    onReshuffle: () -> Unit,
    onKeep: () -> Unit,
    onOpenBin: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppBarCircleButton(
                icon = Icons.AutoMirrored.Outlined.Undo,
                label = "undo",
                enabled = canUndo,
                accent = MaterialTheme.colorScheme.onSurface,
                onClick = onUndo
            )
            AppBarCircleButton(
                icon = Icons.Outlined.Close,
                label = "trash",
                enabled = activePivot == MetroPivot.SWIPE && canSwipe,
                accent = trashColor,
                onClick = onTrash
            )
            AppBarCircleButton(
                icon = Icons.Outlined.Shuffle,
                label = "shuffle",
                enabled = canReshuffle,
                accent = MaterialTheme.colorScheme.primary,
                onClick = onReshuffle
            )
            AppBarCircleButton(
                icon = Icons.Outlined.Check,
                label = "keep",
                enabled = activePivot == MetroPivot.SWIPE && canSwipe,
                accent = keepColor,
                onClick = onKeep
            )
            AppBarCircleButton(
                icon = Icons.Outlined.DeleteOutline,
                label = if (binCount > 0) "bin ($binCount)" else "bin",
                enabled = true,
                accent = if (binCount > 0) trashColor else MaterialTheme.colorScheme.onSurface,
                onClick = onOpenBin
            )
        }
    }
}

@Composable
private fun AppBarCircleButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.28f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp)
    ) {
        Surface(
            modifier = Modifier.size(42.dp),
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, accent)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
