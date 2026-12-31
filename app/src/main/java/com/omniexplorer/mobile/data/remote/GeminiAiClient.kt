package com.omniexplorer.mobile.data.remote

import android.util.Base64
import com.omniexplorer.mobile.data.model.DocumentTranslation
import com.omniexplorer.mobile.data.model.DocumentTranslationKeyDetail
import com.omniexplorer.mobile.data.model.FileItem
import com.omniexplorer.mobile.data.model.SearchHit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeUnit

data class AiSearchOutcome(
    val hits: List<SearchHit>,
    val model: String
)

/**
 * Pure OkHttp client calling Gemini REST API directly using the user's own
 * locally-stored encrypted API key via the `x-goog-api-key` header (never in URL).
 * Prompts and JSON schemas match desktop `server/aiSearch.js` and `server/translator.js`.
 */
class GeminiAiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val MAX_INLINE_FILE_BYTES = 20L * 1024L * 1024L

        // Matches desktop server/aiSearch.js & server/translator.js candidate order
        val CANDIDATE_MODELS = listOf(
            "gemini-3.5-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash"
        )
    }

    suspend fun testConnection(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotBlank()) { "API anahtarı boş olamaz." }

            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", "OK yaz."))
                        )
                    )
                )
            }

            val (_, model) = callWithFallback(cleanKey, bodyJson)
            model
        }
    }

    suspend fun aiSearch(
        apiKey: String,
        query: String,
        files: List<FileItem>
    ): Result<AiSearchOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotBlank()) { "Gemini API anahtarı ayarlanmadı." }
            require(query.isNotBlank()) { "Arama sorgusu boş olamaz." }
            if (files.isEmpty()) return@runCatching AiSearchOutcome(emptyList(), CANDIDATE_MODELS.first())

            val fileEntries = JSONArray()
            for (f in files) {
                val entry = JSONObject()
                    .put("path", f.path)
                    .put("name", f.name)
                    .put("description", f.description?.takeIf { it.isNotBlank() } ?: "(Açıklama yok)")
                f.translation?.summary?.takeIf { it.isNotBlank() }?.let {
                    entry.put("translationSummary", it)
                }
                fileEntries.put(entry)
            }

            val systemPrompt = """
                Sen bir dosya yöneticisi arama asistanısın. Kullanıcı sana bir arama sorgusu ve dosya listesi verecek.
                Her dosyanın adı, kullanıcının eklediği açıklaması ve varsa Türkçe çeviri özeti bulunmaktadır.
                Görevin: Kullanıcının aradığı kavram, niyet veya kelimeler ile en çok eşleşen dosyaları bulmak, alakayı 1-100 puanlamak ve neden eşleştiğini 1 Türkçe cümle ile açıklamak.

                Çıktıyı SADECE JSON formatında ver. Format:
                {
                  "matches": [
                    {
                      "path": "dosya/yolu.pdf",
                      "score": 95,
                      "reason": "Kullanıcının aradığı kira konusu, dosya açıklamasındaki 'Mart ayı kira ödemesi' ile birebir uyuşuyor."
                    }
                  ]
                }
                Yalnızca gerçekten ilgili olan dosyaları ekle (skor >= 40). En alakalıdan aza doğru sırala.
            """.trimIndent()

            val userPrompt = "Arama Sorgusu: \"$query\"\n\nDosya Listesi:\n${fileEntries.toString(2)}"

            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", "$systemPrompt\n\n$userPrompt"))
                            )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().put("responseMimeType", "application/json")
                )
            }

            val (text, model) = callWithFallback(cleanKey, bodyJson)
            val parsed = JSONObject(stripCodeFences(text))
            val matches = parsed.optJSONArray("matches") ?: JSONArray()
            val byPath = files.associateBy { it.path }

            val hits = mutableListOf<SearchHit>()
            for (i in 0 until matches.length()) {
                val m = matches.optJSONObject(i) ?: continue
                val path = m.optString("path")
                val item = byPath[path] ?: continue
                val score = m.optInt("score", 0).coerceIn(0, 100)
                val reason = m.optString("reason").ifBlank { "AI eşleşmesi" }
                hits.add(SearchHit(item = item, score = score, reason = reason))
            }

            AiSearchOutcome(
                hits = hits.sortedByDescending { it.score },
                model = model
            )
        }
    }

    suspend fun translateDocument(
        apiKey: String,
        file: File,
        mimeType: String?
    ): Result<DocumentTranslation> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotBlank()) { "Gemini API anahtarı ayarlanmadı." }
            require(file.exists() && file.isFile) { "Dosya bulunamadı." }
            require(file.length() <= MAX_INLINE_FILE_BYTES) {
                "Dosya boyutu 20 MB sınırını aşıyor. Lütfen daha küçük bir evrak seçin."
            }

            val ext = file.extension.lowercase()
            val resolvedMime = when {
                ext == "pdf" -> "application/pdf"
                !mimeType.isNullOrBlank() && mimeType.startsWith("image/") -> mimeType
                ext in setOf("jpg", "jpeg") -> "image/jpeg"
                ext == "png" -> "image/png"
                ext == "webp" -> "image/webp"
                else -> "application/octet-stream"
            }

            val systemInstruction = """
                Sen profesyonel bir yeminli tercüman ve Almanya'daki resmi evraklar konusunda uzman bir danışmansın.
                Görevin: Sana sunulan resmi evrakı (Almanca mektup, bildirim, sözleşme, fatura, Finanzamt, Bürgeramt, Jobcenter, Krankenkasse vb.) dikkatlice okumak ve Türkçeye en anlaşılır, resmi ve doğru şekilde çevirmektir.

                Çıktıyı SADECE JSON formatında ver. Format:
                {
                  "summary": "Belgenin 1-2 cümlelik Türkçe net özeti (Kimin gönderdiği, ne talep edildiği, ana konu)",
                  "documentType": "Belgenin türü (Örn: Vergi Bildirimi, Sağlık Sigortası Mektubu, Kira Sözleşmesi, Fatura)",
                  "originalLanguage": "Almanca",
                  "keyDetails": [
                    { "label": "Gönderen Kurum/Kişi", "value": "..." },
                    { "label": "Tarih / Son Ödeme Tarihi", "value": "..." },
                    { "label": "Dosya / Müşteri No (Aktenzeichen)", "value": "..." },
                    { "label": "Tutar / Talep (Varsa)", "value": "..." }
                  ],
                  "translatedText": "Belgenin tam, eksiksiz, düzenli paragraflara ve başlıklara ayrılmış Türkçe çevirisi. Almanca önemli terimleri (örneğin Bescheid, Mahnung, Kündigung, Frist) Türkçe karşılığının yanında parantez içinde koru."
                }

                Kurallar:
                1. Asla uydurma bilgi ekleme. Belgede yazmayan hiçbir şeyi ekleme.
                2. Belgedeki önemli tarihleri, isimleri, numaraları ve tutarları kesinlikle eksiksiz aktar.
                3. Çıktı sadece geçerli bir JSON olmalıdır.
            """.trimIndent()

            val base64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            val parts = JSONArray()
                .put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", resolvedMime)
                            .put("data", base64)
                    )
                )
                .put(
                    JSONObject().put(
                        "text",
                        "$systemInstruction\n\nLütfen ekteki evrakı incele ve eksiksiz Türkçe çevirisini JSON formatında üret."
                    )
                )

            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", parts)
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().put("responseMimeType", "application/json")
                )
            }

            val (text, model) = callWithFallback(cleanKey, bodyJson)
            val parsed = JSONObject(stripCodeFences(text))
            val detailsArray = parsed.optJSONArray("keyDetails") ?: JSONArray()
            val keyDetails = mutableListOf<DocumentTranslationKeyDetail>()
            for (i in 0 until detailsArray.length()) {
                val obj = detailsArray.optJSONObject(i) ?: continue
                val label = obj.optString("label").trim()
                val value = obj.optString("value").trim()
                if (label.isNotEmpty() || value.isNotEmpty()) {
                    keyDetails.add(DocumentTranslationKeyDetail(label = label, value = value))
                }
            }

            DocumentTranslation(
                summary = parsed.optString("summary").trim(),
                documentType = parsed.optString("documentType").trim(),
                originalLanguage = parsed.optString("originalLanguage").ifBlank { "Almanca" },
                keyDetails = keyDetails,
                translatedText = parsed.optString("translatedText").trim(),
                translatedAt = Instant.now().toString(),
                model = model
            )
        }
    }

    private fun callWithFallback(apiKey: String, bodyJson: JSONObject): Pair<String, String> {
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBodyString = bodyJson.toString()
        var lastError: Exception? = null

        for (modelName in CANDIDATE_MODELS) {
            try {
                val request = Request.Builder()
                    .url("$BASE_URL/$modelName:generateContent")
                    .header("x-goog-api-key", apiKey)
                    .post(requestBodyString.toRequestBody(mediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val apiMsg = extractApiError(rawBody) ?: "HTTP ${response.code}"
                        throw IllegalStateException("$modelName: $apiMsg")
                    }
                    val root = JSONObject(rawBody)
                    val candidates = root.optJSONArray("candidates")
                        ?: throw IllegalStateException("Gemini yanıt döndürmedi.")
                    val first = candidates.optJSONObject(0)
                        ?: throw IllegalStateException("Gemini aday yanıtı boş.")
                    val content = first.optJSONObject("content")
                        ?: throw IllegalStateException("Gemini içerik alanı boş.")
                    val parts = content.optJSONArray("parts")
                        ?: throw IllegalStateException("Gemini metin alanı boş.")

                    val sb = StringBuilder()
                    for (i in 0 until parts.length()) {
                        val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                        if (t.isNotEmpty()) sb.append(t)
                    }
                    val finalText = sb.toString().trim()
                    if (finalText.isEmpty()) {
                        throw IllegalStateException("Gemini boş yanıt döndürdü.")
                    }
                    return finalText to modelName
                }
            } catch (e: Exception) {
                lastError = e
            }
        }

        throw lastError ?: IllegalStateException("Hiçbir Gemini modeli yanıt vermedi.")
    }

    private fun stripCodeFences(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("```")) {
            s = s.removePrefix("```json").removePrefix("```").trim()
            if (s.endsWith("```")) s = s.removeSuffix("```").trim()
        }
        return s
    }

    private fun extractApiError(rawBody: String): String? {
        return try {
            JSONObject(rawBody).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}
