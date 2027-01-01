package com.hyperisland.download.service

import android.content.Context
import android.content.pm.PackageInstaller
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.model.SourceApp
import com.hyperisland.download.util.AppPrefs
import com.hyperisland.download.util.DebugLogStore
import com.hyperisland.download.util.IconResolver
import com.hyperisland.download.util.SizeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Connects DIRECTLY to Android's PackageInstaller subsystem (no notification reading needed)
 * to observe Google Play Store, GetApps, and APK download/install sessions in real time.
 */
object DirectPackageInstallerMonitor {

    private val GENERIC_LABELS = setOf(
        "downloading", "installing", "updating", "pending", "download",
        "đang tải", "đang cài đặt", "đang cập nhật", "đang chờ"
    )

    private data class CachedSession(
        val title: String,
        val sourceApp: SourceApp,
        val packageName: String?,
        val iconBitmap: Bitmap?,
        val totalBytes: Long
    )

    @Volatile
    var isRegistered: Boolean = false
        private set

    private var callback: PackageInstaller.SessionCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionCache = ConcurrentHashMap<Int, CachedSession>()

    @Synchronized
    fun start(context: Context) {
        if (isRegistered) return
        val appContext = context.applicationContext
        val installer = appContext.packageManager.packageInstaller

        val cb = object : PackageInstaller.SessionCallback() {
            override fun onCreated(sessionId: Int) {
                handleSessionUpdate(appContext, installer, sessionId, null)
            }

            override fun onBadgingChanged(sessionId: Int) {
                handleSessionUpdate(appContext, installer, sessionId, null)
            }

            override fun onActiveChanged(sessionId: Int, active: Boolean) {
                if (active) {
                    handleSessionUpdate(appContext, installer, sessionId, null)
                }
            }

            override fun onProgressChanged(sessionId: Int, progress: Float) {
                handleSessionUpdate(appContext, installer, sessionId, progress)
            }

            override fun onFinished(sessionId: Int, success: Boolean) {
                val key = "direct_session_$sessionId"
                val cached = sessionCache.remove(sessionId)
                if (success && cached != null) {
                    DownloadCoordinator.onUpdate(
                        appContext,
                        DownloadInfo(
                            key = key,
                            sourceApp = cached.sourceApp,
                            title = cached.title,
                            percent = 100,
                            sizeText = cached.totalBytes.takeIf { it > 0L }?.let { SizeFormatter.formatBytes(it) },
                            statusText = "Đã cài đặt",
                            isIndeterminate = false,
                            isFinished = true,
                            isDirect = true,
                            targetPackageName = cached.packageName,
                            iconBitmap = cached.iconBitmap
                        )
                    )
                } else {
                    DownloadCoordinator.onRemoved(appContext, key)
                }
            }
        }

        try {
            installer.registerSessionCallback(cb, mainHandler)
            callback = cb
            isRegistered = true
            DebugLogStore.log("Direct", "Đã kết nối trực tiếp PackageInstaller (CH Play / Cài đặt)")

            installer.allSessions.forEach { session ->
                if (session.isActive) {
                    handleSessionUpdate(appContext, installer, session.sessionId, session.progress)
                }
            }
        } catch (e: Exception) {
            isRegistered = false
            DebugLogStore.log("DirectErr", e.message ?: "Không thể đăng ký PackageInstaller")
        }
    }

    private fun handleSessionUpdate(
        context: Context,
        installer: PackageInstaller,
        sessionId: Int,
        progressOverride: Float?
    ) {
        if (!AppPrefs.isDirectInstallerEnabled(context)) return

        val info = try {
            installer.getSessionInfo(sessionId)
        } catch (_: Exception) {
            null
        } ?: return

        val source = SourceApp.fromPackage(info.installerPackageName) ?: SourceApp.INSTALLER
        val rawProgress = progressOverride ?: info.progress
        val percent = (rawProgress * 100f).roundToInt().coerceIn(0, 100)
        val totalBytes = info.size
        val sizeText = if (totalBytes > 0L) {
            val downloaded = (totalBytes.toDouble() * rawProgress.coerceIn(0f, 1f)).toLong()
            SizeFormatter.formatBytesPair(downloaded, totalBytes)
        } else {
            null
        }

        val prev = sessionCache[sessionId]
        val resolvedTitle = resolveTitle(context, info)
        val title = when {
            resolvedTitle != null && !isGenericTitle(resolvedTitle) -> resolvedTitle
            prev != null && !isGenericTitle(prev.title) -> prev.title
            resolvedTitle != null -> resolvedTitle
            else -> "Đang tải ứng dụng"
        }

        val icon = info.appIcon
            ?: IconResolver.resolveAppIcon(context, info.appPackageName)
            ?: prev?.iconBitmap

        sessionCache[sessionId] = CachedSession(
            title = title,
            sourceApp = source,
            packageName = info.appPackageName ?: prev?.packageName,
            iconBitmap = icon,
            totalBytes = if (totalBytes > 0L) totalBytes else (prev?.totalBytes ?: -1L)
        )

        val statusText = when {
            percent >= 95 -> "Đang cài đặt"
            percent > 0 -> "Đang tải"
            else -> "Đang chuẩn bị"
        }

        DownloadCoordinator.onUpdate(
            context,
            DownloadInfo(
                key = "direct_session_$sessionId",
                sourceApp = source,
                title = title,
                percent = percent,
                sizeText = sizeText,
                statusText = statusText,
                isIndeterminate = false,
                isFinished = false,
                isDirect = true,
                targetPackageName = info.appPackageName ?: prev?.packageName,
                iconBitmap = icon
            )
        )
    }

    fun isGenericTitle(title: String?): Boolean {
        val clean = title?.trim()?.lowercase() ?: return true
        return clean.isBlank() ||
            clean in GENERIC_LABELS ||
            clean == "đang tải ứng dụng" ||
            clean == "đang cài đặt ứng dụng"
    }

    private fun resolveTitle(context: Context, info: PackageInstaller.SessionInfo?): String? {
        val label = info?.appLabel?.toString()?.trim()
        if (!label.isNullOrBlank() && !isGenericTitle(label)) return label

        val pkg = info?.appPackageName
        if (!pkg.isNullOrBlank()) {
            try {
                val appInfo = context.packageManager.getApplicationInfo(pkg, 0)
                val appName = context.packageManager.getApplicationLabel(appInfo).toString()
                if (appName.isNotBlank()) return appName
            } catch (_: Exception) {
            }
            val pretty = pkg.substringAfterLast('.')
                .replaceFirstChar { it.uppercaseChar() }
            if (pretty.isNotBlank()) return pretty
        }
        return label?.takeIf { it.isNotBlank() }
    }
}
