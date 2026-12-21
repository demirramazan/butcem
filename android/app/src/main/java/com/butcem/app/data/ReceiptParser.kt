package com.butcem.app.data

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max

/** Yazı tanımadan gelen bir satır ve fotoğraftaki konumu (piksel). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

/** Fişteki bir kalem: ürün (artı) ya da indirim (eksi) */
data class ReceiptLine(val name: String, val amount: Double)

/** Toplamın güvenilirliği. HIGH: en az iki bağımsız kanıt (toplam satırı, ödeme, ürünlerin toplamı) aynı tutarı gösteriyor. */
enum class Confidence { HIGH, MEDIUM, LOW }

/** Fişten çıkarılan bilgiler. Bulunamayan alanlar null / boş kalır. */
data class ReceiptResult(
    val total: Double?,
    val date: LocalDate?,
    val merchant: String?,
    val category: String?,
    /** Not için kısa ürün adları (en fazla 5) */
    val items: List<String>,
    /** Okunan ham satırlar ("Okunan metni göster" için) */
    val rows: List<String> = emptyList(),
    /** Fiş detayı: tüm ürünler fiyatlarıyla, indirimler eksi */
    val lines: List<ReceiptLine> = emptyList(),
    /** Toplam KDV */
    val vat: Double? = null,
    /** "Kart" ya da "Nakit" */
    val pay: String? = null,
    val confidence: Confidence = Confidence.LOW,
    /** Toplam yanlışsa seçilebilecek diğer olası tutarlar */
    val alternatives: List<Double> = emptyList(),
    /** Yapay zekâ (Gemini) mı okudu */
    val ai: Boolean = false,
) {
    /** Not alanı için kısa özet: "Migros: Ekmek, Süt, Beyaz Peynir" */
    fun noteText(maxLen: Int = 60): String {
        val s = buildString {
            merchant?.let { append(it) }
            if (items.isNotEmpty()) {
                if (isNotEmpty()) append(": ")
                append(items.joinToString(", "))
            }
        }
        return if (s.length <= maxLen) s else s.take(maxLen - 1).trimEnd(' ', ',', ':') + "…"
    }

    /** Harcamanın içine kaydedilecek fiş detayı */
    fun detail() = ReceiptDetail(merchant, lines, vat, pay)
}

/**
 * Türk fişlerini (yazar kasa fişi, e-arşiv, adisyon) çözümler: toplam, tarih, mağaza, kategori, ürünler, KDV, ödeme şekli.
 *
 * Toplam tek bir satıra güvenilerek değil, **kanıt oylamasıyla** bulunur:
 *  - toplam satırları: GENEL TOPLAM / ÖDENECEK / KDV DAHİL TOPLAM TUTAR (40) > TOPLAM (30) > TUTAR, TOP (20) > ARA TOPLAM (10)
 *  - ödeme: kredi/banka kartı tutarı, nakit − para üstü (25)
 *  - ürünlerin toplamı − indirimler (15)
 *  - aynı tutarın birden çok satırda geçmesi (+5)
 *  - cezalar: KDV satırlarındaki tutarlar (−30), indirim/puan/kazanç/para üstü (−20), en pahalı üründen küçük tutar (−10)
 * Okuma hataları tolere edilir: TUTAH/TUTAB, KOV/KDY, "1. 781,98", "l.781,98"; baştaki rakamı düşmüş tutar tam tutara bağlanır.
 *
 * Yazı tanıma sütunları ayrı satırlar olarak verebildiği için ("TOPLAM" solda, "*236,40" sağda) önce aynı hizadaki parçalar
 * tek satırda birleştirilir. Saf Kotlin: birim testleriyle denenir. Web'deki receipt.js aynı mantığı kullanır.
 */
object ReceiptParser {
    private val amountRe = Regex("""\*?\s?(\d{1,3}(?:\.\d{3})+|\d+)\s?[,.]\s?(\d{2})(?!\d)""")

    /**
     * Toplam/ödeme satırları için hoşgörülü tutar: yazı tanımanın tipik hatalarını kabul eder.
     * "1. 781,98", "1 781,98", "1,781,98", "l.781,98" (1 yerine l), "1.78O,98" (0 yerine O) -> 1781.98
     */
    private val looseAmountRe = Regex(
        """(?<![\p{L}\d])((?:[1-9lI|][\dlIOo|]{0,2}(?:\s{0,2}[.,']?\s{0,2}[\dOo]{3})*)|0)\s?[,.]\s?(\d{2})(?!\d)"""
    )
    private val dateRe = Regex("""(\d{1,2})\s?[./-]\s?(\d{1,2})\s?[./-]\s?(\d{4}|\d{2})(?!\d)""")

