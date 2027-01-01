package com.hyperisland.download.util

import java.util.Locale

object SizeFormatter {

    // Matches pairs like "320.68 MB / 2.5 GB", "320.68mb/2.5gb", "12,5 MB of 100 MB", "45 MB trong số 1,2 GB"
    private val SIZE_PAIR_REGEX = Regex(
        pattern = """(\d+(?:[.,]\d+)?)\s*(B|KB|MB|GB|TB|KiB|MiB|GiB)\s*(?:/|of|trong số|trên|của)\s*(\d+(?:[.,]\d+)?)\s*(B|KB|MB|GB|TB|KiB|MiB|GiB)""",
        option = RegexOption.IGNORE_CASE
    )

    // Matches single total size like "91% of 130 MB" or "130 MB"
    private val SINGLE_SIZE_REGEX = Regex(
        pattern = """\b(\d+(?:[.,]\d+)?)\s*(KB|MB|GB|TB|KiB|MiB|GiB)\b""",
        option = RegexOption.IGNORE_CASE
    )

    fun formatBytesPair(downloadedBytes: Long, totalBytes: Long): String? {
        if (totalBytes <= 0L) return null
        val safeDownloaded = downloadedBytes.coerceIn(0L, totalBytes)
        return "${formatBytes(safeDownloaded)}/${formatBytes(totalBytes)}"
    }

    fun formatBytes(bytes: Long): String {
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> trimTrailingZeros(String.format(Locale.US, "%.2f", bytes / gb)) + "gb"
            bytes >= mb -> trimTrailingZeros(String.format(Locale.US, "%.2f", bytes / mb)) + "mb"
            bytes >= kb -> trimTrailingZeros(String.format(Locale.US, "%.1f", bytes / kb)) + "kb"
            else -> "${bytes}b"
        }
    }

    fun extractOrComputeSizeText(text: String, percent: Int): String? {
        if (text.isBlank()) return null

        val pairMatch = SIZE_PAIR_REGEX.find(text)
        if (pairMatch != null) {
            val leftNum = pairMatch.groupValues[1].replace(",", ".")
            val leftUnit = normalizeUnit(pairMatch.groupValues[2])
            val rightNum = pairMatch.groupValues[3].replace(",", ".")
            val rightUnit = normalizeUnit(pairMatch.groupValues[4])
            return "$leftNum$leftUnit/$rightNum$rightUnit"
        }

        // e.g. Play Store: "91% of 130 MB" -> compute downloaded = 91% * 130 MB = 118.30mb/130mb
        val singleMatch = SINGLE_SIZE_REGEX.find(text)
        if (singleMatch != null) {
            val totalVal = singleMatch.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return null
            val unitRaw = normalizeUnit(singleMatch.groupValues[2])
            val totalBytes = toBytes(totalVal, unitRaw)
            if (percent in 0..100 && totalBytes > 0L) {
                val downloadedBytes = ((totalBytes.toDouble() * percent) / 100.0).toLong()
                val totalFormatted = "${singleMatch.groupValues[1].replace(",", ".")}$unitRaw"
                return "${formatBytes(downloadedBytes)}/$totalFormatted"
            }
            return "${singleMatch.groupValues[1].replace(",", ".")}$unitRaw"
        }

        return null
    }

    private fun normalizeUnit(unit: String): String {
        return when (unit.lowercase(Locale.US)) {
            "kib" -> "kb"
            "mib" -> "mb"
            "gib" -> "gb"
            else -> unit.lowercase(Locale.US)
        }
    }

    private fun toBytes(value: Double, unit: String): Long {
        return when (unit) {
            "tb" -> (value * 1024.0 * 1024.0 * 1024.0 * 1024.0).toLong()
            "gb" -> (value * 1024.0 * 1024.0 * 1024.0).toLong()
            "mb" -> (value * 1024.0 * 1024.0).toLong()
            "kb" -> (value * 1024.0).toLong()
            else -> value.toLong()
        }
    }

    private fun trimTrailingZeros(num: String): String {
        return if (num.contains(".")) {
            num.trimEnd('0').trimEnd('.')
        } else {
            num
        }
    }
}
