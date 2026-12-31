package com.omniexplorer.mobile.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.omniexplorer.mobile.data.model.DocumentTranslation
import com.omniexplorer.mobile.data.model.FileItem
import com.omniexplorer.mobile.ui.components.ConfirmDeleteDialog
import com.omniexplorer.mobile.ui.components.TextInputDialog
import com.omniexplorer.mobile.ui.components.formatFileSize
import com.omniexplorer.mobile.ui.components.splitFileName
import com.omniexplorer.mobile.ui.theme.Emerald400
import com.omniexplorer.mobile.ui.theme.Emerald500
import com.omniexplorer.mobile.ui.theme.Emerald950
import com.omniexplorer.mobile.ui.theme.Indigo400
import com.omniexplorer.mobile.ui.theme.Indigo500
import com.omniexplorer.mobile.ui.theme.Rose400
import com.omniexplorer.mobile.ui.theme.Slate100
import com.omniexplorer.mobile.ui.theme.Slate300
import com.omniexplorer.mobile.ui.theme.Slate400
import com.omniexplorer.mobile.ui.theme.Slate700
import com.omniexplorer.mobile.ui.theme.Slate800
import com.omniexplorer.mobile.ui.theme.Slate900
import com.omniexplorer.mobile.ui.theme.Slate950
import com.omniexplorer.mobile.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Custom gesture handler that only consumes touch events when pinching (2+ fingers)
 * or panning while zoomed in (> 1x). At 1x scale, single-finger drags pass through
 * cleanly to HorizontalPager (left/right document swipe) and LazyColumn (PDF scroll).
 */
