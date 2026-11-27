package com.storagetinder.app

import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.storagetinder.app.engine.SwipeSessionManager
import com.storagetinder.app.platform.PlatformMediaRepository
import com.storagetinder.app.ui.StorageTinderApp

fun main() = application {
    val repository = remember { PlatformMediaRepository() }
    val sessionManager = remember { SwipeSessionManager(repository) }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Storage Tinder",
        state = rememberWindowState(width = 1120.dp, height = 780.dp),
        onKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) return@Window false
            when (event.key) {
                Key.DirectionLeft, Key.A -> {
                    sessionManager.swipeLeft()
                    true
                }
                Key.DirectionRight, Key.D -> {
                    sessionManager.swipeRight()
                    true
                }
                Key.Z -> {
                    sessionManager.undoLastSwipe()
                    true
                }
                Key.R -> {
                    sessionManager.reshuffleDeck()
                    true
                }
                else -> false
            }
        }
    ) {
        StorageTinderApp(sessionManager = sessionManager)
    }
}
