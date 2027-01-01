package com.hyperisland.download

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.hyperisland.download.island.NativeHyperIslandManager
import com.hyperisland.download.model.DownloadInfo
import com.hyperisland.download.model.SourceApp
import com.hyperisland.download.service.BackgroundMonitorService
import com.hyperisland.download.service.DirectPackageInstallerMonitor
import com.hyperisland.download.service.DownloadCoordinator
import com.hyperisland.download.service.DownloadNotificationListener
import com.hyperisland.download.util.AppPrefs
import com.hyperisland.download.util.DebugLogStore
import com.hyperisland.download.util.IconResolver
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvDiagnostics: TextView
    private lateinit var btnAppNotifSettings: MaterialButton
    private lateinit var btnBatterySettings: MaterialButton
    private lateinit var btnNotificationPerm: MaterialButton
    private lateinit var btnOpenListenerSettings: MaterialButton
    private lateinit var switchKeepAlive: SwitchMaterial
    private lateinit var switchDirectInstaller: SwitchMaterial
    private lateinit var switchPlayStore: SwitchMaterial
    private lateinit var switchChrome: SwitchMaterial
    private lateinit var switchDownloadMgr: SwitchMaterial
    private lateinit var btnTestIsland: MaterialButton
    private lateinit var btnStopIsland: MaterialButton
    private lateinit var tvLiveLog: TextView
    private lateinit var btnClearLog: MaterialButton

    private val handler = Handler(Looper.getMainLooper())
    private var simPercent = 0
    private var isSimulating = false

    private val logObserver: () -> Unit = {
        runOnUiThread {
            tvLiveLog.text = DebugLogStore.getLogText()
        }
    }

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && AppPrefs.isBackgroundKeepAliveEnabled(this)) {
            BackgroundMonitorService.start(this)
        }
        refreshDiagnostics()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val rootView = findViewById<android.view.View>(R.id.rootScrollView)
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        DirectPackageInstallerMonitor.start(this)

        tvDiagnostics = findViewById(R.id.tvDiagnostics)
        btnAppNotifSettings = findViewById(R.id.btnAppNotifSettings)
        btnBatterySettings = findViewById(R.id.btnBatterySettings)
        btnNotificationPerm = findViewById(R.id.btnNotificationPerm)
        btnOpenListenerSettings = findViewById(R.id.btnOpenListenerSettings)
        switchKeepAlive = findViewById(R.id.switchKeepAlive)
        switchDirectInstaller = findViewById(R.id.switchDirectInstaller)
        switchPlayStore = findViewById(R.id.switchPlayStore)
        switchChrome = findViewById(R.id.switchChrome)
        switchDownloadMgr = findViewById(R.id.switchDownloadMgr)
        btnTestIsland = findViewById(R.id.btnTestIsland)
        btnStopIsland = findViewById(R.id.btnStopIsland)
        tvLiveLog = findViewById(R.id.tvLiveLog)
        btnClearLog = findViewById(R.id.btnClearLog)

        setupSwitches()
        setupButtons()
        DebugLogStore.addListener(logObserver)
        tvLiveLog.text = DebugLogStore.getLogText()

        ensureBackgroundServiceIfEnabled()
    }

    override fun onResume() {
        super.onResume()
        ensureBackgroundServiceIfEnabled()
        refreshDiagnostics()
    }

    override fun onDestroy() {
        DebugLogStore.removeListener(logObserver)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun ensureBackgroundServiceIfEnabled() {
        if (AppPrefs.isBackgroundKeepAliveEnabled(this) && hasNotificationPermission() && !BackgroundMonitorService.isRunning) {
            BackgroundMonitorService.start(this)
        }
    }

    private fun setupSwitches() {
        switchKeepAlive.isChecked = AppPrefs.isBackgroundKeepAliveEnabled(this)
        switchDirectInstaller.isChecked = AppPrefs.isDirectInstallerEnabled(this)
        switchPlayStore.isChecked = AppPrefs.isEnabled(this, SourceApp.PLAY_STORE)
        switchChrome.isChecked = AppPrefs.isEnabled(this, SourceApp.CHROME)
        switchDownloadMgr.isChecked = AppPrefs.isEnabled(this, SourceApp.DOWNLOAD_MANAGER)

        switchKeepAlive.setOnCheckedChangeListener { _, isChecked ->
            AppPrefs.setBackgroundKeepAliveEnabled(this, isChecked)
            if (isChecked) {
                BackgroundMonitorService.start(this)
            } else {
                BackgroundMonitorService.stop(this)
            }
            refreshDiagnostics()
        }
        switchDirectInstaller.setOnCheckedChangeListener { _, isChecked ->
            AppPrefs.setDirectInstallerEnabled(this, isChecked)
        }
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
        btnAppNotifSettings.setOnClickListener {
            openLiveUpdatesSettings()
        }

        btnBatterySettings.setOnClickListener {
            requestIgnoreBatteryOptimizations()
        }

        btnNotificationPerm.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        btnOpenListenerSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        btnTestIsland.setOnClickListener {
            startSimulation()
        }

        btnStopIsland.setOnClickListener {
            stopSimulation()
            DownloadCoordinator.clearAll(this)
        }

        btnClearLog.setOnClickListener {
            DebugLogStore.clear()
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimizations() {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = "package:$packageName".toUri()
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }

    private fun openLiveUpdatesSettings() {
        val intents = listOf(
            Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            },
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            },
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:$packageName".toUri()
            }
        )
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun refreshDiagnostics() {
        val canPromote = NativeHyperIslandManager.canPostPromotedNotifications(this)
        val directActive = DirectPackageInstallerMonitor.isRegistered
        val bgRunning = BackgroundMonitorService.isRunning
        val ignoringBattery = isIgnoringBatteryOptimizations()
        val listenerEnabled = isNotificationListenerEnabled()
        val listenerBound = DownloadNotificationListener.isConnected
        val notifGranted = hasNotificationPermission()

        tvDiagnostics.text = buildString {
            append("• Android API: ${Build.VERSION.SDK_INT} (${Build.MANUFACTURER})\n")
            append("• Live Updates / Hyper Island: ")
            append(if (canPromote) "Đã bật ✓\n" else "Chưa bật (Bấm nút xanh bên dưới)\n")
            append("• Chống đóng băng nền: ")
            append(if (bgRunning) "Đang chạy ✓ (tự nhảy từ CH Play)\n" else "Đang tắt\n")
            append("• Không giới hạn pin: ")
            append(if (ignoringBattery) "Đã bật ✓\n" else "Chưa bật (nên bật để không bị đóng băng)\n")
            append("• Kết nối thẳng CH Play: ")
            append(if (directActive) "Đang chạy ✓\n" else "Chưa kích hoạt\n")
            append("• Cầu nối Chrome & dung lượng CH Play: ")
            append(
                when {
                    listenerEnabled && listenerBound -> "Đã kết nối ✓"
                    listenerEnabled -> "Đã cấp quyền (đang chờ gắn)"
                    else -> "Chưa cấp quyền Đọc thông báo"
                }
            )
        }

        btnNotificationPerm.isEnabled = !notifGranted
        btnNotificationPerm.text = if (notifGranted) "Đã cấp quyền gửi thông báo ✓" else "Cấp quyền gửi thông báo"

        btnBatterySettings.isEnabled = !ignoringBattery
        btnBatterySettings.text = if (ignoringBattery) "Đã bỏ giới hạn pin ✓" else "Bỏ giới hạn pin (Không bị đóng băng)"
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
        simPercent = 4
        val totalGb = 2.5
        val playIcon = IconResolver.resolveAppIcon(this, SourceApp.PLAY_STORE.packageName)

        DebugLogStore.log("Test", "Bắt đầu chạy thử Android 16 Live Updates (Hyper Island không sóng nhạc)")

        val runnable = object : Runnable {
            override fun run() {
                if (!isSimulating) return
                val downloadedMb = (simPercent / 100.0) * (totalGb * 1024.0)
                val sizeStr = if (downloadedMb >= 1024.0) {
                    String.format(Locale.US, "%.2fgb/%.1fgb", downloadedMb / 1024.0, totalGb)
                } else {
                    String.format(Locale.US, "%.2fmb/%.1fgb", downloadedMb, totalGb)
                }

                val isDone = simPercent >= 100
                val info = DownloadInfo(
                    key = "sim_live_test",
                    sourceApp = SourceApp.PLAY_STORE,
                    title = "Genshin Impact (Test)",
                    percent = simPercent,
                    sizeText = sizeStr,
                    statusText = if (isDone) "Đã tải xong" else "Đang tải",
                    isIndeterminate = false,
                    isFinished = isDone,
                    isDirect = true,
                    iconBitmap = playIcon
                )
                NativeHyperIslandManager.showOrUpdate(this@MainActivity, info)

                if (!isDone) {
                    simPercent = (simPercent + 4).coerceAtMost(100)
                    handler.postDelayed(this, 600L)
                } else {
                    isSimulating = false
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
