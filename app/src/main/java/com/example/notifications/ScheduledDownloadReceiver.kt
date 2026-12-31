package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.tools.MediaDownloadOptions

/**
 * Schedules a download for a future time (e.g. off-peak Wi-Fi hours like 2:00 AM).
 */
class ScheduledDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val url = intent.getStringExtra(EXTRA_URL).orEmpty().trim()
        if (url.isBlank()) return
        val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Scheduled Download"
        val opts = MediaDownloadOptions(
            audioOnly = intent.getBooleanExtra(EXTRA_AUDIO_ONLY, false),
            quality = intent.getStringExtra(EXTRA_QUALITY) ?: "best",
            h264Compatible = intent.getBooleanExtra(EXTRA_H264, false),
            isPlaylist = intent.getBooleanExtra(EXTRA_PLAYLIST, false),
            clipStart = intent.getStringExtra(EXTRA_CLIP_START).orEmpty(),
            clipEnd = intent.getStringExtra(EXTRA_CLIP_END).orEmpty(),
            skipSponsors = intent.getBooleanExtra(EXTRA_SKIP_SPONSORS, false),
            embedSubs = intent.getBooleanExtra(EXTRA_EMBED_SUBS, false),
            thumbnailOnly = intent.getBooleanExtra(EXTRA_THUMBNAIL_ONLY, false),
            isAccountBatch = intent.getBooleanExtra(EXTRA_ACCOUNT_BATCH, false),
            accountMaxItems = intent.getIntExtra(EXTRA_ACCOUNT_MAX, 25),
            subtitleLang = intent.getStringExtra(EXTRA_SUB_LANG) ?: "en"
        )
        MediaDownloadService.start(
            context = context.applicationContext,
            url = url,
            title = title,
            audioOnly = opts.audioOnly,
            quality = opts.quality,
            options = opts
        )
    }

    companion object {
        private const val EXTRA_URL = "sched_url"
        private const val EXTRA_TITLE = "sched_title"
        private const val EXTRA_AUDIO_ONLY = "sched_audio_only"
        private const val EXTRA_QUALITY = "sched_quality"
        private const val EXTRA_H264 = "sched_h264"
        private const val EXTRA_PLAYLIST = "sched_playlist"
        private const val EXTRA_CLIP_START = "sched_clip_start"
        private const val EXTRA_CLIP_END = "sched_clip_end"
        private const val EXTRA_SKIP_SPONSORS = "sched_skip_sponsors"
        private const val EXTRA_EMBED_SUBS = "sched_embed_subs"
        private const val EXTRA_THUMBNAIL_ONLY = "sched_thumbnail_only"
        private const val EXTRA_ACCOUNT_BATCH = "sched_account_batch"
        private const val EXTRA_ACCOUNT_MAX = "sched_account_max"
        private const val EXTRA_SUB_LANG = "sched_sub_lang"

        fun schedule(
            context: Context,
            triggerAtMs: Long,
            url: String,
            title: String,
            options: MediaDownloadOptions
        ) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context.applicationContext, ScheduledDownloadReceiver::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_AUDIO_ONLY, options.audioOnly)
                putExtra(EXTRA_QUALITY, options.quality)
                putExtra(EXTRA_H264, options.h264Compatible)
                putExtra(EXTRA_PLAYLIST, options.isPlaylist)
                putExtra(EXTRA_CLIP_START, options.clipStart)
                putExtra(EXTRA_CLIP_END, options.clipEnd)
                putExtra(EXTRA_SKIP_SPONSORS, options.skipSponsors)
                putExtra(EXTRA_EMBED_SUBS, options.embedSubs)
                putExtra(EXTRA_THUMBNAIL_ONLY, options.thumbnailOnly)
                putExtra(EXTRA_ACCOUNT_BATCH, options.isAccountBatch)
                putExtra(EXTRA_ACCOUNT_MAX, options.accountMaxItems)
                putExtra(EXTRA_SUB_LANG, options.subtitleLang)
            }
            val reqCode = (System.currentTimeMillis() % 100000).toInt() + 5000
            val pi = PendingIntent.getBroadcast(
                context.applicationContext,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }
}
