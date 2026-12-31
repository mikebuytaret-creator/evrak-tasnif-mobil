package com.omniexplorer.mobile

import android.app.Application
import com.omniexplorer.mobile.data.local.BackupManager
import com.omniexplorer.mobile.data.local.SecureKeyStore
import com.omniexplorer.mobile.data.local.SyncPreferences
import com.omniexplorer.mobile.data.local.VaultStorageManager
import com.omniexplorer.mobile.data.remote.DesktopSyncClient
import com.omniexplorer.mobile.data.remote.GeminiAiClient

class OmniExplorerApp : Application() {
    lateinit var vaultStorage: VaultStorageManager
        private set
    lateinit var backupManager: BackupManager
        private set
    lateinit var syncPreferences: SyncPreferences
        private set
    lateinit var syncClient: DesktopSyncClient
        private set
    lateinit var secureKeyStore: SecureKeyStore
        private set
    lateinit var geminiAiClient: GeminiAiClient
        private set

    override fun onCreate() {
        super.onCreate()
        vaultStorage = VaultStorageManager(this)
        backupManager = BackupManager(this, vaultStorage)
        syncPreferences = SyncPreferences(this)
        syncClient = DesktopSyncClient()
        secureKeyStore = SecureKeyStore(this)
        geminiAiClient = GeminiAiClient()
    }
}