private fun Modifier.pinchAndPanWhenZoomed(
    scaleProvider: () -> Float,
    minScale: Float = 1f,
    onTransform: (zoom: Float, pan: Offset) -> Unit
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            val currentScale = scaleProvider()
            if (pressedCount >= 2) {
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                if (zoomChange != 1f || panChange != Offset.Zero) {
                    onTransform(zoomChange, panChange)
                }
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            } else if (currentScale > minScale + 0.01f && pressedCount == 1) {
                val panChange = event.calculatePan()
                if (panChange != Offset.Zero) {
                    onTransform(1f, panChange)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            }
        } while (event.changes.any { it.pressed })
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DocumentViewerScreen(
    file: FileItem,
    viewModel: VaultViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val files = remember(state.viewerFiles, file) {
        if (state.viewerFiles.isNotEmpty()) state.viewerFiles else listOf(file)
    }

    val initialPageIndex = remember {
        files.indexOfFirst { it.path == (state.selectedFile?.path ?: file.path) }.coerceAtLeast(0)
    }

    val pagerState = rememberPagerState(
        initialPage = initialPageIndex.coerceIn(0, (files.size - 1).coerceAtLeast(0)),
        pageCount = { files.size }
    )

    val safeIndex = pagerState.currentPage.coerceIn(0, (files.size - 1).coerceAtLeast(0))
    val currentFile = files[safeIndex]
    val localFile = remember(currentFile.path) { viewModel.getLocalFile(currentFile.path) }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }

    val isTranslatable = currentFile.isPdfFile || currentFile.isImageFile
    val hasTranslation = currentFile.translation != null
    val tabs = remember(isTranslatable, hasTranslation) {
        if (isTranslatable || hasTranslation) listOf("Belge", "Açıklama", "TR Çeviri")
        else listOf("Belge", "Açıklama")
    }
    val effectiveTab = selectedTab.coerceAtMost(tabs.lastIndex)

    // Keep ViewModel selectedFile synchronized when swiping left/right
    LaunchedEffect(pagerState.currentPage, files.size) {
        val active = files.getOrNull(pagerState.currentPage.coerceIn(0, (files.size - 1).coerceAtLeast(0)))
        if (active != null && state.selectedFile?.path != active.path) {
            viewModel.selectFile(active)
        }
        isCurrentPageZoomed = false
        if (selectedTab > tabs.lastIndex) {
            selectedTab = 0
        }
    }

    BackHandler(enabled = true) {
        if (effectiveTab != 0) selectedTab = 0 else onBack()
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

    fun shareFile() {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                localFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = currentFile.mimeType ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Belgeyi Paylaş"))
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Paylaşılamadı: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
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
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Geri", tint = Slate100)
                    }
                },
                title = {
                    Column(
                        modifier = Modifier.clickable { showRenameDialog = true }
                    ) {
                        Text(
                            text = currentFile.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val counterText = if (files.size > 1) "${safeIndex + 1}/${files.size} • " else ""
                        Text(
                            text = "$counterText${formatFileSize(currentFile.size)}",
                            fontSize = 11.sp,
                            color = Slate400,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showRenameDialog = true }) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Yeniden Adlandır",
                            tint = Slate300
                        )
                    }
                    IconButton(onClick = { viewModel.uploadFileToDesktop(currentFile) }) {
                        Icon(
                            Icons.Rounded.CloudUpload,
                            contentDescription = "Bilgisayara Gönder",
                            tint = Emerald400
                        )
                    }
                    IconButton(onClick = { shareFile() }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Paylaş", tint = Slate300)
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Sil", tint = Rose400)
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
            TabRow(
                selectedTabIndex = effectiveTab,
                containerColor = Slate900,
                contentColor = Indigo400,
                indicator = { positions ->
                    val idx = effectiveTab.coerceAtMost(positions.lastIndex)
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(positions[idx]),
                        color = if (idx == 2) Emerald400 else Indigo500
                    )
                }
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = effectiveTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (idx == 2) {
                                    Icon(Icons.Rounded.Translate, null, modifier = Modifier.size(14.dp), tint = Emerald400)
                                }
                                Text(
                                    label,
                                    color = if (effectiveTab == idx) {
                                        if (idx == 2) Emerald400 else Slate100
                                    } else Slate400,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    )
                }
            }

            when (effectiveTab) {
                0 -> {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = !isCurrentPageZoomed,
                        key = { idx -> files.getOrNull(idx)?.path ?: "empty_$idx" }
                    ) { pageIndex ->
                        val pageFile = files.getOrNull(pageIndex) ?: return@HorizontalPager
                        val pageLocalFile = remember(pageFile.path) { viewModel.getLocalFile(pageFile.path) }
                        val isActivePage = pageIndex == safeIndex

                        when {
                            pageFile.isPdfFile -> NativePdfViewer(
                                file = pageLocalFile,
                                onZoomChanged = { zoomed ->
                                    if (isActivePage) isCurrentPageZoomed = zoomed
                                }
                            )
                            pageFile.isImageFile -> ZoomableImageViewer(
                                file = pageLocalFile,
                                onZoomChanged = { zoomed ->
                                    if (isActivePage) isCurrentPageZoomed = zoomed
                                }
                            )
                            else -> UnsupportedFileBox(pageFile.name, onShare = ::shareFile)
                        }
                    }
                }

                1 -> {
                    NoteEditorPanel(
                        initialNote = currentFile.description.orEmpty(),
                        filePath = currentFile.path,
                        onSave = { viewModel.saveDescription(currentFile.path, it) }
                    )
                }

                2 -> {
                    TranslationPanel(
                        translation = currentFile.translation,
                        isTranslating = state.isTranslating,
                        hasApiKey = state.hasApiKey,
                        onTranslate = { viewModel.translateFile(currentFile) },
                        onDeleteTranslation = { viewModel.deleteFileTranslation(currentFile) }
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        val (baseName, extension) = remember(currentFile.name) { splitFileName(currentFile.name) }
        TextInputDialog(
            title = "Belgeyi Yeniden Adlandır",
            label = "Belge Adı",
            initialValue = baseName,
            suffixText = extension.ifEmpty { null },
            helperText = if (extension.isNotEmpty()) "Uzantı ($extension) otomatik korunur." else null,
            confirmText = "Değiştir",
            onDismiss = { showRenameDialog = false },
            onConfirm = { newBaseName ->
                showRenameDialog = false
                viewModel.renameItem(currentFile, newBaseName)
            }
        )
    }

    if (showDeleteDialog) {
        ConfirmDeleteDialog(
            itemName = currentFile.name,
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                showDeleteDialog = false
                viewModel.deleteItem(currentFile)
            }
        )
    }
}

/**
 * Thread-safe lazy PDF page renderer backed by a bounded LRU bitmap cache.
 * Only pages actually scrolled into view are rendered, cutting RAM usage dramatically
 * on large multi-page PDFs while keeping scrolling instant.
 */
private class LazyPdfSession(private val file: File) {
    private val renderLock = Any()
    private var pfd: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    @Volatile private var closed = false

    var pageCount: Int = 0
        private set
    var pageAspectRatios: List<Float> = emptyList()
        private set

