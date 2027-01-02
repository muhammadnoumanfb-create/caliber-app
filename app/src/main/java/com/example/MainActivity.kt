package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.notifications.AppUpdateNotifier
import com.example.notifications.CaliberNotificationHelper
import com.example.tools.MediaEngineProvider
import com.example.tools.YoutubeDlMediaEngine
import com.example.ui.ITToolsApp
import com.example.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MediaEngineProvider.overrideFactory = { context -> YoutubeDlMediaEngine(context) }
        CaliberNotificationHelper.ensureChannel(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handleShareIntent(intent)
        enableEdgeToEdge()
        setContent {
            ITToolsApp(viewModel = vm)
        }
        // Pre-warm engine, recover any orphaned download rows & check silent 7-day auto-update off the UI thread
        lifecycleScope.launch(Dispatchers.IO) {
            if (!com.example.notifications.MediaDownloadService.state.value.isDownloading) {
                runCatching {
                    com.example.data.AppDatabase.getInstance(applicationContext)
                        .downloadDao()
                        .markOrphanedAsPaused()
                }
            }
            YoutubeDlMediaEngine.preWarm(applicationContext)
            YoutubeDlMediaEngine.maybeAutoUpdateEngine(applicationContext)
            AppUpdateNotifier.maybeNotifyNewRelease(applicationContext)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        val openToolId = intent?.getStringExtra("open_tool_id")
        if (!openToolId.isNullOrBlank()) {
            vm.openTool(openToolId)
            return
        }
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                vm.onSharedMediaLink(sharedText)
            }
        }
    }
}
