package com.hyperisland.download.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.hyperisland.download.MainActivity
import com.hyperisland.download.R
import com.hyperisland.download.util.DebugLogStore

/**
 * Ultra-lightweight persistent Foreground Service (IMPORTANCE_MIN, completely silent, no status bar icon)
 * whose sole purpose is keeping the process unfrozen by HyperOS/Android Cached Apps Freezer so
 * DirectPackageInstallerMonitor receives Play Store progress IMMEDIATELY while the user is in Play Store.
 */
class BackgroundMonitorService : Service() {

    override fun onCreate() {
        super.onCreate()
        createQuietChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isRunning = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            3001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_island)
            .setContentTitle("Hyper Download Island đang chờ tải")
            .setContentText("Giữ kết nối trực tiếp CH Play & Chrome không bị đóng băng")
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        isRunning = true
        DirectPackageInstallerMonitor.start(this)
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createQuietChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Dịch vụ chạy nền (chống đóng băng)",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Giữ app hoạt động nền để tự bật Hyper Island ngay khi tải trên CH Play"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "hyper_bg_keepalive_min"
        private const val NOTIFICATION_ID = 9001
        private const val ACTION_START = "com.hyperisland.download.BG_START"
        private const val ACTION_STOP = "com.hyperisland.download.BG_STOP"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            try {
                val intent = Intent(context, BackgroundMonitorService::class.java).apply {
                    action = ACTION_START
                }
                ContextCompat.startForegroundService(context, intent)
                DebugLogStore.log("KeepAlive", "Đã bật dịch vụ chống đóng băng nền")
            } catch (e: Exception) {
                DebugLogStore.log("KeepAliveErr", e.message ?: "Không thể bật chạy nền")
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, BackgroundMonitorService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
                isRunning = false
            } catch (_: Exception) {
            }
        }
    }
}
