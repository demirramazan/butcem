package com.butcem.app.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GeminiParseTest {
    private val bim = """{"total": 236.9, "date": "2026-11-30", "merchant": "BİM", "category": "market",
        "items": [{"name":"Beyaz Peynir","amount":129.5},{"name":"Ekmek","amount":15},{"name":"Süt","amount":92.4}],
        "vat": 32.1, "pay": "Kart"}"""

    @Test fun generateContentResponse() {
        val resp = JSONObject().put("candidates", org.json.JSONArray().put(JSONObject().put("content",
            JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", bim))))))
        val r = GeminiParse.normalize(GeminiParse.parseJson(GeminiParse.responseText(resp)))
        assertEquals(236.9, r.total!!, 0.001)
        assertEquals(LocalDate.of(2026, 11, 30), r.date)
        assertEquals("BİM", r.merchant)
        assertEquals("market", r.category)
        assertEquals("Kart", r.pay)
        assertEquals(32.1, r.vat!!, 0.001)
        assertEquals(3, r.lines.size)
        assertEquals(Confidence.HIGH, r.confidence)
        assertTrue(r.ai)
    }

    @Test fun interactionsResponseAndFences() {
        val resp = JSONObject().put("outputs", org.json.JSONArray().put(JSONObject().put("type", "text").put("text", "```json\n$bim\n```")))
        val r = GeminiParse.normalize(GeminiParse.parseJson(GeminiParse.responseText(resp)))
        assertEquals(236.9, r.total!!, 0.001)
        assertEquals(JSONObject().put("output_text", bim).let { GeminiParse.responseText(it) }, bim)
    }

    @Test fun turkishStringNumbersAndMismatch() {
        val r = GeminiParse.normalize(JSONObject("""{"total":"1.781,98","items":[{"name":"Ürün","amount":"1.700,00"}],"category":"bilinmeyen","pay":"Havale"}"""))
        assertEquals(1781.98, r.total!!, 0.001)
        assertEquals(Confidence.MEDIUM, r.confidence)
        assertEquals(listOf(1700.0), r.alternatives)
        assertNull(r.category)
        assertNull(r.pay)
    }

    @Test fun noTotalIsLow() {
        val r = GeminiParse.normalize(JSONObject("""{"total":null,"merchant":null,"items":[]}"""))
        assertNull(r.total)
        assertNull(r.merchant)
        assertEquals(Confidence.LOW, r.confidence)
    }
}
