package com.omniexplorer.mobile.data.local

import android.content.Context
import com.omniexplorer.mobile.data.model.DesktopConnectionConfig

class SyncPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("omni_sync_prefs", Context.MODE_PRIVATE)

    fun load(): DesktopConnectionConfig {
        return DesktopConnectionConfig(
            baseUrl = prefs.getString(KEY_BASE_URL, "").orEmpty(),
            token = prefs.getString(KEY_TOKEN, "").orEmpty(),
            pin = prefs.getString(KEY_PIN, "").orEmpty(),
            targetDesktopFolder = prefs.getString(KEY_TARGET_FOLDER, "telefondan indirilenler")
                ?: "telefondan indirilenler"
        )
    }

    fun save(config: DesktopConnectionConfig) {
        prefs.edit()
            .putString(KEY_BASE_URL, config.baseUrl.trimEnd('/'))
            .putString(KEY_TOKEN, config.token.trim())
            .putString(KEY_PIN, config.pin.trim())
            .putString(KEY_TARGET_FOLDER, config.targetDesktopFolder.trim().ifEmpty { "telefondan indirilenler" })
            .apply()
    }

    fun clearAuth() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_PIN)
            .apply()
    }

    companion object {
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_TOKEN = "token"
        private const val KEY_PIN = "pin"
        private const val KEY_TARGET_FOLDER = "target_folder"
    }
}
