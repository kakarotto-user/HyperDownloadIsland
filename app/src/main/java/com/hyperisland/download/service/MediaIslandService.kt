package com.hyperisland.download.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.hyperisland.download.MainActivity
import com.hyperisland.download.R
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.model.SourceApp
import com.hyperisland.download.ui.ProgressArtRenderer

class MediaIslandService : Service() {

    private lateinit var mediaSession: MediaSessionCompat
    private var isForegroundStarted = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        mediaSession = MediaSessionCompat(this, "HyperDownloadIslandSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onStop() {
                    stopIsland()
                }

                override fun onPause() {
                    stopIsland()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Đang tải..."
                val artist = intent.getStringExtra(EXTRA_ARTIST) ?: ""
                val album = intent.getStringExtra(EXTRA_ALBUM) ?: "Hyper Download"
                val percent = intent.getIntExtra(EXTRA_PERCENT, 0)
                val accentColor = intent.getIntExtra(EXTRA_ACCENT_COLOR, SourceApp.PLAY_STORE.accentColor)
                val isIndeterminate = intent.getBooleanExtra(EXTRA_INDETERMINATE, false)

                updateMediaIsland(title, artist, album, percent, accentColor, isIndeterminate)
            }
            ACTION_STOP -> {
                stopIsland()
            }
        }
        return START_NOT_STICKY
    }

    private fun updateMediaIsland(
        title: String,
        artist: String,
        album: String,
        percent: Int,
        accentColor: Int,
        isIndeterminate: Boolean
    ) {
        val safePercent = percent.coerceIn(0, 100)
        val artBitmap = ProgressArtRenderer.render(safePercent, accentColor, isIndeterminate)

        // Duration = 100_000ms (100%), Position = percent * 1000ms, Speed = 0f so seekbar mirrors exact %
        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, album)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, 100_000L)
            .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artBitmap)
            .build()

        mediaSession.setMetadata(metadata)

        val playbackState = PlaybackStateCompat.Builder()
            .setActions(PlaybackStateCompat.ACTION_STOP or PlaybackStateCompat.ACTION_PAUSE)
            .setState(
                PlaybackStateCompat.STATE_PLAYING,
                if (isIndeterminate) 0L else safePercent * 1000L,
                0f
            )
            .build()

        mediaSession.setPlaybackState(playbackState)
        if (!mediaSession.isActive) {
            mediaSession.isActive = true
        }

        val notification = buildNotification(title, artist)
        if (!isForegroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
        } else {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(title: String, artist: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MediaIslandService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_island)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                NotificationCompat.Action(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Ẩn",
                    stopPendingIntent
                )
            )
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0)
            )
            .build()
    }

    private fun stopIsland() {
        mediaSession.isActive = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        isForegroundStarted = false
        stopSelf()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Hyper Island Tiến độ tải",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Hiển thị tiến độ tải từ CH Play và Chrome lên Hyper Island"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        mediaSession.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "hyper_download_island_channel"
        private const val NOTIFICATION_ID = 9001

        const val ACTION_UPDATE = "com.hyperisland.download.ACTION_UPDATE"
        const val ACTION_STOP = "com.hyperisland.download.ACTION_STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_ALBUM = "extra_album"
        const val EXTRA_PERCENT = "extra_percent"
        const val EXTRA_ACCENT_COLOR = "extra_accent_color"
        const val EXTRA_INDETERMINATE = "extra_indeterminate"

        fun update(context: Context, info: DownloadInfo) {
            val intent = Intent(context, MediaIslandService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, info.title)
                putExtra(EXTRA_ARTIST, info.formatArtistLine())
                putExtra(EXTRA_ALBUM, info.sourceApp.displayName)
                putExtra(EXTRA_PERCENT, info.percent)
                putExtra(EXTRA_ACCENT_COLOR, info.sourceApp.accentColor)
                putExtra(EXTRA_INDETERMINATE, info.isIndeterminate)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, MediaIslandService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
