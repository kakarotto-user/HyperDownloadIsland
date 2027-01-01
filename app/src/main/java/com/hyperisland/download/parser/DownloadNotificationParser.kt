package com.hyperisland.download.parser

import android.app.Notification
import android.service.notification.StatusBarNotification
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.model.SourceApp

object DownloadNotificationParser {

    // Matches pairs like "320.68 MB / 2.5 GB", "320.68mb/2.5gb", "12,5 MB of 100 MB", "45 MB trong số 1,2 GB"
    private val SIZE_PAIR_REGEX = Regex(
        pattern = """(\d+(?:[.,]\d+)?\s*(?:B|KB|MB|GB|TB|KiB|MiB|GiB))\s*(?:/|of|trong số|trên)\s*(\d+(?:[.,]\d+)?\s*(?:B|KB|MB|GB|TB|KiB|MiB|GiB))""",
        option = RegexOption.IGNORE_CASE
    )

    // Fallback: single size like "320.68 MB"
    private val SINGLE_SIZE_REGEX = Regex(
        pattern = """\b(\d+(?:[.,]\d+)?\s*(?:KB|MB|GB|TB|KiB|MiB|GiB))\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val PERCENT_REGEX = Regex("""(\d{1,3})\s*%""")

    private val ACTIVE_KEYWORDS = listOf(
        "downloading", "đang tải", "installing", "đang cài",
        "updating", "đang cập nhật", "pending", "đang chờ",
        "verifying", "đang xác minh"
    )

    private val FINISHED_KEYWORDS = listOf(
        "download complete", "tải xuống hoàn tất", "đã tải xong",
        "installed", "đã cài đặt", "updated", "đã cập nhật",
        "failed", "không thành công", "paused", "đã tạm dừng"
    )

    fun parse(sbn: StatusBarNotification): DownloadInfo? {
        val source = SourceApp.fromPackage(sbn.packageName) ?: return null
        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: return null

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim().orEmpty()

        val combinedText = listOf(text, subText, bigText, infoText)
            .filter { it.isNotBlank() }
            .joinToString(" • ")

        val lowerAll = "$title $combinedText".lowercase()

        // Ignore completed / failed notifications
        if (!sbn.isOngoing && FINISHED_KEYWORDS.any { lowerAll.contains(it) }) {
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

        val percentFromText = PERCENT_REGEX.find(combinedText)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 100) ?: -1

        val percent = when {
            percentFromExtras >= 0 -> percentFromExtras
            percentFromText >= 0 -> percentFromText
            else -> -1
        }

        val hasProgress = max > 0 || isIndeterminate || percent >= 0
        val hasActiveKeyword = ACTIVE_KEYWORDS.any { lowerAll.contains(it) }

        // Only handle actual download/install/update notifications
        if (!hasProgress && !(sbn.isOngoing && hasActiveKeyword)) {
            return null
        }

        val sizeText = extractSizeText(combinedText)
        val statusText = when {
            lowerAll.contains("installing") || lowerAll.contains("đang cài") -> "Đang cài đặt"
            lowerAll.contains("updating") || lowerAll.contains("đang cập nhật") -> "Đang cập nhật"
            lowerAll.contains("pending") || lowerAll.contains("đang chờ") -> "Đang chờ..."
            else -> "Đang tải"
        }

        val displayTitle = title.ifBlank { source.displayName }

        return DownloadInfo(
            key = sbn.key,
            sourceApp = source,
            title = displayTitle,
            percent = percent,
            sizeText = sizeText,
            statusText = statusText,
            isIndeterminate = isIndeterminate && percent < 0
        )
    }

    fun extractSizeText(text: String): String? {
        if (text.isBlank()) return null

        val pairMatch = SIZE_PAIR_REGEX.find(text)
        if (pairMatch != null) {
            val downloaded = normalizeSize(pairMatch.groupValues[1])
            val total = normalizeSize(pairMatch.groupValues[2])
            return "$downloaded/$total"
        }

        val singleMatch = SINGLE_SIZE_REGEX.find(text)
        if (singleMatch != null) {
            return normalizeSize(singleMatch.groupValues[1])
        }

        return null
    }

    private fun normalizeSize(raw: String): String {
        return raw.replace(",", ".")
            .replace(Regex("\\s+"), "")
            .lowercase()
    }
}
