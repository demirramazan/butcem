package com.butcem.app.data

import org.json.JSONObject
import java.text.NumberFormat
import kotlin.math.roundToLong

/** Borç/alacakta kullanılabilen varlıklar. src: altın kaynağındaki adı */
data class Asset(val code: String, val name: String, val short: String, val gold: Boolean = false, val src: String? = null)

val ASSETS = listOf(
    Asset("TRY", "Türk Lirası", "₺"),
    Asset("USD", "ABD Doları", "$"),
    Asset("EUR", "Euro", "€"),
    Asset("GBP", "İngiliz Sterlini", "£"),
    Asset("CHF", "İsviçre Frangı", "CHF"),
    Asset("GA", "Gram altın (24 ayar)", "gr altın", true, "GRA"),
    Asset("G22", "22 ayar bilezik (gram)", "gr 22 ayar", true, "YIA"),
    Asset("CEYREK", "Çeyrek altın", "çeyrek", true, "CEYREKALTIN"),
    Asset("YARIM", "Yarım altın", "yarım", true, "YARIMALTIN"),
    Asset("TAM", "Tam altın", "tam altın", true, "TAMALTIN"),
    Asset("CUMHURIYET", "Cumhuriyet altını", "Cumhuriyet", true, "CUMHURIYETALTINI"),
    Asset("GUMUS", "Gümüş (gram)", "gr gümüş", true, "GUMUS"),
)
fun asset(code: String?) = ASSETS.firstOrNull { it.code == code } ?: ASSETS[0]

private val qty0 = NumberFormat.getNumberInstance(Fmt.TR).apply { maximumFractionDigits = 0 }
private val qty2 = NumberFormat.getNumberInstance(Fmt.TR).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }
/** Miktarı birimiyle yazar: "500 $", "3 çeyrek", "12,50 gr altın", "845,60 ₺" */
fun qty(amount: Double, code: String): String {
    if (code == "TRY") return Fmt.money(amount)
    val v = Math.round(amount * 100) / 100.0
    return (if (v == v.roundToLong().toDouble()) qty0 else qty2).format(v) + " " + asset(code).short
}

data class Quote(val name: String, val buy: Double, val sell: Double, val change: Double? = null)

data class Rates(
    val fx: Map<String, Quote> = emptyMap(),
    val gold: Map<String, Quote> = emptyMap(),
    val fxDate: String? = null,
    val fxSource: String? = null,
    val goldDate: String? = null,
    val fetchedAt: Long = 0,
    /** Kuyumcu ayarı uygulandıysa ayarsız piyasa fiyatları */
    val marketGold: Map<String, Quote> = emptyMap(),
    /** Kuyumcu ayarı uygulanan altın kodları */
    val calibratedCodes: Set<String> = emptySet(),
) {
    /** Piyasa (ayarsız) altın fiyatı */
    fun market(code: String): Quote? = (marketGold.ifEmpty { gold })[code]

    /** İçindeki saf altının değeri (işçiliksiz), has altın satış fiyatıyla */
    fun pureValue(code: String): Double? = GoldCalc.PURE_GR[code]?.let { g -> market("HAS")?.sell?.times(g) }

    /** Kuyumcu ayarını altın fiyatlarına uygular (ayarsız fiyatlar marketGold'da kalır) */
    fun calibrated(cal: Map<String, GoldCal>): Rates {
        if (cal.isEmpty()) return this
        val base = marketGold.ifEmpty { gold }
        val codes = base.keys.filter { GoldCalc.offset(cal, it, true) != null || GoldCalc.offset(cal, it, false) != null }.toSet()
        val adjusted = base.mapValues { (code, q) ->
            if (code !in codes) q
            else q.copy(
                buy = q.buy * (1 + (GoldCalc.offset(cal, code, false) ?: 0.0)),
                sell = q.sell * (1 + (GoldCalc.offset(cal, code, true) ?: 0.0)),
            )
        }
        return copy(gold = adjusted, marketGold = base, calibratedCodes = codes)
    }

    /** 1 birimin TL değeri. sell=true: satış (alırsan / borç), false: alış (bozdurursan / alacak) */
    fun price(code: String, sell: Boolean): Double? {
        if (code == "TRY") return 1.0
        val q = if (asset(code).gold) gold[code] else fx[code]
        return q?.let { if (sell) it.sell else it.buy }
    }
    fun toTRY(amount: Double, code: String, sell: Boolean) = price(code, sell)?.times(amount)
}

