package com.omniexplorer.mobile.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.omniexplorer.mobile.data.local.MetadataManager
import com.omniexplorer.mobile.data.model.FileItem
import com.omniexplorer.mobile.ui.components.formatFileSize
import com.omniexplorer.mobile.ui.theme.Amber400
import com.omniexplorer.mobile.ui.theme.Emerald400
import com.omniexplorer.mobile.ui.theme.Emerald500
import com.omniexplorer.mobile.ui.theme.Emerald950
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopSyncScreen(
    viewModel: VaultViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var hostInput by remember(state.syncConfig.baseUrl) { mutableStateOf(state.syncConfig.baseUrl) }
    var pinInput by remember { mutableStateOf(state.syncConfig.pin) }
    var targetFolderInput by remember(state.syncConfig.targetDesktopFolder) {
        mutableStateOf(state.syncConfig.targetDesktopFolder)
    }
    var selectedTab by remember { mutableIntStateOf(0) }

    fun handleBack() {
        when {
            state.isConnected && selectedTab == 0 && state.remoteFolder.isNotEmpty() -> {
                val parent = state.remoteFolder.substringBeforeLast('/', "")
                viewModel.navigateRemoteFolder(parent)
            }
            selectedTab != 0 -> selectedTab = 0
            else -> onBack()
        }
    }

    BackHandler(enabled = true) { handleBack() }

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

    fun startQrScan() {
        val scanner = GmsBarcodeScanning.getClient(context)
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val raw = barcode.rawValue.orEmpty()
                if (raw.isNotBlank()) viewModel.pairFromQr(raw)
            }
            .addOnFailureListener { err ->
                android.widget.Toast.makeText(
                    context,
                    "QR okuyucu açılamadı: ${err.message}",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
    }

    Scaffold(
        containerColor = Slate950,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Slate900,
                    titleContentColor = Slate100
                ),
                navigationIcon = {
                    IconButton(onClick = { handleBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Geri", tint = Slate100)
                    }
                },
                title = {
                    Column {
                        Text("Masaüstü Eşleşme", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (state.isConnected) "Bağlı • ${state.syncConfig.baseUrl}" else "Wi-Fi üzerinden bağlan",
                            fontSize = 11.sp,
                            color = if (state.isConnected) Emerald400 else Slate400
                        )
                    }
                },
                actions = {
                    if (state.isConnected) {
                        IconButton(onClick = { viewModel.connectAndLoadDesktop() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Yenile", tint = Slate300)
                        }
                        IconButton(onClick = { viewModel.disconnectDesktop() }) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = "Bağlantıyı Kes", tint = Rose400)
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (!state.isConnected) {
                // Connection / Pairing Form
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Slate900,
                        border = BorderStroke(1.dp, Slate800),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Wifi, null, tint = Indigo400)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Aynı Wi-Fi Ağındaki Bilgisayara Bağlan",
                                    color = Slate100,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Text(
                                "Masaüstü OmniExplorer'da \"Telefona Bağlan\" penceresini açıp QR kodu okutun veya IP + PIN girin.",
                                color = Slate400,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )

                            Button(
                                onClick = { startQrScan() },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Indigo500),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.QrCodeScanner, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("QR Kod ile Hızlı Bağlan")
                            }

                            OutlinedTextField(
                                value = hostInput,
                                onValueChange = { hostInput = it },
                                label = { Text("Bilgisayar Adresi (Örn: 192.168.1.42:4545)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Indigo500,
                                    unfocusedBorderColor = Slate700
                                )
                            )
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { pinInput = it },
                                label = { Text("Güvenlik PIN Kodu") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Indigo500,
                                    unfocusedBorderColor = Slate700
                                )
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.pairWithPin(hostInput, pinInput) },
                                    modifier = Modifier.weight(1f),
                                    enabled = !state.isSyncLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500)
                                ) {
                                    Text("PIN ile Bağlan", color = Slate950, fontWeight = FontWeight.Bold)
                                }
                                if (state.syncConfig.token.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { viewModel.connectAndLoadDesktop() },
                                        enabled = !state.isSyncLoading
                                    ) {
                                        Text("Tekrar Bağlan")
                                    }
                                }
                            }
                        }
                    }

                    if (state.isSyncLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(state.syncStatusText ?: "Bağlanıyor...", color = Slate300, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                // Connected Workspace Browser & Push/Pull Controls
                if (state.isSyncLoading) {
                    Surface(color = Indigo500.copy(alpha = 0.16f), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Indigo400)
                            Text(state.syncStatusText ?: "Senkronize ediliyor...", color = Slate100, fontSize = 12.sp)
                        }
                    }
                }

                TabRow(selectedTabIndex = selectedTab, containerColor = Slate900) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                                Text("PC'den İndir", fontSize = 13.sp)
                            }
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(16.dp))
                                Text("PC'ye Gönder (${state.allFiles.size})", fontSize = 13.sp)
                            }
                        }
                    )
                }

                if (selectedTab == 0) {
                    // Metadata sync quick action + Remote folder breadcrumb
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PC: ${state.remoteWorkspace?.totalFiles ?: 0} belge",
                            color = Slate300,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = { viewModel.syncRemoteMetadataOnly() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Notları Eşitle", fontSize = 11.sp)
                        }
                    }

                    RemoteBreadcrumbBar(
                        currentFolder = state.remoteFolder,
                        onNavigate = viewModel::navigateRemoteFolder
                    )

                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.remoteCurrentEntries, key = { it.path }) { entry ->
                            if (entry.isDirectory) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.navigateRemoteFolder(entry.path) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = Slate900,
                                    border = BorderStroke(1.dp, Slate800)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Folder, null, tint = Amber400)
                                        Spacer(Modifier.width(10.dp))
                                        Text(entry.name, color = Slate100, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    }
                                }
                            } else {
                                val alreadyLocal = MetadataManager.normalizeRelPath(entry.path) in state.localPathsSet
                                RemoteFileRow(
                                    item = entry,
                                    alreadyLocal = alreadyLocal,
                                    onDownload = { viewModel.downloadRemoteFile(entry) }
                                )
                            }
                        }
                    }
                } else {
                    // Push mobile vault files to desktop
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = targetFolderInput,
                            onValueChange = {
                                targetFolderInput = it
                                viewModel.updateTargetDesktopFolder(it)
                            },
                            label = { Text("Bilgisayardaki Hedef Klasör") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Indigo500,
                                unfocusedBorderColor = Slate700
                            )
                        )
                        Button(
                            onClick = { viewModel.uploadAllToDesktop() },
                            enabled = !state.isSyncLoading && state.allFiles.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald500)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, null, tint = Slate950, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Tüm Kasayı PC'ye Gönder (${state.allFiles.size})",
                                color = Slate950,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.allFiles, key = { it.path }) { item ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Slate900,
                                border = BorderStroke(1.dp, Slate800),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val icon = when {
                                        item.isPdfFile -> Icons.Rounded.PictureAsPdf
                                        item.isImageFile -> Icons.Rounded.Image
                                        else -> Icons.Rounded.InsertDriveFile
                                    }
                                    val tint = when {
                                        item.isPdfFile -> Rose400
                                        item.isImageFile -> Purple400
                                        else -> Indigo400
                                    }
                                    Icon(icon, null, tint = tint)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.name,
                                            color = Slate100,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            item.description?.takeIf { it.isNotBlank() } ?: item.path,
                                            color = Slate400,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.uploadFileToDesktop(item) },
                                        enabled = !state.isSyncLoading
                                    ) {
                                        Icon(Icons.Rounded.CloudUpload, contentDescription = "Gönder", tint = Emerald400)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteFileRow(
    item: FileItem,
    alreadyLocal: Boolean,
    onDownload: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Slate900,
        border = BorderStroke(1.dp, Slate800),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val icon = when {
                item.isPdfFile -> Icons.Rounded.PictureAsPdf
                item.isImageFile -> Icons.Rounded.Image
                else -> Icons.Rounded.InsertDriveFile
            }
            val tint = when {
                item.isPdfFile -> Rose400
                item.isImageFile -> Purple400
                else -> Indigo400
            }
            Icon(icon, null, tint = tint)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.name,
                    color = Slate100,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(formatFileSize(item.size), color = Slate400, fontSize = 11.sp)
                    if (item.translation != null) {
                        Surface(shape = RoundedCornerShape(5.dp), color = Emerald950) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(Icons.Rounded.Translate, null, tint = Emerald400, modifier = Modifier.size(10.dp))
                                Text("TR", color = Emerald400, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (alreadyLocal) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = Emerald400, modifier = Modifier.size(13.dp))
                    }
                }
                if (!item.description.isNullOrBlank()) {
                    Text(
                        item.description.orEmpty(),
                        color = Slate300,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDownload) {
                Icon(
                    Icons.Rounded.CloudDownload,
                    contentDescription = "İndir",
                    tint = if (alreadyLocal) Emerald400 else Indigo400
                )
            }
        }
    }
}

@Composable
private fun RemoteBreadcrumbBar(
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
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Slate900,
            modifier = Modifier.clickable { onNavigate("") }
        ) {
            Text(
                "PC Kök",
                color = Indigo400,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        var acc = ""
        segments.forEach { seg ->
            acc = if (acc.isEmpty()) seg else "$acc/$seg"
            val target = acc
            Icon(Icons.Rounded.ChevronRight, null, tint = Slate400, modifier = Modifier.size(14.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Slate900,
                modifier = Modifier.clickable { onNavigate(target) }
            ) {
                Text(
                    seg,
                    color = Slate300,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
