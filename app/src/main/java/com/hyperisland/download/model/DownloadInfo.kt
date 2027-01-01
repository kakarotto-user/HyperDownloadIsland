package com.hyperisland.download.model

import android.graphics.Bitmap

enum class SourceApp(
    val packageName: String,
    val displayName: String,
    val accentHex: String
) {
    PLAY_STORE("com.android.vending", "CH Play", "#00C853"),
    CHROME("com.android.chrome", "Chrome", "#4285F4"),
    DOWNLOAD_MANAGER("com.android.providers.downloads", "Tải xuống", "#FF9100"),
    INSTALLER("com.google.android.packageinstaller", "Cài đặt ứng dụng", "#00C853");

    companion object {
        fun fromPackage(pkg: String?): SourceApp? {
            if (pkg.isNullOrBlank()) return null
            return entries.firstOrNull { it.packageName == pkg }
                ?: when {
                    pkg.contains("vending") || pkg.contains("play") -> PLAY_STORE
                    pkg.contains("chrome") -> CHROME
                    pkg.contains("downloads") -> DOWNLOAD_MANAGER
                    pkg.contains("packageinstaller") || pkg.contains("mipicks") -> INSTALLER
                    else -> null
                }
        }
    }
}

data class DownloadInfo(
    val key: String,
    val sourceApp: SourceApp,
    val title: String,
    val percent: Int,
    val sizeText: String?,
    val statusText: String,
    val isIndeterminate: Boolean,
    val isFinished: Boolean = false,
    val isDirect: Boolean = false,
    val targetPackageName: String? = null,
    val iconBitmap: Bitmap? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun formatDetailLine(): String {
        if (isFinished) {
            return if (!sizeText.isNullOrBlank()) "Hoàn tất • $sizeText" else "Hoàn tất • ${sourceApp.displayName}"
        }
        val percentPart = if (percent in 0..100 && !isIndeterminate) "$percent%" else statusText
        return when {
            !sizeText.isNullOrBlank() -> "$percentPart • $sizeText"
            percent in 0..100 && !isIndeterminate -> "$percent% • ${sourceApp.displayName}"
            else -> "$statusText • ${sourceApp.displayName}"
        }
    }
}
