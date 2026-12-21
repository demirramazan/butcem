package com.butcem.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Gemini'nin yanıtını uygulamanın fiş sonucuna çevirir (saf Kotlin, birim testli). Web'deki gemini.js ile aynı. */
object GeminiParse {
    const val CATS = "market, fatura, kira, ulasim, yemek, saglik, giyim, eglence, egitim, borc, cocuk, diger"

    val PROMPT = """Bu bir Türkiye'den alışveriş fişi, yazar kasa fişi, e-arşiv fatura ya da adisyon fotoğrafı.
Fişten bilgileri çıkar ve SADECE şu biçimde JSON döndür (açıklama yazma):
{"total": number|null, "date": "YYYY-MM-DD"|null, "merchant": string|null, "category": string|null,
 "items": [{"name": string, "amount": number}], "vat": number|null, "pay": "Kart"|"Nakit"|null}
Kurallar:
- total: müşterinin ÖDEDİĞİ toplam (GENEL TOPLAM, ÖDENECEK TUTAR, KDV DAHİL TOPLAM, TOPLAM, TUTAR). KDV tutarını (TOPKDV, TOPLAM KDV), ara toplamı, verilen nakit parayı ya da para üstünü ASLA total yazma.
- Tutarlar Türkçe yazılır: "1.234,56" = 1234.56. Sayıları nokta ondalıklı number olarak yaz.
- items: her ürün satırı; name kısa ve düzgün Türkçe (ör. "Beyaz Peynir"), amount o satırın TL tutarı. İndirimleri negatif amount ile ekle. Adet/kg bilgisini ada yazma.
- vat: fişteki toplam KDV tutarı. pay: kartla ödendiyse "Kart", nakitse "Nakit".
- merchant: mağaza/marka adı (ör. "BİM", "Migros", "Shell"); şirket eklerini (A.Ş., LTD. ŞTİ.) yazma.
- category şunlardan biri: $CATS.
- Okunamayan alanı null bırak, tahmin uydurma."""

    /** Yanıttan modelin yazdığı metni bulur (generateContent ve Interactions biçimleri) */
    fun responseText(j: JSONObject): String {
        j.optString("output_text").takeIf { it.isNotBlank() }?.let { return it }
        j.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.let { parts ->
            return (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.optString("text").orEmpty() }
        }
        fun walk(o: Any?): String? = when (o) {
            is JSONObject -> o.keys().asSequence().firstNotNullOfOrNull { k ->
                val v = o.opt(k)
                if (v is String && (k == "text" || k == "output_text") && v.contains("{")) v else walk(v)
            }
            is JSONArray -> (0 until o.length()).firstNotNullOfOrNull { walk(o.opt(it)) }
            else -> null
        }
        return walk(j).orEmpty()
    }

    /** Modelin yazdığı JSON (```json ... ``` sarılı da olabilir) */
    fun parseJson(text: String): JSONObject {
        val s = text.replace(Regex("```(?:json)?", RegexOption.IGNORE_CASE), "").trim()
        val a = s.indexOf('{'); val b = s.lastIndexOf('}')
        require(a >= 0 && b > a) { "Gemini fişi okuyamadı." }
        return JSONObject(s.substring(a, b + 1))
    }

    private fun num(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.replace(".", "").replace(',', '.').toDoubleOrNull()
        else -> null
    }?.takeIf { it.isFinite() }?.let { Math.round(it * 100) / 100.0 }

    /** JSON'u fiş sonucuna çevirir; ürünlerin toplamı toplamı tutuyorsa "doğrulandı" */
    fun normalize(o: JSONObject): ReceiptResult {
        val arr = o.optJSONArray("items") ?: JSONArray()
        val lines = (0 until arr.length()).mapNotNull { i ->
            val it = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = it.optString("name").trim().take(40)
            val amount = num(it.opt("amount"))
            if (name.isBlank() || amount == null || amount == 0.0) null else ReceiptLine(name, amount)
        }
        val total = num(o.opt("total"))
        val sum = Math.round(lines.sumOf { it.amount } * 100) / 100.0
        val matches = total != null && lines.isNotEmpty() && kotlin.math.abs(sum - total) < 0.05
        val date = o.optString("date").takeIf { Regex("""\d{4}-\d{2}-\d{2}""").matches(it) }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val cat = o.optString("category").lowercase().takeIf { it in CATS.split(", ") }
        val pay = o.optString("pay").takeIf { it == "Kart" || it == "Nakit" }
        val merchant = if (o.isNull("merchant")) null else o.optString("merchant").trim().takeIf { it.isNotBlank() }?.take(30)
        return ReceiptResult(
            total = total, date = date, merchant = merchant, category = cat,
            items = lines.filter { it.amount > 0 }.map { it.name.split(" ").take(3).joinToString(" ").take(22) }.distinct().take(5),
            lines = lines, vat = num(o.opt("vat")), pay = pay,
            confidence = when { total == null -> Confidence.LOW; matches -> Confidence.HIGH; else -> Confidence.MEDIUM },
            alternatives = if (total != null && lines.isNotEmpty() && !matches && sum > 0) listOf(sum) else emptyList(),
            ai = true,
        )
    }
}
