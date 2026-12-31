package com.omniexplorer.mobile.data.local

import com.omniexplorer.mobile.data.model.DocumentTranslation
import com.omniexplorer.mobile.data.model.FileMetadataRecord
import com.omniexplorer.mobile.data.model.WorkspaceMetadata
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

/**
 * Manages the hidden `.workspace_meta.json` inside the app's isolated vault.
 * Uses the exact same schema and MD5-first-8KB fingerprint algorithm as desktop server/metadataManager.js.
 */
class MetadataManager(private val vaultRoot: File) {

    companion object {
        const val META_FILE_NAME = ".workspace_meta.json"
        private const val FINGERPRINT_SAMPLE_BYTES = 8192

        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
            prettyPrint = true
        }

        fun normalizeRelPath(relPath: String): String {
            return relPath.replace('\\', '/').trimStart('/').trimEnd('/')
        }

        fun computeFingerprint(file: File): String {
            if (!file.exists() || !file.isFile) return ""
            return try {
                val length = file.length()
                val toRead = minOf(FINGERPRINT_SAMPLE_BYTES.toLong(), length).toInt()
                val buffer = ByteArray(toRead)
                if (toRead > 0) {
                    FileInputStream(file).use { input ->
                        var offset = 0
                        while (offset < toRead) {
                            val read = input.read(buffer, offset, toRead - offset)
                            if (read <= 0) break
                            offset += read
                        }
                    }
                }
                val md5 = MessageDigest.getInstance("MD5").digest(buffer)
                val hex = md5.joinToString("") { "%02x".format(it) }
                "$length-$hex"
            } catch (_: Exception) {
                ""
            }
        }
    }

    private val metaFile: File
        get() = File(vaultRoot, META_FILE_NAME)

    @Synchronized
    fun loadMetadata(): WorkspaceMetadata {
        return try {
            if (metaFile.exists()) {
                val text = metaFile.readText(Charsets.UTF_8)
                json.decodeFromString<WorkspaceMetadata>(text)
            } else {
                WorkspaceMetadata()
            }
        } catch (_: Exception) {
            WorkspaceMetadata()
        }
    }

    @Synchronized
    fun saveMetadata(data: WorkspaceMetadata): Boolean {
        return try {
            if (!vaultRoot.exists()) vaultRoot.mkdirs()
            val tempFile = File(vaultRoot, "$META_FILE_NAME.tmp")
            tempFile.writeText(json.encodeToString(data), Charsets.UTF_8)
            if (!tempFile.renameTo(metaFile)) {
                tempFile.copyTo(metaFile, overwrite = true)
                tempFile.delete()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun updateDescription(relPath: String, description: String): FileMetadataRecord {
        val cleanPath = normalizeRelPath(relPath)
        val data = loadMetadata()
        val file = File(vaultRoot, cleanPath)
        val fp = computeFingerprint(file)
        val now = Instant.now().toString()

        val existing = data.files[cleanPath]
        val updated = if (existing == null) {
            FileMetadataRecord(
                id = UUID.randomUUID().toString(),
                path = cleanPath,
                name = cleanPath.substringAfterLast('/'),
                description = description,
                fingerprint = fp,
                updatedAt = now
            )
        } else {
            existing.copy(
                description = description,
                fingerprint = fp.ifEmpty { existing.fingerprint },
                updatedAt = now
            )
        }
        data.files[cleanPath] = updated
        saveMetadata(data)
        return updated
    }

    @Synchronized
    fun upsertMetadata(
        relPath: String,
        description: String?,
        translation: DocumentTranslation?,
        remoteId: String? = null
    ) {
        val cleanPath = normalizeRelPath(relPath)
        val data = loadMetadata()
        val file = File(vaultRoot, cleanPath)
        val fp = computeFingerprint(file)
        val now = Instant.now().toString()

        val existing = data.files[cleanPath]
        data.files[cleanPath] = FileMetadataRecord(
            id = existing?.id?.ifEmpty { null } ?: remoteId ?: UUID.randomUUID().toString(),
            path = cleanPath,
            name = cleanPath.substringAfterLast('/'),
            description = description ?: existing?.description.orEmpty(),
            fingerprint = fp.ifEmpty { existing?.fingerprint.orEmpty() },
            updatedAt = now,
            translation = translation ?: existing?.translation
        )
        saveMetadata(data)
    }

    @Synchronized
    fun updateTranslation(relPath: String, translation: DocumentTranslation): FileMetadataRecord {
        val cleanPath = normalizeRelPath(relPath)
        val data = loadMetadata()
        val file = File(vaultRoot, cleanPath)
        val fp = computeFingerprint(file)
        val now = Instant.now().toString()

        val existing = data.files[cleanPath]
        val updated = if (existing == null) {
            FileMetadataRecord(
                id = UUID.randomUUID().toString(),
                path = cleanPath,
                name = cleanPath.substringAfterLast('/'),
                description = "",
                fingerprint = fp,
                updatedAt = now,
                translation = translation
            )
        } else {
            existing.copy(
                fingerprint = fp.ifEmpty { existing.fingerprint },
                updatedAt = now,
                translation = translation
            )
        }
        data.files[cleanPath] = updated
        saveMetadata(data)
        return updated
    }

    @Synchronized
    fun deleteTranslation(relPath: String) {
        val cleanPath = normalizeRelPath(relPath)
        val data = loadMetadata()
        val existing = data.files[cleanPath] ?: return
        data.files[cleanPath] = existing.copy(
            translation = null,
            updatedAt = Instant.now().toString()
        )
        saveMetadata(data)
    }

    @Synchronized
    fun onRenamedOrMoved(oldRelPath: String, newRelPath: String) {
        val cleanOld = normalizeRelPath(oldRelPath)
        val cleanNew = normalizeRelPath(newRelPath)
        if (cleanOld == cleanNew) return

        val data = loadMetadata()
        var changed = false
        val now = Instant.now().toString()

        val exact = data.files.remove(cleanOld)
        if (exact != null) {
            val fp = computeFingerprint(File(vaultRoot, cleanNew))
            data.files[cleanNew] = exact.copy(
                path = cleanNew,
                name = cleanNew.substringAfterLast('/'),
                fingerprint = fp.ifEmpty { exact.fingerprint },
                updatedAt = now
            )
            changed = true
        } else {
            val oldPrefix = "$cleanOld/"
            val newPrefix = "$cleanNew/"
            val keysToMove = data.files.keys.filter { it.startsWith(oldPrefix) }
            for (key in keysToMove) {
                val record = data.files.remove(key) ?: continue
                val remainder = key.removePrefix(oldPrefix)
                val targetKey = normalizeRelPath(newPrefix + remainder)
                data.files[targetKey] = record.copy(
                    path = targetKey,
                    name = targetKey.substringAfterLast('/'),
                    updatedAt = now
                )
                changed = true
            }
        }

        if (changed) saveMetadata(data)
    }

    @Synchronized
    fun onDeleted(relPath: String) {
        val cleanPath = normalizeRelPath(relPath)
        val data = loadMetadata()
        var changed = data.files.remove(cleanPath) != null
        val prefix = "$cleanPath/"
        val nestedKeys = data.files.keys.filter { it.startsWith(prefix) }
        for (key in nestedKeys) {
            data.files.remove(key)
            changed = true
        }
        if (changed) saveMetadata(data)
    }

    @Synchronized
    fun reconcile(activeRelPaths: Set<String>) {
        val normalizedActive = activeRelPaths.map { normalizeRelPath(it) }.toSet()
        val data = loadMetadata()
        val orphanKeys = data.files.keys.filter { it !in normalizedActive }
        if (orphanKeys.isEmpty()) return

        var changed = false
        for (orphanKey in orphanKeys) {
            val orphan = data.files[orphanKey] ?: continue
            if (orphan.fingerprint.isEmpty()) continue

            val match = normalizedActive.firstOrNull { curr ->
                !data.files.containsKey(curr) &&
                    computeFingerprint(File(vaultRoot, curr)) == orphan.fingerprint
            }
            if (match != null) {
                data.files.remove(orphanKey)
                data.files[match] = orphan.copy(
                    path = match,
                    name = match.substringAfterLast('/'),
                    updatedAt = Instant.now().toString()
                )
                changed = true
            }
        }

        if (changed) saveMetadata(data)
    }
}