    private val pageCache = object : LruCache<Int, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    suspend fun open(): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(renderLock) {
            runCatching {
                if (closed) throw IllegalStateException("PDF oturumu kapalı.")
                val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val pdf = PdfRenderer(descriptor)
                val count = pdf.pageCount
                val ratios = ArrayList<Float>(count)
                for (i in 0 until count) {
                    pdf.openPage(i).use { page ->
                        val w = page.width.coerceAtLeast(1).toFloat()
                        val h = page.height.coerceAtLeast(1).toFloat()
                        ratios.add((w / h).coerceIn(0.4f, 2.5f))
                    }
                }
                pfd = descriptor
                renderer = pdf
                pageCount = count
                pageAspectRatios = ratios
                Unit
            }
        }
    }

    fun getCachedPage(index: Int): Bitmap? {
        val bmp = pageCache.get(index)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    suspend fun renderPage(index: Int, maxWidth: Int = 1280): Bitmap? = withContext(Dispatchers.IO) {
        getCachedPage(index)?.let { return@withContext it }
        synchronized(renderLock) {
            if (closed) return@withContext null
            getCachedPage(index)?.let { return@withContext it }
            val pdf = renderer ?: return@withContext null
            if (index !in 0 until pdf.pageCount) return@withContext null
            try {
                pdf.openPage(index).use { page ->
                    val ratio = maxWidth.toFloat() / page.width.coerceAtLeast(1)
                    val targetW = maxWidth
                    val targetH = (page.height * ratio).toInt().coerceIn(200, 2800)
                    val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pageCache.put(index, bmp)
                    bmp
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    fun close() {
        synchronized(renderLock) {
            closed = true
            pageCache.evictAll()
            try {
                renderer?.close()
            } catch (_: Exception) {
            }
            try {
                pfd?.close()
            } catch (_: Exception) {
            }
            renderer = null
            pfd = null
        }
    }

    companion object {
        private const val MAX_CACHE_BYTES = 24 * 1024 * 1024 // 24 MB bounded page cache
    }
}

@Composable
private fun NativePdfViewer(
    file: File,
    onZoomChanged: (Boolean) -> Unit
) {
    val session = remember(file.absolutePath, file.lastModified()) { LazyPdfSession(file) }
    var pageCount by remember(session) { mutableIntStateOf(0) }
    var aspectRatios by remember(session) { mutableStateOf<List<Float>>(emptyList()) }
    var isLoading by remember(session) { mutableStateOf(true) }
    var errorMsg by remember(session) { mutableStateOf<String?>(null) }
    var scale by remember(file.absolutePath) { mutableFloatStateOf(1f) }
    var offset by remember(file.absolutePath) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale) {
        onZoomChanged(scale > 1.01f)
    }

    DisposableEffect(session) {
        onDispose { session.close() }
    }

    LaunchedEffect(session) {
        isLoading = true
        errorMsg = null
        session.open()
            .onSuccess {
                pageCount = session.pageCount
                aspectRatios = session.pageAspectRatios
            }
            .onFailure {
                errorMsg = it.message ?: "PDF açılamadı."
            }
        isLoading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate950)
            .pinchAndPanWhenZoomed(
                scaleProvider = { scale },
                minScale = 1f
            ) { zoom, pan ->
                val nextScale = (scale * zoom).coerceIn(1f, 3.5f)
                scale = nextScale
                offset = if (nextScale > 1.01f) offset + pan else Offset.Zero
            }
    ) {
        when {
            isLoading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = Indigo400)
                    Spacer(Modifier.height(10.dp))
                    Text("PDF hazırlanıyor...", color = Slate400, fontSize = 13.sp)
                }
            }

            errorMsg != null -> {
                Text(
                    text = errorMsg.orEmpty(),
                    color = Slate300,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    userScrollEnabled = scale <= 1.01f
                ) {
                    items(count = pageCount, key = { it }) { index ->
                        val ratio = aspectRatios.getOrElse(index) { 0.707f }
                        val pageBitmap by produceState<Bitmap?>(
                            initialValue = session.getCachedPage(index),
                            key1 = session,
                            key2 = index
                        ) {
                            if (value == null) {
                                value = session.renderPage(index)
                            }
                        }

                        Column {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(ratio)
                            ) {
                                val bmp = pageBitmap
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Sayfa ${index + 1}",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp,
                                            color = Indigo400
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Sayfa ${index + 1} / $pageCount",
                                color = Slate400,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImageViewer(
    file: File,
    onZoomChanged: (Boolean) -> Unit
) {
    var scale by remember(file.absolutePath) { mutableFloatStateOf(1f) }
    var rotation by remember(file.absolutePath) { mutableFloatStateOf(0f) }
    var offset by remember(file.absolutePath) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale) {
        onZoomChanged(scale > 1.01f)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Slate950)
                .pinchAndPanWhenZoomed(
                    scaleProvider = { scale },
                    minScale = 1f
                ) { zoom, pan ->
                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = nextScale
                    offset = if (nextScale > 1.01f) offset + pan else Offset.Zero
                },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = file,
                contentDescription = file.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        rotationZ = rotation
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        }
        Surface(color = Slate900, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { scale = (scale - 0.5f).coerceAtLeast(1f); if (scale == 1f) offset = Offset.Zero }) {
                    Icon(Icons.Rounded.ZoomOut, contentDescription = "Küçült", tint = Slate300)
                }
                Text("${(scale * 100).toInt()}%", color = Slate100, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
                IconButton(onClick = { scale = (scale + 0.5f).coerceAtMost(5f) }) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Büyüt", tint = Slate300)
                }
                Spacer(Modifier.width(16.dp))
                IconButton(onClick = { rotation = (rotation + 90f) % 360f }) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = "Döndür", tint = Slate300)
                }
            }
        }
    }
}

