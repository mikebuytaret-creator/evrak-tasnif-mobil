package com.omniexplorer.mobile.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.omniexplorer.mobile.data.model.FileItem
import com.omniexplorer.mobile.data.model.SortMode
import com.omniexplorer.mobile.data.model.ViewMode
import com.omniexplorer.mobile.ui.components.AiSettingsDialog
import com.omniexplorer.mobile.ui.components.BackupRestoreDialog
import com.omniexplorer.mobile.ui.components.ConfirmBulkDeleteDialog
import com.omniexplorer.mobile.ui.components.ConfirmDeleteDialog
import com.omniexplorer.mobile.ui.components.FileGridTile
import com.omniexplorer.mobile.ui.components.FileItemCard
import com.omniexplorer.mobile.ui.components.FolderCard
import com.omniexplorer.mobile.ui.components.FolderGridTile
import com.omniexplorer.mobile.ui.components.MoveItemDialog
import com.omniexplorer.mobile.ui.components.SaveDocumentMetaDialog
import com.omniexplorer.mobile.ui.components.TextInputDialog
import com.omniexplorer.mobile.ui.components.splitFileName
import com.omniexplorer.mobile.ui.theme.Amber400
import com.omniexplorer.mobile.ui.theme.Emerald400
import com.omniexplorer.mobile.ui.theme.Emerald500
import com.omniexplorer.mobile.ui.theme.Indigo400
import com.omniexplorer.mobile.ui.theme.Indigo500
import com.omniexplorer.mobile.ui.theme.Purple400
import com.omniexplorer.mobile.ui.theme.Rose400
import com.omniexplorer.mobile.ui.theme.Slate100
import com.omniexplorer.mobile.ui.theme.Slate300
import com.omniexplorer.mobile.ui.theme.Slate400
import com.omniexplorer.mobile.ui.theme.Slate700
import com.omniexplorer.mobile.ui.theme.Slate800
import com.omniexplorer.mobile.ui.theme.Slate900
import com.omniexplorer.mobile.ui.theme.Slate950
import com.omniexplorer.mobile.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    viewModel: VaultViewModel,
    onOpenFile: (FileItem, List<FileItem>) -> Unit,
    onOpenSync: () -> Unit,
    onOpenScanCleanup: (List<Uri>) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    var fabExpanded by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showAiSettingsDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showColumnBadge by remember { mutableStateOf(false) }
    var itemToRename by remember { mutableStateOf<FileItem?>(null) }
    var itemToMove by remember { mutableStateOf<FileItem?>(null) }
    var itemToDelete by remember { mutableStateOf<FileItem?>(null) }

    // Multi-select state
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkMoveDialog by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    val selectionMode = selectedPaths.isNotEmpty()

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    var pendingSavePdfUri by remember { mutableStateOf<Uri?>(null) }
    var pendingScanPageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    LaunchedEffect(showColumnBadge, state.gridColumns) {
        if (showColumnBadge) {
            delay(1100)
            showColumnBadge = false
        }
    }

    val visibleFiles = remember(state.searchQuery, state.searchHits, state.currentEntries) {
        if (state.searchQuery.isNotBlank()) state.searchHits.map { it.item }
        else state.currentEntries.filter { !it.isDirectory }
    }
    val selectedItems = remember(selectedPaths, visibleFiles, state.tree) {
        val byPath = state.allFiles.associateBy { it.path }
        selectedPaths.mapNotNull { byPath[it] }
    }

    fun toggleSelection(path: String) {
        selectedPaths = if (path in selectedPaths) selectedPaths - path else selectedPaths + path
    }

    fun shareMultipleFiles(items: List<FileItem>) {
        if (items.isEmpty()) return
        try {
            val uris = ArrayList(items.mapNotNull { item ->
                val f = viewModel.getLocalFile(item.path)
                if (f.exists()) {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                } else null
            })
            if (uris.isEmpty()) {
                android.widget.Toast.makeText(context, "Paylaşılacak dosya bulunamadı.", android.widget.Toast.LENGTH_SHORT).show()
                return
            }
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = items.first().mimeType ?: "*/*"
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                val distinctMimes = items.map { it.mimeType ?: "*/*" }.distinct()
                val commonMime = if (distinctMimes.size == 1) distinctMimes.first() else "*/*"
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = commonMime
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            context.startActivity(Intent.createChooser(intent, "${uris.size} Belgeyi Paylaş"))
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Paylaşılamadı: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(state.currentFolder) {
        selectedPaths = emptySet()
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    // Intercept Android Back button so it steps back instead of exiting the app
    BackHandler(
        enabled = selectionMode || fabExpanded || state.searchQuery.isNotEmpty() || state.currentFolder.isNotEmpty()
    ) {
        when {
            selectionMode -> selectedPaths = emptySet()
            fabExpanded -> fabExpanded = false
            state.searchQuery.isNotEmpty() -> viewModel.onSearchQueryChanged("")
            state.currentFolder.isNotEmpty() -> {
                val parent = state.currentFolder.substringBeforeLast('/', "")
                viewModel.navigateToFolder(parent)
            }
        }
    }

    // 1. Android Photo Picker (never requests READ_MEDIA_IMAGES or scans gallery!)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importUris(uris)
    }

    // 2. Document / PDF Picker (Storage Access Framework)
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importUris(uris)
    }

    // 2b. ZIP Backup Export & Import launchers
    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importBackup(uri)
    }

    // 3. System Camera capture strictly into app-private cache (never enters DCIM/Gallery!)
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null && file.exists()) {
            pendingSaveFile = file
        } else {
            file?.delete()
        }
    }

    // 4. Google ML Kit Document Scanner (auto-edge detect, perspective crop, multi-page PDF)
    val docScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pdfUri = scanResult?.pdf?.uri
            val pageUris = scanResult?.pages?.map { it.imageUri }.orEmpty()
            if (pdfUri != null) {
                pendingSavePdfUri = pdfUri
                pendingScanPageUris = pageUris
            } else if (pageUris.isNotEmpty()) {
                onOpenScanCleanup(pageUris)
            }
        }
    }

    fun launchCamera() {
        fabExpanded = false
        try {
            val tempFile = viewModel.createTempCameraFile()
            pendingCameraFile = tempFile
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempFile
            )
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            pendingCameraFile = null
            android.widget.Toast.makeText(
                context,
                "Kamera başlatılamadı: ${e.message}",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun launchDocumentScanner() {
        fabExpanded = false
        val activity = context.findActivity()
        if (activity == null) {
            launchCamera()
            return
        }
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(30)
            .setResultFormats(
                GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
                GmsDocumentScannerOptions.RESULT_FORMAT_JPEG
            )
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()

        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(activity)
            .addOnSuccessListener { intentSender ->
                docScannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener {
                // Smooth fallback to private system camera if Play Services ML Kit isn't available
                android.widget.Toast.makeText(
                    context,
                    "Belge tarayıcı açılamadı, kamera moduna geçiliyor...",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                launchCamera()
            }
    }

    Scaffold(
        containerColor = Slate950,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Indigo500.copy(alpha = 0.22f),
                        titleContentColor = Slate100
                    ),
                    navigationIcon = {
                        IconButton(onClick = { selectedPaths = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Seçimi Kapat", tint = Slate100)
                        }
                    },
                    title = {
                        Text(
                            text = "${selectedItems.size} belge seçildi",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate100
                        )
                    },
                    actions = {
                        val allVisibleSelected = visibleFiles.isNotEmpty() && visibleFiles.all { it.path in selectedPaths }
                        IconButton(
                            onClick = {
                                selectedPaths = if (allVisibleSelected) {
                                    emptySet()
                                } else {
                                    visibleFiles.map { it.path }.toSet()
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.SelectAll,
                                contentDescription = if (allVisibleSelected) "Seçimi Temizle" else "Tümünü Seç",
                                tint = if (allVisibleSelected) Indigo400 else Slate100
                            )
                        }
                    }
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Slate900,
                        titleContentColor = Slate100
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.size(32.dp),
                                shape = RoundedCornerShape(8.dp),
                                color = Indigo500
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.FolderSpecial,
                                        contentDescription = null,
                                        tint = Slate100,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    "OmniExplorer",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate100
                                )
                                Text(
                                    "İzole Kasa • ${state.totalFiles} belge",
                                    fontSize = 11.sp,
                                    color = Slate400
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { showAiSettingsDialog = true }) {
                            Box {
                                Icon(
                                    Icons.Rounded.Settings,
                                    contentDescription = "AI Ayarları",
                                    tint = if (state.hasApiKey) Indigo400 else Slate300
                                )
                                if (state.hasApiKey) {
                                    Surface(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .align(Alignment.TopEnd),
                                        shape = CircleShape,
                                        color = Emerald500
                                    ) {}
                                }
                            }
                        }
                        IconButton(onClick = { showBackupDialog = true }) {
                            Icon(
                                Icons.Rounded.Archive,
                                contentDescription = "Yedekle / Geri Yükle",
                                tint = Slate300
                            )
                        }
                        IconButton(onClick = { showNewFolderDialog = true }) {
                            Icon(
                                Icons.Rounded.CreateNewFolder,
                                contentDescription = "Yeni Klasör",
                                tint = Slate300
                            )
                        }
                        IconButton(onClick = onOpenSync) {
                            Box {
                                Icon(
                                    Icons.Rounded.Wifi,
                                    contentDescription = "Bilgisayara Bağlan",
                                    tint = if (state.isConnected) Emerald400 else Slate300
                                )
                                if (state.isConnected) {
                                    Surface(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .align(Alignment.TopEnd),
                                        shape = CircleShape,
                                        color = Emerald500
                                    ) {}
                                }
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = selectionMode) {
                Surface(
                    color = Slate900,
                    tonalElevation = NavigationBarDefaults.Elevation,
                    border = BorderStroke(1.dp, Slate800),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BulkActionItem(
                            icon = Icons.Rounded.DriveFileMove,
                            label = "Taşı",
                            tint = Amber400,
                            onClick = { showBulkMoveDialog = true }
                        )
                        BulkActionItem(
                            icon = Icons.Rounded.Share,
                            label = "Paylaş",
                            tint = Indigo400,
                            onClick = {
                                shareMultipleFiles(selectedItems)
                                selectedPaths = emptySet()
                            }
                        )
                        BulkActionItem(
                            icon = Icons.Rounded.CloudUpload,
                            label = "Wi-Fi Yükle",
                            tint = Emerald400,
                            onClick = {
                                val batch = selectedItems
                                selectedPaths = emptySet()
                                viewModel.uploadItemsToDesktop(batch)
                            }
                        )
                        BulkActionItem(
                            icon = Icons.Rounded.Delete,
                            label = "Sil",
                            tint = Rose400,
                            onClick = { showBulkDeleteDialog = true }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (!selectionMode) {
                Column(horizontalAlignment = Alignment.End) {
                    AnimatedVisibility(visible = fabExpanded) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            FabMiniAction(
                                label = "Belge Tara (PDF)",
                                icon = Icons.Rounded.DocumentScanner,
                                tint = Emerald400,
                                onClick = { launchDocumentScanner() }
                            )
                            FabMiniAction(
                                label = "Kamera (Özel Kasa)",
                                icon = Icons.Rounded.CameraAlt,
                                tint = Rose400,
                                onClick = { launchCamera() }
                            )
                            FabMiniAction(
                                label = "Galeriden Fotoğraf Seç",
                                icon = Icons.Rounded.PhotoLibrary,
                                tint = Purple400,
                                onClick = {
                                    fabExpanded = false
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                            FabMiniAction(
                                label = "PDF / Dosya İçe Aktar",
                                icon = Icons.Rounded.UploadFile,
                                tint = Indigo400,
                                onClick = {
                                    fabExpanded = false
                                    docPickerLauncher.launch(arrayOf("application/pdf", "image/*", "*/*"))
                                }
                            )
                        }
                    }
                    FloatingActionButton(
                        onClick = { fabExpanded = !fabExpanded },
                        containerColor = Indigo500,
                        contentColor = Slate100,
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = if (fabExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = "Belge Ekle"
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Search Bar (Local Turkish fuzzy search + on-demand Gemini AI semantic search)
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                placeholder = { Text("Belge ara veya AI'a sor (örn: mart kirası)...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Slate400) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    if (state.hasApiKey) viewModel.runAiSearch()
                                    else showAiSettingsDialog = true
                                },
                                enabled = !state.isAiSearching
                            ) {
                                if (state.isAiSearching) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Indigo400
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        contentDescription = "Gemini AI ile Ara",
                                        tint = if (state.hasApiKey) Indigo400 else Slate400
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                Icon(Icons.Rounded.Close, null, tint = Slate400)
                            }
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (state.hasApiKey && state.searchQuery.isNotBlank()) {
                            viewModel.runAiSearch()
                        }
                    }
                ),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Indigo500,
                    unfocusedBorderColor = Slate800,
                    focusedContainerColor = Slate900,
                    unfocusedContainerColor = Slate900,
                    focusedTextColor = Slate100,
                    unfocusedTextColor = Slate100
                )
            )

            // Active AI search badge
            if (state.searchQuery.isNotBlank() && (state.aiSearchActive || state.isAiSearching)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Indigo500.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Indigo500.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Indigo400, modifier = Modifier.size(15.dp))
                            Text(
                                text = if (state.isAiSearching) "Gemini AI belgeleri analiz ediyor..."
                                else "Gemini AI sonuçları • ${state.aiSearchModel.orEmpty()}",
                                color = Slate100,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!state.isAiSearching) {
                            Text(
                                text = "Yerel",
                                color = Indigo400,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { viewModel.switchToLocalSearch() }
                            )
                        }
                    }
                }
            }

            // Folder Breadcrumb + Sort & View Mode Toolbar
            if (state.searchQuery.isBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        BreadcrumbBar(
                            currentFolder = state.currentFolder,
                            onNavigate = viewModel::navigateToFolder
                        )
                    }

                    // Sort dropdown menu
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sort,
                                contentDescription = "Sırala",
                                tint = if (state.sortMode != SortMode.DEFAULT) Indigo400 else Slate300,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = mode.label,
                                            fontWeight = if (state.sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                            color = if (state.sortMode == mode) Indigo400 else Slate100
                                        )
                                    },
                                    trailingIcon = if (state.sortMode == mode) {
                                        { Icon(Icons.Rounded.Check, null, tint = Indigo400, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        showSortMenu = false
                                        viewModel.setSortMode(mode)
                                    }
                                )
                            }
                        }
                    }

                    // List / Gallery Grid toggle
                    IconButton(
                        onClick = { viewModel.toggleViewMode() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (state.viewMode == ViewMode.LIST) Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
                            contentDescription = if (state.viewMode == ViewMode.LIST) "Galeri Görünümü" else "Liste Görünümü",
                            tint = if (state.viewMode == ViewMode.GRID) Indigo400 else Slate300,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (state.isBusy) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Indigo400)
                    Text("İşleniyor...", color = Slate300, fontSize = 12.sp)
                }
            }

            // Content Area (List or Pinch-to-Resize Gallery Grid)
            val currentColumnsState by rememberUpdatedState(state.gridColumns)
            val pinchModifier = Modifier.pointerInput(state.viewMode) {
                if (state.viewMode != ViewMode.GRID) return@pointerInput
                var accumulatedZoom = 1f
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    accumulatedZoom = 1f
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                accumulatedZoom *= zoom
                                val cols = currentColumnsState
                                if (accumulatedZoom > 1.22f && cols > 2) {
                                    viewModel.setGridColumns(cols - 1)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showColumnBadge = true
                                    accumulatedZoom = 1f
                                } else if (accumulatedZoom < 0.80f && cols < 5) {
                                    viewModel.setGridColumns(cols + 1)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showColumnBadge = true
                                    accumulatedZoom = 1f
                                }
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (state.searchQuery.isNotBlank()) {
                    if (state.searchHits.isEmpty()) {
                        EmptyMessage(
                            title = "Sonuç bulunamadı",
                            subtitle = "\"${state.searchQuery}\" ile eşleşen belge veya açıklama yok."
                        )
                    } else if (state.viewMode == ViewMode.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(state.gridColumns),
                            modifier = Modifier.fillMaxSize().then(pinchModifier),
                            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            gridItems(state.searchHits, key = { it.item.path }) { hit ->
                                FileGridTile(
                                    item = hit.item,
                                    localFile = remember(hit.item.path) { viewModel.getLocalFile(hit.item.path) },
                                    columns = state.gridColumns,
                                    selectionMode = selectionMode,
                                    isSelected = hit.item.path in selectedPaths,
                                    onOpen = {
                                        if (selectionMode) toggleSelection(hit.item.path)
                                        else onOpenFile(hit.item, visibleFiles)
                                    },
                                    onLongPress = { toggleSelection(hit.item.path) }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.searchHits, key = { it.item.path }) { hit ->
                                FileItemCard(
                                    item = hit.item,
                                    localFile = remember(hit.item.path) { viewModel.getLocalFile(hit.item.path) },
                                    isNoteExpanded = hit.item.path in state.expandedNotePaths,
                                    selectionMode = selectionMode,
                                    isSelected = hit.item.path in selectedPaths,
                                    matchBadge = "%${hit.score} • ${hit.reason}",
                                    onOpen = {
                                        if (selectionMode) toggleSelection(hit.item.path)
                                        else onOpenFile(hit.item, visibleFiles)
                                    },
                                    onLongPress = { toggleSelection(hit.item.path) },
                                    onToggleNote = { viewModel.toggleNoteExpanded(hit.item.path) },
                                    onSaveNote = { viewModel.saveDescription(hit.item.path, it) },
                                    onRename = { itemToRename = hit.item },
                                    onMove = { itemToMove = hit.item },
                                    onSendToDesktop = { viewModel.uploadFileToDesktop(hit.item) },
                                    onDelete = { itemToDelete = hit.item }
                                )
                            }
                        }
                    }
                } else {
                    val entries = state.currentEntries
                    if (entries.isEmpty() && !state.isLoading) {
                        EmptyMessage(
                            title = if (state.currentFolder.isEmpty()) "Belge Kasanız Henüz Boş" else "Bu Klasör Boş",
                            subtitle = "Telefonunuzun galerisi taranmaz. Sağ alttaki + butonundan belge tarayın, kamerayla çekin veya sadece istediğiniz fotoğraf/PDF'leri bu klasöre ekleyin."
                        )
                    } else if (state.viewMode == ViewMode.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(state.gridColumns),
                            modifier = Modifier.fillMaxSize().then(pinchModifier),
                            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            gridItems(entries, key = { it.path }) { entry ->
                                if (entry.isDirectory) {
                                    FolderGridTile(
                                        item = entry,
                                        columns = state.gridColumns,
                                        onOpen = { viewModel.navigateToFolder(entry.path) },
                                        onLongPress = { itemToRename = entry }
                                    )
                                } else {
                                    FileGridTile(
                                        item = entry,
                                        localFile = remember(entry.path) { viewModel.getLocalFile(entry.path) },
                                        columns = state.gridColumns,
                                        selectionMode = selectionMode,
                                        isSelected = entry.path in selectedPaths,
                                        onOpen = {
                                            if (selectionMode) toggleSelection(entry.path)
                                            else onOpenFile(entry, visibleFiles)
                                        },
                                        onLongPress = { toggleSelection(entry.path) }
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(entries, key = { it.path }) { entry ->
                                if (entry.isDirectory) {
                                    FolderCard(
                                        item = entry,
                                        onOpen = { viewModel.navigateToFolder(entry.path) },
                                        onRename = { itemToRename = entry },
                                        onMove = { itemToMove = entry },
                                        onDelete = { itemToDelete = entry }
                                    )
                                } else {
                                    FileItemCard(
                                        item = entry,
                                        localFile = remember(entry.path) { viewModel.getLocalFile(entry.path) },
                                        isNoteExpanded = entry.path in state.expandedNotePaths,
                                        selectionMode = selectionMode,
                                        isSelected = entry.path in selectedPaths,
                                        onOpen = {
                                            if (selectionMode) toggleSelection(entry.path)
                                            else onOpenFile(entry, visibleFiles)
                                        },
                                        onLongPress = { toggleSelection(entry.path) },
                                        onToggleNote = { viewModel.toggleNoteExpanded(entry.path) },
                                        onSaveNote = { viewModel.saveDescription(entry.path, it) },
                                        onRename = { itemToRename = entry },
                                        onMove = { itemToMove = entry },
                                        onSendToDesktop = { viewModel.uploadFileToDesktop(entry) },
                                        onDelete = { itemToDelete = entry }
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating column-count indicator while pinching in gallery view
                androidx.compose.animation.AnimatedVisibility(
                    visible = showColumnBadge && state.viewMode == ViewMode.GRID,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Slate900.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, Indigo400.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "Satırda ${state.gridColumns} belge",
                            color = Slate100,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }

    // Dialogs
    if (showBackupDialog) {
        BackupRestoreDialog(
            totalFiles = state.totalFiles,
            totalBytes = state.vaultSizeBytes,
            onDismiss = { showBackupDialog = false },
            onExportZip = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                exportZipLauncher.launch("OmniExplorer_Yedek_$stamp.zip")
            },
            onImportZip = {
                importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            }
        )
    }

    if (showAiSettingsDialog) {
        AiSettingsDialog(
            hasApiKey = state.hasApiKey,
            maskedApiKey = state.maskedApiKey,
            isTesting = state.isTestingApiKey,
            testMessage = state.apiKeyTestMessage,
            testSuccess = state.apiKeyTestSuccess,
            onDismiss = {
                showAiSettingsDialog = false
                viewModel.clearApiKeyTestStatus()
            },
            onSaveKey = { viewModel.saveApiKey(it) },
            onTestKey = { viewModel.testApiKey(it) },
            onClearKey = { viewModel.clearApiKey() }
        )
    }

    if (showNewFolderDialog) {
        TextInputDialog(
            title = "Yeni Klasör",
            label = "Klasör Adı",
            confirmText = "Oluştur",
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { name ->
                showNewFolderDialog = false
                viewModel.createFolder(name)
            }
        )
    }

    itemToRename?.let { target ->
        val (initialBase, ext) = remember(target.name, target.isDirectory) {
            if (target.isDirectory) target.name to ""
            else splitFileName(target.name)
        }
        TextInputDialog(
            title = if (target.isDirectory) "Klasörü Yeniden Adlandır" else "Belgeyi Yeniden Adlandır",
            label = if (target.isDirectory) "Klasör Adı" else "Belge Adı",
            initialValue = initialBase,
            suffixText = ext.ifEmpty { null },
            helperText = if (ext.isNotEmpty()) "Uzantı ($ext) otomatik korunur." else null,
            confirmText = "Değiştir",
            onDismiss = { itemToRename = null },
            onConfirm = { newName ->
                itemToRename = null
                viewModel.renameItem(target, newName)
            }
        )
    }

    if (showBulkMoveDialog) {
        MoveItemDialog(
            itemName = "${selectedItems.size} Belge",
            folders = state.allFolders,
            onDismiss = { showBulkMoveDialog = false },
            onSelectFolder = { folder ->
                val batch = selectedItems
                showBulkMoveDialog = false
                selectedPaths = emptySet()
                viewModel.moveItems(batch, folder)
            }
        )
    }

    if (showBulkDeleteDialog) {
        ConfirmBulkDeleteDialog(
            count = selectedItems.size,
            onDismiss = { showBulkDeleteDialog = false },
            onConfirm = {
                val batch = selectedItems
                showBulkDeleteDialog = false
                selectedPaths = emptySet()
                viewModel.deleteItems(batch)
            }
        )
    }

    itemToMove?.let { target ->
        MoveItemDialog(
            itemName = target.name,
            folders = state.allFolders.filter { it != target.path && !it.startsWith("${target.path}/") },
            onDismiss = { itemToMove = null },
            onSelectFolder = { folder ->
                itemToMove = null
                viewModel.moveItem(target, folder)
            }
        )
    }

    itemToDelete?.let { target ->
        ConfirmDeleteDialog(
            itemName = target.name,
            onDismiss = { itemToDelete = null },
            onConfirm = {
                itemToDelete = null
                viewModel.deleteItem(target)
            }
        )
    }

    pendingSaveFile?.let { file ->
        val stamp = remember(file) { SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) }
        SaveDocumentMetaDialog(
            title = "Fotoğrafı Kasaya Kaydet",
            suggestedName = "Belge_$stamp.jpg",
            onDismiss = {
                file.delete()
                pendingSaveFile = null
            },
            onConfirm = { docName, desc ->
                pendingSaveFile = null
                viewModel.importScannedFile(file, docName, desc, deleteSourceAfter = true)
            }
        )
    }

    pendingSavePdfUri?.let { uri ->
        val stamp = remember(uri) { SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) }
        val pages = pendingScanPageUris
        SaveDocumentMetaDialog(
            title = "Taranan PDF'i Kasaya Kaydet",
            suggestedName = "Tarama_$stamp.pdf",
            onDismiss = {
                pendingSavePdfUri = null
                pendingScanPageUris = emptyList()
            },
            onCleanPages = if (pages.isNotEmpty()) {
                {
                    pendingSavePdfUri = null
                    pendingScanPageUris = emptyList()
                    onOpenScanCleanup(pages)
                }
            } else null,
            onConfirm = { docName, desc ->
                val finalName = if (docName.lowercase(Locale.ROOT).endsWith(".pdf")) docName else "$docName.pdf"
                pendingSavePdfUri = null
                pendingScanPageUris = emptyList()
                viewModel.importScannedUri(uri, finalName, desc)
            }
        )
    }
}

@Composable
private fun BulkActionItem(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, color = Slate100, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FabMiniAction(
    label: String,
    icon: ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Slate900,
            border = BorderStroke(1.dp, Slate700),
            modifier = Modifier.clickable { onClick() }
        ) {
            Text(
                text = label,
                color = Slate100,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = Slate900,
            contentColor = tint,
            shape = CircleShape
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun BreadcrumbBar(
    currentFolder: String,
    onNavigate: (String) -> Unit
) {
    val segments = remember(currentFolder) {
        if (currentFolder.isEmpty()) emptyList() else currentFolder.split("/").filter { it.isNotEmpty() }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (segments.isEmpty()) Indigo500.copy(alpha = 0.2f) else Slate900,
            modifier = Modifier.clickable { onNavigate("") }
        ) {
            Text(
                text = "Kasa",
                color = if (segments.isEmpty()) Indigo400 else Slate300,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        var acc = ""
        segments.forEachIndexed { idx, segment ->
            acc = if (acc.isEmpty()) segment else "$acc/$segment"
            val targetPath = acc
            val isLast = idx == segments.lastIndex
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Slate400,
                modifier = Modifier.size(16.dp)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isLast) Amber400.copy(alpha = 0.16f) else Slate900,
                modifier = Modifier.clickable { onNavigate(targetPath) }
            ) {
                Text(
                    text = segment,
                    color = if (isLast) Amber400 else Slate300,
                    fontSize = 12.sp,
                    fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyMessage(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Rounded.FolderSpecial,
                contentDescription = null,
                tint = Slate700,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                color = Slate100,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = Slate400,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )
        }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
