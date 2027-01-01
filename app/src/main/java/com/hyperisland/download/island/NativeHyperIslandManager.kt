package com.hyperisland.download.island

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hyperisland.download.MainActivity
import com.hyperisland.download.R
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.service.IslandActionReceiver
import com.hyperisland.download.util.DebugLogStore
import com.hyperisland.download.util.IconResolver

/**
 * Renders download progress directly onto HyperOS 3 Hyper Island via Android 16's official
 * Live Updates API (POST_PROMOTED_NOTIFICATIONS + NotificationCompat.ProgressStyle +
 * setRequestPromotedOngoing + setShortCriticalText).
 *
 * Works without root, without Xiaomi whitelist, and without music waveform!
 */
object NativeHyperIslandManager {

    private const val CHANNEL_ID = "hyper_live_download_updates_v3"
    private const val NOTIFICATION_ID = 9016

    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoDismissRunnable: Runnable? = null
    private var lastPostedKey: String? = null
    private var isCurrentlyShowing = false
    private var hasLoggedPromotionStatus = false

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return

        // Android 16 Live Updates require channel importance > IMPORTANCE_MIN
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Tiến độ tải trực tiếp (Live Updates)",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Hiển thị trực tiếp tiến độ tải CH Play & Chrome lên Hyper Island"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    fun showOrUpdate(context: Context, info: DownloadInfo) {
        ensureChannel(context)
        cancelPendingDismiss()

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val isUpdate = isCurrentlyShowing && lastPostedKey == info.key
        val safePercent = info.percent.coerceIn(0, 100)
        val accentColorInt = parseAccentColor(if (info.isFinished) "#34C759" else info.sourceApp.accentHex)

        val iconBitmap = IconResolver.resolveBestBitmap(
            context = context,
            explicitBitmap = info.iconBitmap,
            targetPackage = info.targetPackageName,
            sourcePackage = info.sourceApp.packageName
        )

        val titleLine = when {
            info.isFinished -> "${info.title} (100%)"
            info.isIndeterminate -> info.title
            else -> "${info.title} ($safePercent%)"
        }

        val detailLine = when {
            info.isFinished && !info.sizeText.isNullOrBlank() -> "Hoàn tất • ${info.sizeText}"
            info.isFinished -> "Hoàn tất • ${info.sourceApp.displayName}"
            !info.sizeText.isNullOrBlank() -> "${info.sourceApp.displayName} • ${info.sizeText}"
            else -> "${info.statusText} • ${info.sourceApp.displayName}"
        }

        // Short critical text shown directly on the Hyper Island pill (must be < 7 chars to never truncate)
        val chipText = when {
            info.isFinished -> "100%"
            info.isIndeterminate -> "..."
            else -> "$safePercent%"
        }

        val progressStyle = NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressSegments(
                listOf(
                    NotificationCompat.ProgressStyle.Segment(100)
                        .setColor(accentColorInt)
                )
            )
            .apply {
                if (info.isIndeterminate && !info.isFinished) {
                    setProgressIndeterminate(true)
                } else {
                    setProgress(if (info.isFinished) 100 else safePercent)
                }
            }

        val tapIntent = buildTapPendingIntent(context, info)
        val dismissActionIntent = buildDismissPendingIntent(context)

        val notifBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_island)
            .setLargeIcon(iconBitmap)
            .setContentTitle(titleLine)
            .setContentText(detailLine)
            .setSubText(info.sourceApp.displayName)
            .setContentIntent(tapIntent)
            .setOngoing(!info.isFinished)
            .setAutoCancel(info.isFinished)
            .setOnlyAlertOnce(isUpdate)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(chipText)
            .setStyle(progressStyle)
            .addAction(0, "Ẩn", dismissActionIntent)

        val notification = notifBuilder.build()

        if (!hasLoggedPromotionStatus) {
            hasLoggedPromotionStatus = true
            val canPromote = canPostPromotedNotifications(context)
            val promotable = if (Build.VERSION.SDK_INT >= 36) {
                try {
                    notification.hasPromotableCharacteristics()
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
            DebugLogStore.log(
                "LiveUpdate",
                "API=${Build.VERSION.SDK_INT}, canPromote=$canPromote, promotable=$promotable, chip=$chipText"
            )
        }

        try {
            nm.notify(NOTIFICATION_ID, notification)
            isCurrentlyShowing = true
            lastPostedKey = info.key
        } catch (e: Exception) {
            DebugLogStore.log("LiveErr", e.message ?: "notify failed")
        }

        if (info.isFinished) {
            scheduleDismiss(context, 3000L)
        }
    }

    fun dismiss(context: Context) {
        cancelPendingDismiss()
        val nm = context.getSystemService(NotificationManager::class.java)
        nm?.cancel(NOTIFICATION_ID)
        isCurrentlyShowing = false
        lastPostedKey = null
        hasLoggedPromotionStatus = false
    }

    fun canPostPromotedNotifications(context: Context): Boolean {
        return try {
            NotificationManagerCompat.from(context).canPostPromotedNotifications()
        } catch (_: Throwable) {
            false
        }
    }

    private fun parseAccentColor(hex: String): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            Color.parseColor("#4285F4")
        }
    }

    private fun scheduleDismiss(context: Context, delayMs: Long) {
        val appContext = context.applicationContext
        val runnable = Runnable {
            dismiss(appContext)
        }
        autoDismissRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelPendingDismiss() {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
    }

    private fun buildTapPendingIntent(context: Context, info: DownloadInfo): PendingIntent {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(info.sourceApp.packageName)
            ?: Intent(context, MainActivity::class.java)
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            context,
            2001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildDismissPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, IslandActionReceiver::class.java).apply {
            action = IslandActionReceiver.ACTION_DISMISS_ISLAND
        }
        return PendingIntent.getBroadcast(
            context,
            2002,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
