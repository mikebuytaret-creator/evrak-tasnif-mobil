package com.omniexplorer.mobile.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.omniexplorer.mobile.data.model.DocumentTranslation
import com.omniexplorer.mobile.data.model.FileItem
import com.omniexplorer.mobile.data.model.SearchHit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

/**
 * Isolated app-private vault stored at `context.filesDir/OmniVault`.
 * Never scans the phone's gallery/DCIM; only documents captured or imported
 * specifically into this app appear here.
 */
class VaultStorageManager(private val context: Context) {

    companion object {
        const val VAULT_DIR_NAME = "OmniVault"
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
        private val TR_MAP = mapOf(
            'ç' to 'c', 'Ç' to 'c',
            'ğ' to 'g', 'Ğ' to 'g',
            'ı' to 'i', 'İ' to 'i', 'I' to 'i',
            'ö' to 'o', 'Ö' to 'o',
            'ş' to 's', 'Ş' to 's',
            'ü' to 'u', 'Ü' to 'u'
        )

        fun foldTurkish(text: String): String {
            val sb = StringBuilder(text.length)
            for (ch in text) {
                sb.append(TR_MAP[ch] ?: ch.lowercaseChar())
            }
            return sb.toString()
        }
    }

    val vaultRoot: File = File(context.filesDir, VAULT_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    val cameraCacheDir: File = File(context.cacheDir, "camera_capture").apply {
        if (!exists()) mkdirs()
    }

    val metadataManager = MetadataManager(vaultRoot)

    private fun resolveSafeFile(relPath: String): File {
        val clean = MetadataManager.normalizeRelPath(relPath)
        val target = if (clean.isEmpty()) vaultRoot else File(vaultRoot, clean)
        val rootCanonical = vaultRoot.canonicalPath
        val targetCanonical = target.canonicalPath
        require(targetCanonical == rootCanonical || targetCanonical.startsWith(rootCanonical + File.separator)) {
            "Geçersiz dosya yolu: $relPath"
        }
        return target
    }

    fun getFile(relPath: String): File = resolveSafeFile(relPath)

    fun createTempCameraFile(extension: String = "jpg"): File {
        if (!cameraCacheDir.exists()) cameraCacheDir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(cameraCacheDir, "scan_${stamp}_${System.currentTimeMillis() % 1000}.$extension")
    }

    suspend fun scanVault(): Pair<List<FileItem>, Int> = withContext(Dispatchers.IO) {
        if (!vaultRoot.exists()) vaultRoot.mkdirs()
        val activePaths = mutableSetOf<String>()
        collectRelPaths(vaultRoot, "", activePaths)
        metadataManager.reconcile(activePaths)
        val meta = metadataManager.loadMetadata()

        var fileCount = 0
        fun buildTree(dir: File, relPrefix: String): List<FileItem> {
            val children = dir.listFiles()
                ?.filter {
                    val name = it.name
                    name != MetadataManager.META_FILE_NAME &&
                        name != "${MetadataManager.META_FILE_NAME}.tmp"
                }
                ?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase(Locale("tr", "TR")) }))
                ?: emptyList()

