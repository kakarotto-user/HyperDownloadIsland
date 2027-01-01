package com.hyperisland.download.service

import android.content.Context
import com.hyperisland.download.island.NativeHyperIslandManager
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.util.DebugLogStore
import java.util.concurrent.ConcurrentHashMap

object DownloadCoordinator {

    private val activeDownloads = ConcurrentHashMap<String, DownloadInfo>()
    private val lastRenderTime = ConcurrentHashMap<String, Long>()
    private val lastRenderPercent = ConcurrentHashMap<String, Int>()
    private const val MIN_UPDATE_INTERVAL_MS = 350L

    fun onUpdate(context: Context, info: DownloadInfo) {
        val existing = activeDownloads[info.key]

        // Find matching peer from same source app (e.g. Direct PackageInstaller + Play Store Notification)
        val peer = activeDownloads.values.firstOrNull {
            it.key != info.key && (
                it.title.equals(info.title, ignoreCase = true) ||
                    (it.sourceApp == info.sourceApp && it.isDirect != info.isDirect)
                )
        }

        val bestTitle = when {
            !DirectPackageInstallerMonitor.isGenericTitle(info.title) -> info.title
            existing != null && !DirectPackageInstallerMonitor.isGenericTitle(existing.title) -> existing.title
            peer != null && !DirectPackageInstallerMonitor.isGenericTitle(peer.title) -> peer.title
            else -> info.title
        }

        val merged = info.copy(
            title = bestTitle,
            iconBitmap = info.iconBitmap ?: existing?.iconBitmap ?: peer?.iconBitmap,
            sizeText = info.sizeText ?: existing?.sizeText ?: peer?.sizeText,
            targetPackageName = info.targetPackageName ?: existing?.targetPackageName ?: peer?.targetPackageName
        )

        activeDownloads[merged.key] = merged

        val now = System.currentTimeMillis()
        val prevTime = lastRenderTime[merged.key] ?: 0L
        val prevPercent = lastRenderPercent[merged.key] ?: -999

        val shouldThrottle = !merged.isFinished &&
            merged.percent == prevPercent &&
            (now - prevTime) < MIN_UPDATE_INTERVAL_MS

        if (shouldThrottle) return

        lastRenderTime[merged.key] = now
        lastRenderPercent[merged.key] = merged.percent

        val modeTag = if (merged.isDirect) "Direct" else "Bridge"
        DebugLogStore.log(modeTag, "${merged.title} -> ${merged.formatDetailLine()}")

        renderLatest(context)

        if (merged.isFinished) {
            activeDownloads.remove(merged.key)
            lastRenderTime.remove(merged.key)
            lastRenderPercent.remove(merged.key)
        }
    }

    fun onRemoved(context: Context, key: String) {
        if (activeDownloads.remove(key) != null) {
            lastRenderTime.remove(key)
            lastRenderPercent.remove(key)
            DebugLogStore.log("Done", "Kết thúc phiên $key")
            renderLatest(context)
        }
    }

    fun clearAll(context: Context) {
        activeDownloads.clear()
        lastRenderTime.clear()
        lastRenderPercent.clear()
        NativeHyperIslandManager.dismiss(context)
    }

    private fun renderLatest(context: Context) {
        val latest = activeDownloads.values.maxWithOrNull(
            compareBy<DownloadInfo> { it.timestamp }.thenBy { if (it.isDirect) 1 else 0 }
        )
        if (latest != null) {
            NativeHyperIslandManager.showOrUpdate(context.applicationContext, latest)
        } else {
            NativeHyperIslandManager.dismiss(context.applicationContext)
        }
    }
}
