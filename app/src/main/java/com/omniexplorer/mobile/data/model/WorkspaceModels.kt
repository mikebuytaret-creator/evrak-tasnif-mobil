package com.omniexplorer.mobile.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Exact match for desktop client/src/types.ts & server/metadataManager.js
 * so .workspace_meta.json and Wi-Fi sync payloads are 100% compatible.
 */
@Serializable
data class DocumentTranslationKeyDetail(
    val label: String = "",
    val value: String = ""
)

@Serializable
data class DocumentTranslation(
    val summary: String = "",
    val documentType: String = "",
    val originalLanguage: String = "",
    val keyDetails: List<DocumentTranslationKeyDetail> = emptyList(),
    val translatedText: String = "",
    val translatedAt: String = "",
    val model: String? = null
)

@Serializable
data class FileMetadataRecord(
    val id: String = "",
    val path: String = "",
    val name: String = "",
    val description: String = "",
    val fingerprint: String = "",
    val updatedAt: String = "",
    val translation: DocumentTranslation? = null
)

@Serializable
data class WorkspaceMetadata(
    val version: Int = 1,
    val files: MutableMap<String, FileMetadataRecord> = mutableMapOf(),
    val settings: MutableMap<String, JsonElement> = mutableMapOf()
)

@Serializable
data class FileItem(
    val type: String = "file", // "file" | "directory"
    val name: String = "",
    val path: String = "",
    val size: Long? = null,
    val mtime: String? = null,
    val extension: String? = null,
    val mimeType: String? = null,
    val isPdf: Boolean? = null,
    val isImage: Boolean? = null,
    val description: String? = null,
    val metadataId: String? = null,
    val translation: DocumentTranslation? = null,
    val children: List<FileItem>? = null
) {
    val isDirectory: Boolean get() = type == "directory"
    val isPdfFile: Boolean get() = isPdf == true || name.endsWith(".pdf", ignoreCase = true)
    val isImageFile: Boolean
        get() = isImage == true || listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp", ".heic")
            .any { name.endsWith(it, ignoreCase = true) }
}

@Serializable
data class WorkspaceResponse(
    val workspacePath: String? = null,
    val tree: List<FileItem> = emptyList(),
    val totalFiles: Int = 0
)

@Serializable
data class VerifyPinResponse(
    val success: Boolean = false,
    val token: String? = null,
    val error: String? = null
)

@Serializable
data class MobileStatusResponse(
    val active: Boolean = false,
    val authenticated: Boolean = false,
    val code: String? = null,
    val error: String? = null
)

@Serializable
data class UploadedFileEntry(
    val name: String = "",
    val size: Long = 0L
)

@Serializable
data class UploadResponse(
    val success: Boolean = false,
    val message: String? = null,
    val folder: String? = null,
    val files: List<UploadedFileEntry>? = null,
    val error: String? = null
)

data class SearchHit(
    val item: FileItem,
    val score: Int,
    val reason: String
)

data class DesktopConnectionConfig(
    val baseUrl: String = "",
    val token: String = "",
    val pin: String = "",
    val targetDesktopFolder: String = "telefondan indirilenler"
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && (token.isNotBlank() || pin.isNotBlank())
}

enum class SortMode(val label: String) {
    DEFAULT("Varsayılan (Ad A→Z)"),
    NAME_DESC("Ad (Z → A)"),
    DATE_DESC("Tarih (Yeni → Eski)"),
    DATE_ASC("Tarih (Eski → Yeni)"),
    SIZE_DESC("Boyut (Büyük → Küçük)"),
    SIZE_ASC("Boyut (Küçük → Büyük)"),
    TYPE("Tür (PDF / Görsel)")
}

enum class ViewMode {
    LIST,
    GRID
}
