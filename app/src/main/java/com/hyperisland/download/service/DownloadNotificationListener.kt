package com.hyperisland.download.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.parser.DownloadNotificationParser
import com.hyperisland.download.util.AppPrefs
import java.util.concurrent.ConcurrentHashMap

class DownloadNotificationListener : NotificationListenerService() {

    private val activeDownloads = ConcurrentHashMap<String, DownloadInfo>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeNotifications?.forEach { sbn ->
            handleNotification(sbn)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        handleNotification(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (activeDownloads.remove(sbn.key) != null) {
            syncIslandState()
        }
    }

    private fun handleNotification(sbn: StatusBarNotification) {
        val parsed = DownloadNotificationParser.parse(sbn)
        if (parsed == null) {
            if (activeDownloads.remove(sbn.key) != null) {
                syncIslandState()
            }
            return
        }

        if (!AppPrefs.isEnabled(this, parsed.sourceApp)) {
            if (activeDownloads.remove(sbn.key) != null) {
                syncIslandState()
            }
            return
        }

        activeDownloads[sbn.key] = parsed
        syncIslandState()
    }

    private fun syncIslandState() {
        val latest = activeDownloads.values.maxByOrNull { it.timestamp }
        if (latest != null) {
            MediaIslandService.update(this, latest)
        } else {
            MediaIslandService.stop(this)
        }
    }
}
