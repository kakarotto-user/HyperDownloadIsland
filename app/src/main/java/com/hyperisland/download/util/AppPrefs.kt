package com.hyperisland.download.util

import android.content.Context
import com.hyperisland.download.model.SourceApp

object AppPrefs {
    private const val PREF_NAME = "hyper_download_prefs"
    private const val KEY_BG_KEEP_ALIVE = "bg_keep_alive_enabled"
    private const val KEY_DIRECT_INSTALLER = "monitor_direct_installer"
    private const val KEY_PLAY_STORE = "monitor_play_store"
    private const val KEY_CHROME = "monitor_chrome"
    private const val KEY_DOWNLOAD_MGR = "monitor_download_manager"

    fun isBackgroundKeepAliveEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_BG_KEEP_ALIVE, true)
    }

    fun setBackgroundKeepAliveEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_BG_KEEP_ALIVE, enabled).apply()
    }

    fun isDirectInstallerEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_DIRECT_INSTALLER, true)
    }

    fun setDirectInstallerEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_DIRECT_INSTALLER, enabled).apply()
    }

    fun isEnabled(context: Context, source: SourceApp): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return when (source) {
            SourceApp.PLAY_STORE -> prefs.getBoolean(KEY_PLAY_STORE, true)
            SourceApp.CHROME -> prefs.getBoolean(KEY_CHROME, true)
            SourceApp.DOWNLOAD_MANAGER -> prefs.getBoolean(KEY_DOWNLOAD_MGR, true)
            SourceApp.INSTALLER -> prefs.getBoolean(KEY_DIRECT_INSTALLER, true)
        }
    }

    fun setEnabled(context: Context, source: SourceApp, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val key = when (source) {
            SourceApp.PLAY_STORE -> KEY_PLAY_STORE
            SourceApp.CHROME -> KEY_CHROME
            SourceApp.DOWNLOAD_MANAGER -> KEY_DOWNLOAD_MGR
            SourceApp.INSTALLER -> KEY_DIRECT_INSTALLER
        }
        prefs.edit().putBoolean(key, enabled).apply()
    }
}
