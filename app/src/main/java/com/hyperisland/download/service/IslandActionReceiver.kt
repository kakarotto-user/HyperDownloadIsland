package com.hyperisland.download.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class IslandActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_DISMISS_ISLAND) {
            DownloadCoordinator.clearAll(context.applicationContext)
        }
    }

    companion object {
        const val ACTION_DISMISS_ISLAND = "com.hyperisland.download.ACTION_DISMISS_ISLAND"
    }
}
