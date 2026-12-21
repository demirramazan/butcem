package com.butcem.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldCityTest {
    private val rates = Rates(
        gold = mapOf(
            "CEYREK" to Quote("Çeyrek", 9886.0, 10171.0),
            "YARIM" to Quote("Yarım", 19771.0, 20343.0),
            "GA" to Quote("Gram", 5963.87, 5964.82),
            "HAS" to Quote("Has", 5934.05, 5935.0),
        ),
    )

    @Test
    fun kuyumcu_ayari_grup_icinde_yayilir_gram_etkilenmez() {
        // Ankara kuyumcusu: çeyrek satış 10.450, alış 9.850
        val cal = mapOf("CEYREK" to GoldCal(buy = 9850.0 / 9886 - 1, sell = 10450.0 / 10171 - 1))
        val r = rates.calibrated(cal)
        assertEquals(10450.0, r.price("CEYREK", sell = true)!!, 0.01)
        assertEquals(9850.0, r.price("CEYREK", sell = false)!!, 0.01)
        assertEquals(20343.0 * 10450 / 10171, r.price("YARIM", sell = true)!!, 0.01)   // aynı oran
        assertEquals(5964.82, r.price("GA", sell = true)!!, 0.001)                     // gram ayrı grup
        assertEquals(setOf("CEYREK", "YARIM"), r.calibratedCodes)
        assertEquals(10171.0, r.market("CEYREK")!!.sell, 0.0)                          // piyasa korunur
        // iki kez uygulamak iki kat etmez
        assertEquals(10450.0, r.calibrated(cal).price("CEYREK", sell = true)!!, 0.01)
        // 3 çeyrek alacak (alış) kuyumcu fiyatıyla
        assertEquals(3 * 9850.0, r.toTRY(3.0, "CEYREK", sell = false)!!, 0.01)
    }

    @Test
    fun saf_altin_degeri() {
        assertEquals(1.75 * 0.916 * 5935.0, rates.pureValue("CEYREK")!!, 0.01)
        assertNull(rates.pureValue("GUMUS"))
    }

    @Test
    fun konumdan_il_ve_turkce_ek() {
        assertEquals("Ankara", Iller.nearest(40.0, 32.87).first)       // Keçiören
        assertEquals("Muğla", Iller.nearest(37.03, 27.43).first)       // Bodrum
        assertEquals("İstanbul", Iller.nearest(40.99, 29.03).first)    // Kadıköy
        assertEquals("İzmir", Iller.nearest(38.43, 27.15).first)
        assertTrue(Iller.nearest(48.85, 2.35).second > 250)            // Paris: Türkiye dışı
        assertEquals(81, Iller.NAMES.size)
        assertEquals(
            listOf("Ankara'daki", "İzmir'deki", "Kayseri'deki", "Sinop'taki", "Muş'taki", "Kars'taki", "Düzce'deki"),
            listOf("Ankara", "İzmir", "Kayseri", "Sinop", "Muş", "Kars", "Düzce").map(Iller::locKi),
        )
    }

    @Test
    fun il_ve_ayar_yedekte_web_bicimiyle_korunur() {
        val d = BudgetData(city = "Ankara", goldCal = mapOf("Ankara" to mapOf("CEYREK" to GoldCal(sell = 0.027, date = "2026-11-29"))))
        val back = BudgetJson.decode(BudgetJson.encode(d))
        assertEquals("Ankara", back.city)
        assertEquals(d.goldCal, back.goldCal)
        val web = """{"incomes":[],"expenses":[],"city":"İzmir","goldCal":{"İzmir":{"CEYREK":{"buy":-0.0036,"date":"2026-11-29","sell":0.0274}}}}"""
        val w = BudgetJson.decode(web)
        assertEquals("İzmir", w.city)
        assertEquals(0.0274, w.goldCal["İzmir"]!!["CEYREK"]!!.sell!!, 1e-9)
    }
}