            return children.map { entry ->
                val relPath = if (relPrefix.isEmpty()) entry.name else "$relPrefix/${entry.name}"
                if (entry.isDirectory) {
                    FileItem(
                        type = "directory",
                        name = entry.name,
                        path = relPath,
                        mtime = Instant.ofEpochMilli(entry.lastModified()).toString(),
                        children = buildTree(entry, relPath)
                    )
                } else {
                    fileCount++
                    val ext = entry.extension.lowercase(Locale.ROOT)
                    val record = meta.files[MetadataManager.normalizeRelPath(relPath)]
                    FileItem(
                        type = "file",
                        name = entry.name,
                        path = relPath,
                        size = entry.length(),
                        mtime = Instant.ofEpochMilli(entry.lastModified()).toString(),
                        extension = if (ext.isNotEmpty()) ".$ext" else "",
                        mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                            ?: if (ext == "pdf") "application/pdf" else "application/octet-stream",
                        isPdf = ext == "pdf",
                        isImage = ext in IMAGE_EXTS,
                        description = record?.description.orEmpty(),
                        metadataId = record?.id,
                        translation = record?.translation
                    )
                }
            }
        }

        val tree = buildTree(vaultRoot, "")
        tree to fileCount
    }

    private fun collectRelPaths(dir: File, prefix: String, out: MutableSet<String>) {
        dir.listFiles()?.forEach { f ->
            if (f.name == MetadataManager.META_FILE_NAME || f.name == "${MetadataManager.META_FILE_NAME}.tmp") {
                return@forEach
            }
            val rel = if (prefix.isEmpty()) f.name else "$prefix/${f.name}"
            if (f.isDirectory) {
                collectRelPaths(f, rel, out)
            } else {
                out.add(MetadataManager.normalizeRelPath(rel))
            }
        }
    }

    fun flattenFolders(tree: List<FileItem>): List<String> {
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

    fun flattenFiles(tree: List<FileItem>): List<FileItem> {
        val result = mutableListOf<FileItem>()
        fun visit(items: List<FileItem>) {
            for (item in items) {
                if (item.isDirectory) {
                    item.children?.let { visit(it) }
                } else {
                    result.add(item)
                }
            }
        }
        visit(tree)
        return result
    }

    suspend fun createFolder(parentRelPath: String, rawName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeName(rawName)
            require(safeName.isNotBlank()) { "Klasör adı boş olamaz." }
            val relPath = if (parentRelPath.isBlank()) safeName else "${MetadataManager.normalizeRelPath(parentRelPath)}/$safeName"
            val target = resolveSafeFile(relPath)
            if (target.exists()) throw IllegalStateException("Bu isimde bir klasör zaten var.")
            if (!target.mkdirs()) throw IllegalStateException("Klasör oluşturulamadı.")
            relPath
        }
    }

    suspend fun importFromUri(
        uri: Uri,
        targetFolder: String,
        preferredName: String? = null,
        description: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = resolveSafeFile(targetFolder).apply { if (!exists()) mkdirs() }
            val detectedName = resolveDisplayName(uri) ?: generateTimestampName(extensionFromUri(uri))
            val requestedName = preferredName?.takeIf { it.isNotBlank() }?.let { pref ->
                val ext = detectedName.substringAfterLast('.', "")
                if (pref.contains('.') || ext.isEmpty()) pref else "$pref.$ext"
            } ?: detectedName

            val destFile = uniqueFile(dir, sanitizeName(requestedName))
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Dosya okunamadı.")

            val relPath = vaultRoot.toPath().relativize(destFile.toPath()).toString().replace('\\', '/')
            if (!description.isNullOrBlank()) {
                metadataManager.updateDescription(relPath, description.trim())
            }
            relPath
        }
    }

    suspend fun importLocalFile(
        source: File,
        targetFolder: String,
        preferredName: String? = null,
        description: String? = null,
        deleteSourceAfter: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = resolveSafeFile(targetFolder).apply { if (!exists()) mkdirs() }
            val ext = source.extension.ifEmpty { "jpg" }
            val baseName = preferredName?.takeIf { it.isNotBlank() }?.let { pref ->
                if (pref.lowercase(Locale.ROOT).endsWith(".$ext")) pref else "$pref.$ext"
            } ?: generateTimestampName(ext)

            val destFile = uniqueFile(dir, sanitizeName(baseName))
            source.copyTo(destFile, overwrite = false)
            if (deleteSourceAfter) source.delete()

            val relPath = vaultRoot.toPath().relativize(destFile.toPath()).toString().replace('\\', '/')
            if (!description.isNullOrBlank()) {
                metadataManager.updateDescription(relPath, description.trim())
            }
            relPath
        }
    }

    suspend fun saveDownloadedFile(
        relPath: String,
        writeStream: (File) -> Unit,
        description: String? = null,
        translation: DocumentTranslation? = null,
        remoteId: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = MetadataManager.normalizeRelPath(relPath)
            val dest = resolveSafeFile(clean)
            dest.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val temp = File(dest.parentFile, "${dest.name}.part")
            try {
                writeStream(temp)
                if (dest.exists()) dest.delete()
                if (!temp.renameTo(dest)) {
                    temp.copyTo(dest, overwrite = true)
                    temp.delete()
                }
            } catch (e: Exception) {
                if (temp.exists()) temp.delete()
                throw e
            }
            if (!description.isNullOrBlank() || translation != null) {
                metadataManager.upsertMetadata(clean, description, translation, remoteId)
            }
            clean
        }
    }

    suspend fun updateDescription(relPath: String, description: String) = withContext(Dispatchers.IO) {
        metadataManager.updateDescription(relPath, description)
    }

    suspend fun renameItem(oldRelPath: String, newName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanOld = MetadataManager.normalizeRelPath(oldRelPath)
            val oldFile = resolveSafeFile(cleanOld)
            if (!oldFile.exists()) throw IllegalStateException("Dosya bulunamadı.")

            var cleanName = sanitizeName(newName)
            require(cleanName.isNotBlank()) { "Yeni ad boş olamaz." }
            if (oldFile.isFile && oldFile.extension.isNotEmpty()) {
                val origExt = oldFile.extension
                val dotExt = ".$origExt"
                val base = if (cleanName.endsWith(dotExt, ignoreCase = true) && cleanName.length > dotExt.length) {
                    cleanName.dropLast(dotExt.length)
                } else {
                    cleanName
                }
                val safeBase = base.trim().trim('.')
                require(safeBase.isNotBlank()) { "Yeni ad boş olamaz." }
                cleanName = "$safeBase.$origExt"
            }

            val parentRel = cleanOld.substringBeforeLast('/', "")
            val newRelPath = if (parentRel.isEmpty()) cleanName else "$parentRel/$cleanName"
            val newFile = resolveSafeFile(newRelPath)
            if (newFile.exists() && newFile.canonicalPath != oldFile.canonicalPath) {
                throw IllegalStateException("Bu isimde bir dosya/klasör zaten var.")
            }
            if (!oldFile.renameTo(newFile)) throw IllegalStateException("Yeniden adlandırma başarısız.")
            metadataManager.onRenamedOrMoved(cleanOld, newRelPath)
            newRelPath
        }
    }

    suspend fun moveItem(oldRelPath: String, targetFolderRelPath: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanOld = MetadataManager.normalizeRelPath(oldRelPath)
            val oldFile = resolveSafeFile(cleanOld)
            if (!oldFile.exists()) throw IllegalStateException("Dosya bulunamadı.")

            val cleanTargetFolder = MetadataManager.normalizeRelPath(targetFolderRelPath)
            val targetDir = resolveSafeFile(cleanTargetFolder).apply { if (!exists()) mkdirs() }
            val newRelPath = if (cleanTargetFolder.isEmpty()) oldFile.name else "$cleanTargetFolder/${oldFile.name}"
            val newFile = resolveSafeFile(newRelPath)

            if (newFile.canonicalPath == oldFile.canonicalPath) return@runCatching cleanOld
            if (oldFile.isDirectory && newFile.canonicalPath.startsWith(oldFile.canonicalPath + File.separator)) {
                throw IllegalStateException("Bir klasör kendi içine taşınamaz.")
            }
            val finalDest = uniqueFile(targetDir, oldFile.name)
            if (!oldFile.renameTo(finalDest)) {
                oldFile.copyRecursively(finalDest, overwrite = true)
                oldFile.deleteRecursively()
            }
            val finalRel = vaultRoot.toPath().relativize(finalDest.toPath()).toString().replace('\\', '/')
            metadataManager.onRenamedOrMoved(cleanOld, finalRel)
            finalRel
        }
    }

    suspend fun deleteItem(relPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = MetadataManager.normalizeRelPath(relPath)
            val target = resolveSafeFile(clean)
            if (target.exists()) {
                val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
                if (!deleted) throw IllegalStateException("Silme işlemi başarısız.")
            }
            metadataManager.onDeleted(clean)
        }
    }

    fun searchLocal(tree: List<FileItem>, rawQuery: String): List<SearchHit> {
        val query = foldTurkish(rawQuery.trim())
        if (query.isEmpty()) return emptyList()
        val tokens = query.split(Regex("\\s+")).filter { it.isNotEmpty() }

        return flattenFiles(tree).mapNotNull { file ->
            val nameF = foldTurkish(file.name)
            val descF = foldTurkish(file.description.orEmpty())
            val pathF = foldTurkish(file.path)
            val trSummaryF = foldTurkish(file.translation?.summary.orEmpty())
            val trTextF = foldTurkish(file.translation?.translatedText.orEmpty())

            var score = 0
            val reasons = mutableListOf<String>()

            if (nameF.contains(query)) {
                score += 45; reasons.add("Dosya adı")
            }
            if (descF.contains(query)) {
                score += 40; reasons.add("Açıklama")
            }
            if (trSummaryF.contains(query) || trTextF.contains(query)) {
                score += 30; reasons.add("Çeviri")
            }
            if (pathF.contains(query) && !nameF.contains(query)) {
                score += 15; reasons.add("Klasör")
            }

            var tokenHits = 0
            for (t in tokens) {
                if (nameF.contains(t) || descF.contains(t) || pathF.contains(t) || trSummaryF.contains(t) || trTextF.contains(t)) {
                    tokenHits++
                }
            }
            if (tokenHits > 0 && score == 0) {
                score = (tokenHits * 25).coerceAtMost(85)
                reasons.add("$tokenHits kelime eşleşti")
            } else if (tokenHits == tokens.size && tokens.size > 1) {
                score = (score + 15).coerceAtMost(99)
            }

            if (score > 0) SearchHit(file, score.coerceAtMost(100), reasons.distinct().joinToString(" • "))
            else null
        }.sortedByDescending { it.score }
    }

    suspend fun buildPdfFromImageFiles(
        imageFiles: List<File>,
        targetFolder: String,
        preferredName: String? = null,
        description: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(imageFiles.isNotEmpty()) { "PDF için sayfa bulunamadı." }
            val dir = resolveSafeFile(targetFolder).apply { if (!exists()) mkdirs() }
            val baseName = preferredName?.takeIf { it.isNotBlank() }?.let { pref ->
                if (pref.lowercase(Locale.ROOT).endsWith(".pdf")) pref else "$pref.pdf"
            } ?: generateTimestampName("pdf")
            val destFile = uniqueFile(dir, sanitizeName(baseName))

            val pdfDocument = PdfDocument()
            try {
                imageFiles.forEachIndexed { idx, file ->
                    val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                        ?: throw IllegalStateException("Sayfa ${idx + 1} okunamadı.")
                    try {
                        val pageInfo = PdfDocument.PageInfo.Builder(
                            bitmap.width.coerceAtLeast(1),
                            bitmap.height.coerceAtLeast(1),
                            idx + 1
                        ).create()
                        val page = pdfDocument.startPage(pageInfo)
                        page.canvas.drawColor(android.graphics.Color.WHITE)
                        page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                        pdfDocument.finishPage(page)
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                }
                FileOutputStream(destFile).use { out ->
                    pdfDocument.writeTo(out)
                }
            } finally {
                pdfDocument.close()
            }

            val relPath = vaultRoot.toPath().relativize(destFile.toPath()).toString().replace('\\', '/')
            if (!description.isNullOrBlank()) {
                metadataManager.updateDescription(relPath, description.trim())
            }
            relPath
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extensionFromUri(uri: Uri): String {
        val mime = context.contentResolver.getType(uri)
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
    }

    private fun generateTimestampName(ext: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "Belge_$stamp.$ext"
    }

    private fun sanitizeName(name: String): String {
        return name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('.')
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_($counter)$ext")
            counter++
        }
        return candidate
    }
}
