package com.omniexplorer.mobile.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.omniexplorer.mobile.OmniExplorerApp
import com.omniexplorer.mobile.data.local.MetadataManager
import com.omniexplorer.mobile.data.model.DesktopConnectionConfig
import com.omniexplorer.mobile.data.model.FileItem
import com.omniexplorer.mobile.data.model.SearchHit
import com.omniexplorer.mobile.data.model.SortMode
import com.omniexplorer.mobile.data.model.ViewMode
import com.omniexplorer.mobile.data.model.WorkspaceResponse
import com.omniexplorer.mobile.data.remote.DesktopSyncClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.util.Locale

data class VaultUiState(
    val tree: List<FileItem> = emptyList(),
    val totalFiles: Int = 0,
    val vaultSizeBytes: Long = 0L,
    val currentFolder: String = "",
    val searchQuery: String = "",
    val searchHits: List<SearchHit> = emptyList(),
    val expandedNotePaths: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val selectedFile: FileItem? = null,
    val viewerFiles: List<FileItem> = emptyList(),
    val syncConfig: DesktopConnectionConfig = DesktopConnectionConfig(),
    val isConnected: Boolean = false,
    val remoteWorkspace: WorkspaceResponse? = null,
    val remoteFolder: String = "",
    val isSyncLoading: Boolean = false,
    val syncStatusText: String? = null,
    // Gemini AI (user-supplied, Android Keystore encrypted)
    val hasApiKey: Boolean = false,
    val maskedApiKey: String? = null,
    val isAiSearching: Boolean = false,
    val aiSearchActive: Boolean = false,
    val aiSearchModel: String? = null,
    val isTranslating: Boolean = false,
    val isTestingApiKey: Boolean = false,
    val apiKeyTestMessage: String? = null,
    val apiKeyTestSuccess: Boolean? = null,
    // Sorting & Gallery View
    val sortMode: SortMode = SortMode.DEFAULT,
    val viewMode: ViewMode = ViewMode.LIST,
    val gridColumns: Int = 3,
    // Pending scanned JPEG pages for permanent manual cleanup/eraser
    val pendingScanPageUris: List<Uri> = emptyList()
) {
    val allFolders: List<String>
        get() {
            val result = mutableListOf("")
            fun visit(items: List<FileItem>) {
                for (item in items) {
                    if (item.isDirectory) {
                        result.add(item.path)
                        item.children?.let { visit(it) }
                    }
                }
            }
            visit(tree)
            return result
        }

    val allFiles: List<FileItem>
        get() {
            val result = mutableListOf<FileItem>()
            fun visit(items: List<FileItem>) {
                for (item in items) {
                    if (item.isDirectory) item.children?.let { visit(it) }
                    else result.add(item)
                }
            }
            visit(tree)
            return result
        }

    val currentEntries: List<FileItem>
        get() {
            val raw = if (currentFolder.isEmpty()) tree
            else findChildrenOfFolder(tree, currentFolder) ?: emptyList()
            return sortEntries(raw, sortMode)
        }

    private fun sortEntries(entries: List<FileItem>, mode: SortMode): List<FileItem> {
        val trLocale = Locale("tr", "TR")
        val folders = entries.filter { it.isDirectory }
        val files = entries.filter { !it.isDirectory }

        val sortedFolders = when (mode) {
            SortMode.NAME_DESC -> folders.sortedByDescending { it.name.lowercase(trLocale) }
            SortMode.DATE_DESC -> folders.sortedByDescending { parseMtimeMillis(it.mtime) }
            SortMode.DATE_ASC -> folders.sortedBy { parseMtimeMillis(it.mtime) }
            else -> folders.sortedBy { it.name.lowercase(trLocale) }
        }

        val sortedFiles = when (mode) {
            SortMode.DEFAULT -> files.sortedBy { it.name.lowercase(trLocale) }
            SortMode.NAME_DESC -> files.sortedByDescending { it.name.lowercase(trLocale) }
            SortMode.DATE_DESC -> files.sortedByDescending { parseMtimeMillis(it.mtime) }
            SortMode.DATE_ASC -> files.sortedBy { parseMtimeMillis(it.mtime) }
            SortMode.SIZE_DESC -> files.sortedByDescending { it.size ?: 0L }
            SortMode.SIZE_ASC -> files.sortedBy { it.size ?: 0L }
            SortMode.TYPE -> files.sortedWith(
                compareBy<FileItem>(
                    {
                        when {
                            it.isPdfFile -> 0
                            it.isImageFile -> 1
                            else -> 2
                        }
                    },
                    { it.name.lowercase(trLocale) }
                )
            )
        }

        return sortedFolders + sortedFiles
    }

    private fun parseMtimeMillis(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        return try {
            Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            0L
        }
    }

    val remoteCurrentEntries: List<FileItem>
        get() {
            val root = remoteWorkspace?.tree ?: return emptyList()
            if (remoteFolder.isEmpty()) return root
            return findChildrenOfFolder(root, remoteFolder) ?: emptyList()
        }

    val localPathsSet: Set<String>
        get() = allFiles.map { MetadataManager.normalizeRelPath(it.path) }.toSet()

    private fun findChildrenOfFolder(nodes: List<FileItem>, targetPath: String): List<FileItem>? {
        val clean = MetadataManager.normalizeRelPath(targetPath)
        for (node in nodes) {
            if (node.isDirectory) {
                if (MetadataManager.normalizeRelPath(node.path) == clean) return node.children.orEmpty()
                val nested = findChildrenOfFolder(node.children.orEmpty(), clean)
                if (nested != null) return nested
            }
        }
        return null
    }
}

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as OmniExplorerApp
    private val storage = app.vaultStorage
    private val backupManager = app.backupManager
    private val prefs = app.syncPreferences
    private val syncClient = app.syncClient
    private val keyStore = app.secureKeyStore
    private val aiClient = app.geminiAiClient

    private val _uiState = MutableStateFlow(
        VaultUiState(
            syncConfig = prefs.load(),
            hasApiKey = keyStore.hasApiKey(),
            maskedApiKey = keyStore.getMaskedPreview(),
            sortMode = prefs.loadSortMode(),
            viewMode = prefs.loadViewMode(),
            gridColumns = prefs.loadGridColumns()
        )
    )
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    init {
        refreshVault()
    }

    fun refreshVault() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val (tree, count) = storage.scanVault()
            val (_, sizeBytes) = backupManager.getVaultStats()
            _uiState.update { state ->
                val hits = if (state.searchQuery.isNotBlank() && !state.aiSearchActive) {
                    storage.searchLocal(tree, state.searchQuery)
                } else if (state.aiSearchActive) {
                    val byPath = storage.flattenFiles(tree).associateBy { it.path }
                    state.searchHits.mapNotNull { h -> byPath[h.item.path]?.let { h.copy(item = it) } }
                } else emptyList()
                val allFlattened = storage.flattenFiles(tree)
                val updatedSelected = state.selectedFile?.let { sel ->
                    allFlattened.firstOrNull { it.path == sel.path }
                }
                val updatedViewerFiles = if (state.viewerFiles.isEmpty()) {
                    emptyList()
                } else {
                    val byPath = allFlattened.associateBy { it.path }
                    state.viewerFiles.mapNotNull { byPath[it.path] }
                }
                state.copy(
                    tree = tree,
                    totalFiles = count,
                    vaultSizeBytes = sizeBytes,
                    searchHits = hits,
                    selectedFile = updatedSelected,
                    viewerFiles = updatedViewerFiles,
                    isLoading = false
                )
            }
        }
    }

    fun navigateToFolder(path: String) {
        _uiState.update { it.copy(currentFolder = MetadataManager.normalizeRelPath(path)) }
    }

    fun setSortMode(mode: SortMode) {
        prefs.saveSortMode(mode)
        _uiState.update { it.copy(sortMode = mode) }
    }

    fun setViewMode(mode: ViewMode) {
        prefs.saveViewMode(mode)
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun toggleViewMode() {
        val next = if (_uiState.value.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
        setViewMode(next)
    }

    fun setGridColumns(columns: Int) {
        val clamped = columns.coerceIn(2, 5)
        if (clamped == _uiState.value.gridColumns) return
        prefs.saveGridColumns(clamped)
        _uiState.update { it.copy(gridColumns = clamped) }
    }

    fun setPendingScanPages(uris: List<Uri>) {
        _uiState.update { it.copy(pendingScanPageUris = uris) }
    }

    fun clearPendingScanPages() {
        _uiState.update { it.copy(pendingScanPageUris = emptyList()) }
    }

    fun savePdfFromCleanedFiles(
        pageFiles: List<File>,
        docName: String?,
        description: String?
    ) {
        if (pageFiles.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val folder = _uiState.value.currentFolder
            storage.buildPdfFromImageFiles(pageFiles, folder, docName, description)
                .onSuccess {
                    emitMessage("Temizlenmiş PDF kasaya kaydedildi.")
                    refreshVault()
                }
                .onFailure {
                    emitError(it.message ?: "PDF oluşturulamadı.")
                }
            pageFiles.forEach { runCatching { it.delete() } }
            _uiState.update { it.copy(isBusy = false, pendingScanPageUris = emptyList()) }
        }
    }

    fun navigateRemoteFolder(path: String) {
        _uiState.update { it.copy(remoteFolder = MetadataManager.normalizeRelPath(path)) }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { state ->
            val hits = if (query.isNotBlank()) storage.searchLocal(state.tree, query) else emptyList()
            state.copy(
                searchQuery = query,
                searchHits = hits,
                aiSearchActive = false,
                aiSearchModel = null
            )
        }
    }

    // --- Gemini AI (Keystore-encrypted key, never embedded in APK) ---

    fun saveApiKey(rawKey: String) {
        val clean = rawKey.trim()
        val ok = keyStore.saveApiKey(clean)
        if (ok) {
            _uiState.update {
                it.copy(
                    hasApiKey = keyStore.hasApiKey(),
                    maskedApiKey = keyStore.getMaskedPreview(),
                    apiKeyTestMessage = null,
                    apiKeyTestSuccess = null
                )
            }
            emitMessage(if (clean.isEmpty()) "API anahtarı silindi." else "API anahtarı şifreli olarak kaydedildi.")
        } else {
            emitError("API anahtarı kaydedilemedi.")
        }
    }

    fun clearApiKey() {
        keyStore.clearApiKey()
        _uiState.update {
            it.copy(
                hasApiKey = false,
                maskedApiKey = null,
                aiSearchActive = false,
                aiSearchModel = null,
                apiKeyTestMessage = null,
                apiKeyTestSuccess = null
            )
        }
        emitMessage("API anahtarı cihazdan kaldırıldı.")
    }

    fun clearApiKeyTestStatus() {
        _uiState.update { it.copy(apiKeyTestMessage = null, apiKeyTestSuccess = null) }
    }

    fun testApiKey(candidateKey: String? = null) {
        val effectiveKey = candidateKey?.trim()?.takeIf { it.isNotBlank() } ?: keyStore.getApiKey()
        if (effectiveKey.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    apiKeyTestMessage = "Lütfen önce bir Gemini API anahtarı girin.",
                    apiKeyTestSuccess = false
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingApiKey = true, apiKeyTestMessage = "Bağlantı test ediliyor...", apiKeyTestSuccess = null) }
            aiClient.testConnection(effectiveKey)
                .onSuccess { model ->
                    _uiState.update {
                        it.copy(
                            isTestingApiKey = false,
                            apiKeyTestMessage = "Bağlantı başarılı! ($model)",
                            apiKeyTestSuccess = true
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isTestingApiKey = false,
                            apiKeyTestMessage = err.message ?: "Bağlantı hatası.",
                            apiKeyTestSuccess = false
                        )
                    }
                }
        }
    }

    fun runAiSearch() {
        val query = _uiState.value.searchQuery.trim()
        if (query.isEmpty()) {
            emitError("Önce arama kutusuna ne aradığınızı yazın.")
            return
        }
        val apiKey = keyStore.getApiKey()
        if (apiKey.isNullOrBlank()) {
            val localHits = storage.searchLocal(_uiState.value.tree, query)
            _uiState.update {
                it.copy(searchHits = localHits, aiSearchActive = false, aiSearchModel = null)
            }
            emitError("AI arama için üstteki Ayarlar simgesinden Gemini API anahtarınızı ekleyin. Şu an yerel arama gösteriliyor.")
            return
        }
        val allFiles = _uiState.value.allFiles
        if (allFiles.isEmpty()) {
            emitMessage("Kasada henüz belge yok.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAiSearching = true) }
            aiClient.aiSearch(apiKey, query, allFiles)
                .onSuccess { outcome ->
                    _uiState.update {
                        it.copy(
                            isAiSearching = false,
                            searchHits = outcome.hits,
                            aiSearchActive = true,
                            aiSearchModel = outcome.model
                        )
                    }
                    if (outcome.hits.isEmpty()) {
                        emitMessage("Gemini AI alakalı bir belge bulamadı.")
                    } else {
                        emitMessage("Gemini AI ile ${outcome.hits.size} eşleşme bulundu (${outcome.model}).")
                    }
                }
                .onFailure { err ->
                    val localHits = storage.searchLocal(_uiState.value.tree, query)
                    _uiState.update {
                        it.copy(
                            isAiSearching = false,
                            searchHits = localHits,
                            aiSearchActive = false,
                            aiSearchModel = null
                        )
                    }
                    emitError("AI hatası, yerel arama devrede: ${err.message}")
                }
        }
    }

    fun switchToLocalSearch() {
        _uiState.update { state ->
            val hits = if (state.searchQuery.isNotBlank()) storage.searchLocal(state.tree, state.searchQuery) else emptyList()
            state.copy(searchHits = hits, aiSearchActive = false, aiSearchModel = null)
        }
    }

    fun translateFile(item: FileItem) {
        val apiKey = keyStore.getApiKey()
        if (apiKey.isNullOrBlank()) {
            emitError("Çeviri için ana ekrandaki Ayarlar simgesinden Gemini API anahtarınızı ekleyin.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTranslating = true) }
            val localFile = storage.getFile(item.path)
            aiClient.translateDocument(apiKey, localFile, item.mimeType)
                .onSuccess { translation ->
                    storage.metadataManager.updateTranslation(item.path, translation)
                    _uiState.update { state ->
                        val updatedSelected = if (state.selectedFile?.path == item.path) {
                            state.selectedFile.copy(translation = translation)
                        } else state.selectedFile
                        val updatedViewerFiles = state.viewerFiles.map { f ->
                            if (f.path == item.path) f.copy(translation = translation) else f
                        }
                        state.copy(
                            isTranslating = false,
                            selectedFile = updatedSelected,
                            viewerFiles = updatedViewerFiles
                        )
                    }
                    emitMessage("Belge Türkçeye çevrildi ve .workspace_meta.json içine kaydedildi.")
                    refreshVault()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isTranslating = false) }
                    emitError("Çeviri hatası: ${err.message}")
                }
        }
    }

    fun deleteFileTranslation(item: FileItem) {
        viewModelScope.launch {
            storage.metadataManager.deleteTranslation(item.path)
            _uiState.update { state ->
                val updatedSelected = if (state.selectedFile?.path == item.path) {
                    state.selectedFile.copy(translation = null)
                } else state.selectedFile
                val updatedViewerFiles = state.viewerFiles.map { f ->
                    if (f.path == item.path) f.copy(translation = null) else f
                }
                state.copy(selectedFile = updatedSelected, viewerFiles = updatedViewerFiles)
            }
            emitMessage("Çeviri silindi.")
            refreshVault()
        }
    }

    fun toggleNoteExpanded(path: String) {
        _uiState.update { state ->
            val next = state.expandedNotePaths.toMutableSet()
            if (!next.add(path)) next.remove(path)
            state.copy(expandedNotePaths = next)
        }
    }

    fun selectFile(item: FileItem?) {
        _uiState.update { it.copy(selectedFile = item) }
    }

    fun openFile(item: FileItem, siblings: List<FileItem>) {
        val list = siblings.ifEmpty { listOf(item) }
        _uiState.update { it.copy(selectedFile = item, viewerFiles = list) }
    }

    fun getLocalFile(relPath: String): File = storage.getFile(relPath)

    fun createTempCameraFile(): File = storage.createTempCameraFile("jpg")

    fun createFolder(name: String) {
        viewModelScope.launch {
            val parent = _uiState.value.currentFolder
            storage.createFolder(parent, name)
                .onSuccess {
                    emitMessage("\"$name\" klasörü oluşturuldu.")
                    refreshVault()
                }
                .onFailure { emitError(it.message) }
        }
    }

    fun importUris(uris: List<Uri>, description: String? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val folder = _uiState.value.currentFolder
            var successCount = 0
            var lastError: String? = null
            for (uri in uris) {
                storage.importFromUri(uri, folder, description = description)
                    .onSuccess { successCount++ }
                    .onFailure { lastError = it.message }
            }
            _uiState.update { it.copy(isBusy = false) }
            if (successCount > 0) {
                emitMessage("$successCount dosya uygulama klasörüne eklendi.")
                refreshVault()
            } else if (lastError != null) {
                emitError(lastError)
            }
        }
    }

    fun importScannedFile(
        source: File,
        docName: String?,
        description: String?,
        deleteSourceAfter: Boolean = true
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val folder = _uiState.value.currentFolder
            storage.importLocalFile(
                source = source,
                targetFolder = folder,
                preferredName = docName,
                description = description,
                deleteSourceAfter = deleteSourceAfter
            ).onSuccess {
                emitMessage("Belge kasaya kaydedildi.")
                refreshVault()
            }.onFailure {
                emitError(it.message)
            }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    fun importScannedUri(uri: Uri, docName: String?, description: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val folder = _uiState.value.currentFolder
            storage.importFromUri(
                uri = uri,
                targetFolder = folder,
                preferredName = docName,
                description = description
            ).onSuccess {
                emitMessage("Taranan PDF kasaya kaydedildi.")
                refreshVault()
            }.onFailure {
                emitError(it.message)
            }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    fun saveDescription(relPath: String, description: String) {
        viewModelScope.launch {
            storage.updateDescription(relPath, description.trim())
            emitMessage("Açıklama kaydedildi.")
            refreshVault()
        }
    }

    fun renameItem(item: FileItem, newName: String) {
        viewModelScope.launch {
            storage.renameItem(item.path, newName)
                .onSuccess { newRelPath ->
                    val updatedName = newRelPath.substringAfterLast('/')
                    // Keep DocumentViewer open and synced if the renamed file is in the active pager
                    _uiState.update { state ->
                        val nextSelected = if (state.selectedFile?.path == item.path) {
                            state.selectedFile.copy(path = newRelPath, name = updatedName)
                        } else state.selectedFile
                        val nextViewerFiles = state.viewerFiles.map { f ->
                            if (f.path == item.path) f.copy(path = newRelPath, name = updatedName) else f
                        }
                        state.copy(selectedFile = nextSelected, viewerFiles = nextViewerFiles)
                    }
                    emitMessage("Ad güncellendi.")
                    refreshVault()
                }
                .onFailure { emitError(it.message) }
        }
    }

    fun moveItem(item: FileItem, targetFolder: String) {
        viewModelScope.launch {
            storage.moveItem(item.path, targetFolder)
                .onSuccess {
                    emitMessage("Dosya taşındı.")
                    refreshVault()
                }
                .onFailure { emitError(it.message) }
        }
    }

    fun moveItems(items: List<FileItem>, targetFolder: String) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            var moved = 0
            var lastError: String? = null
            for (item in items) {
                storage.moveItem(item.path, targetFolder)
                    .onSuccess { moved++ }
                    .onFailure { lastError = it.message }
            }
            _uiState.update { it.copy(isBusy = false) }
            if (moved > 0) {
                emitMessage("$moved belge taşındı.")
                refreshVault()
            } else if (lastError != null) {
                emitError(lastError)
            }
        }
    }

    fun deleteItem(item: FileItem) {
        viewModelScope.launch {
            storage.deleteItem(item.path)
                .onSuccess {
                    _uiState.update { state ->
                        val oldIdx = state.viewerFiles.indexOfFirst { it.path == item.path }
                        val remaining = state.viewerFiles.filterNot { it.path == item.path }
                        val nextSelected = if (state.selectedFile?.path == item.path) {
                            when {
                                remaining.isEmpty() -> null
                                oldIdx >= remaining.size -> remaining.last()
                                oldIdx >= 0 -> remaining[oldIdx]
                                else -> null
                            }
                        } else state.selectedFile
                        state.copy(selectedFile = nextSelected, viewerFiles = remaining)
                    }
                    emitMessage("\"${item.name}\" silindi.")
                    refreshVault()
                }
                .onFailure { emitError(it.message) }
        }
    }

    fun deleteItems(items: List<FileItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            var deleted = 0
            var lastError: String? = null
            val deletedPaths = mutableSetOf<String>()
            for (item in items) {
                storage.deleteItem(item.path)
                    .onSuccess {
                        deleted++
                        deletedPaths.add(item.path)
                    }
                    .onFailure { lastError = it.message }
            }
            _uiState.update { state ->
                val remaining = state.viewerFiles.filterNot { it.path in deletedPaths }
                val nextSelected = if (state.selectedFile?.path in deletedPaths) null else state.selectedFile
                state.copy(isBusy = false, viewerFiles = remaining, selectedFile = nextSelected)
            }
            if (deleted > 0) {
                emitMessage("$deleted belge silindi.")
                refreshVault()
            } else if (lastError != null) {
                emitError(lastError)
            }
        }
    }

    // --- Desktop Wi-Fi Sync ---

    fun updateTargetDesktopFolder(folder: String) {
        val updated = _uiState.value.syncConfig.copy(targetDesktopFolder = folder)
        prefs.save(updated)
        _uiState.update { it.copy(syncConfig = updated) }
    }

    fun pairFromQr(rawQr: String) {
        val parsed = DesktopSyncClient.parsePairingUrl(rawQr)
        if (parsed == null) {
            emitError("Geçersiz QR kodu. Masaüstü 'Telefona Bağlan' ekranındaki QR kodu okutun.")
            return
        }
        val merged = parsed.copy(targetDesktopFolder = _uiState.value.syncConfig.targetDesktopFolder)
        prefs.save(merged)
        _uiState.update { it.copy(syncConfig = merged) }
        connectAndLoadDesktop(merged)
    }

    fun pairWithPin(rawHost: String, pin: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncLoading = true, syncStatusText = "PIN doğrulanıyor...") }
            val baseUrl = DesktopSyncClient.normalizeBaseUrl(rawHost)
            syncClient.verifyPin(baseUrl, pin)
                .onSuccess { token ->
                    val cfg = _uiState.value.syncConfig.copy(
                        baseUrl = baseUrl,
                        token = token,
                        pin = pin.trim()
                    )
                    prefs.save(cfg)
                    _uiState.update { it.copy(syncConfig = cfg) }
                    connectAndLoadDesktop(cfg)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSyncLoading = false, isConnected = false, syncStatusText = null) }
                    emitError(err.message ?: "Bilgisayara bağlanılamadı.")
                }
        }
    }

    fun connectAndLoadDesktop(configOverride: DesktopConnectionConfig? = null) {
        val cfg = configOverride ?: _uiState.value.syncConfig
        if (!cfg.isConfigured) {
            emitError("Önce QR kod okutun veya bilgisayar IP + PIN girin.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncLoading = true, syncStatusText = "Bilgisayar taranıyor...") }
            syncClient.fetchWorkspace(cfg)
                .onSuccess { workspace ->
                    _uiState.update {
                        it.copy(
                            isConnected = true,
                            remoteWorkspace = workspace,
                            isSyncLoading = false,
                            syncStatusText = "Bağlı • ${workspace.totalFiles} dosya bulundu"
                        )
                    }
                    emitMessage("Bilgisayar ile bağlantı kuruldu (${workspace.totalFiles} dosya).")
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isConnected = false,
                            isSyncLoading = false,
                            syncStatusText = err.message
                        )
                    }
                    emitError(err.message ?: "Bilgisayara erişilemedi.")
                }
        }
    }

    fun disconnectDesktop() {
        prefs.clearAuth()
        val cfg = _uiState.value.syncConfig.copy(token = "", pin = "")
        _uiState.update {
            it.copy(
                syncConfig = cfg,
                isConnected = false,
                remoteWorkspace = null,
                remoteFolder = "",
                syncStatusText = null
            )
        }
    }

    fun downloadRemoteFile(item: FileItem) {
        val cfg = _uiState.value.syncConfig
        if (!cfg.isConfigured) {
            emitError("Önce bilgisayara bağlanın.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncLoading = true, syncStatusText = "İndiriliyor: ${item.name}") }
            // Direct streaming download into the isolated vault
            val result = runCatching {
                val dest = storage.getFile(item.path)
                dest.parentFile?.let { if (!it.exists()) it.mkdirs() }
                val temp = File(dest.parentFile, "${dest.name}.part")
                syncClient.downloadFileTo(cfg, item.path, temp).getOrThrow()
                if (dest.exists()) dest.delete()
                if (!temp.renameTo(dest)) {
                    temp.copyTo(dest, overwrite = true)
                    temp.delete()
                }
                if (!item.description.isNullOrBlank() || item.translation != null) {
                    storage.metadataManager.upsertMetadata(
                        relPath = item.path,
                        description = item.description,
                        translation = item.translation,
                        remoteId = item.metadataId
                    )
                }
            }
            _uiState.update { it.copy(isSyncLoading = false, syncStatusText = null) }
            result.onSuccess {
                emitMessage("\"${item.name}\" açıklama/çevirisiyle kasaya indirildi.")
                refreshVault()
            }.onFailure {
                emitError(it.message ?: "İndirme hatası.")
            }
        }
    }

    fun syncRemoteMetadataOnly() {
        val remoteTree = _uiState.value.remoteWorkspace?.tree ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncLoading = true) }
            val localSet = _uiState.value.localPathsSet
            var synced = 0
            for (rf in storage.flattenFiles(remoteTree)) {
                val norm = MetadataManager.normalizeRelPath(rf.path)
                if (norm in localSet && (!rf.description.isNullOrBlank() || rf.translation != null)) {
                    storage.metadataManager.upsertMetadata(
                        relPath = rf.path,
                        description = rf.description,
                        translation = rf.translation,
                        remoteId = rf.metadataId
                    )
                    synced++
                }
            }
            _uiState.update { it.copy(isSyncLoading = false) }
            emitMessage("$synced dosyanın açıklama ve çevirisi güncellendi.")
            refreshVault()
        }
    }

    fun uploadFileToDesktop(item: FileItem) {
        val cfg = _uiState.value.syncConfig
        if (!cfg.isConfigured) {
            emitError("Önce bilgisayara bağlanın.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncLoading = true, syncStatusText = "Gönderiliyor: ${item.name}") }
            val localFile = storage.getFile(item.path)
            val targetFolder = cfg.targetDesktopFolder.ifBlank { "telefondan indirilenler" }
            syncClient.uploadFile(cfg, localFile, item, targetFolder)
                .onSuccess { resp ->
                    _uiState.update { it.copy(isSyncLoading = false, syncStatusText = null) }
                    emitMessage(resp.message ?: "\"${item.name}\" bilgisayara gönderildi.")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSyncLoading = false, syncStatusText = null) }
                    emitError(err.message ?: "Gönderim başarısız.")
                }
        }
    }

    fun uploadItemsToDesktop(items: List<FileItem>) {
        val cfg = _uiState.value.syncConfig
        if (!cfg.isConfigured) {
            emitError("Önce bilgisayara bağlanın.")
            return
        }
        if (items.isEmpty()) {
            emitError("Gönderilecek dosya seçilmedi.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncLoading = true, isBusy = true) }
            val targetFolder = cfg.targetDesktopFolder.ifBlank { "telefondan indirilenler" }
            var ok = 0
            for ((idx, item) in items.withIndex()) {
                _uiState.update { it.copy(syncStatusText = "Gönderiliyor (${idx + 1}/${items.size}): ${item.name}") }
                val res = syncClient.uploadFile(cfg, storage.getFile(item.path), item, targetFolder)
                if (res.isSuccess) ok++
            }
            _uiState.update { it.copy(isSyncLoading = false, isBusy = false, syncStatusText = null) }
            emitMessage("$ok / ${items.size} belge bilgisayara gönderildi.")
        }
    }

    fun uploadAllToDesktop() {
        uploadItemsToDesktop(_uiState.value.allFiles)
    }

    fun exportBackup(outputUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            backupManager.exportVaultToZip(outputUri)
                .onSuccess { count ->
                    emitMessage("ZIP yedek oluşturuldu ($count belge + tüm notlar).")
                }
                .onFailure { err ->
                    emitError(err.message ?: "Yedekleme başarısız.")
                }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    fun importBackup(inputUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            backupManager.importVaultFromZip(inputUri)
                .onSuccess { count ->
                    emitMessage("Yedek geri yüklendi ($count belge + notlar birleştirildi).")
                    refreshVault()
                }
                .onFailure { err ->
                    emitError(err.message ?: "Geri yükleme başarısız.")
                }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    fun clearMessage() = _uiState.update { it.copy(message = null) }
    fun clearError() = _uiState.update { it.copy(error = null) }

    private fun emitMessage(msg: String) {
        _uiState.update { it.copy(message = msg, error = null) }
    }

    private fun emitError(err: String?) {
        _uiState.update { it.copy(error = err ?: "Beklenmeyen bir hata oluştu.") }
    }
}
