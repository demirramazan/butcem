package com.butcem.app.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

data class RemKind(val id: String, val name: String, val emoji: String, val cat: String?, val pay: String, val hint: String)

enum class RemStatus { OVERDUE, TODAY, SOON, LATER, OPEN, DONE }

/** Hatırlatma kuralları (saf Kotlin, birim testli). Web'deki reminders.js ile aynı mantık. */
object Rem {
    val KINDS = listOf(
        RemKind("bill", "Fatura", "🧾", "fatura", "Ödendi", "Elektrik, su, doğalgaz, internet, telefon faturaları"),
        RemKind("card", "Kart / Kredi", "💳", "borc", "Ödendi", "Kredi kartı son ödeme tarihi, kredi taksiti"),
        RemKind("debt", "Borcum", "🔴", "borc", "Öde", "Birine olan borcun: TL, döviz veya altın"),
        RemKind("receivable", "Alacağım", "🟢", null, "Tahsil et", "Birinden alacağın: TL, döviz veya altın"),
        RemKind("other", "Diğer", "📅", "diger", "Tamam", "Kira, aidat, vergi, sigorta, muayene, abonelik…"),
    )
    fun kind(id: String) = KINDS.firstOrNull { it.id == id } ?: KINDS.last()

    val TEMPLATES = listOf(
        "bill" to "Elektrik faturası", "bill" to "Su faturası", "bill" to "Doğalgaz faturası", "bill" to "İnternet faturası",
        "bill" to "Telefon faturası", "card" to "Kredi kartı son ödeme", "card" to "Kredi taksiti", "other" to "Kira",
        "other" to "Aidat", "other" to "MTV (araç vergisi)", "other" to "Kasko / sigorta", "other" to "Araç muayenesi",
        "other" to "Emlak vergisi", "other" to "Abonelik (Netflix, Spotify…)",
    )
    val REPEATS = listOf("none" to "Tekrarlamaz", "weekly" to "Her hafta", "monthly" to "Her ay", "yearly" to "Her yıl")
    val BEFORE = listOf(0 to "Son gün", 1 to "1 gün önce", 3 to "3 gün önce", 7 to "1 hafta önce")

    private val yearlyWords = Regex("(?i)vergi|sigorta|muayene|MTV")
    fun defaultRepeat(kind: String, title: String) = when {
        yearlyWords.containsMatchIn(title) -> "yearly"
        kind == "bill" || kind == "card" || Regex("Kira|Aidat|Abonelik").containsMatchIn(title) -> "monthly"
        else -> "none"
    }
    fun defaultCat(kind: String, title: String) = if (Regex("Kira|Aidat").containsMatchIn(title)) "kira" else kind(kind).cat ?: "diger"

    private fun round2(v: Double) = Math.round(v * 100) / 100.0
    fun paid(r: Reminder) = r.payments.sumOf { it.amount }
    /** Borç/alacakta kalan miktar; faturada beklenen tutar */
    fun remaining(r: Reminder) = if (r.isMoney) max(0.0, round2(r.amount - paid(r))) else r.amount
    fun dueDate(r: Reminder) = r.due?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun daysLeft(r: Reminder, today: LocalDate): Int? = dueDate(r)?.let { ChronoUnit.DAYS.between(today, it).toInt() }

    fun status(r: Reminder, today: LocalDate): RemStatus {
        if (r.done) return RemStatus.DONE
        val d = daysLeft(r, today) ?: return RemStatus.OPEN
        return when {
            d < 0 -> RemStatus.OVERDUE
            d == 0 -> RemStatus.TODAY
            d <= 7 -> RemStatus.SOON
            else -> RemStatus.LATER
        }
    }

    /** Bugün bildirim gösterilmeli mi? (gecikmiş ya da "kaç gün önce" süresine girmiş) */
    fun isDueForAlert(r: Reminder, today: LocalDate): Boolean {
        if (r.done) return false
        val d = daysLeft(r, today) ?: return false
        return d <= r.before
    }

    /** Tekrarlayan hatırlatmanın bir sonraki son tarihi. Ayın 31'i gibi günler kısa aylarda son güne çekilir. */
    fun nextDue(r: Reminder): String? {
        val d = dueDate(r) ?: return r.due
        val next = when (r.repeat) {
            "weekly" -> d.plusWeeks(1)
            "monthly" -> d.plusMonths(1).let { n -> n.withDayOfMonth(min(r.anchor ?: d.dayOfMonth, n.lengthOfMonth())) }
            "yearly" -> d.plusYears(1).let { n -> n.withDayOfMonth(min(r.anchor ?: d.dayOfMonth, n.lengthOfMonth())) }
            else -> d
        }
        return next.toString()
    }

    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", Fmt.TR)
    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMMM yyyy", Fmt.TR)

    fun dueLabel(r: Reminder, today: LocalDate): String {
        if (r.done) return r.doneAt?.let { "Tamamlandı · " + LocalDate.parse(it).format(dayMonthYear) } ?: "Tamamlandı"
        val d = daysLeft(r, today) ?: return "Son tarih yok"
        return when {
            d < 0 -> "${-d} gün gecikti"
            d == 0 -> "Bugün son gün"
            d == 1 -> "Yarın son gün"
            else -> "$d gün kaldı · ${dueDate(r)!!.format(dayMonth)}"
        }
    }

    fun repeatLabel(r: Reminder): String {
        val d = dueDate(r) ?: return ""
        return when (r.repeat) {
            "weekly" -> "Her " + d.dayOfWeek.getDisplayName(TextStyle.FULL, Fmt.TR)
            "monthly" -> "Her ayın ${r.anchor ?: d.dayOfMonth}. günü"
            "yearly" -> "Her yıl " + d.format(dayMonth)
            else -> ""
        }
    }
}
