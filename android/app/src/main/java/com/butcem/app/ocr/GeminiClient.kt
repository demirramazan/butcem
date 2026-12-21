package com.butcem.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.butcem.app.data.GeminiParse
import com.butcem.app.data.ReceiptResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Yapay zekâ ile fiş okuma (Google Gemini). Fotoğraf Gemini'ye gönderilir, sonuç JSON olarak döner.
 * API anahtarı sadece bu telefonda (SharedPreferences) saklanır, yedeğe girmez. Anahtar: https://aistudio.google.com/apikey
 * İki istek biçimi denenir: generateContent (klasik) ve Interactions (yeni). Web'deki gemini.js ile aynı.
 */
object GeminiClient {
    val MODELS = listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-flash-latest")
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta"

    class GeminiException(message: String, val status: Int = 0, val tryNext: Boolean = false) : Exception(message)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("gemini", Context.MODE_PRIVATE)
    /** Kopyalarken gelen boşluk, satır sonu, tırnak ve görünmeyen karakterleri atar (anahtar sadece harf, rakam, - _ ve . içerir; AIza… ya da yeni biçim AQ.…) */
    fun cleanKey(s: String) = s.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' || it == '.' }
    fun key(ctx: Context) = cleanKey(prefs(ctx).getString("key", "").orEmpty())
    fun model(ctx: Context) = prefs(ctx).getString("model", MODELS[0]) ?: MODELS[0]
    fun hasKey(ctx: Context) = key(ctx).isNotBlank()
    fun save(ctx: Context, key: String, model: String) = prefs(ctx).edit().putString("key", cleanKey(key)).putString("model", model).apply()
    fun clear(ctx: Context) = prefs(ctx).edit().clear().apply()

    /** Fotoğrafı uzun kenarı en fazla 1600 px JPEG'e çevirir (döndürme bilgisi uygulanır) */
    private fun jpegBase64(ctx: Context, uri: Uri): String {
        val bmp: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                val s = minOf(1.0, 1600.0 / max(info.size.width, info.size.height))
                d.setTargetSize((info.size.width * s).roundToInt(), (info.size.height * s).roundToInt())
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            var sample = 1
            while (max(o.outWidth, o.outHeight) / (sample * 2) >= 1600) sample *= 2
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: throw GeminiException("Fotoğraf açılamadı.")
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bmp.recycle() // büyük fotoğrafın belleğini hemen bırak
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun post(url: String, body: JSONObject, key: String, headers: Map<String, String> = emptyMap()): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = 15000; c.readTimeout = 45000
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val j = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (code in 200..299) return j
            val m = j.optJSONObject("error")?.optString("message").orEmpty()
            throw when {
                code == 400 && m.contains("api key", ignoreCase = true) -> GeminiException("API anahtarı geçersiz. Ayarlar'dan kontrol et.", 400)
                code == 401 || code == 403 -> GeminiException("API anahtarı reddedildi. Eksik kopyalanmış olabilir: AI Studio'da anahtarın yanındaki kopyala simgesiyle tekrar kopyala ya da yeni anahtar oluştur.", code)
                code == 429 -> GeminiException("Ücretsiz kullanım kotası doldu. Biraz sonra tekrar dene.", 429)
                else -> GeminiException(m.ifBlank { "Gemini hatası ($code)" }, code, code == 404 || code == 400 || code == 405)
            }
        } catch (e: GeminiException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw GeminiException("Gemini yanıt vermedi (zaman aşımı).")
        } catch (e: Exception) {
            throw GeminiException("İnternet bağlantısı yok ya da Gemini'ye ulaşılamadı.")
        } finally {
            c.disconnect()
        }
    }

    /** parts: metin ya da (mime, base64) görüntü */
    private sealed interface Part { data class Text(val text: String) : Part; data class Image(val mime: String, val data: String) : Part }

    private fun ask(parts: List<Part>, key: String, model: String): String {
        try {
            val p = JSONArray(parts.map {
                when (it) {
                    is Part.Text -> JSONObject().put("text", it.text)
                    is Part.Image -> JSONObject().put("inline_data", JSONObject().put("mime_type", it.mime).put("data", it.data))
                }
            })
            val j = post(
                "$BASE/models/${URLEncoder.encode(model, "UTF-8")}:generateContent",
                JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", p)))
                    .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0)),
                key,
            )
            return GeminiParse.responseText(j)
        } catch (e: GeminiException) {
            if (!e.tryNext) throw e
        }
        val input = JSONArray(parts.map {
            when (it) {
                is Part.Text -> JSONObject().put("type", "text").put("text", it.text)
                is Part.Image -> JSONObject().put("type", "image").put("data", it.data).put("mime_type", it.mime)
            }
        })
        val j = post(
            "$BASE/interactions",
            JSONObject().put("model", model).put("input", input)
                .put("response_format", JSONObject().put("type", "text").put("mime_type", "application/json")),
            key, mapOf("Api-Revision" to "2026-05-20"),
        )
        return GeminiParse.responseText(j)
    }

    /** Seçili modeli, bulunamazsa sıradakileri dener */
    private fun askAny(ctx: Context, parts: List<Part>): Pair<String, String> {
        val key = key(ctx)
        if (key.isBlank()) throw GeminiException("Önce Ayarlar'dan Gemini API anahtarını gir.")
        val chosen = model(ctx)
        var last: GeminiException? = null
        for (m in listOf(chosen) + MODELS.filter { it != chosen }) {
            try {
                return ask(parts, key, m) to m
            } catch (e: GeminiException) {
                last = e
                if (!e.tryNext) throw e
            }
        }
        throw last ?: GeminiException("Gemini'ye ulaşılamadı.")
    }

    suspend fun read(ctx: Context, uri: Uri): ReceiptResult = withContext(Dispatchers.IO) {
        val data = jpegBase64(ctx, uri)
        val (text, _) = askAny(ctx, listOf(Part.Text(GeminiParse.PROMPT), Part.Image("image/jpeg", data)))
        try { GeminiParse.normalize(GeminiParse.parseJson(text)) } catch (e: Exception) { throw GeminiException("Gemini fişi okuyamadı.") }
    }

    /** Ayarlardaki "Bağlantıyı dene": çalışan modelin adını döndürür */
    suspend fun test(ctx: Context): String = withContext(Dispatchers.IO) {
        val (text, model) = askAny(ctx, listOf(Part.Text("""Sadece {"ok": true} JSON döndür.""")))
        GeminiParse.parseJson(text)
        model
    }
}
