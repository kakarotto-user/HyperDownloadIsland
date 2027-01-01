package com.hyperisland.download

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.model.SourceApp
import com.hyperisland.download.service.DownloadNotificationListener
import com.hyperisland.download.service.MediaIslandService
import com.hyperisland.download.util.AppPrefs
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvListenerStatus: TextView
    private lateinit var btnOpenListenerSettings: MaterialButton
    private lateinit var btnNotificationPerm: MaterialButton
    private lateinit var switchPlayStore: SwitchMaterial
    private lateinit var switchChrome: SwitchMaterial
    private lateinit var switchDownloadMgr: SwitchMaterial
    private lateinit var btnTestIsland: MaterialButton
    private lateinit var btnStopIsland: MaterialButton

    private val handler = Handler(Looper.getMainLooper())
    private var simPercent = 0
    private var isSimulating = false

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshPermissionStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvListenerStatus = findViewById(R.id.tvListenerStatus)
        btnOpenListenerSettings = findViewById(R.id.btnOpenListenerSettings)
        btnNotificationPerm = findViewById(R.id.btnNotificationPerm)
        switchPlayStore = findViewById(R.id.switchPlayStore)
        switchChrome = findViewById(R.id.switchChrome)
        switchDownloadMgr = findViewById(R.id.switchDownloadMgr)
        btnTestIsland = findViewById(R.id.btnTestIsland)
        btnStopIsland = findViewById(R.id.btnStopIsland)

        setupSwitches()
        setupButtons()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun setupSwitches() {
        switchPlayStore.isChecked = AppPrefs.isEnabled(this, SourceApp.PLAY_STORE)
        switchChrome.isChecked = AppPrefs.isEnabled(this, SourceApp.CHROME)
        switchDownloadMgr.isChecked = AppPrefs.isEnabled(this, SourceApp.DOWNLOAD_MANAGER)

        switchPlayStore.setOnCheckedChangeListener { _, isChecked ->
            AppPrefs.setEnabled(this, SourceApp.PLAY_STORE, isChecked)
        }
        switchChrome.setOnCheckedChangeListener { _, isChecked ->
            AppPrefs.setEnabled(this, SourceApp.CHROME, isChecked)
        }
        switchDownloadMgr.setOnCheckedChangeListener { _, isChecked ->
            AppPrefs.setEnabled(this, SourceApp.DOWNLOAD_MANAGER, isChecked)
        }
    }

    private fun setupButtons() {
        btnOpenListenerSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        btnNotificationPerm.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        btnTestIsland.setOnClickListener {
            startSimulation()
        }

        btnStopIsland.setOnClickListener {
            stopSimulation()
            MediaIslandService.stop(this)
        }
    }

    private fun refreshPermissionStatus() {
        val listenerEnabled = isNotificationListenerEnabled()
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        tvListenerStatus.text = if (listenerEnabled && notifGranted) {
            "Trạng thái: Đã sẵn sàng (Đang lắng nghe CH Play & Chrome)"
        } else {
            buildString {
                append("Cần cấp quyền: ")
                val missing = mutableListOf<String>()
                if (!listenerEnabled) missing.add("Đọc thông báo")
                if (!notifGranted) missing.add("Gửi thông báo")
                append(missing.joinToString(", "))
            }
        }

        btnNotificationPerm.isEnabled = !notifGranted
        btnNotificationPerm.text = if (notifGranted) "Đã cấp quyền thông báo" else "Cấp quyền gửi thông báo"
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?: return false
        val target = ComponentName(this, DownloadNotificationListener::class.java).flattenToString()
        return flat.split(":").any { TextUtils.equals(it, target) }
    }

    private fun startSimulation() {
        stopSimulation()
        isSimulating = true
        simPercent = 0
        val totalGb = 2.5

        val runnable = object : Runnable {
            override fun run() {
                if (!isSimulating) return
                val downloadedMb = (simPercent / 100.0) * (totalGb * 1024.0)
                val sizeStr = if (downloadedMb >= 1024.0) {
                    String.format(Locale.US, "%.2fgb/%.1fgb", downloadedMb / 1024.0, totalGb)
                } else {
                    String.format(Locale.US, "%.2fmb/%.1fgb", downloadedMb, totalGb)
                }

                val info = DownloadInfo(
                    key = "sim_test",
                    sourceApp = SourceApp.PLAY_STORE,
                    title = "Genshin Impact (Test)",
                    percent = simPercent,
                    sizeText = sizeStr,
                    statusText = "Đang tải",
                    isIndeterminate = false
                )
                MediaIslandService.update(this@MainActivity, info)

                if (simPercent < 100) {
                    simPercent += 4
                    if (simPercent > 100) simPercent = 100
                    handler.postDelayed(this, 600L)
                } else {
                    isSimulating = false
                    handler.postDelayed({
                        MediaIslandService.stop(this@MainActivity)
                    }, 2000L)
                }
            }
        }
        handler.post(runnable)
    }

    private fun stopSimulation() {
        isSimulating = false
        handler.removeCallbacksAndMessages(null)
    }
}
