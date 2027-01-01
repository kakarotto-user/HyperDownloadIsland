package com.hyperisland.download

import android.app.Application
import com.hyperisland.download.island.NativeHyperIslandManager
import com.hyperisland.download.service.DirectPackageInstallerMonitor

class HyperDownloadApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NativeHyperIslandManager.ensureChannel(this)
        DirectPackageInstallerMonitor.start(this)
    }
}
