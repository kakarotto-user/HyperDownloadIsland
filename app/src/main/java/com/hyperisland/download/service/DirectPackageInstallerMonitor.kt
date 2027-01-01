package com.hyperisland.download.service

import android.content.Context
import android.content.pm.PackageInstaller
import android.os.Handler
import android.os.Looper
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.model.SourceApp
import com.hyperisland.download.util.AppPrefs
import com.hyperisland.download.util.DebugLogStore
import com.hyperisland.download.util.IconResolver
import com.hyperisland.download.util.SizeFormatter
import kotlin.math.roundToInt

/**
 * Connects DIRECTLY to Android's PackageInstaller subsystem (no notification reading needed)
 * to observe Google Play Store, GetApps, and APK download/install sessions in real time.
 */
object DirectPackageInstallerMonitor {

    @Volatile
    var isRegistered: Boolean = false
        private set

    private var callback: PackageInstaller.SessionCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())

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
                if (success) {
                    val info = installer.getSessionInfo(sessionId)
                    val title = resolveTitle(appContext, info)
                    val source = SourceApp.fromPackage(info?.installerPackageName) ?: SourceApp.PLAY_STORE
                    DownloadCoordinator.onUpdate(
                        appContext,
                        DownloadInfo(
                            key = key,
                            sourceApp = source,
                            title = title,
                            percent = 100,
                            sizeText = info?.size?.takeIf { it > 0L }?.let { SizeFormatter.formatBytes(it) },
                            statusText = "Đã cài đặt",
                            isIndeterminate = false,
                            isFinished = true,
                            isDirect = true,
                            targetPackageName = info?.appPackageName,
                            iconBitmap = info?.appIcon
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

            // Pick up any already active sessions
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

        val title = resolveTitle(context, info)
        val icon = info.appIcon ?: IconResolver.resolveAppIcon(context, info.appPackageName)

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
                targetPackageName = info.appPackageName,
                iconBitmap = icon
            )
        )
    }

    private fun resolveTitle(context: Context, info: PackageInstaller.SessionInfo?): String {
        val label = info?.appLabel?.toString()?.trim()
        if (!label.isNullOrBlank()) return label

        val pkg = info?.appPackageName
        if (!pkg.isNullOrBlank()) {
            try {
                val appInfo = context.packageManager.getApplicationInfo(pkg, 0)
                val appName = context.packageManager.getApplicationLabel(appInfo).toString()
                if (appName.isNotBlank()) return appName
            } catch (_: Exception) {
            }
            return pkg.substringAfterLast('.')
        }
        return "Đang cài đặt ứng dụng"
    }
}
