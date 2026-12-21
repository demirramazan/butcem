package com.butcem.app.data

import java.time.LocalDate
import java.time.YearMonth

/**
 * Kredi kartı: hesap kesim günü (cut) ve son ödeme günü (due), 1-31.
 * Son ödeme günü kesim gününden önce ya da aynıysa ekstrenin son ödemesi ertesi aydadır.
 */
data class Card(val id: String, val name: String, val cut: Int, val due: Int)

/** Taksitli alışverişin bir taksiti: grup kimliği, kaçıncı taksit, toplam taksit, alışverişin toplam tutarı */
data class Installment(val id: String, val no: Int, val of: Int, val total: Double)

/** Bir ekstre dönemi: start..end (dahil), son ödeme tarihi ve dönemdeki kart harcamaları toplamı */
data class Statement(val month: YearMonth, val start: LocalDate, val end: LocalDate, val due: LocalDate, val amount: Double = 0.0)

data class CardStatus(
    /** Kesilmiş son ekstre */
    val last: Statement,
    /** Devam eden dönem */
    val current: Statement,
    /** Sonraki dönemlere düşen taksitler toplamı */
    val future: Double,
    /** Kaç alışverişin taksiti sonraki dönemlere kalıyor */
    val futureCount: Int,
)

/** Kart dönemi ve taksit hesapları (web'deki cards.js ile aynı) */
object Cards {
    val INSTALLMENTS = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 15, 18, 24, 36)

    private fun round2(v: Double) = Math.round(v * 100) / 100.0
    private fun dayIn(m: YearMonth, day: Int) = m.atDay(minOf(day, m.lengthOfMonth()))

    /** m ayındaki hesap kesim tarihi (31'i olmayan ayda son gün) */
    fun cutDate(c: Card, m: YearMonth): LocalDate = dayIn(m, c.cut)

    /** m ayında kesilen ekstrenin son ödeme tarihi */
    fun dueDate(c: Card, m: YearMonth): LocalDate = dayIn(if (c.due > c.cut) m else m.plusMonths(1), c.due)

    /** m ayında kesilen ekstrenin dönemi (tutarsız) */
    fun period(c: Card, m: YearMonth) = Statement(m, cutDate(c, m.minusMonths(1)).plusDays(1), cutDate(c, m), dueDate(c, m))

    /** Tarihin düştüğü ekstre dönemi */
    fun periodAt(c: Card, d: LocalDate): Statement {
        val m = YearMonth.from(d)
        return if (!d.isAfter(cutDate(c, m))) period(c, m) else period(c, m.plusMonths(1))
    }

    private fun inRange(e: Expense, c: Card, a: LocalDate, b: LocalDate): Boolean {
        if (e.card != c.id) return false
        val d = runCatching { LocalDate.parse(e.date) }.getOrNull() ?: return false
        return !d.isBefore(a) && !d.isAfter(b)
    }

    private fun withAmount(s: Statement, c: Card, expenses: List<Expense>) =
        s.copy(amount = round2(expenses.filter { inRange(it, c, s.start, s.end) }.sumOf { it.amount }))

    fun status(c: Card, expenses: List<Expense>, today: LocalDate): CardStatus {
        val cur = periodAt(c, today)
        val last = period(c, cur.month.minusMonths(1))
        val end = cur.end.toString()
        val later = expenses.filter { it.card == c.id && it.date > end }
        return CardStatus(
            last = withAmount(last, c, expenses),
            current = withAmount(cur, c, expenses),
            future = round2(later.sumOf { it.amount }),
            futureCount = later.map { it.inst?.id ?: it.id }.distinct().size,
        )
    }

    /** Son ödeme tarihi verilen ekstre (hatırlatmada ödenecek tutar için) */
    fun statementByDue(c: Card, due: LocalDate, expenses: List<Expense>): Statement? {
        val m = YearMonth.from(due)
        return (0 downTo -2).map { period(c, m.plusMonths(it.toLong())) }.firstOrNull { it.due == due }?.let { withAmount(it, c, expenses) }
    }

    /** Bugünden sonraki ilk son ödeme tarihi (kesilmiş ekstre henüz ödenmediyse onun tarihi) */
    fun nextDue(c: Card, today: LocalDate): LocalDate {
        val cur = periodAt(c, today)
        val last = period(c, cur.month.minusMonths(1))
        return if (!last.due.isBefore(today)) last.due else cur.due
    }

    /** Toplamı n taksite böler; kuruş farkı son taksite eklenir */
    fun split(total: Double, n: Int): List<Double> {
        val each = Math.floor(total / n * 100) / 100
        return List(n) { if (it < n - 1) each else round2(total - each * (n - 1)) }
    }

    /** Tarihe k ay ekler (ayın 31'i kısa ayda son güne çekilir) */
    fun addMonths(d: LocalDate, k: Int): LocalDate = d.plusMonths(k.toLong())
}

/** Karta bağlı son ödeme hatırlatmasının ekstresi (ödenecek tutar = o son ödeme tarihli ekstre) */
fun reminderStatement(d: BudgetData, r: Reminder): Statement? {
    val c = r.cardId?.let { id -> d.cards.firstOrNull { it.id == id } } ?: return null
    val due = Rem.dueDate(r) ?: return null
    return Cards.statementByDue(c, due, d.expenses)
}

/** Hatırlatmada ödenecek / kalan tutar: karta bağlıysa ekstre tutarı */
fun reminderLeft(d: BudgetData, r: Reminder): Double = reminderStatement(d, r)?.amount ?: Rem.remaining(r)
