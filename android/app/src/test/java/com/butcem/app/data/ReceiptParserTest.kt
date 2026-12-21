package com.butcem.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ReceiptParserTest {
    private val today = LocalDate.of(2026, 11, 28)

    /** Yazı tanımanın verdiği gibi: her parça ayrı, konumuyla birlikte. */
    private fun line(text: String, left: Int, top: Int) = OcrLine(text, left, top, left + text.length * 12, top + 24)

    @Test
    fun market_fisi_sutunlar_ayri() {
        val lines = listOf(
            line("MİGROS TİCARET A.Ş.", 100, 10),
            line("ATAŞEHİR MAĞAZASI", 100, 40),
            line("TARİH : 28.11.2026", 20, 80), line("SAAT : 14:32", 400, 81),
            line("FİŞ NO : 0042", 20, 110),
            line("EKMEK", 20, 150), line("%1", 300, 151), line("*12,50", 450, 150),
            line("SÜT 1 LT", 20, 180), line("%1", 300, 181), line("*34,90", 450, 179),
            line("BEYAZ PEYNİR", 20, 210), line("%1", 300, 211), line("*189,00", 450, 212),
            line("TOPKDV", 20, 250), line("*2,34", 450, 251),
            line("TOPLAM", 20, 280), line("*236,40", 450, 281),
            line("NAKİT", 20, 310), line("*250,00", 450, 310),
            line("PARA ÜSTÜ", 20, 340), line("*13,60", 450, 341),
        )
        val r = ReceiptParser.parse(lines, today)
        assertEquals(236.40, r.total!!, 0.001)
        assertEquals(LocalDate.of(2026, 11, 28), r.date)
        assertEquals("Migros", r.merchant)
        assertEquals("market", r.category)
        assertEquals(listOf("Ekmek", "Süt", "Beyaz Peynir"), r.items)
        assertEquals("Migros: Ekmek, Süt, Beyaz Peynir", r.noteText())
    }

    @Test
    fun bilinmeyen_magaza_genel_toplam_ayni_satirda() {
        val r = ReceiptParser.parseRows(
            listOf(
                "KARDEŞLER KIRTASİYE LTD. ŞTİ.",
                "TEL: 0212 555 44 33",
                "28/11/26 15:10",
                "DEFTER 3 ADET X 25,00   *75,00",
                "KALEM *40,00",
                "GENEL TOPLAM: 1.245,90 TL",
            ),
            today,
        )
        assertEquals(1245.90, r.total!!, 0.001)
        assertEquals(LocalDate.of(2026, 11, 28), r.date)
        assertEquals("Kardeşler Kırtasiye", r.merchant)
        assertEquals("egitim", r.category)
        assertEquals(listOf("Defter", "Kalem"), r.items)
    }

    @Test
    fun akaryakit() {
        val r = ReceiptParser.parseRows(
            listOf("SHELL PETROL A.Ş.", "27.11.2026", "MOTORİN 30,12 LT", "TOPLAM *1.500,00", "KREDİ KARTI *1.500,00"),
            today,
        )
        assertEquals(1500.0, r.total!!, 0.001)
        assertEquals("Shell", r.merchant)
        assertEquals("ulasim", r.category)
        assertEquals(LocalDate.of(2026, 11, 27), r.date)
    }

    @Test
    fun toplam_yazmiyorsa_en_buyuk_tutar_ama_nakit_haric() {
        val r = ReceiptParser.parseRows(listOf("DÖNERCİ ALİ", "DÖNER *150,00", "AYRAN *30,00", "*180,00", "NAKİT *200,00"), today)
        assertEquals(180.0, r.total!!, 0.001)
        assertEquals("yemek", r.category)
    }

    @Test
    fun tarih_tutar_sanilmaz_ve_gelecek_tarih_alinmaz() {
        assertEquals(emptyList<Double>(), ReceiptParser.amounts("TARİH 28.11.2026"))
        assertEquals(listOf(45000.0), ReceiptParser.amounts("*45.000,00"))
        assertEquals(listOf(12.5), ReceiptParser.amounts("12.50"))
        assertNull(ReceiptParser.parseRows(listOf("01.01.2099"), today).date)
    }

    @Test
    fun yuzde_isareti_yanlis_okunursa_urun_adina_karismaz() {
        val r = ReceiptParser.parseRows(listOf("MİGROS", "28.11.2026", "EKMEK  \$1  *12,50", "SÜT  &8  *34,90", "ZEYTİN S1 *20,00", "TOPLAM *67,40"), today)
        assertEquals(listOf("Ekmek", "Süt", "Zeytin"), r.items)
    }

    // ---- Uzun fişte toplam yanlış okunması: 1.781,98 -> 781,98 ----

    private fun total(vararg rows: String) =
        ReceiptParser.parseRows(listOf("MİGROS", "28.11.2026") + rows.toList(), today).total!!

    @Test
    fun toplamda_nokta_bosluk_veya_harf_okunursa() {
        assertEquals(1781.98, total("TOPLAM  *1. 781,98"), 0.001)
        assertEquals(1781.98, total("TOPLAM *1 781,98"), 0.001)
        assertEquals(1781.98, total("TOPLAM *l.781,98"), 0.001)
        assertEquals(1781.98, total("TOPLAM *1,781,98"), 0.001)
        assertEquals(1781.98, total("TOPLAM *1.781,98"), 0.001)
    }

    @Test
    fun toplam_parca_parca_okunursa_birlesir() {
        val lines = listOf(
            line("MİGROS", 100, 10),
            line("TOPLAM", 20, 900), line("*1.", 380, 900), line("781,98", 420, 901),
        )
        assertEquals(1781.98, ReceiptParser.parse(lines, today).total!!, 0.001)
    }

    @Test
    fun bastaki_rakam_dustuyse_kart_odemesinden_duzelir() {
        assertEquals(1781.98, total("TOPLAM *781,98", "KREDİ KARTI *1.781,98"), 0.001)
    }

    @Test
    fun bastaki_rakam_dustuyse_nakit_eksi_para_ustunden_duzelir() {
        assertEquals(1781.98, total("TOPLAM *781,98", "NAKİT *2.000,00", "PARA ÜSTÜ *218,02"), 0.001)
    }

    @Test
    fun bastaki_rakam_dustuyse_urun_toplamindan_duzelir() {
        assertEquals(1781.98, total("TELEVİZYON KUMANDASI *1.000,00", "KAHVE *781,98", "TOPLAM *781,98"), 0.001)
    }

    @Test
    fun egik_fotografta_tutar_alt_satira_kaydiysa() {
        assertEquals(1781.98, total("TOPLAM", "*1.781,98", "NAKİT *2.000,00"), 0.001)
    }

    @Test
    fun dogru_toplam_bozulmaz() {
        // nakit - para üstü = toplam, ürün toplamı = toplam: değişmemeli
        assertEquals(236.40, total("EKMEK *12,50", "SÜT *34,90", "PEYNİR *189,00", "TOPLAM *236,40", "NAKİT *250,00", "PARA ÜSTÜ *13,60"), 0.001)
        // kart tutarı farklı ama sonu uymuyorsa (bahşiş vb.) toplam korunur
        assertEquals(236.40, total("TOPLAM *236,40", "KREDİ KARTI *260,00"), 0.001)
    }

    // ---- Toplam yerine sadece "TUTAR" yazan fişler ----

    @Test
    fun sadece_tutar_yazan_fis() {
        val r = ReceiptParser.parseRows(
            listOf("BÜFE ÇAĞDAŞ", "01.12.2026 09:12", "SİMİT  2 X 15,00  *30,00", "ÇAY  *10,00", "AYRAN  *15,00", "TUTAR  *55,00", "NAKİT  *100,00", "PARA ÜSTÜ  *45,00"),
            today,
        )
        assertEquals(55.0, r.total!!, 0.001)
        assertEquals(listOf("Simit", "Çay", "Ayran"), r.items)
    }

    @Test
    fun tutar_ara_toplamdan_onceliklidir() {
        assertEquals(240.0, total("EKMEK *250,00", "ARA TOPLAM *250,00", "İNDİRİM *10,00", "TUTAR *240,00"), 0.001)
    }

    @Test
    fun kdv_dahil_tutar_toplamdir_kdv_tutari_degildir() {
        assertEquals(1245.90, total("KDV HARİÇ TUTAR: 1.038,25 TL", "HESAPLANAN KDV (%20): 207,65 TL", "KDV DAHİL TUTAR: 1.245,90 TL"), 0.001)
        assertEquals(1245.90, total("KDV TUTARI 207,65", "KDV'Lİ TUTAR 1.245,90"), 0.001)
        assertEquals(1245.90, total("Mal Hizmet Toplam Tutarı 1.038,25", "Hesaplanan KDV 207,65", "Vergiler Dahil Toplam Tutar 1.245,90", "Ödenecek Tutar 1.245,90"), 0.001)
    }

    @Test
    fun tutar_yanlis_okunursa_ve_sutun_basligi() {
        assertEquals(245.90, total("TUTAH *245,90"), 0.001)
        assertEquals(245.90, total("TUTAB  *245,90"), 0.001)
        // üstte "ÜRÜN ADET TUTAR" başlığı olan fiş: başlık ürün sayılmaz, alttaki TUTAR toplamdır
        val r = ReceiptParser.parseRows(
            listOf("ŞOK MARKET", "01.12.2026", "ÜRÜN   ADET   TUTAR", "SÜT  1  34,90", "EKMEK  2  12,50", "PEYNİR  1  36,00", "TUTAR  *83,40"),
            today,
        )
        assertEquals(83.40, r.total!!, 0.001)
        assertEquals(listOf("Süt", "Ekmek", "Peynir"), r.items)
    }

    @Test
    fun tutar_metni_iki_ondalikli() {
        assertEquals("236,40", Fmt.amountText(236.4))
        assertEquals("45000", Fmt.amountText(45000.0))
        assertEquals("12,05", Fmt.amountText(12.05))
        assertEquals("", Fmt.amountText(0.0))
    }
}
