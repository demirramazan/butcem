package com.butcem.app.data

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToLong

object Fmt {
    val TR: Locale = Locale.forLanguageTag("tr-TR")
    private val nf0 = NumberFormat.getNumberInstance(TR).apply { maximumFractionDigits = 0 }
    private val nf2 = NumberFormat.getNumberInstance(TR).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }
    private val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", TR)
    private val dayFmt = DateTimeFormatter.ofPattern("d MMMM EEEE", TR)
    private val shortFmt = DateTimeFormatter.ofPattern("d MMMM yyyy", TR)

    /** 1234.5 -> "1.234,50 ₺", 1500 -> "1.500 ₺" */
    fun money(n: Double): String {
        val a = abs(n)
        val f = if (abs(a - a.roundToLong()) < 0.005) nf0 else nf2
        return (if (n < -0.004) "-" else "") + f.format(a) + " ₺"
    }

    private val thousands = Regex("""^\d{1,3}(\.\d{3})+$""")

    /** "45.000", "45.000,50", "1250,75", "12.5" hepsini doğru anlar. */
    fun parseAmount(s: String): Double {
        var t = s.trim().replace(" ", "").replace("₺", "").replace("TL", "", ignoreCase = true)
        if (t.contains(',')) t = t.replace(".", "").replace(',', '.')
        else if (thousands.matches(t)) t = t.replace(".", "") // 45.000 -> 45000
        val v = t.toDoubleOrNull() ?: return 0.0
        return if (v.isFinite()) round(v * 100) / 100 else 0.0
    }

    /** Düzenleme alanının ham metni (binlik nokta yok): 250.75 -> "250,75", 236.4 -> "236,40", 45000.0 -> "45000" */
    fun amountText(n: Double): String = when {
        n == 0.0 -> ""
        n % 1.0 == 0.0 -> BigDecimal.valueOf(n).toBigInteger().toString()
        else -> String.format(Locale.US, "%.2f", n).replace('.', ',')
    }

    /**
     * Klavyeden gelen metni ham tutara çevirir: sadece rakam, tek virgül, en fazla 2 ondalık.
     * Nokta tuşu ondalık virgül sayılır; yapıştırılan "45.000" binlik olarak okunur.
     */
    fun cleanAmountInput(s: String): String {
        val src = if (!s.contains(',') && thousands.matches(s.trim())) s.replace(".", "") else s
        val t = src.replace('.', ',').filter { it.isDigit() || it == ',' }
        val i = t.indexOf(',')
        val intRaw = if (i >= 0) t.substring(0, i) else t
        val dec = if (i >= 0) t.substring(i + 1).replace(",", "").take(2) else null
        var int = intRaw.trimStart('0')
        if (int.isEmpty() && (dec != null || intRaw.isNotEmpty())) int = "0"
        return int.take(10) + (dec?.let { ",$it" } ?: "")
    }

    /** Ham tutara binlik nokta ekler: "45000,5" -> "45.000,5" */
    fun groupAmount(raw: String): String {
        val i = raw.indexOf(',')
        val int = if (i >= 0) raw.substring(0, i) else raw
        val rest = if (i >= 0) raw.substring(i) else ""
        val sb = StringBuilder()
        int.forEachIndexed { idx, ch ->
            if (idx > 0 && (int.length - idx) % 3 == 0) sb.append('.')
            sb.append(ch)
        }
        return sb.toString() + rest
    }

    fun monthName(m: YearMonth): String = m.format(monthFmt).replaceFirstChar { it.titlecase(TR) }

    fun dayLabel(d: String, today: LocalDate = LocalDate.now()): String {
        val date = runCatching { LocalDate.parse(d) }.getOrNull() ?: return d
        return when (date) {
            today -> "Bugün"
            today.minusDays(1) -> "Dün"
            else -> date.format(dayFmt)
        }
    }

    fun shortDate(d: LocalDate): String = d.format(shortFmt)

    private val shortDayFmt = java.time.format.DateTimeFormatter.ofPattern("d MMM", TR)
    /** "13 Kas" */
    fun shortDay(d: LocalDate): String = d.format(shortDayFmt)
}
