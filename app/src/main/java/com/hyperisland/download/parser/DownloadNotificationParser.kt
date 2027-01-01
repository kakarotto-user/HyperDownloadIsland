package com.hyperisland.download.parser

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.model.SourceApp
import com.hyperisland.download.util.IconResolver
import com.hyperisland.download.util.SizeFormatter

object DownloadNotificationParser {

    private val PERCENT_REGEX = Regex("""(\d{1,3})\s*%""")

    private val ACTIVE_KEYWORDS = listOf(
        "downloading", "đang tải", "installing", "đang cài",
        "updating", "đang cập nhật", "pending", "đang chờ",
        "verifying", "đang xác minh", "left", "còn lại"
    )

    private val FINISHED_KEYWORDS = listOf(
        "download complete", "tải xuống hoàn tất", "đã tải xong",
        "installed", "đã cài đặt", "updated", "đã cập nhật",
        "failed", "không thành công", "paused", "đã tạm dừng",
        "incognito", "ẩn danh"
    )

    fun parse(context: Context, sbn: StatusBarNotification): DownloadInfo? {
        val source = SourceApp.fromPackage(sbn.packageName) ?: return null
        val notification = sbn.notification ?: return null

        // Ignore empty group summary notifications (common in Play Store & Chrome)
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
            return null
        }

        val extras = notification.extras ?: return null

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim().orEmpty()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim() }
            ?.filter { it.isNotBlank() }
            ?.joinToString(" • ")
            .orEmpty()

        val combinedText = listOf(text, subText, bigText, infoText, textLines)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")

        val lowerAll = "$title $combinedText".lowercase()

        // Ignore Chrome Incognito / finished / failed notifications
        if (FINISHED_KEYWORDS.any { lowerAll.contains(it) }) {
            return null
        }

        val progress = extras.getInt(Notification.EXTRA_PROGRESS, -1)
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val isIndeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)

        val percentFromExtras = if (max > 0 && progress in 0..max) {
            ((progress.toLong() * 100L) / max.toLong()).toInt().coerceIn(0, 100)
        } else {
            -1
        }

        val percentFromText = PERCENT_REGEX.find("$title $combinedText")
            ?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 100) ?: -1

        val percent = when {
            percentFromExtras >= 0 -> percentFromExtras
            percentFromText >= 0 -> percentFromText
            else -> -1
        }

        val channelId = notification.channelId?.lowercase().orEmpty()
        val isDownloadChannel = channelId.contains("download") || channelId.contains("install")
        val hasActiveKeyword = ACTIVE_KEYWORDS.any { lowerAll.contains(it) }
        val hasProgress = max > 0 || isIndeterminate || percent >= 0

        if (!hasProgress && !(sbn.isOngoing && (hasActiveKeyword || isDownloadChannel))) {
            return null
        }

        val sizeText = SizeFormatter.extractOrComputeSizeText("$title $combinedText", percent)
        val statusText = when {
            lowerAll.contains("installing") || lowerAll.contains("đang cài") -> "Đang cài đặt"
            lowerAll.contains("updating") || lowerAll.contains("đang cập nhật") -> "Đang cập nhật"
            lowerAll.contains("pending") || lowerAll.contains("đang chờ") -> "Đang chờ..."
            else -> "Đang tải"
        }

        val displayTitle = title.ifBlank { source.displayName }
        val largeIconBitmap = IconResolver.resolveNotificationLargeIcon(context, notification)

        return DownloadInfo(
            key = "notif_${sbn.key}",
            sourceApp = source,
            title = displayTitle,
            percent = if (percent >= 0) percent else 0,
            sizeText = sizeText,
            statusText = statusText,
            isIndeterminate = isIndeterminate && percent < 0,
            isFinished = false,
            isDirect = false,
            iconBitmap = largeIconBitmap
        )
    }
}
