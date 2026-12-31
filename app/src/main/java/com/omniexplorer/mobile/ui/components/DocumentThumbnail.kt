package com.omniexplorer.mobile.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.omniexplorer.mobile.data.model.FileItem
import com.omniexplorer.mobile.ui.theme.Indigo400
import com.omniexplorer.mobile.ui.theme.Purple400
import com.omniexplorer.mobile.ui.theme.Rose400
import com.omniexplorer.mobile.ui.theme.Slate700
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lightweight in-memory LRU cache for rendered PDF page-1 thumbnails.
 * Renders a single shared 320px thumbnail per PDF so switching between list view
 * and 2/3/4/5-column gallery grids reuses the exact same cached bitmap with zero re-renders.
 */
private object PdfThumbnailCache {
    private const val MAX_CACHE_BYTES = 10 * 1024 * 1024 // 10 MB
    private const val SHARED_RENDER_WIDTH_PX = 320

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val renderLock = Any()

    fun keyFor(file: File): String = "${file.absolutePath}|${file.lastModified()}"

    fun get(key: String): Bitmap? {
        val bmp = cache.get(key)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun loadOrRender(file: File): Bitmap? {
        if (!file.exists() || !file.isFile) return null
        val key = keyFor(file)
        get(key)?.let { return it }

        return synchronized(renderLock) {
            get(key)?.let { return it }
            try {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (renderer.pageCount <= 0) return null
                        renderer.openPage(0).use { page ->
                            val ratio = SHARED_RENDER_WIDTH_PX.toFloat() / page.width.coerceAtLeast(1)
                            val targetW = SHARED_RENDER_WIDTH_PX
                            val targetH = (page.height * ratio).toInt().coerceIn(100, 520)
                            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            cache.put(key, bitmap)
                            bitmap
                        }
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * Shows a real thumbnail preview (image crop or rendered PDF page 1) instead of static icons.
 * Falls back cleanly to the tinted file-type icon when unavailable.
 */
@Composable
fun DocumentThumbnail(
    item: FileItem,
    localFile: File?,
    size: Dp = 52.dp,
    fillContainer: Boolean = false,
    renderWidthPx: Int = if (fillContainer) 420 else 220,
    showPdfBadge: Boolean = true,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    val sizeModifier = if (fillContainer) modifier.fillMaxSize() else modifier.size(size)
    val fileExists = localFile != null && localFile.exists() && localFile.isFile

    when {
        item.isImageFile && fileExists -> {
            val context = LocalContext.current
            val imageRequest = remember(localFile?.absolutePath, localFile?.lastModified(), renderWidthPx) {
                ImageRequest.Builder(context)
                    .data(localFile)
                    .size(renderWidthPx, renderWidthPx)
                    .crossfade(true)
                    .build()
            }
            Surface(
                modifier = sizeModifier,
                shape = shape,
                color = Purple400.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, Slate700.copy(alpha = 0.7f))
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape)
                )
            }
        }

        item.isPdfFile && fileExists -> {
            val cacheKey = remember(localFile?.absolutePath, localFile?.lastModified()) {
                localFile?.let { PdfThumbnailCache.keyFor(it) }.orEmpty()
            }
            val thumbnail by produceState<Bitmap?>(
                initialValue = PdfThumbnailCache.get(cacheKey),
                key1 = cacheKey
            ) {
                if (value == null && localFile != null) {
                    value = withContext(Dispatchers.IO) {
                        PdfThumbnailCache.loadOrRender(localFile)
                    }
                }
            }

            Surface(
                modifier = sizeModifier,
                shape = shape,
                color = if (thumbnail != null) Color.White else Rose400.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, Slate700.copy(alpha = 0.7f))
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val bmp = thumbnail
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(shape)
                        )
                        if (showPdfBadge) {
                            // Subtle corner badge so PDFs are instantly distinguishable from photos
                            Surface(
                                shape = RoundedCornerShape(topStart = 5.dp),
                                color = Color(0xFFE11D48).copy(alpha = 0.92f),
                                modifier = Modifier.align(Alignment.BottomEnd)
                            ) {
                                Text(
                                    text = "PDF",
                                    color = Color.White,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = Rose400,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        else -> {
            val iconVector = when {
                item.isPdfFile -> Icons.Rounded.PictureAsPdf
                item.isImageFile -> Icons.Rounded.Image
                else -> Icons.Rounded.InsertDriveFile
            }
            val iconTint = when {
                item.isPdfFile -> Rose400
                item.isImageFile -> Purple400
                else -> Indigo400
            }
            Surface(
                modifier = sizeModifier,
                shape = shape,
                color = iconTint.copy(alpha = 0.14f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}
