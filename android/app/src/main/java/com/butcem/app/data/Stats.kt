package com.butcem.app.data

import java.time.LocalDate
import java.time.YearMonth

data class MonthStats(
    val incomes: List<Income>,
    val expenses: List<Expense>,
    val income: Double,
    val spent: Double,
    val byCat: Map<String, Double>,
    val daily: List<Double>,
    val daysInMonth: Int,
    val isCurrent: Boolean,
    val today: Int,
    /** Bu ay için bugün dahil kalan gün sayısı (geçmiş aylarda 0). */
    val daysLeft: Int,
    /** Devreden + gelir − tasarruf hedefi − harcanan: hedefi tutturarak daha ne kadar harcanabilir. */
    val available: Double,
    /** Bu hızla giderse ay sonundaki toplam harcama tahmini. */
    val projected: Double?,
    /** Geçen aydan devreden bakiye (artı ya da eksi) */
    val carry: Double = 0.0,
) {
    /** Bu ay kullanılabilecek toplam: devreden + gelir */
    val pool get() = carry + income
    val remaining get() = pool - spent
    val usedPercent get() = if (pool > 0) spent / pool * 100 else if (spent > 0) 100.0 else 0.0
}

/**
 * Önceki aylardan devreden bakiye = önceki ayların (gelir − gider) toplamı, yani geçen ayın ay sonu bakiyesi.
 * Kayıt olarak saklanmaz, her seferinde hesaplanır: geçmiş bir ay düzeltilirse devir de güncellenir.
 */
fun carryInto(d: BudgetData, month: YearMonth): Double {
    if (d.carryOff) return 0.0
    val key = month.toString()
    fun take(date: String) = date.length >= 7 && date.substring(0, 7).let { it < key && it >= d.carryFrom }
    val net = d.incomes.filter { take(it.date) }.sumOf { it.amount } - d.expenses.filter { take(it.date) }.sumOf { it.amount }
    return Math.round(net * 100) / 100.0
}

/**
 * Sabit işlemleri henüz eklenmemiş aylar: ilk sabit işlemin başladığı aydan bu aya kadar.
 * Uygulama bir ay hiç açılmadıysa o ayın maaş/kira gibi kayıtları da eklensin diye.
 */
fun pendingRecurringMonths(d: BudgetData, now: YearMonth): List<YearMonth> {
    val first = d.recurring.mapNotNull { runCatching { YearMonth.parse(it.since) }.getOrNull() }.minOrNull() ?: return emptyList()
    return generateSequence(first) { it.plusMonths(1) }.takeWhile { it <= now }.filter { it.toString() !in d.applied }.toList()
}

fun computeStats(d: BudgetData, month: YearMonth, now: LocalDate): MonthStats {
    val key = month.toString() // "2026-11"
    val inc = d.incomes.filter { it.date.startsWith(key) }
    val exp = d.expenses.filter { it.date.startsWith(key) }
    val income = inc.sumOf { it.amount }
    val spent = exp.sumOf { it.amount }
    val byCat = exp.groupBy { it.cat }.mapValues { (_, v) -> v.sumOf { it.amount } }
    val dim = month.lengthOfMonth()
    val carry = carryInto(d, month)
    val daily = DoubleArray(dim)
    exp.forEach { e ->
        val day = e.date.substring(8, 10).toIntOrNull()
        if (day != null && day in 1..dim) daily[day - 1] += e.amount
    }
    val nowMonth = YearMonth.from(now)
    val isCur = month == nowMonth
    val today = now.dayOfMonth
    val daysLeft = when {
        isCur -> dim - today + 1
        month < nowMonth -> 0
        else -> dim
    }
    return MonthStats(
        incomes = inc,
        expenses = exp,
        income = income,
        spent = spent,
        byCat = byCat,
        daily = daily.toList(),
        daysInMonth = dim,
        isCurrent = isCur,
        today = today,
        daysLeft = daysLeft,
        available = carry + income - d.goal - spent,
        projected = if (isCur && today >= 3) spent / today * dim else null,
        carry = carry,
    )
}