    /** "TUTAR" ve yazı tanıma hataları: TUTAH, TUTAB, TVTAR, TUT4R */
    private const val TUTAR = """T[UV]T[A4][RHB]"""
    /** "KDV" ve yazı tanıma hataları: KDY, KDU, KOV, K.D.V. */
    private const val KDV = """(?:K\.?\s?D\.?\s?[VYU]|K\.?\s?[O0]\.?\s?V)"""
    private val kdvIncluded = Regex("""$KDV\.?\s*['’`]?\s*(DAHIL|LI\b)""")
    private val kdvWord = Regex("""(^|[^A-Z])$KDV(?![A-KM-Z])|T[O0]P\s*$KDV""")
    /** KDV satırı (KDV tutarı, TOPKDV, KDV hariç…) — "KDV DAHİL" toplamdır, KDV satırı sayılmaz */
    private fun isKdvRow(s: String) = kdvWord.containsMatchIn(s) && !kdvIncluded.containsMatchIn(s)

    private val cardRe = Regex("""KART|KREDI|BANKA|VISA|MASTER|BONUS|MAXIMUM|WORLD|AXESS|TEMASSIZ|POS\b""")
    private val cashRe = Regex("NAKIT")
    private val changeRe = Regex("""PARA\s*UST|USTU""")
    /** Toplam olamayacak satırlar: indirim, puan, kazanç, para üstü, iade */
    private val exclRe = Regex("""INDIRIM|ISKONTO|USTU|KAZAN|PUAN|MONEY|IADE""")
    private val discountRe = Regex("""INDIRIM|ISKONTO|KAMPANYA""")
    private fun notTotal(s: String) = isKdvRow(s) || exclRe.containsMatchIn(s) || cashRe.containsMatchIn(s)

    private val paraRe = Regex("PARA")
    private val topRe = Regex("""T[O0]P""")
    private val vatSkipRe = Regex("HARIC|MATRAH")
    private val headerNoise = Regex("""TARIH|SAAT|FIS|VKN|V\.D|VERGI|TEL|ADRES|MAH\b|MAH\.|CAD|SOK\.|NO:|TCKN|MERSIS|HOSGELDINIZ|BELGE|KASA|ARSIV|FATURA|WWW|\.COM""")
    private val itemNoise = Regex("""T[O0]PLAM|(^|[^A-Z])T[O0]P([^A-Z]|$)|ARA\s*T[O0]P|NAKIT|KREDI\s*KART|BANKA\s*KART|FIS\s*N|TARIH|SAAT|KASIYER|ODEME|PARA\s*UST|$TUTAR|KAZAN|PUAN""")

    // Toplam satırı öncelikleri
    private val p1 = Regex("""ARA\s*(T[O0]P|$TUTAR)|MAL\s*HIZMET""")
    private val p4 = Regex("""GENEL\s*T[O0]P|[O0]DENECEK|T[O0]PLAM\s*$TUTAR|$KDV\.?\s*['’`]?\s*(DAHIL|LI\b)""")
    private val p3 = Regex("""T[O0]P[L1I]A[MN]""")
    private val p2 = Regex("""(^|[^A-Z])T[O0]P([^A-Z]|$)|$TUTAR""")

    /** KDV oranı "%1", "%10" (yazı tanıma % işaretini bazen $, & veya tek başına S okur) */
    private val percentRe = Regex("""[%$&]\s?\d+|(?<=^|\s)S\d{1,2}(?=\s|$)""")
    private val qtyRe = Regex("""(?i)\b\d+([.,]\d+)?\s?(X|ADET|AD|KG|GR|LT)\b""")
    private val loneX = Regex("""(?i)(^|\s)X(?=\s|$)""")
    /** Ürün adında kalan adet, barkod gibi tek başına sayılar ("SÜT  1  34,90" -> "Süt") */
    private val longNum = Regex("""\b\d+([.,]\d+)?\b""")
    private val spaces = Regex("""\s+""")
    private val companyWords = setOf(
        "AS", "A.S", "LTD", "STI", "TIC", "SAN", "VE", "TICARET", "SANAYI",
        "LIMITED", "SIRKETI", "ANONIM", "MAGAZACILIK", "PAZARLAMA",
    )

