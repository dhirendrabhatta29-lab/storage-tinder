package com.storagetinder.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.storagetinder.app.engine.SessionUiState
import com.storagetinder.app.platform.HapticKind
import com.storagetinder.app.ui.components.LiquidGlassPanel
import com.storagetinder.app.ui.theme.LocalExtendedColors

@Composable
fun SettingsScreen(
    state: SessionUiState,
    onHaptic: (HapticKind) -> Unit = {},
    onToggleRememberFolders: (Boolean) -> Unit,
    onToggleRootMode: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleAutoPlayVideos: (Boolean) -> Unit,
    onToggleMuteVideos: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "STORAGE & FOLDERS",
                style = MaterialTheme.typography.labelSmall,
                color = extended.eyebrowColor
            )
            Spacer(Modifier.height(8.dp))
            SettingToggleTile(
                icon = Icons.Outlined.Bookmarks,
                eyebrow = "PERSISTENT SOURCES",
                title = "remember attached folders",
                description = "Keep attached folders saved across app restarts (recommended ON for mobile, optional on PC).",
                checked = state.rememberFolders,
                accentBorder = if (state.rememberFolders) MaterialTheme.colorScheme.primary else null,
                onCheckedChange = {
                    onHaptic(HapticKind.UI_TAP)
                    onToggleRememberFolders(it)
                }
            )
        }
        if (state.supportsRootAccess) {
            item {
                Text(
                    text = "ELEVATED ANDROID ACCESS",
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.eyebrowColor
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleTile(
                    icon = Icons.Outlined.AdminPanelSettings,
                    eyebrow = if (state.rootAccessGranted && state.rootModeEnabled) {
                        "ROOT GRANTED (UID=0)"
                    } else {
                        "OPTIONAL SUPERUSER MODE"
                    },
                    title = "root access (su)",
                    description = "Prompts su for silent batch permanent deletion without Android Scoped Storage dialogs and scans protected folders like Android/media.",
                    checked = state.rootModeEnabled,
                    accentBorder = if (state.rootModeEnabled) extended.keepAccent else null,
                    onCheckedChange = {
                        onHaptic(HapticKind.UI_TAP)
                        onToggleRootMode(it)
                    }
                )
            }
        }

        item {
            Text(
                text = "SWIPE & HAPTICS",
                style = MaterialTheme.typography.labelSmall,
                color = extended.eyebrowColor
            )
            Spacer(Modifier.height(8.dp))
            SettingToggleTile(
                icon = Icons.Outlined.Vibration,
                eyebrow = "TACTILE FEEDBACK",
                title = "swipe haptics",
                description = "Single-stage tactile feedback across swipes, switches, and bin actions.",
                checked = state.hapticsEnabled,
                onCheckedChange = { enabled ->
                    onToggleHaptics(enabled)
                    if (enabled) onHaptic(HapticKind.UI_TAP)
                }
            )
        }

        item {
            Text(
                text = "NATIVE INLINE VIDEO",
                style = MaterialTheme.typography.labelSmall,
                color = extended.eyebrowColor
            )
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingToggleTile(
                    icon = Icons.Outlined.VideoSettings,
                    eyebrow = "MEDIA3 / AVPLAYER",
                    title = "auto-play videos in deck",
                    description = "Plays videos directly inside the swipe card without leaving the app.",
                    checked = state.autoPlayVideos,
                    onCheckedChange = {
                        onHaptic(HapticKind.UI_TAP)
                        onToggleAutoPlayVideos(it)
                    }
                )
                SettingToggleTile(
                    icon = Icons.Outlined.VideoSettings,
                    eyebrow = "AUDIO DEFAULT",
                    title = "mute videos by default",
                    description = "Start inline videos muted; tap the sound pill on the card anytime to unmute.",
                    checked = state.muteVideosByDefault,
                    onCheckedChange = {
                        onHaptic(HapticKind.UI_TAP)
                        onToggleMuteVideos(it)
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingToggleTile(
    icon: ImageVector,
    eyebrow: String,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentBorder: androidx.compose.ui.graphics.Color? = null
) {
    LiquidGlassPanel(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        accentBorder = accentBorder
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}
