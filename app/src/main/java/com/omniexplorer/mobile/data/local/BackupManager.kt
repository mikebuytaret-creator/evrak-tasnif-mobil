package com.omniexplorer.mobile.data.local

import android.content.Context
import android.net.Uri
import com.omniexplorer.mobile.data.model.WorkspaceMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Streams the entire isolated `OmniVault/` directory (including `.workspace_meta.json`)
 * to/from a single ZIP archive chosen via Storage Access Framework.
 */
class BackupManager(
    private val context: Context,
    private val storage: VaultStorageManager
) {
    private val vaultRoot: File get() = storage.vaultRoot
    private val metadataManager: MetadataManager get() = storage.metadataManager

    suspend fun getVaultStats(): Pair<Int, Long> = withContext(Dispatchers.IO) {
        var count = 0
        var bytes = 0L
        fun walk(dir: File) {
            dir.listFiles()?.forEach { f ->
                if (f.name == "${MetadataManager.META_FILE_NAME}.tmp" || f.name.endsWith(".part")) {
                    return@forEach
                }
                if (f.isDirectory) {
                    walk(f)
                } else {
                    if (f.name != MetadataManager.META_FILE_NAME) {
                        count++
                    }
                    bytes += f.length()
                }
            }
        }
        if (vaultRoot.exists()) walk(vaultRoot)
        count to bytes
    }

    suspend fun exportVaultToZip(outputUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val outStream = context.contentResolver.openOutputStream(outputUri)
                ?: throw IllegalStateException("Yedek dosyası oluşturulamadı.")

            var exportedDocs = 0
            val buffer = ByteArray(8192)
            val rootPath = vaultRoot.toPath()

            ZipOutputStream(BufferedOutputStream(outStream)).use { zipOut ->
                fun addRecursive(dir: File) {
                    dir.listFiles()?.sortedBy { it.name }?.forEach { entry ->
                        if (entry.name == "${MetadataManager.META_FILE_NAME}.tmp" || entry.name.endsWith(".part")) {
                            return@forEach
                        }
                        if (entry.isDirectory) {
                            addRecursive(entry)
                        } else {
                            val relPath = rootPath.relativize(entry.toPath())
                                .toString()
                                .replace('\\', '/')
                            val zipEntry = ZipEntry(relPath)
                            zipEntry.time = entry.lastModified()
                            zipOut.putNextEntry(zipEntry)
                            BufferedInputStream(FileInputStream(entry)).use { input ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    zipOut.write(buffer, 0, read)
                                }
                            }
                            zipOut.closeEntry()
                            if (entry.name != MetadataManager.META_FILE_NAME) {
                                exportedDocs++
                            }
                        }
                    }
                }

                if (vaultRoot.exists()) {
                    addRecursive(vaultRoot)
                }
            }

            exportedDocs
        }
    }

    suspend fun importVaultFromZip(inputUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val inStream = context.contentResolver.openInputStream(inputUri)
                ?: throw IllegalStateException("Yedek dosyası açılamadı.")

            if (!vaultRoot.exists()) vaultRoot.mkdirs()
            val canonicalRoot = vaultRoot.canonicalPath
            val buffer = ByteArray(8192)
            var importedDocs = 0
            var incomingMetadataJson: String? = null

            ZipInputStream(BufferedInputStream(inStream)).use { zipIn ->
                while (true) {
                    val entry = zipIn.nextEntry ?: break
                    val cleanName = MetadataManager.normalizeRelPath(entry.name)
                    if (cleanName.isEmpty() || cleanName.startsWith("__MACOSX/")) {
                        zipIn.closeEntry()
                        continue
                    }

                    if (entry.isDirectory) {
                        val dir = File(vaultRoot, cleanName)
                        val canonicalDir = dir.canonicalPath
                        if (canonicalDir == canonicalRoot || canonicalDir.startsWith(canonicalRoot + File.separator)) {
                            dir.mkdirs()
                        }
                        zipIn.closeEntry()
                        continue
                    }

                    // Merge .workspace_meta.json instead of blindly overwriting existing notes
                    if (cleanName == MetadataManager.META_FILE_NAME) {
                        incomingMetadataJson = zipIn.readBytes().toString(Charsets.UTF_8)
                        zipIn.closeEntry()
                        continue
                    }

                    if (cleanName.endsWith(".tmp") || cleanName.endsWith(".part")) {
                        zipIn.closeEntry()
                        continue
                    }

                    val target = File(vaultRoot, cleanName)
                    val canonicalTarget = target.canonicalPath
                    // Strict Zip Slip guard
                    require(canonicalTarget.startsWith(canonicalRoot + File.separator)) {
                        "Güvensiz ZIP yolu engellendi: $cleanName"
                    }

                    target.parentFile?.let { if (!it.exists()) it.mkdirs() }
                    val tempFile = File(target.parentFile, "${target.name}.part")
                    try {
                        BufferedOutputStream(FileOutputStream(tempFile)).use { out ->
                            while (true) {
                                val read = zipIn.read(buffer)
                                if (read <= 0) break
                                out.write(buffer, 0, read)
                            }
                        }
                        if (target.exists()) target.delete()
                        if (!tempFile.renameTo(target)) {
                            tempFile.copyTo(target, overwrite = true)
                            tempFile.delete()
                        }
                        importedDocs++
                    } catch (e: Exception) {
                        if (tempFile.exists()) tempFile.delete()
                        throw e
                    } finally {
                        zipIn.closeEntry()
                    }
                }
            }

            incomingMetadataJson?.let { rawJson ->
                mergeMetadataJson(rawJson)
            }

            importedDocs
        }
    }

    private fun mergeMetadataJson(incomingRaw: String) {
        val incoming = try {
            MetadataManager.json.decodeFromString<WorkspaceMetadata>(incomingRaw)
        } catch (_: Exception) {
            return
        }

        val current = metadataManager.loadMetadata()
        var changed = false

        for ((rawKey, incomingRecord) in incoming.files) {
            val key = MetadataManager.normalizeRelPath(rawKey)
            val existing = current.files[key]
            if (existing == null || incomingRecord.updatedAt >= existing.updatedAt) {
                current.files[key] = incomingRecord.copy(path = key)
                changed = true
            }
        }

        for ((k, v) in incoming.settings) {
            if (!current.settings.containsKey(k)) {
                current.settings[k] = v
                changed = true
            }
        }

        if (changed) {
            metadataManager.saveMetadata(current)
        }
    }
}