    private class Brand(key: String, val name: String, val cat: String) {
        val re = Regex("(^|[^A-Z0-9])" + Regex.escape(key) + "([^A-Z0-9]|$)")
    }

    /** Bilinen mağazalar: fişin üst kısmında geçerse adı ve kategorisi buradan alınır. */
    private val brands = listOf(
        Brand("MIGROS", "Migros", "market"), Brand("A101", "A101", "market"), Brand("BIM", "BİM", "market"),
        Brand("SOK", "Şok", "market"), Brand("CARREFOURSA", "CarrefourSA", "market"), Brand("CARREFOUR", "CarrefourSA", "market"),
        Brand("MACROCENTER", "Macrocenter", "market"), Brand("METRO", "Metro", "market"), Brand("HAKMAR", "Hakmar", "market"),
        Brand("FILE", "File", "market"), Brand("TARIM KREDI", "Tarım Kredi", "market"), Brand("BIZIM TOPTAN", "Bizim Toptan", "market"),
        Brand("SHELL", "Shell", "ulasim"), Brand("OPET", "Opet", "ulasim"), Brand("PETROL OFISI", "Petrol Ofisi", "ulasim"),
        Brand("BP", "BP", "ulasim"), Brand("AYTEMIZ", "Aytemiz", "ulasim"),
        Brand("STARBUCKS", "Starbucks", "yemek"), Brand("BURGER KING", "Burger King", "yemek"),
        Brand("MCDONALD", "McDonald's", "yemek"), Brand("DOMINO", "Domino's", "yemek"), Brand("SIMIT SARAYI", "Simit Sarayı", "yemek"),
        Brand("LC WAIKIKI", "LC Waikiki", "giyim"), Brand("DEFACTO", "DeFacto", "giyim"), Brand("KOTON", "Koton", "giyim"),
        Brand("BOYNER", "Boyner", "giyim"), Brand("FLO", "Flo", "giyim"),
        Brand("D&R", "D&R", "egitim"), Brand("TOYZZ", "Toyzz Shop", "cocuk"),
        Brand("GRATIS", "Gratis", "diger"), Brand("WATSONS", "Watsons", "diger"), Brand("TEKNOSA", "Teknosa", "diger"),
    )

    /** Mağaza tanınmazsa fişteki kelimelerden kategori tahmini (sıra önemli: akaryakıt "MARKET"ten önce). */
    private val catWords = listOf(
        "ulasim" to Regex("AKARYAKIT|MOTORIN|BENZIN|LPG|OTOPARK|TAKSI|PETROL"),
        "saglik" to Regex("ECZANE|ECZA DEPO|HASTANE|KLINIK|OPTIK"),
        "yemek" to Regex("RESTORAN|RESTAURANT|CAFE|KAFE|KAHVE|BURGER|PIZZA|DONER|KEBAP|LOKANTA|PASTANE|FIRIN|SIMIT|BAKLAVA"),
        "fatura" to Regex("ELEKTRIK|DOGALGAZ|DOGAL GAZ|IGDAS|ENERJISA|SU IDARESI|ISKI|ASKI|TURKCELL|VODAFONE|TELEKOM|SUPERONLINE|INTERNET"),
        "giyim" to Regex("GIYIM|TEKSTIL|AYAKKABI|KONFEKSIYON"),
        "egitim" to Regex("KIRTASIYE|KITAP|YAYIN"),
        "eglence" to Regex("SINEMA|CINEMA|BILET|TIYATRO"),
        "cocuk" to Regex("OYUNCAK|BEBE"),
        "market" to Regex("MARKET|GIDA|BAKKAL|MANAV|KASAP|SARKUTERI"),
    )

    /** Büyük harf + Türkçe karakterleri sadeleştirir: "Migros Ticaret A.Ş." -> "MIGROS TICARET A.S." */
    fun norm(s: String): String = s.uppercase(Fmt.TR).map {
        when (it) { 'İ' -> 'I'; 'Ş' -> 'S'; 'Ğ' -> 'G'; 'Ü' -> 'U'; 'Ö' -> 'O'; 'Ç' -> 'C'; else -> it }
    }.joinToString("")

