package com.hyperisland.download.island

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import com.hyperisland.download.MainActivity
import com.hyperisland.download.R
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.util.DebugLogStore
import com.hyperisland.download.util.IconResolver
import io.github.d4viddf.hyperisland_kit.HyperIslandNotification
import io.github.d4viddf.hyperisland_kit.HyperPicture
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoLeft
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoRight
import io.github.d4viddf.hyperisland_kit.models.PicInfo
import io.github.d4viddf.hyperisland_kit.models.TextInfo

object NativeHyperIslandManager {

    private const val CHANNEL_ID = "hyper_native_download_island_v2"
    private const val NOTIFICATION_ID = 9002
    private const val PIC_APP_ICON = "app_icon"
    private const val PIC_TICK = "done_tick"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoDismissRunnable: Runnable? = null
    private var lastPostedKey: String? = null
    private var isCurrentlyShowing = false

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return

        // HyperOS requires DEFAULT or HIGH importance for native Focus/Hyper Island display
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Hyper Island Tiến độ tải (Native)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Hiển thị trực tiếp tiến độ tải lên Hyper Island (không sóng nhạc)"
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
        val detailLine = info.formatDetailLine()
        val accentHex = if (info.isFinished) "#34C759" else info.sourceApp.accentHex

        val iconBitmap = IconResolver.resolveBestBitmap(
            context = context,
            explicitBitmap = info.iconBitmap,
            targetPackage = info.targetPackageName,
            sourcePackage = info.sourceApp.packageName
        )

        val builder = HyperIslandNotification.Builder(
            context = context,
            businessName = "download_${info.sourceApp.name.lowercase()}",
            ticker = "${info.title} • $detailLine"
        )

        builder.setShowNotification(true)
        builder.setEnableFloat(!isUpdate)
        builder.setIslandFirstFloat(!isUpdate)
        builder.addPicture(HyperPicture(PIC_APP_ICON, iconBitmap))

        builder.setChatInfo(
            title = info.title,
            content = detailLine,
            pictureKey = PIC_APP_ICON,
            appPkg = info.targetPackageName ?: info.sourceApp.packageName
        )

        if (info.isFinished) {
            builder.addPicture(HyperPicture(PIC_TICK, context, R.drawable.ic_check_done))
            builder.setProgressBar(100, "#34C759")
            builder.setBigIslandInfo(
                left = ImageTextInfoLeft(
                    type = 1,
                    picInfo = PicInfo(1, PIC_APP_ICON),
                    textInfo = TextInfo("100%", null)
                ),
                right = ImageTextInfoRight(
                    type = 2,
                    picInfo = PicInfo(1, PIC_TICK),
                    textInfo = TextInfo("Xong", null)
                )
            )
            builder.setSmallIsland(PIC_TICK)
            builder.setIslandConfig(
                timeout = 5,
                dismissible = true,
                highlightColor = "#34C759"
            )
        } else if (info.isIndeterminate) {
            builder.setBigIslandInfo(
                left = ImageTextInfoLeft(
                    type = 1,
                    picInfo = PicInfo(1, PIC_APP_ICON),
                    textInfo = TextInfo(info.statusText, null)
                ),
                right = ImageTextInfoRight(
                    type = 1,
                    picInfo = PicInfo(1, PIC_APP_ICON),
                    textInfo = TextInfo(info.title.take(14), null)
                )
            )
            builder.setSmallIsland(PIC_APP_ICON)
            builder.setIslandConfig(
                timeout = 120,
                dismissible = true,
                highlightColor = accentHex
            )
        } else {
            // Native linear progress bar in expanded card
            builder.setProgressBar(safePercent, accentHex)
            // Native pill: Left = Real App Icon + "%", Right = Native Circular Progress Ring (NO music wave!)
            builder.setBigIslandProgressCircle(
                pictureKey = PIC_APP_ICON,
                title = "$safePercent%",
                progress = safePercent,
                color = accentHex,
                isCCW = false
            )
            // Small island when coexisting with music: App icon inside circular progress ring
            builder.setSmallIslandCircularProgress(
                pictureKey = PIC_APP_ICON,
                progress = safePercent,
                color = accentHex,
                isCCW = false
            )
            builder.setIslandConfig(
                timeout = 120,
                dismissible = true,
                highlightColor = accentHex
            )
        }

        val resourceBundle = builder.buildResourceBundle()
        val jsonParam = builder.buildJsonParam()

        val tapIntent = buildTapPendingIntent(context, info)

        val notifBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_island)
            .setLargeIcon(iconBitmap)
            .setContentTitle(info.title)
            .setContentText(detailLine)
            .setContentIntent(tapIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(!info.isFinished)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setProgress(100, safePercent, info.isIndeterminate && !info.isFinished)
            .addExtras(resourceBundle)

        val notification = notifBuilder.build()
        notification.extras.putString("miui.focus.param", jsonParam)

        try {
            nm.notify(NOTIFICATION_ID, notification)
            isCurrentlyShowing = true
            lastPostedKey = info.key
        } catch (e: Exception) {
            DebugLogStore.log("IslandErr", e.message ?: "notify failed")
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

    fun isSupportIsland(): Boolean {
        return getSystemPropertyBoolean("persist.sys.feature.island", false)
    }

    fun getFocusProtocolVersion(context: Context): Int {
        return try {
            Settings.System.getInt(context.contentResolver, "notification_focus_protocol", 0)
        } catch (_: Exception) {
            0
        }
    }

    fun hasFocusPermission(context: Context): Boolean {
        return try {
            val uri = "content://miui.statusbar.notification.public".toUri()
            val extras = Bundle().apply { putString("package", context.packageName) }
            val result = context.contentResolver.call(uri, "canShowFocus", null, extras)
            result?.getBoolean("canShowFocus", false) ?: false
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("PrivateApi")
    private fun getSystemPropertyBoolean(key: String, defaultValue: Boolean): Boolean {
        return try {
            val clazz = Class.forName("android.os.SystemProperties")
            val method = clazz.getDeclaredMethod("getBoolean", String::class.java, Boolean::class.javaPrimitiveType)
            (method.invoke(null, key, defaultValue) as? Boolean) ?: defaultValue
        } catch (_: Exception) {
            defaultValue
        }
    }
}