/** Kuyumcu ayarı ve altın içeriği hesapları */
object GoldCalc {
    /** Birlikte ayarlanan gruplar: çeyreği ayarlarsan yarım/tam/Cumhuriyet de aynı oranla ayarlanır */
    private val GROUP = mapOf(
        "CEYREK" to "ziynet", "YARIM" to "ziynet", "TAM" to "ziynet", "CUMHURIYET" to "ziynet",
        "GA" to "gram", "G22" to "gram", "HAS" to "gram", "GUMUS" to "gumus",
    )
    /** İçindeki saf altın (gram): ziynetler 22 ayar (0,916) */
    val PURE_GR = mapOf(
        "GA" to 0.995, "G22" to 0.916, "CEYREK" to 1.75 * 0.916, "YARIM" to 3.5 * 0.916,
        "TAM" to 7.0 * 0.916, "CUMHURIYET" to 7.216 * 0.916,
    )
    val WEIGHT = mapOf(
        "CEYREK" to "1,75 gr · 22 ayar", "YARIM" to "3,50 gr · 22 ayar", "TAM" to "7,00 gr · 22 ayar",
        "CUMHURIYET" to "7,22 gr · 22 ayar", "GA" to "1 gr · 24 ayar", "G22" to "1 gr · 22 ayar",
    )

    /** Önce altının kendi ayarı, yoksa aynı gruptaki ayarların ortalaması */
    fun offset(cal: Map<String, GoldCal>, code: String, sell: Boolean): Double? {
        cal[code]?.let { c -> (if (sell) c.sell else c.buy)?.let { return it } }
        val g = GROUP[code] ?: return null
        val vals = cal.filterKeys { GROUP[it] == g }.values.mapNotNull { if (sell) it.sell else it.buy }
        return if (vals.isEmpty()) null else vals.average()
    }
}

/**
 * Döviz: TCMB günlük kurları (today.xml). Altın: TCMB yayınlamadığı için Truncgil Finans (Kapalıçarşı).
 * Saf Kotlin + org.json: birim testlerle denenir.
 */