    /** Satırdaki para tutarları (tarihler hariç): "*1.234,56" -> 1234.56 */
    fun amounts(text: String): List<Double> =
        amountRe.findAll(text.replace(dateRe, " ")).mapNotNull { m ->
            (m.groupValues[1].replace(".", "") + "." + m.groupValues[2]).toDoubleOrNull()
        }.filter { it > 0 && it < 1_000_000 }.toList()

    /** Hoşgörülü tutar okuma (sadece toplam ve ödeme satırlarında kullanılır). */
    fun looseAmounts(text: String): List<Double> =
        looseAmountRe.findAll(text.replace(dateRe, " ")).mapNotNull { m ->
            val int = m.groupValues[1].map { c ->
                when (c) { 'l', 'I', '|' -> '1'; 'O', 'o' -> '0'; else -> c }
            }.filter { it.isDigit() }.joinToString("")
            "$int.${m.groupValues[2]}".toDoubleOrNull()
        }.filter { it > 0 && it < 1_000_000 }.toList()

    private fun round2(v: Double) = Math.round(v * 100) / 100.0
    private fun cents(v: Double) = Math.round(v * 100)

    /** Okuma baştaki rakam(lar)ı düşürmüş mü? 781,98 ile 1.781,98: sonu aynı, başı eksik. */
    private fun droppedLeadingDigits(read: Long, other: Long) =
        read >= 1000 && other > read && other.toString().endsWith(read.toString())

    /** Aynı yükseklikteki parçaları soldan sağa birleştirip satır listesi yapar. */
    fun groupRows(lines: List<OcrLine>): List<String> {
        class Row(var cy: Double, var h: Int, val items: MutableList<OcrLine>)
        val rows = mutableListOf<Row>()
        lines.filter { it.text.isNotBlank() }.sortedBy { (it.top + it.bottom) / 2.0 }.forEach { l ->
            val cy = (l.top + l.bottom) / 2.0
            val h = max(1, l.bottom - l.top)
            val r = rows.lastOrNull()
            if (r != null && abs(cy - r.cy) < max(h, r.h) * 0.6) {
                r.items += l
                r.cy = (r.cy * (r.items.size - 1) + cy) / r.items.size
                r.h = max(r.h, h)
            } else {
                rows += Row(cy, h, mutableListOf(l))
            }
        }
        return rows.map { r -> r.items.sortedBy { it.left }.joinToString("  ") { it.text.trim() } }
    }

    fun parse(lines: List<OcrLine>, today: LocalDate = LocalDate.now()): ReceiptResult =
        parseRows(groupRows(lines), today)

