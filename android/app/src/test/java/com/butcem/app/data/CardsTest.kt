package com.butcem.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Web'deki cards.js testleriyle aynı durumlar */
class CardsTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val a = Card("a", "Bonus", cut = 12, due = 22)
    private val b = Card("b", "World", cut = 28, due = 8)
    private val z = Card("z", "Axess", cut = 31, due = 10)
    private val g = Installment("g", 3, 6, 1200.0)
    private val ex = listOf(
        Expense("1", "2026-11-20", 100.0, "market", card = "a"), Expense("2", "2026-12-12", 50.0, "market", card = "a"), // geçen ekstre: 150
        Expense("3", "2026-12-13", 70.0, "market", card = "a"), Expense("4", "2026-12-20", 30.0, "market", card = "a"),  // bu dönem: 100
        Expense("5", "2027-01-20", 200.0, "diger", card = "a", inst = g), Expense("6", "2027-02-20", 200.0, "diger", card = "a", inst = g),
        Expense("7", "2026-12-15", 999.0, "market"),                                                                    // nakit, sayılmaz
    )

    @Test fun kartDurumu() {
        val s = Cards.status(a, ex, d("2026-12-21"))
        assertEquals(listOf(d("2026-11-13"), d("2026-12-12"), d("2026-12-22")), listOf(s.last.start, s.last.end, s.last.due))
        assertEquals(150.0, s.last.amount, 0.001)
        assertEquals(listOf(d("2026-12-13"), d("2027-01-12"), d("2027-01-22")), listOf(s.current.start, s.current.end, s.current.due))
        assertEquals(100.0, s.current.amount, 0.001)
        assertEquals(400.0, s.future, 0.001)
        assertEquals(1, s.futureCount)
    }

    @Test fun sonOdemeTarihleri() {
        assertEquals(d("2026-12-22"), Cards.nextDue(a, d("2026-12-21")))
        assertEquals(d("2027-01-22"), Cards.nextDue(a, d("2026-12-23")))
        assertEquals(d("2027-01-08"), Cards.dueDate(b, YearMonth.of(2026, 12)))  // son ödeme kesimden önce -> ertesi ay
        assertEquals(d("2026-12-28"), Cards.statementByDue(b, d("2027-01-08"), emptyList())!!.end)
        assertEquals(d("2026-12-12"), Cards.periodAt(a, d("2026-12-12")).end)   // kesim günü o döneme dahil
    }

    @Test fun kisaAylar() {
        assertEquals(d("2027-02-28"), Cards.cutDate(z, YearMonth.of(2027, 2)))
        assertEquals(d("2027-03-01"), Cards.period(z, YearMonth.of(2027, 3)).start)
        assertEquals(d("2026-02-28"), Cards.addMonths(d("2026-01-31"), 1))
    }

    @Test fun taksitBolme() {
        assertEquals(listOf(333.33, 333.33, 333.34), Cards.split(1000.0, 3))
        assertEquals(List(6) { 2000.0 }, Cards.split(12000.0, 6))
    }

    @Test fun jsonGidipGelir() {
        val data = BudgetData(
            expenses = listOf(Expense("x", "2026-12-01", 2000.0, "diger", "Buzdolabı", card = "a", inst = Installment("g", 1, 6, 12000.0))),
            cards = listOf(a),
            reminders = listOf(Reminder("r", "card", "Bonus son ödeme", due = "2026-12-22", cardId = "a")),
        )
        val back = BudgetJson.decode(BudgetJson.encode(data))
        assertEquals(data.cards, back.cards)
        assertEquals(data.expenses, back.expenses)
        assertEquals("a", back.reminders.single().cardId)
    }
}
