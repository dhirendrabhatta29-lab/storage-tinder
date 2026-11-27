package com.storagetinder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.storagetinder.app.engine.SwipeSessionManager
import com.storagetinder.app.platform.PlatformMediaRepository
import com.storagetinder.app.ui.StorageTinderApp

class MainActivity : ComponentActivity() {
    private lateinit var repository: PlatformMediaRepository
    private lateinit var sessionManager: SwipeSessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = PlatformMediaRepository(this)
        sessionManager = SwipeSessionManager(repository, lifecycleScope)

        setContent {
            StorageTinderApp(sessionManager = sessionManager)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::sessionManager.isInitialized) {
            sessionManager.refreshAccessState()
        }
    }
}