    fun parseRows(rows: List<String>, today: LocalDate = LocalDate.now()): ReceiptResult {
        val n = rows.map(::norm)
        val letters = rows.map { r -> r.count { it.isLetter() } }
        val kdv = n.map(::isKdvRow)
        val loose = rows.map(::looseAmounts)

        // ---- Tarih: son 3 yıl içindeki ilk geçerli tarih
        var date: LocalDate? = null
        var dateIdx = -1
        loop@ for (i in rows.indices) {
            for (m in dateRe.findAll(rows[i])) {
                val (d, mo, y) = m.destructured
                val year = y.toInt().let { if (it < 100) 2000 + it else it }
                val dt = runCatching { LocalDate.of(year, mo.toInt(), d.toInt()) }.getOrNull() ?: continue
                if (dt.isAfter(today.plusDays(1)) || !dt.isAfter(today.minusYears(3))) continue
                date = dt; dateIdx = i
                break@loop
            }
        }

        // ---- Mağaza ve kategori
        val head = n.take(6)
        val brand = brands.firstOrNull { b -> head.any { b.re.containsMatchIn(it) } }
        val merchantIdx = if (brand != null) head.indexOfFirst { brand.re.containsMatchIn(it) }
        else (0 until minOf(6, rows.size)).firstOrNull { i ->
            letters[i] >= 3 && amounts(rows[i]).isEmpty() && !headerNoise.containsMatchIn(n[i])
        } ?: -1
        val merchant = brand?.name ?: merchantIdx.takeIf { it >= 0 }?.let { cleanMerchant(rows[it]) }
        val category = brand?.cat
            ?: catWords.firstOrNull { (_, re) -> head.any { re.containsMatchIn(it) } }?.first
            ?: catWords.firstOrNull { (_, re) -> n.any { re.containsMatchIn(it) } }?.first

        // ---- Toplam satırları (anahtar kelime + tutar). Eğik fotoğrafta tutar komşu satıra kaymış olabilir.
        class Kw(val idx: Int, val p: Int, val v: Double)
        val kws = mutableListOf<Kw>()
        for (i in rows.indices) {
            if (notTotal(n[i])) continue
            val p = totalPriority(n[i])
            if (p == 0) continue
            var am = loose[i]
            if (am.isEmpty()) {
                for (j in intArrayOf(i + 1, i - 1)) {
                    if (j in rows.indices && letters[j] < 3 && !kdv[j] && loose[j].isNotEmpty()) { am = loose[j]; break }
                }
            }
            if (am.isNotEmpty()) kws += Kw(i, p, am.last())
        }

        // ---- Ödeme satırları
        val cardIdx = rows.indices.filter { cardRe.containsMatchIn(n[it]) && !exclRe.containsMatchIn(n[it]) && !kdv[it] && loose[it].isNotEmpty() }
        val cards = cardIdx.map { loose[it].last() }
        val cashIdx = rows.indices.filter { cashRe.containsMatchIn(n[it]) && loose[it].isNotEmpty() }
        val cash = cashIdx.map { loose[it].last() }.maxOrNull()
        val change = rows.indices.filter { changeRe.containsMatchIn(n[it]) }.mapNotNull { loose[it].lastOrNull() }.maxOrNull()

        // ---- Ürünler: başlıktan ilk toplam / KDV / ödeme satırına kadar olan fiyatlı satırlar
        val start = maxOf(merchantIdx, dateIdx) + 1
        val stops = kws.map { it.idx } + cardIdx + cashIdx + rows.indices.filter { kdv[it] && loose[it].isNotEmpty() }
        val end = stops.filter { it >= start }.minOrNull() ?: rows.size
        val itemLines = mutableListOf<ReceiptLine>()
        for (i in start until end) {
            val am = amounts(rows[i])
            if (am.isEmpty() || discountRe.containsMatchIn(n[i]) || itemNoise.containsMatchIn(n[i]) || kdv[i]) continue
            val name = cleanItem(rows[i], 6, 40) ?: continue
            itemLines += ReceiptLine(name, am.last())
        }
        // ---- İndirimler: "TOPLAM İNDİRİM" satırı varsa o, yoksa tek tek indirim satırları
        val discRows = rows.indices.filter { it >= start && discountRe.containsMatchIn(n[it]) && !kdv[it] && amounts(rows[it]).isNotEmpty() }
        val discounts = (discRows.firstOrNull { topRe.containsMatchIn(n[it]) }?.let { listOf(it) } ?: discRows).map { i ->
            ReceiptLine(cleanItem(rows[i], 4, 30) ?: "İndirim", -abs(amounts(rows[i]).last()))
        }
        val itemsNet = round2(itemLines.sumOf { it.amount } + discounts.sumOf { it.amount })
        val maxItem = itemLines.maxOfOrNull { it.amount } ?: 0.0

        // ---- Kanıt oylaması
        val score = HashMap<Long, Double>()
        val src = HashMap<Long, MutableSet<String>>()
        fun add(v: Double, s: Double, from: String) {
            if (v <= 0) return
            val k = cents(v)
            score[k] = (score[k] ?: 0.0) + s
            src.getOrPut(k) { mutableSetOf() } += from
        }
        fun penalize(v: Double, s: Double) { val k = cents(v); score[k]?.let { score[k] = it - s } }

        kws.forEach { add(it.v, it.p * 10.0, "toplam") }
        cards.forEach { add(it, 25.0, "ödeme") }
        if (cash != null && change != null && cash > change) add(round2(cash - change), 25.0, "ödeme")
        if (itemLines.size >= 2 || (itemLines.isNotEmpty() && discounts.isNotEmpty())) add(itemsNet, 15.0, "ürünler")
        // En büyük iki tutar zayıf aday (toplam satırı hiç okunmadıysa ve alternatif listesi için)
        rows.indices.filter { !notTotal(n[it]) && !paraRe.containsMatchIn(n[it]) }
            .flatMap { amounts(rows[it]) }.distinct().sortedDescending().take(2).forEach { add(it, 1.0, "büyük") }
        // Aynı tutar birden çok satırda geçiyorsa (TOPLAM ve KART gibi)
        val seen = HashMap<Long, Int>()
        rows.indices.filter { !kdv[it] }.forEach { i -> loose[i].map(::cents).toSet().forEach { seen[it] = (seen[it] ?: 0) + 1 } }
        seen.filter { it.value >= 2 }.keys.forEach { k -> score[k]?.let { score[k] = it + 5 } }
        // Cezalar
        rows.indices.filter { kdv[it] }.flatMap { loose[it] }.forEach { penalize(it, 30.0) }
        rows.indices.filter { exclRe.containsMatchIn(n[it]) }.flatMap { loose[it] }.forEach { penalize(it, 20.0) }
        if (discounts.isEmpty() && maxItem > 0) score.keys.toList().forEach { k -> if (k < cents(maxItem)) score[k] = score[k]!! - 10 }
        // Baştaki rakamı düşmüş okuma (781,98) puanını tam tutara (1.781,98) aktar
        for (a in score.keys.sorted()) {
            val sa = score[a] ?: continue
            if (sa <= 0) continue
            val b = score.keys.filter { it != a && (score[it] ?: 0.0) > 0 && droppedLeadingDigits(a, it) }.maxByOrNull { score[it]!! } ?: continue
            score[b] = score[b]!! + sa
            src.getOrPut(b) { mutableSetOf() } += src[a].orEmpty()
            score[a] = 0.0
        }

        val ranked = score.entries.filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<Long, Double>> { it.value }.thenByDescending { it.key })
        val best = ranked.firstOrNull()
        val total: Double?
        val confidence: Confidence
        if (best == null) {
            total = rows.indices.filterNot { notTotal(n[it]) || paraRe.containsMatchIn(n[it]) }.flatMap { amounts(rows[it]) }.maxOrNull()
            confidence = Confidence.LOW
        } else {
            total = best.key / 100.0
            val kinds = src[best.key].orEmpty().intersect(setOf("toplam", "ödeme", "ürünler"))
            confidence = when {
                kinds.size >= 2 -> Confidence.HIGH
                best.value >= 30 -> Confidence.MEDIUM
                else -> Confidence.LOW
            }
        }
        val alternatives = ranked.map { it.key / 100.0 }.filter { it != total }.take(3)

