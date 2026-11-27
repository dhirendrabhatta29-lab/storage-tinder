package com.storagetinder.app

import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import com.storagetinder.app.engine.SwipeSessionManager
import com.storagetinder.app.platform.PlatformMediaRepository
import com.storagetinder.app.ui.StorageTinderApp

fun MainViewController() = ComposeUIViewController {
    val repository = remember { PlatformMediaRepository() }
    val sessionManager = remember { SwipeSessionManager(repository) }
    StorageTinderApp(sessionManager = sessionManager)
}
