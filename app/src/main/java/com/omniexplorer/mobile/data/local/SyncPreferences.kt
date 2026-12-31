package com.omniexplorer.mobile.data.local

import android.content.Context
import com.omniexplorer.mobile.data.model.DesktopConnectionConfig
import com.omniexplorer.mobile.data.model.SortMode
import com.omniexplorer.mobile.data.model.ViewMode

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

    fun loadSortMode(): SortMode {
        val raw = prefs.getString(KEY_SORT_MODE, SortMode.DEFAULT.name)
        return SortMode.entries.firstOrNull { it.name == raw } ?: SortMode.DEFAULT
    }

    fun saveSortMode(mode: SortMode) {
        prefs.edit().putString(KEY_SORT_MODE, mode.name).apply()
    }

    fun loadViewMode(): ViewMode {
        val raw = prefs.getString(KEY_VIEW_MODE, ViewMode.LIST.name)
        return ViewMode.entries.firstOrNull { it.name == raw } ?: ViewMode.LIST
    }

    fun saveViewMode(mode: ViewMode) {
        prefs.edit().putString(KEY_VIEW_MODE, mode.name).apply()
    }

    fun loadGridColumns(): Int {
        return prefs.getInt(KEY_GRID_COLUMNS, 3).coerceIn(2, 5)
    }

    fun saveGridColumns(columns: Int) {
        prefs.edit().putInt(KEY_GRID_COLUMNS, columns.coerceIn(2, 5)).apply()
    }

    companion object {
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_TOKEN = "token"
        private const val KEY_PIN = "pin"
        private const val KEY_TARGET_FOLDER = "target_folder"
        private const val KEY_SORT_MODE = "sort_mode"
        private const val KEY_VIEW_MODE = "view_mode"
        private const val KEY_GRID_COLUMNS = "grid_columns"
    }
}
