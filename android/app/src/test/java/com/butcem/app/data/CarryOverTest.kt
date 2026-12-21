package com.butcem.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CarryOverTest {
    private val today = LocalDate.of(2026, 12, 1)
    private val data = BudgetData(
        incomes = listOf(Income("i1", "2026-10-01", 30000.0, "Maaş"), Income("i2", "2026-11-01", 30000.0, "Maaş")),
        expenses = listOf(
            Expense("e1", "2026-10-05", 26000.0, "market"),
            Expense("e2", "2026-11-03", 15000.0, "kira"),
            Expense("e3", "2026-11-20", 6700.0, "market"),
        ),
    )
    private fun st(m: String, d: BudgetData = data) = computeStats(d, YearMonth.parse(m), today)

    @Test
    fun kalan_sonraki_aya_zincirle_devreder() {
        assertEquals(0.0, st("2026-10").carry, 0.0)
        assertEquals(4000.0, st("2026-11").carry, 0.001)          // Ekim: 30.000 − 26.000
        assertEquals(12300.0, st("2026-11").remaining, 0.001)     // 4.000 + 30.000 − 21.700
        assertEquals(12300.0, st("2026-12").carry, 0.001)         // Aralık 0 değil, devreden görünür
        assertEquals(12300.0, st("2026-12").remaining, 0.001)
        assertEquals(12300.0, st("2026-12").available, 0.001)     // günlük öneri devreden dahil
    }

    @Test
    fun eksi_kalan_da_devreder_ve_kullanim_yuzdesi_devredenle_hesaplanir() {
        val over = data.copy(expenses = data.expenses + Expense("e4", "2026-11-25", 20000.0, "diger"))
        assertEquals(-7700.0, st("2026-12", over).carry, 0.001)   // 12.300 − 20.000
        val dec = st("2026-12", data.copy(expenses = data.expenses + Expense("e5", "2026-12-01", 6150.0, "market")))
        assertEquals(50.0, dec.usedPercent, 0.001)                // 6.150 / 12.300
    }

    @Test
    fun devir_kapatilabilir_ve_bir_aydan_baslatilabilir() {
        assertEquals(0.0, st("2026-12", data.copy(carryOff = true)).carry, 0.0)
        assertEquals(8300.0, st("2026-12", data.copy(carryFrom = "2026-11")).carry, 0.001)   // sadece Kasım
        assertEquals(0.0, st("2026-12", data.copy(carryFrom = "2026-12")).carry, 0.0)
    }

    @Test
    fun ayar_yedekte_korunur() {
        val back = BudgetJson.decode(BudgetJson.encode(data.copy(carryOff = true, carryFrom = "2026-11")))
        assertEquals(true, back.carryOff)
        assertEquals("2026-11", back.carryFrom)
        // eski yedeklerde alan yok: devir açık, tüm geçmiş
        val old = BudgetJson.decode("""{"incomes":[],"expenses":[]}""")
        assertEquals(false, old.carryOff)
        assertEquals("", old.carryFrom)
    }
}
