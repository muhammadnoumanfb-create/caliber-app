package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.notifications.CaliberNotificationHelper
import com.example.notifications.MediaDownloadService
import com.example.tools.MediaEngineProvider
import com.example.tools.MediaLinkEngine
import com.example.tools.YoutubeDlMediaEngine
import com.example.ui.theme.ITToolsTheme

/**
 * Translucent Share-Sheet overlay allowing 1-tap background downloads directly
 * from YouTube, TikTok, Instagram, Chrome, etc. without leaving that app.
 */
class QuickShareDownloadActivity : ComponentActivity() {

    private var pendingStart: (() -> Unit)? = null

    private val requestNotifPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        pendingStart?.invoke()
        pendingStart = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (MediaEngineProvider.overrideFactory == null) {
            MediaEngineProvider.overrideFactory = { ctx -> YoutubeDlMediaEngine(ctx) }
        }
        CaliberNotificationHelper.ensureChannel(this)

        val rawText = if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        } else {
            ""
        }
        val extractedUrl = MediaLinkEngine.extractFirstUrl(rawText).trim()
        if (extractedUrl.isBlank()) {
            Toast.makeText(this, "No valid link found.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val inspected = MediaLinkEngine.inspectLink(extractedUrl).getOrNull()
        val displayTitle = inspected?.platform?.label?.let { "$it Media" } ?: "Caliber Download"

        setContent {
            ITToolsTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { finish() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        tonalElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            "Quick Download",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            extractedUrl,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        launchBackgroundDownload(extractedUrl, displayTitle, audioOnly = false, quality = "best")
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(50.dp)
                                ) {
                                    Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Best MP4", maxLines = 1, softWrap = false)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        launchBackgroundDownload(extractedUrl, displayTitle, audioOnly = true, quality = "best")
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(50.dp)
                                ) {
                                    Icon(Icons.Rounded.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Audio MP3", maxLines = 1, softWrap = false)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        launchBackgroundDownload(extractedUrl, displayTitle, audioOnly = false, quality = "1080")
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Text("1080p", maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = {
                                        launchBackgroundDownload(extractedUrl, displayTitle, audioOnly = false, quality = "720")
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Text("720p", maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val fullIntent = Intent(this@QuickShareDownloadActivity, MainActivity::class.java).apply {
                                            action = Intent.ACTION_SEND
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, extractedUrl)
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        }
                                        startActivity(fullIntent)
                                        finish()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1.2f).height(46.dp)
                                ) {
                                    Text("Full Studio", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun launchBackgroundDownload(
        url: String,
        title: String,
        audioOnly: Boolean,
        quality: String
    ) {
        val startAction = {
            MediaDownloadService.start(
                context = applicationContext,
                url = url,
                title = title,
                audioOnly = audioOnly,
                quality = quality
            )
            val label = if (audioOnly) "MP3" else quality.uppercase()
            Toast.makeText(applicationContext, "Downloading $label in background...", Toast.LENGTH_SHORT).show()
            finish()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingStart = startAction
            requestNotifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startAction()
        }
    }
}
