package com.butcem.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Farklı firmaların fiş yapıları ve yazı tanıma hataları: toplam, KDV, ödeme şekli, fiş detayı */
class ReceiptChainsTest {
    private val today = LocalDate.of(2026, 12, 7)
    private fun parse(vararg rows: String) = ReceiptParser.parseRows(rows.toList(), today)
    private fun lines(r: ReceiptResult) = r.lines.map { it.name to it.amount }

    private val bim = arrayOf(
        "BİM BİRLEŞİK MAĞAZALAR A.Ş.", "KEÇİÖREN/ANKARA", "TARİH: 07.12.2026  SAAT: 18:22", "FİŞ NO: 0045",
        "SÜT 1 LT   %1   *34,50", "EKMEK   %1   *12,50", "DETERJAN 4 KG   %20   *189,90",
        "TOPLAM KDV   *32,10", "ÖDENECEK KDV DAHİL TOPLAM TUTAR   *236,90", "BANKA KREDİ KARTI   *236,90",
    )

    @Test
    fun bim_toplam_kdv_odenecek_kdv_dahil_ve_kart() {
        val r = parse(*bim)
        assertEquals(236.90, r.total!!, 0.001)
        assertEquals(Confidence.HIGH, r.confidence)
        assertEquals(32.10, r.vat!!, 0.001)
        assertEquals("Kart", r.pay)
        assertEquals("BİM", r.merchant)
        assertEquals(listOf("Süt" to 34.50, "Ekmek" to 12.50, "Deterjan" to 189.90), lines(r))
    }

    @Test
    fun bim_okuma_hatalari_kov_ve_bolunmus_satir() {
        val r = parse(
            "BİM BİRLEŞİK MAĞAZALAR A.Ş.", "07.12.2026", "SÜT 1 LT  %1  *34,50", "EKMEK  %1  *12,50", "DETERJAN 4 KG  %20  *189,90",
            "TOPLAM KOV   *32,10", "ÖDENECEK KDV DAHİL", "TOPLAM TUTAR   *236,90", "BANKA KREDİ KARTI   *236,90",
        )
        assertEquals(236.90, r.total!!, 0.001)
        assertEquals(32.10, r.vat!!, 0.001)
    }

    @Test
    fun toplam_satiri_hic_okunmadiysa_kart_ve_urunler_karar_verir() {
        val r = parse(
            "BİM BİRLEŞİK MAĞAZALAR A.Ş.", "07.12.2026", "SÜT 1 LT  %1  *34,50", "EKMEK  %1  *12,50", "DETERJAN 4 KG  %20  *189,90",
            "TOPLAM KDV   *32,10", "BANKA KREDİ KARTI   *236,90",
        )
        assertEquals(236.90, r.total!!, 0.001)
        assertEquals(Confidence.HIGH, r.confidence)
    }

    @Test
    fun yanlis_okunan_toplam_kdv_satiri_kazanamaz() {
        // "TOPLAM KDV" satırı "TOPLAM K" diye okunmuş: KDV olduğu anlaşılmıyor ama kart + ürünler + ödenecek ağır basar
        val r = parse(*bim.map { it.replace("TOPLAM KDV", "TOPLAM K") }.toTypedArray())
        assertEquals(236.90, r.total!!, 0.001)
    }

    @Test
    fun a101_topkdv_toplam_nakit_para_ustu() {
        val r = parse(
            "A101 YENİ MAĞAZACILIK A.Ş.", "07/12/2026 12:05", "ÇİKOLATA  %1  *24,75", "SU 5 LT  %1  *18,50",
            "TOPKDV  *0,43", "TOPLAM  *43,25", "NAKİT  *50,00", "PARA ÜSTÜ  *6,75",
        )
        assertEquals(43.25, r.total!!, 0.001)
        assertEquals(Confidence.HIGH, r.confidence)
        assertEquals("Nakit", r.pay)
        assertEquals(0.43, r.vat!!, 0.001)
        assertEquals(listOf("Çikolata" to 24.75, "Su" to 18.50), lines(r))
    }

    @Test
    fun migros_ara_toplam_indirim_money_kazanci() {
        val r = parse(
            "MİGROS TİCARET A.Ş.", "07.12.2026", "BEYAZ PEYNİR  %1  *85,00", "ZEYTİN  %1  *35,00",
            "ARA TOPLAM  *120,00", "İNDİRİM  *10,00", "TOPLAM  *110,00", "TOPKDV  *8,15",
            "KREDİ KARTI  *110,00", "MONEY KAZANCINIZ  *2,20",
        )
        assertEquals(110.0, r.total!!, 0.001)
        assertEquals(Confidence.HIGH, r.confidence)
        assertEquals(listOf("Beyaz Peynir" to 85.0, "Zeytin" to 35.0, "İndirim" to -10.0), lines(r))
    }

    @Test
    fun carrefour_genel_toplam_visa() {
        val r = parse("CARREFOURSA", "07.12.2026", "DOMATES 1,25 KG  *43,60", "MAKARNA  *302,00", "KDV  31,42", "GENEL TOPLAM  345,60", "VISA  345,60")
        assertEquals(345.60, r.total!!, 0.001)
        assertEquals(Confidence.HIGH, r.confidence)
    }

    @Test
    fun restoran_servis_bedeli_genel_toplam() {
        val r = parse("LEZZET LOKANTASI", "07.12.2026 20:10", "İSKENDER 2 X 400,00  800,00", "AYRAN 2 X 50,00  100,00",
            "ARA TOPLAM  900,00", "SERVİS %10  90,00", "GENEL TOPLAM  990,00", "KREDİ KARTI  990,00")
        assertEquals(990.0, r.total!!, 0.001)
        assertEquals("yemek", r.category)
    }

    @Test
    fun belirsiz_fiste_alternatifler_sunulur() {
        val r = parse("DÜKKAN", "07.12.2026", "ÜRÜN A  *50,00", "*120,00", "*70,00")
        assertTrue(r.total != null)
        assertEquals(Confidence.LOW, r.confidence)
        assertTrue(r.alternatives.isNotEmpty())
        assertTrue(r.alternatives.none { it == r.total })
    }

    @Test
    fun fis_detayi_uzun_urun_adlari() {
        val r = parse("MİGROS", "07.12.2026", "PINAR TAM YAĞLI SÜT 1 LT  %1  *34,50", "ETİ BURÇAK BİSKÜVİ 2 X 12,25  %1  *24,50", "TOPLAM *59,00")
        assertEquals(listOf("Pınar Tam Yağlı Süt" to 34.50, "Eti Burçak Bisküvi" to 24.50), lines(r))
        assertEquals("Migros: Pınar Tam Yağlı, Eti Burçak Bisküvi", r.noteText())
        // harcamaya kaydedilecek detay
        val d = r.detail()
        assertEquals("Migros", d.merchant)
        assertEquals(2, d.items.size)
    }
}
