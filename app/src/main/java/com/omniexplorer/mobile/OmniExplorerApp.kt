package com.omniexplorer.mobile

import android.app.Application
import com.omniexplorer.mobile.data.local.SyncPreferences
import com.omniexplorer.mobile.data.local.VaultStorageManager
import com.omniexplorer.mobile.data.remote.DesktopSyncClient

class OmniExplorerApp : Application() {
    lateinit var vaultStorage: VaultStorageManager
        private set
    lateinit var syncPreferences: SyncPreferences
        private set
    lateinit var syncClient: DesktopSyncClient
        private set

    override fun onCreate() {
        super.onCreate()
        vaultStorage = VaultStorageManager(this)
        syncPreferences = SyncPreferences(this)
        syncClient = DesktopSyncClient()
    }
}
