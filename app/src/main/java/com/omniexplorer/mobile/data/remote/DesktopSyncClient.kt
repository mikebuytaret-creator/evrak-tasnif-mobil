package com.omniexplorer.mobile.data.remote

import com.omniexplorer.mobile.data.local.MetadataManager
import com.omniexplorer.mobile.data.model.DesktopConnectionConfig
import com.omniexplorer.mobile.data.model.FileItem
import com.omniexplorer.mobile.data.model.MobileStatusResponse
import com.omniexplorer.mobile.data.model.UploadResponse
import com.omniexplorer.mobile.data.model.VerifyPinResponse
import com.omniexplorer.mobile.data.model.WorkspaceResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Talks directly to the existing OmniExplorer Desktop Express server over local Wi-Fi.
 * Requires zero changes to the desktop codebase.
 */
class DesktopSyncClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = MetadataManager.json

    companion object {
        fun normalizeBaseUrl(input: String): String {
            var url = input.trim().trimEnd('/')
            if (url.isEmpty()) return ""
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "http://$url"
            }
            return try {
                val uri = URI(url)
                val scheme = uri.scheme ?: "http"
                val host = uri.host ?: return url
                val port = if (uri.port != -1) uri.port else 4545
                "$scheme://$host:$port"
            } catch (_: Exception) {
                url
            }
        }

        /**
         * Parses desktop QR code URLs like:
         * `http://192.168.1.10:4545/mobile?token=abc123`
         */
        fun parsePairingUrl(raw: String): DesktopConnectionConfig? {
            return try {
                val trimmed = raw.trim()
                if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
                val uri = URI(trimmed)
                val scheme = uri.scheme ?: "http"
                val host = uri.host ?: return null
                val port = if (uri.port != -1) uri.port else 4545
                val baseUrl = "$scheme://$host:$port"
                val query = uri.rawQuery.orEmpty()
                val params = query.split("&").mapNotNull { part ->
                    val idx = part.indexOf('=')
                    if (idx <= 0) null
                    else part.substring(0, idx) to java.net.URLDecoder.decode(part.substring(idx + 1), "UTF-8")
                }.toMap()
                DesktopConnectionConfig(
                    baseUrl = baseUrl,
                    token = params["token"].orEmpty(),
                    pin = params["pin"].orEmpty()
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun encodePathSegments(relPath: String): String {
            return MetadataManager.normalizeRelPath(relPath)
                .split("/")
                .filter { it.isNotEmpty() }
                .joinToString("/") { segment ->
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
        }
    }

    private fun Request.Builder.applyAuth(config: DesktopConnectionConfig): Request.Builder {
        if (config.token.isNotBlank()) header("x-mobile-token", config.token)
        if (config.pin.isNotBlank()) header("x-mobile-pin", config.pin)
        return this
    }

    suspend fun verifyPin(rawBaseUrl: String, pin: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeBaseUrl(rawBaseUrl)
            require(baseUrl.isNotBlank()) { "Bilgisayar IP adresi boş olamaz." }
            val cleanPin = pin.trim().replace(Regex("\\s+"), "")
            require(cleanPin.isNotBlank()) { "PIN kodu boş olamaz." }

            val request = Request.Builder()
                .url("$baseUrl/api/mobile/verify-pin?pin=${URLEncoder.encode(cleanPin, "UTF-8")}")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = runCatching { json.decodeFromString<VerifyPinResponse>(body).error }.getOrNull()
                    throw IllegalStateException(err ?: "PIN doğrulama hatası (${response.code})")
                }
                val parsed = json.decodeFromString<VerifyPinResponse>(body)
                parsed.token?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Sunucudan bağlantı anahtarı alınamadı.")
            }
        }
    }

    suspend fun checkStatus(config: DesktopConnectionConfig): Result<MobileStatusResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("${normalizeBaseUrl(config.baseUrl)}/api/mobile/status")
                    .applyAuth(config)
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        throw IllegalStateException("Sunucu yanıt vermedi (${response.code})")
                    }
                    val parsed = json.decodeFromString<MobileStatusResponse>(body)
                    if (!response.isSuccessful && parsed.error != null) {
                        throw IllegalStateException(parsed.error)
                    }
                    parsed
                }
            }
        }

    suspend fun fetchWorkspace(config: DesktopConnectionConfig): Result<WorkspaceResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("${normalizeBaseUrl(config.baseUrl)}/api/workspace")
                    .applyAuth(config)
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IllegalStateException(extractError(body) ?: "Bilgisayar klasörü okunamadı (${response.code})")
                    }
                    json.decodeFromString<WorkspaceResponse>(body)
                }
            }
        }

    suspend fun downloadFileTo(
        config: DesktopConnectionConfig,
        remoteRelPath: String,
        destFile: File
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = encodePathSegments(remoteRelPath)
            val request = Request.Builder()
                .url("${normalizeBaseUrl(config.baseUrl)}/api/download/$encoded")
                .applyAuth(config)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("İndirme başarısız (${response.code})")
                }
                val body = response.body ?: throw IllegalStateException("Boş dosya yanıtı.")
                body.byteStream().use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            Unit
        }
    }

    suspend fun uploadFile(
        config: DesktopConnectionConfig,
        localFile: File,
        item: FileItem,
        targetFolder: String
    ): Result<UploadResponse> = withContext(Dispatchers.IO) {
        runCatching {
            require(localFile.exists()) { "Dosya bulunamadı: ${localFile.name}" }
            val cleanFolder = MetadataManager.normalizeRelPath(targetFolder)
                .ifEmpty { "telefondan indirilenler" }
            val baseUrl = normalizeBaseUrl(config.baseUrl)
            val mediaType = (item.mimeType ?: "application/octet-stream").toMediaTypeOrNull()

            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "files",
                    localFile.name,
                    localFile.asRequestBody(mediaType)
                )
                .build()

            val encodedFolder = URLEncoder.encode(cleanFolder, "UTF-8")
            val request = Request.Builder()
                .url("$baseUrl/api/mobile/upload?targetFolder=$encodedFolder")
                .applyAuth(config)
                .post(body)
                .build()

            val responseParsed = client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException(extractError(raw) ?: "Yükleme başarısız (${response.code})")
                }
                json.decodeFromString<UploadResponse>(raw)
            }

            // Best-effort description sync to desktop .workspace_meta.json
            val description = item.description?.trim().orEmpty()
            if (description.isNotEmpty()) {
                val uploadedName = extractFirstUploadedFileName(responseParsed) ?: localFile.name
                pushDescriptionBestEffort(config, "$cleanFolder/$uploadedName", description)
            }

            responseParsed
        }
    }

    /**
     * Uploads an image as a PDF using desktop's scanner endpoint, which atomically writes
     * the description into desktop's `.workspace_meta.json`.
     */
    suspend fun uploadImageAsDocument(
        config: DesktopConnectionConfig,
        localImage: File,
        docName: String,
        description: String,
        targetFolder: String
    ): Result<UploadResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanFolder = MetadataManager.normalizeRelPath(targetFolder)
                .ifEmpty { "telefondan indirilenler" }
            val mediaType = "image/jpeg".toMediaTypeOrNull()
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("pages", localImage.name, localImage.asRequestBody(mediaType))
                .addFormDataPart("docName", docName)
                .addFormDataPart("description", description)
                .addFormDataPart("targetFolder", cleanFolder)
                .build()

            val request = Request.Builder()
                .url("${normalizeBaseUrl(config.baseUrl)}/api/mobile/upload-document")
                .applyAuth(config)
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException(extractError(raw) ?: "Belge gönderimi başarısız (${response.code})")
                }
                json.decodeFromString<UploadResponse>(raw)
            }
        }
    }

    suspend fun pushDescriptionBestEffort(
        config: DesktopConnectionConfig,
        remoteRelPath: String,
        description: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject()
                .put("path", MetadataManager.normalizeRelPath(remoteRelPath))
                .put("description", description)
                .toString()
            val request = Request.Builder()
                .url("${normalizeBaseUrl(config.baseUrl)}/api/files/description")
                .applyAuth(config)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(request).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    private fun extractFirstUploadedFileName(resp: UploadResponse): String? {
        return resp.files?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
    }

    private fun extractError(rawBody: String): String? {
        return try {
            val obj = JSONObject(rawBody)
            obj.optString("error").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}
