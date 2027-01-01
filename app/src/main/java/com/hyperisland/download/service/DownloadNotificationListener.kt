package com.hyperisland.download.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hyperisland.download.parser.DownloadNotificationParser
import com.hyperisland.download.util.AppPrefs
import com.hyperisland.download.util.DebugLogStore

class DownloadNotificationListener : NotificationListenerService() {

    override fun onCreate() {
        super.onCreate()
        DirectPackageInstallerMonitor.start(this)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        DirectPackageInstallerMonitor.start(this)
        DebugLogStore.log("Listener", "Cầu nối thông báo Chrome/CH Play đã kết nối")
        activeNotifications?.forEach { sbn ->
            handleNotification(sbn)
        }
    }

    override fun onListenerDisconnected() {
        isConnected = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        handleNotification(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        DownloadCoordinator.onRemoved(this, "notif_${sbn.key}")
    }

    private fun handleNotification(sbn: StatusBarNotification) {
        val parsed = DownloadNotificationParser.parse(this, sbn)
        if (parsed == null) {
            DownloadCoordinator.onRemoved(this, "notif_${sbn.key}")
            return
        }

        if (!AppPrefs.isEnabled(this, parsed.sourceApp)) {
            DownloadCoordinator.onRemoved(this, "notif_${sbn.key}")
            return
        }

        DownloadCoordinator.onUpdate(this, parsed)
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false
            private set
    }
}