@Composable
private fun NoteEditorPanel(
    initialNote: String,
    filePath: String,
    onSave: (String) -> Unit
) {
    var text by remember(filePath, initialNote) { mutableStateOf(initialNote) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Belge Açıklaması & Notlar",
            color = Slate100,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Masaüstü OmniExplorer ile birebir aynı .workspace_meta.json formatında saklanır.",
            color = Slate400,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            placeholder = { Text("Bu belge hakkında notlarınızı yazın...") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Indigo500,
                unfocusedBorderColor = Slate700,
                focusedContainerColor = Slate900,
                unfocusedContainerColor = Slate900,
                focusedTextColor = Slate100,
                unfocusedTextColor = Slate100
            )
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onSave(text) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Indigo500),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Açıklamayı Kaydet")
        }
    }
}

@Composable
private fun TranslationPanel(
    translation: DocumentTranslation?,
    isTranslating: Boolean,
    hasApiKey: Boolean,
    onTranslate: () -> Unit,
    onDeleteTranslation: () -> Unit
) {
    if (isTranslating) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Emerald400)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Gemini AI belgeyi okuyor ve Türkçeye çeviriyor...",
                    color = Slate100,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Resmi terimler, tarihler ve tutarlar çıkarılıyor.",
                    color = Slate400,
                    fontSize = 12.sp
                )
            }
        }
        return
    }

    if (translation == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Indigo400,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "Henüz Türkçe Çeviri Yok",
                    color = Slate100,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (hasApiKey) {
                        "Belgeyi Gemini AI ile inceleyip özet, önemli bilgiler ve tam Türkçe çeviriyi .workspace_meta.json içine kaydedebilirsiniz."
                    } else {
                        "Bu özelliği kullanmak için ana ekrandaki Ayarlar (dişli) simgesinden Gemini API anahtarınızı ekleyin. Anahtar cihazınızda şifreli saklanır."
                    },
                    color = Slate400,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onTranslate,
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo500),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Translate, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Gemini AI ile Türkçeye Çevir")
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onTranslate,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Yeniden Çevir", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onDeleteTranslation,
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.Delete, null, tint = Rose400, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sil", color = Rose400, fontSize = 12.sp)
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Emerald950,
            border = BorderStroke(1.dp, Emerald500.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = translation.documentType.ifBlank { "Belge Özeti" },
                    color = Emerald400,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                if (!translation.model.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Model: ${translation.model}",
                        color = Emerald400.copy(alpha = 0.75f),
                        fontSize = 10.sp
                    )
                }
                if (translation.summary.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = translation.summary,
                        color = Slate100,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }

        if (translation.keyDetails.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Slate900,
                border = BorderStroke(1.dp, Slate800),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Önemli Bilgiler", color = Indigo400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    translation.keyDetails.forEachIndexed { idx, kv ->
                        if (idx > 0) HorizontalDivider(color = Slate800, modifier = Modifier.padding(vertical = 6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(kv.label, color = Slate400, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                            Text(
                                kv.value,
                                color = Slate100,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(0.55f)
                            )
                        }
                    }
                }
            }
        }

        if (translation.translatedText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Slate900,
                border = BorderStroke(1.dp, Slate800),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Tam Türkçe Çeviri", color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = translation.translatedText,
                        color = Slate100,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun UnsupportedFileBox(fileName: String, onShare: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.InsertDriveFile, null, tint = Slate700, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(10.dp))
            Text(fileName, color = Slate100, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Bu dosya türü uygulama içinde önizlenemiyor. Dış uygulamada açmak için paylaşabilirsiniz.",
                color = Slate400,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(14.dp))
            Button(onClick = onShare, colors = ButtonDefaults.buttonColors(containerColor = Indigo500)) {
                Text("Paylaş / Dışarıda Aç")
            }
        }
    }
}
