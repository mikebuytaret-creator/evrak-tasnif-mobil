package com.omniexplorer.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniexplorer.mobile.data.model.FileItem
import com.omniexplorer.mobile.ui.theme.Amber400
import com.omniexplorer.mobile.ui.theme.Emerald400
import com.omniexplorer.mobile.ui.theme.Emerald950
import com.omniexplorer.mobile.ui.theme.Indigo500
import com.omniexplorer.mobile.ui.theme.Slate100
import com.omniexplorer.mobile.ui.theme.Slate400
import com.omniexplorer.mobile.ui.theme.Slate800
import com.omniexplorer.mobile.ui.theme.Slate900
import com.omniexplorer.mobile.ui.theme.Slate950
import java.io.File

private fun countNestedFiles(node: FileItem): Int {
    if (!node.isDirectory) return 1
    return node.children.orEmpty().sumOf { countNestedFiles(it) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderGridTile(
    item: FileItem,
    columns: Int,
    onOpen: () -> Unit,
    onLongPress: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val count = countNestedFiles(item)
    val compact = columns >= 4

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .combinedClickable(
                onClick = onOpen,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            ),
        shape = RoundedCornerShape(10.dp),
        color = Slate900,
        border = BorderStroke(1.dp, Slate800)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = Amber400,
                modifier = Modifier.size(if (compact) 28.dp else 40.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.name,
                color = Slate100,
                fontSize = if (compact) 10.sp else 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            if (!compact) {
                Text(
                    text = if (count == 0) "Boş" else "$count dosya",
                    color = Slate400,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGridTile(
    item: FileItem,
    localFile: File?,
    columns: Int,
    selectionMode: Boolean,
    isSelected: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val compact = columns >= 4
    val renderPx = when (columns) {
        2 -> 540
        3 -> 400
        else -> 260
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .combinedClickable(
                onClick = onOpen,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            ),
        shape = RoundedCornerShape(10.dp),
        color = Slate900,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) Indigo500 else Slate800
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            DocumentThumbnail(
                item = item,
                localFile = localFile,
                fillContainer = true,
                renderWidthPx = renderPx,
                showPdfBadge = false
            )

            // Bottom readability gradient + compact filename
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .padding(horizontal = if (compact) 4.dp else 6.dp, vertical = if (compact) 3.dp else 5.dp)
            ) {
                Text(
                    text = item.name,
                    color = Color.White,
                    fontSize = if (compact) 9.sp else 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Top-right micro badges (PDF / TR)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.translation != null && !compact) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = Emerald950.copy(alpha = 0.92f)
                    ) {
                        Icon(
                            Icons.Rounded.Translate,
                            contentDescription = "TR Çeviri",
                            tint = Emerald400,
                            modifier = Modifier
                                .padding(2.dp)
                                .size(11.dp)
                        )
                    }
                }
                if (item.isPdfFile) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color(0xFFE11D48).copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = "PDF",
                            color = Color.White,
                            fontSize = if (compact) 7.sp else 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            // Multi-select indicator overlay
            if (selectionMode) {
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) Indigo500 else Slate950.copy(alpha = 0.72f),
                    modifier = Modifier
                        .size(if (compact) 20.dp else 24.dp)
                        .align(Alignment.TopStart)
                        .padding(3.dp)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isSelected) Slate100 else Slate400,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
