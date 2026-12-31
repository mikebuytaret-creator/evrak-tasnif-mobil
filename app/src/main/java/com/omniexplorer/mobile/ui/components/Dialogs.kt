package com.omniexplorer.mobile.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.RestorePage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniexplorer.mobile.ui.theme.Amber400
import com.omniexplorer.mobile.ui.theme.Emerald400
import com.omniexplorer.mobile.ui.theme.Emerald500
import com.omniexplorer.mobile.ui.theme.Indigo500
import com.omniexplorer.mobile.ui.theme.Rose400
import com.omniexplorer.mobile.ui.theme.Slate100
import com.omniexplorer.mobile.ui.theme.Slate300
import com.omniexplorer.mobile.ui.theme.Slate400
import com.omniexplorer.mobile.ui.theme.Slate800
import com.omniexplorer.mobile.ui.theme.Slate950

/**
 * Splits a file name into editable base name and preserved extension (including dot).
 * Example: "rapor.2026.pdf" -> ("rapor.2026", ".pdf")
 */
fun splitFileName(fileName: String): Pair<String, String> {
    val dotIndex = fileName.lastIndexOf('.')
    if (dotIndex <= 0 || dotIndex == fileName.lastIndex) {
        return fileName to ""
    }
    return fileName.substring(0, dotIndex) to fileName.substring(dotIndex)
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String = "",
    suffixText: String? = null,
    helperText: String? = null,
    confirmText: String = "Kaydet",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(label) },
                    suffix = if (!suffixText.isNullOrEmpty()) {
                        {
                            Text(
                                text = suffixText,
                                color = Slate400,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else null,
                    supportingText = if (!helperText.isNullOrEmpty()) {
                        { Text(helperText, color = Slate400, fontSize = 11.sp) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (value.isNotBlank()) onConfirm(value.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = Indigo500)
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}

@Composable
fun SaveDocumentMetaDialog(
    title: String,
    suggestedName: String,
    onDismiss: () -> Unit,
    onConfirm: (docName: String, description: String) -> Unit
) {
    val (suggestedBase, suggestedExt) = remember(suggestedName) { splitFileName(suggestedName) }
    var docName by remember(suggestedName) { mutableStateOf(suggestedBase) }
    var description by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = docName,
                    onValueChange = { docName = it },
                    label = { Text("Belge Adı") },
                    suffix = if (suggestedExt.isNotEmpty()) {
                        {
                            Text(
                                text = suggestedExt,
                                color = Slate400,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Açıklama / Not (İsteğe bağlı)") },
                    placeholder = { Text("Örn: Sigorta poliçesi 2026") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val base = docName.trim().ifBlank { suggestedBase }
                    val finalName = if (suggestedExt.isNotEmpty() && !base.endsWith(suggestedExt, ignoreCase = true)) {
                        "$base$suggestedExt"
                    } else {
                        base
                    }
                    onConfirm(finalName, description.trim())
                },
                colors = ButtonDefaults.buttonColors(containerColor = Indigo500)
            ) {
                Text("Kasaya Kaydet")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}

@Composable
fun MoveItemDialog(
    itemName: String,
    folders: List<String>,
    onDismiss: () -> Unit,
    onSelectFolder: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("\"$itemName\" Taşı") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                items(folders) { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectFolder(folder) }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Folder, null, tint = Amber400)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (folder.isEmpty()) "Ana Kasa (Kök Klasör)" else folder,
                            color = Slate100
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}

@Composable
fun ConfirmDeleteDialog(
    itemName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Silmeyi Onayla") },
        text = {
            Column {
                Text("\"$itemName\" uygulamanın kasasından kalıcı olarak silinecek.")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Açıklama ve çeviri notları da temizlenir.",
                    color = Slate400
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Rose400)
            ) {
                Text("Sil")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}

@Composable
fun ConfirmBulkDeleteDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$count Belgeyi Sil") },
        text = {
            Column {
                Text("Seçili $count belge uygulamanın kasasından kalıcı olarak silinecek.")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Açıklama ve çeviri notları da temizlenir.",
                    color = Slate400
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Rose400)
            ) {
                Text("Tümünü Sil")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}

@Composable
fun BackupRestoreDialog(
    totalFiles: Int,
    totalBytes: Long,
    onDismiss: () -> Unit,
    onExportZip: () -> Unit,
    onImportZip: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yedekle & Geri Yükle") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Slate800,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Kasa Boyutu: $totalFiles belge • ${formatFileSize(totalBytes).ifEmpty { "0 B" }}",
                            color = Slate100,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Tüm klasörler, PDF/fotoğraflar, açıklamalar ve TR çeviriler (.workspace_meta.json) tek ZIP dosyasına dahil edilir.",
                            color = Slate300,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Text(
                    text = "Not: Android'in otomatik Google Drive yedeği 25 MB ile sınırlıdır. Önemli evraklar için düzenli ZIP yedek almanız önerilir. Geri yüklemede mevcut dosyalar silinmez; güncel notlar korunarak birleştirilir.",
                    color = Slate400,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )

                Button(
                    onClick = { onDismiss(); onExportZip() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Archive, null, tint = Slate950, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ZIP Yedek Al (Dışa Aktar)", color = Slate950, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { onDismiss(); onImportZip() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.RestorePage, null, tint = Emerald400, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ZIP Yedekten Geri Yükle", color = Slate100)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Kapat") }
        }
    )
}
