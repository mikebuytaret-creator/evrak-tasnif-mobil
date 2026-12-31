package com.omniexplorer.mobile.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniexplorer.mobile.ui.theme.Emerald500
import com.omniexplorer.mobile.ui.theme.Indigo400
import com.omniexplorer.mobile.ui.theme.Indigo500
import com.omniexplorer.mobile.ui.theme.Slate100
import com.omniexplorer.mobile.ui.theme.Slate300
import com.omniexplorer.mobile.ui.theme.Slate400
import com.omniexplorer.mobile.ui.theme.Slate700
import com.omniexplorer.mobile.ui.theme.Slate800
import com.omniexplorer.mobile.ui.theme.Slate900
import com.omniexplorer.mobile.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Permanent manual eraser/white-out stroke stored in normalized image coordinates (0f..1f)
 * so rendered bitmaps and exported PDFs match the user's strokes pixel-for-pixel forever.
 */
private data class EraseStroke(
    val points: List<Offset>,
    val brushSizeRatio: Float,
    val color: Color
)

/**
 * Permanent manual cleanup screen for scanned pages.
 * Unlike ML Kit's non-destructive "Säubern" brush (which can revert when Play Services
 * re-applies auto-enhancement filters), strokes drawn here are flattened directly onto
 * the JPEG bitmap and exported into a clean PDF via Android's native PdfDocument API.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanCleanupScreen(
    pageUris: List<Uri>,
    onCancel: () -> Unit,
    onExportCleanedFiles: (List<File>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentIndex by remember { mutableIntStateOf(0) }
    var brushWidthPxOnScreen by remember { mutableFloatStateOf(42f) }
    var usePaperColor by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    // Per-page decoded bitmaps, sampled paper colors, and permanent stroke lists
    val bitmaps = remember(pageUris) { mutableStateListOf<Bitmap?>().apply { repeat(pageUris.size) { add(null) } } }
    val paperColors = remember(pageUris) { mutableStateListOf<Color>().apply { repeat(pageUris.size) { add(Color.White) } } }
    val strokesByPage = remember(pageUris) {
        pageUris.indices.map { mutableStateListOf<EraseStroke>() }
    }
    var activeStrokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var activeStrokeColor by remember { mutableStateOf(Color.White) }
    var activeStrokeRatio by remember { mutableFloatStateOf(0.04f) }

    BackHandler(enabled = !isSaving) { onCancel() }

    LaunchedEffect(pageUris) {
        withContext(Dispatchers.IO) {
            pageUris.forEachIndexed { idx, uri ->
                val bmp = decodeScaledBitmap(context, uri, maxDim = 2200)
                if (bmp != null) {
                    val cornerColor = samplePaperColor(bmp)
                    withContext(Dispatchers.Main) {
                        bitmaps[idx] = bmp
                        paperColors[idx] = cornerColor
                    }
                }
            }
        }
    }

    DisposableEffect(pageUris) {
        onDispose {
            bitmaps.forEach { if (it != null && !it.isRecycled) it.recycle() }
        }
    }

    val safeIdx = currentIndex.coerceIn(0, (pageUris.size - 1).coerceAtLeast(0))
    val currentBitmap = bitmaps.getOrNull(safeIdx)
    val currentStrokes = strokesByPage.getOrNull(safeIdx)
    val currentPaperColor = paperColors.getOrElse(safeIdx) { Color.White }
    val selectedColor = if (usePaperColor) currentPaperColor else Color.White

    fun exportAllPages() {
        if (isSaving) return
        isSaving = true
        scope.launch {
            val outFiles = withContext(Dispatchers.IO) {
                val cacheDir = File(context.cacheDir, "cleaned_scans").apply { if (!exists()) mkdirs() }
                val results = mutableListOf<File>()
                pageUris.forEachIndexed { idx, uri ->
                    val src = bitmaps.getOrNull(idx) ?: decodeScaledBitmap(context, uri, maxDim = 2200)
                    if (src != null) {
                        val copy = src.copy(Bitmap.Config.ARGB_8888, true)
                        val canvas = android.graphics.Canvas(copy)
                        val pageStrokes = strokesByPage.getOrNull(idx).orEmpty()
                        val minDim = min(copy.width, copy.height).toFloat()

                        for (stroke in pageStrokes) {
                            if (stroke.points.isEmpty()) continue
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = stroke.color.toArgb()
                                style = Paint.Style.STROKE
                                strokeWidth = (stroke.brushSizeRatio * minDim).coerceAtLeast(6f)
                                strokeCap = Paint.Cap.ROUND
                                strokeJoin = Paint.Join.ROUND
                            }
                            if (stroke.points.size == 1) {
                                val p = stroke.points.first()
                                paint.style = Paint.Style.FILL
                                canvas.drawCircle(
                                    p.x * copy.width,
                                    p.y * copy.height,
                                    paint.strokeWidth / 2f,
                                    paint
                                )
                            } else {
                                val path = AndroidPath()
                                path.moveTo(stroke.points[0].x * copy.width, stroke.points[0].y * copy.height)
                                for (i in 1 until stroke.points.size) {
                                    path.lineTo(stroke.points[i].x * copy.width, stroke.points[i].y * copy.height)
                                }
                                canvas.drawPath(path, paint)
                            }
                        }

                        val outFile = File(cacheDir, "clean_page_${System.currentTimeMillis()}_$idx.jpg")
                        FileOutputStream(outFile).use { fos ->
                            copy.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                        }
                        copy.recycle()
                        results.add(outFile)
                    }
                }
                results
            }
            isSaving = false
            onExportCleanedFiles(outFiles)
        }
    }

    Scaffold(
        containerColor = Slate950,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Slate900,
                    titleContentColor = Slate100
                ),
                navigationIcon = {
                    IconButton(onClick = onCancel, enabled = !isSaving) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "İptal", tint = Slate100)
                    }
                },
                title = {
                    Column {
                        Text("Kalıcı Alan / Leke Sil", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Sayfa ${safeIdx + 1} / ${pageUris.size} • Sildiğiniz yerler geri gelmez",
                            fontSize = 11.sp,
                            color = Slate400
                        )
                    }
                },
                actions = {
                    IconButton(
                        enabled = !isSaving && currentStrokes != null && currentStrokes.isNotEmpty(),
                        onClick = {
                            if (currentStrokes != null && currentStrokes.isNotEmpty()) {
                                currentStrokes.removeAt(currentStrokes.lastIndex)
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Geri Al", tint = Slate300)
                    }
                    IconButton(
                        enabled = !isSaving && currentStrokes != null && currentStrokes.isNotEmpty(),
                        onClick = { currentStrokes?.clear() }
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Sayfayı Temizle", tint = Slate300)
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = Slate900,
                border = BorderStroke(1.dp, Slate800),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Color swatch + Brush size slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ColorPill(
                            color = Color.White,
                            label = "Beyaz",
                            selected = !usePaperColor,
                            onClick = { usePaperColor = false }
                        )
                        ColorPill(
                            color = currentPaperColor,
                            label = "Kağıt",
                            selected = usePaperColor,
                            onClick = { usePaperColor = true }
                        )
                        Slider(
                            value = brushWidthPxOnScreen,
                            onValueChange = { brushWidthPxOnScreen = it },
                            valueRange = 14f..110f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = Indigo400,
                                activeTrackColor = Indigo500
                            )
                        )
                    }

                    // Page switcher + Save PDF CTA
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (pageUris.size > 1) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    enabled = safeIdx > 0 && !isSaving,
                                    onClick = { currentIndex = safeIdx - 1 }
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateBefore, null, tint = Slate100)
                                }
                                Text("${safeIdx + 1}/${pageUris.size}", color = Slate300, fontSize = 12.sp)
                                IconButton(
                                    enabled = safeIdx < pageUris.lastIndex && !isSaving,
                                    onClick = { currentIndex = safeIdx + 1 }
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateNext, null, tint = Slate100)
                                }
                            }
                        } else {
                            Text(
                                text = "Parmağınızla silinecek alanı boyayın",
                                color = Slate400,
                                fontSize = 11.sp
                            )
                        }

                        Button(
                            onClick = { exportAllPages() },
                            enabled = !isSaving && currentBitmap != null,
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald500),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Slate950
                                )
                            } else {
                                Icon(Icons.Rounded.Check, null, tint = Slate950, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (isSaving) "İşleniyor..." else "PDF Oluştur",
                                color = Slate950,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Slate950)
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = currentBitmap
            if (bmp == null) {
                CircularProgressIndicator(color = Indigo400)
            } else {
                val maxW = constraints.maxWidth.toFloat()
                val maxH = constraints.maxHeight.toFloat()
                val scale = min(maxW / bmp.width.toFloat(), maxH / bmp.height.toFloat())
                val drawW = (bmp.width * scale).roundToInt().coerceAtLeast(1)
                val drawH = (bmp.height * scale).roundToInt().coerceAtLeast(1)
                val offsetX = ((maxW - drawW) / 2f).roundToInt()
                val offsetY = ((maxH - drawH) / 2f).roundToInt()
                val minDrawDim = min(drawW, drawH).toFloat().coerceAtLeast(1f)

                fun toNormalized(pos: Offset): Offset {
                    val nx = ((pos.x - offsetX) / drawW.toFloat()).coerceIn(0f, 1f)
                    val ny = ((pos.y - offsetY) / drawH.toFloat()).coerceIn(0f, 1f)
                    return Offset(nx, ny)
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(safeIdx, usePaperColor, brushWidthPxOnScreen) {
                            detectTapGestures { pos ->
                                val norm = toNormalized(pos)
                                currentStrokes?.add(
                                    EraseStroke(
                                        points = listOf(norm),
                                        brushSizeRatio = brushWidthPxOnScreen / minDrawDim,
                                        color = selectedColor
                                    )
                                )
                            }
                        }
                        .pointerInput(safeIdx, usePaperColor, brushWidthPxOnScreen) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    activeStrokeColor = selectedColor
                                    activeStrokeRatio = brushWidthPxOnScreen / minDrawDim
                                    activeStrokePoints = listOf(toNormalized(start))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activeStrokePoints = activeStrokePoints + toNormalized(change.position)
                                },
                                onDragEnd = {
                                    if (activeStrokePoints.isNotEmpty()) {
                                        currentStrokes?.add(
                                            EraseStroke(
                                                points = activeStrokePoints,
                                                brushSizeRatio = activeStrokeRatio,
                                                color = activeStrokeColor
                                            )
                                        )
                                    }
                                    activeStrokePoints = emptyList()
                                },
                                onDragCancel = {
                                    activeStrokePoints = emptyList()
                                }
                            )
                        }
                ) {
                    drawImage(
                        image = bmp.asImageBitmap(),
                        dstOffset = IntOffset(offsetX, offsetY),
                        dstSize = IntSize(drawW, drawH)
                    )

                    fun drawStroke(stroke: EraseStroke) {
                        val pxWidth = (stroke.brushSizeRatio * minDrawDim).coerceAtLeast(4f)
                        if (stroke.points.size == 1) {
                            val p = stroke.points.first()
                            drawCircle(
                                color = stroke.color,
                                radius = pxWidth / 2f,
                                center = Offset(offsetX + p.x * drawW, offsetY + p.y * drawH)
                            )
                        } else if (stroke.points.size > 1) {
                            val path = Path().apply {
                                val p0 = stroke.points[0]
                                moveTo(offsetX + p0.x * drawW, offsetY + p0.y * drawH)
                                for (i in 1 until stroke.points.size) {
                                    val pi = stroke.points[i]
                                    lineTo(offsetX + pi.x * drawW, offsetY + pi.y * drawH)
                                }
                            }
                            drawPath(
                                path = path,
                                color = stroke.color,
                                style = Stroke(width = pxWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    currentStrokes?.forEach { drawStroke(it) }
                    if (activeStrokePoints.isNotEmpty()) {
                        drawStroke(
                            EraseStroke(
                                points = activeStrokePoints,
                                brushSizeRatio = activeStrokeRatio,
                                color = activeStrokeColor
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorPill(
    color: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) Indigo500.copy(alpha = 0.25f) else Slate800,
        border = BorderStroke(1.dp, if (selected) Indigo400 else Slate700),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                modifier = Modifier.size(14.dp),
                shape = CircleShape,
                color = color,
                border = BorderStroke(1.dp, Slate400)
            ) {}
            Text(label, color = Slate100, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun decodeScaledBitmap(context: android.content.Context, uri: Uri, maxDim: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (_: Exception) {
        null
    }
}

/**
 * Samples the average color near the 4 inner corners so the "Kağıt" brush blends
 * naturally into off-white or slightly shaded scanned documents.
 */
private fun samplePaperColor(bmp: Bitmap): Color {
    val w = bmp.width
    val h = bmp.height
    if (w < 10 || h < 10) return Color.White
    val dx = (w * 0.05f).toInt().coerceIn(2, w - 1)
    val dy = (h * 0.05f).toInt().coerceIn(2, h - 1)
    val points = listOf(
        dx to dy,
        (w - dx) to dy,
        dx to (h - dy),
        (w - dx) to (h - dy)
    )
    var r = 0L; var g = 0L; var b = 0L
    for ((px, py) in points) {
        val c = bmp.getPixel(px.coerceIn(0, w - 1), py.coerceIn(0, h - 1))
        r += android.graphics.Color.red(c)
        g += android.graphics.Color.green(c)
        b += android.graphics.Color.blue(c)
    }
    return Color((r / 4).toInt(), (g / 4).toInt(), (b / 4).toInt())
}