object RatesParser {
    private val FX_NAMES = mapOf(
        "USD" to "ABD Doları", "EUR" to "Euro", "GBP" to "İngiliz Sterlini", "CHF" to "İsviçre Frangı", "JPY" to "Japon Yeni",
        "SAR" to "Suudi Riyali", "AUD" to "Avustralya Doları", "CAD" to "Kanada Doları", "SEK" to "İsveç Kronu",
        "NOK" to "Norveç Kronu", "DKK" to "Danimarka Kronu", "KWD" to "Kuveyt Dinarı", "RUB" to "Rus Rublesi",
        "CNY" to "Çin Yuanı", "AZN" to "Azerbaycan Manatı", "RON" to "Rumen Leyi", "BGN" to "Bulgar Levası",
        "IRR" to "İran Riyali", "PKR" to "Pakistan Rupisi", "QAR" to "Katar Riyali", "KRW" to "Güney Kore Wonu",
        "AED" to "BAE Dirhemi", "KZT" to "Kazak Tengesi", "XDR" to "Özel Çekme Hakkı",
    )
    private val currencyRe = Regex("""<Currency\b([^>]*)>(.*?)</Currency>""", RegexOption.DOT_MATCHES_ALL)
    private val codeRe = Regex("""CurrencyCode="([A-Z]{3})"""")
    private val dateRe = Regex("""Tarih="([\d.]+)"""")
    private fun tag(body: String, name: String) = Regex("<$name>([^<]*)</$name>").find(body)?.groupValues?.get(1)?.trim()

    data class Tcmb(val fx: Map<String, Quote>, val date: String?)

    fun parseTcmb(xml: String): Tcmb {
        val fx = linkedMapOf<String, Quote>()
        currencyRe.findAll(xml).forEach { m ->
            val code = codeRe.find(m.groupValues[1])?.groupValues?.get(1) ?: return@forEach
            val body = m.groupValues[2]
            val unit = tag(body, "Unit")?.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
            val buy = tag(body, "ForexBuying")?.toDoubleOrNull()?.takeIf { it > 0 } ?: return@forEach
            val sell = tag(body, "ForexSelling")?.toDoubleOrNull()?.takeIf { it > 0 } ?: return@forEach
            fx[code] = Quote(FX_NAMES[code] ?: tag(body, "Isim") ?: code, buy / unit, sell / unit)
        }
        require(fx.containsKey("USD")) { "TCMB kuru boş" }
        return Tcmb(fx, dateRe.find(xml)?.groupValues?.get(1))
    }

    data class Truncgil(val gold: Map<String, Quote>, val fx: Map<String, Quote>, val date: String?)

    private fun num(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.replace(".", "").replace(',', '.').toDoubleOrNull()
        else -> null
    }?.takeIf { !it.isNaN() }

    fun parseTruncgil(json: String): Truncgil {
        val j = JSONObject(json)
        val gold = linkedMapOf<String, Quote>()
        (ASSETS.filter { it.src != null }.map { Triple(it.code, it.src!!, it.name) } + Triple("HAS", "HAS", "Has altın (gram)")).forEach { (code, src, name) ->
            val v = j.optJSONObject(src) ?: return@forEach
            val sell = num(v.opt("Selling"))?.takeIf { it > 0 } ?: return@forEach
            val buy = num(v.opt("Buying"))?.takeIf { it > 0 } ?: sell
            gold[code] = Quote(name, buy, sell, num(v.opt("Change")))
        }
        val fx = linkedMapOf<String, Quote>()
        j.keys().forEach { k ->
            val v = j.optJSONObject(k) ?: return@forEach
            if (v.optString("Type") != "Currency") return@forEach
            val buy = num(v.opt("Buying"))?.takeIf { it > 0 } ?: return@forEach
            val sell = num(v.opt("Selling"))?.takeIf { it > 0 } ?: return@forEach
            fx[k] = Quote(FX_NAMES[k] ?: k, buy, sell, num(v.opt("Change")))
        }
        return Truncgil(gold, fx, j.optString("Update_Date").takeIf { it.isNotBlank() })
    }
}

/** Son alınan kurları dosyada saklamak için */
object RatesJson {
    private fun quotes(m: Map<String, Quote>) = JSONObject().apply {
        m.forEach { (k, q) ->
            put(k, JSONObject().apply { put("name", q.name); put("buy", q.buy); put("sell", q.sell); q.change?.let { put("change", it) } })
        }
    }
    private fun quotes(o: JSONObject?): Map<String, Quote> {
        if (o == null) return emptyMap()
        val m = linkedMapOf<String, Quote>()
        o.keys().forEach { k ->
            val q = o.getJSONObject(k)
            m[k] = Quote(q.optString("name", k), q.getDouble("buy"), q.getDouble("sell"), if (q.has("change")) q.getDouble("change") else null)
        }
        return m
    }
    fun encode(r: Rates): String = JSONObject().apply {
        put("fx", quotes(r.fx)); put("gold", quotes(r.gold))
        put("fxDate", r.fxDate ?: ""); put("fxSource", r.fxSource ?: ""); put("goldDate", r.goldDate ?: ""); put("fetchedAt", r.fetchedAt)
    }.toString()
    fun decode(s: String): Rates {
        val o = JSONObject(s)
        return Rates(
            quotes(o.optJSONObject("fx")), quotes(o.optJSONObject("gold")),
            o.optString("fxDate").ifBlank { null }, o.optString("fxSource").ifBlank { null },
            o.optString("goldDate").ifBlank { null }, o.optLong("fetchedAt"),
        )
    }
}