        // ---- KDV ve ödeme şekli
        val vatRows = rows.indices.filter { kdv[it] && !vatSkipRe.containsMatchIn(n[it]) && loose[it].isNotEmpty() }
        val vat = (vatRows.firstOrNull { topRe.containsMatchIn(n[it]) } ?: vatRows.singleOrNull())?.let { loose[it].last() }
            ?: vatRows.mapNotNull { loose[it].lastOrNull() }.maxOrNull()
        val pay = when { cards.isNotEmpty() -> "Kart"; cash != null -> "Nakit"; else -> null }

        val shortItems = itemLines.map { it.name.split(" ").take(3).joinToString(" ").take(22) }.distinct().take(5)
        return ReceiptResult(total, date, merchant, category, shortItems, rows, itemLines + discounts, vat, pay, confidence, alternatives)
    }

    private fun totalPriority(s: String): Int = when {
        p1.containsMatchIn(s) -> 1
        p4.containsMatchIn(s) -> 4
        p3.containsMatchIn(s) -> 3
        p2.containsMatchIn(s) -> 2
        else -> 0
    }

    private fun titleWord(w: String) = w.lowercase(Fmt.TR).replaceFirstChar { it.titlecase(Fmt.TR) }

    private fun cleanMerchant(s: String): String? {
        val words = s.split(spaces).filter { w -> w.isNotBlank() && norm(w).trim('.', ',') !in companyWords }
        val r = words.take(3).joinToString(" ") { titleWord(it) }.trim(' ', '.', ',', '-')
        return r.takeIf { it.count { c -> c.isLetter() } >= 3 }?.take(30)
    }

    /** Satırdan ürün adı: fiyat, KDV oranı, adet/miktar, barkod atılır */
    private fun cleanItem(row: String, maxWords: Int, maxLen: Int): String? {
        val s = row.replace(dateRe, " ").replace(amountRe, " ")
            .replace(percentRe, " ").replace("*", " ")
            .replace(qtyRe, " ").replace(loneX, " ").replace(longNum, " ")
            .replace(spaces, " ").trim(' ', '.', ',', '-', ':')
        if (s.count { it.isLetter() } < 2) return null
        return s.split(" ").take(maxWords).joinToString(" ") { titleWord(it) }.take(maxLen).trim()
    }
}
