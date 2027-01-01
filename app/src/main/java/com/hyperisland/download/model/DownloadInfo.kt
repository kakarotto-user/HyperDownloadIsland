package com.hyperisland.download.model

enum class SourceApp(
    val packageName: String,
    val displayName: String,
    val accentColor: Int
) {
    PLAY_STORE("com.android.vending", "CH Play", 0xFF00E676.toInt()),
    CHROME("com.android.chrome", "Chrome", 0xFF4285F4.toInt()),
    DOWNLOAD_MANAGER("com.android.providers.downloads", "Tải xuống", 0xFFFF9100.toInt());

    companion object {
        fun fromPackage(pkg: String): SourceApp? = entries.firstOrNull { it.packageName == pkg }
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
    val timestamp: Long = System.currentTimeMillis()
) {
    fun formatArtistLine(): String {
        val percentPart = if (percent in 0..100 && !isIndeterminate) "$percent%" else statusText
        return when {
            !sizeText.isNullOrBlank() -> "$percentPart • $sizeText"
            percent in 0..100 && !isIndeterminate -> "$percent% • ${sourceApp.displayName}"
            else -> "$statusText • ${sourceApp.displayName}"
        }
    }
}
