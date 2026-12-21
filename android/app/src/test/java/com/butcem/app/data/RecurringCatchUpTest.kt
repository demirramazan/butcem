package com.butcem.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class RecurringCatchUpTest {
    private val maas = Recurring("r1", "inc", "Maaş", 50000.0, null, 1, "2026-09")
    private val kira = Recurring("r2", "exp", "Kira", 15000.0, "kira", 5, "2026-10")

    @Test fun atlananAylarDaEklenir() {
        // Ekim hiç açılmamış: Ekim de eklenecekler arasında olmalı
        val d = BudgetData(recurring = listOf(maas, kira), applied = setOf("2026-09", "2026-11"))
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 12)), pendingRecurringMonths(d, YearMonth.of(2026, 12)))
    }

    @Test fun hepsiIslenmisseBos() {
        val d = BudgetData(recurring = listOf(maas), applied = setOf("2026-09", "2026-10", "2026-11", "2026-12"))
        assertEquals(emptyList<YearMonth>(), pendingRecurringMonths(d, YearMonth.of(2026, 12)))
    }

    @Test fun sabitIslemYoksaBos() {
        assertEquals(emptyList<YearMonth>(), pendingRecurringMonths(BudgetData(), YearMonth.of(2026, 12)))
    }
}
