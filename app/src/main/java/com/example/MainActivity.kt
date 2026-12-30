package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.notifications.CaliberNotificationHelper
import com.example.tools.MediaEngineProvider
import com.example.tools.YoutubeDlMediaEngine
import com.example.ui.ITToolsApp
import com.example.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MediaEngineProvider.overrideFactory = { context -> YoutubeDlMediaEngine(context) }
        CaliberNotificationHelper.ensureChannel(this)
        handleShareIntent(intent)
        enableEdgeToEdge()
        setContent {
            ITToolsApp(viewModel = vm)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                vm.onSharedMediaLink(sharedText)
            }
        }
    }
}
