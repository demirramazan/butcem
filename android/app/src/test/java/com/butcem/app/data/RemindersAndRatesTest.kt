package com.butcem.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RemindersAndRatesTest {
    private val today = LocalDate.of(2026, 11, 29)
    private fun rem(kind: String = "bill", due: String? = "2026-11-30", repeat: String = "none", anchor: Int? = null, before: Int = 3, amount: Double = 100.0, payments: List<Payment> = emptyList()) =
        Reminder(id = "x", kind = kind, title = "T", due = due, repeat = repeat, anchor = anchor, before = before, amount = amount, payments = payments)

    @Test
    fun durum_gruplari() {
        assertEquals(RemStatus.OVERDUE, Rem.status(rem(due = "2026-11-27"), today))
        assertEquals(RemStatus.TODAY, Rem.status(rem(due = "2026-11-29"), today))
        assertEquals(RemStatus.SOON, Rem.status(rem(due = "2026-12-06"), today))
        assertEquals(RemStatus.LATER, Rem.status(rem(due = "2026-12-07"), today))
        assertEquals(RemStatus.OPEN, Rem.status(rem(kind = "debt", due = null), today))
        assertEquals(RemStatus.DONE, Rem.status(rem().copy(done = true), today))
    }

    @Test
    fun aylik_tekrar_ayin_sonunu_korur() {
        // 31 Ocak -> 28 Şubat -> 31 Mart (anchor sayesinde 28'e kaymaz)
        val jan = rem(due = "2026-01-31", repeat = "monthly", anchor = 31)
        val feb = Rem.nextDue(jan)
        assertEquals("2026-02-28", feb)
        assertEquals("2026-03-31", Rem.nextDue(jan.copy(due = feb)))
        assertEquals("2026-12-06", Rem.nextDue(rem(due = "2026-11-29", repeat = "weekly")))
        assertEquals("2028-02-29", Rem.nextDue(rem(due = "2027-02-28", repeat = "yearly", anchor = 29)))
        assertEquals("2026-11-30", Rem.nextDue(rem(repeat = "none")))
    }

    @Test
    fun kalan_ve_bildirim_zamani() {
        val debt = rem(kind = "debt", amount = 500.0, payments = listOf(Payment("2026-11-01", 200.0)))
        assertEquals(300.0, Rem.remaining(debt), 0.001)
        assertTrue(Rem.isDueForAlert(rem(due = "2026-12-02", before = 3), today))   // 3 gün kaldı, 3 gün önce
        assertFalse(Rem.isDueForAlert(rem(due = "2026-12-03", before = 3), today))  // 4 gün kaldı
        assertTrue(Rem.isDueForAlert(rem(due = "2026-11-20", before = 0), today))   // gecikmiş
        assertFalse(Rem.isDueForAlert(rem(kind = "debt", due = null), today))       // tarihsiz
        assertEquals("2 gün gecikti", Rem.dueLabel(rem(due = "2026-11-27"), today))
        assertEquals("Her ayın 15. günü", Rem.repeatLabel(rem(due = "2026-12-15", repeat = "monthly", anchor = 15)))
    }

    @Test
    fun tcmb_kurlari_birim_ile_bolunur() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <Tarih_Date Tarih="27.11.2026" Date="11/27/2026" Bulten_No="2026/224">
            <Currency CrossOrder="0" Kod="USD" CurrencyCode="USD"><Unit>1</Unit><Isim>ABD DOLARI</Isim>
              <ForexBuying>50.6044</ForexBuying><ForexSelling>50.6955</ForexSelling><BanknoteBuying>50.5690</BanknoteBuying><BanknoteSelling>50.7716</BanknoteSelling></Currency>
            <Currency CrossOrder="1" Kod="JPY" CurrencyCode="JPY"><Unit>100</Unit><Isim>JAPON YENİ</Isim>
              <ForexBuying>31.6647</ForexBuying><ForexSelling>31.8744</ForexSelling><BanknoteBuying></BanknoteBuying><BanknoteSelling></BanknoteSelling></Currency>
            <Currency CrossOrder="2" Kod="XYZ" CurrencyCode="XYZ"><Unit>1</Unit><Isim>BOŞ</Isim><ForexBuying></ForexBuying><ForexSelling></ForexSelling></Currency>
            </Tarih_Date>"""
        val r = RatesParser.parseTcmb(xml)
        assertEquals("27.11.2026", r.date)
        assertEquals(50.6044, r.fx["USD"]!!.buy, 1e-9)
        assertEquals(0.318744, r.fx["JPY"]!!.sell, 1e-9)
        assertNull(r.fx["XYZ"])
    }

    @Test
    fun altin_ve_tl_karsiligi() {
        val json = """{"Update_Date":"2026-11-29 11:42:02",
            "USD":{"Buying":50.7507,"Type":"Currency","Selling":50.7842,"Change":0.2},
            "GRA":{"Buying":5963.87,"Type":"Gold","Selling":5964.82,"Change":2.58},
            "CEYREKALTIN":{"Buying":"9.886,00","Type":"Gold","Selling":"10.171,00","Change":1.49},
            "ONS":{"Buying":0,"Type":"Gold","Selling":0}}"""
        val t = RatesParser.parseTruncgil(json)
        assertEquals(5964.82, t.gold["GA"]!!.sell, 1e-9)
        assertEquals(9886.0, t.gold["CEYREK"]!!.buy, 1e-9)
        assertEquals(50.7842, t.fx["USD"]!!.sell, 1e-9)
        val rates = Rates(fx = mapOf("USD" to Quote("ABD Doları", 50.6044, 50.6955)), gold = t.gold)
        assertEquals(25347.75, rates.toTRY(500.0, "USD", sell = true)!!, 0.001)   // borç: satış
        assertEquals(29658.0, rates.toTRY(3.0, "CEYREK", sell = false)!!, 0.001)  // alacak: alış
        assertEquals(1.0, rates.price("TRY", true)!!, 0.0)
        assertNull(rates.price("EUR", true))
        // dosyaya yaz / oku
        val back = RatesJson.decode(RatesJson.encode(rates.copy(fxSource = "TCMB", fetchedAt = 5)))
        assertEquals(rates.fx, back.fx); assertEquals("TCMB", back.fxSource); assertEquals(5L, back.fetchedAt)
    }

    @Test
    fun hatirlatmalar_yedekte_web_bicimiyle_korunur() {
        val r = Reminder(id = "a1", kind = "debt", title = "Borç – Ahmet", person = "Ahmet", amount = 500.0, asset = "USD",
            due = null, payments = listOf(Payment("2026-11-29", 200.0, null)), created = "2026-11-29")
        val back = BudgetJson.decode(BudgetJson.encode(BudgetData(reminders = listOf(r))))
        assertEquals(listOf(r), back.reminders)
        // web'in yazdığı biçim: due "" ve anchor null
        val web = """{"incomes":[],"expenses":[],"reminders":[{"id":"w1","kind":"bill","title":"Elektrik","amount":845.6,"asset":"TRY",
            "due":"2026-11-30","repeat":"monthly","anchor":30,"before":3,"cat":"fatura","note":"","payments":[],"done":false}]}"""
        val w = BudgetJson.decode(web).reminders.single()
        assertEquals("2026-11-30", w.due); assertEquals(30, w.anchor); assertEquals("fatura", w.cat)
    }
}
