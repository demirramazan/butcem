package com.butcem.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Kurları internetten alır (TCMB + Truncgil) ve son alınanı telefonda saklar (internet yokken gösterilir). */
class RatesRepository(context: Context) {
    private val file = File(context.filesDir, "rates.json")

    fun cached(): Rates? = runCatching { RatesJson.decode(file.readText()) }.getOrNull()

    /** @return yeni kurlar ve alınamayan kısımlar ("altın", "döviz") */
    suspend fun fetch(previous: Rates?): Pair<Rates, List<String>> = withContext(Dispatchers.IO) {
        val errors = mutableListOf<String>()
        val tg = runCatching { RatesParser.parseTruncgil(get(TRUNCGIL)) }.getOrNull()
        if (tg == null || tg.gold.isEmpty()) errors += "altın"
        val tcmb = runCatching { RatesParser.parseTcmb(get(TCMB)) }.getOrNull()

        var fx = tcmb?.fx; var fxDate = tcmb?.date; var fxSource = if (tcmb != null) "TCMB" else null
        if (fx == null && tg != null && tg.fx.containsKey("USD")) { fx = tg.fx; fxDate = tg.date; fxSource = "Truncgil" }
        if (fx == null) errors += "döviz"
        if (fx == null && (tg == null || tg.gold.isEmpty())) error("Kurlar alınamadı")

        val rates = Rates(
            fx = fx ?: previous?.fx.orEmpty(),
            gold = tg?.gold?.takeIf { it.isNotEmpty() } ?: previous?.gold.orEmpty(),
            fxDate = fxDate ?: previous?.fxDate,
            fxSource = fxSource ?: previous?.fxSource,
            goldDate = tg?.date ?: previous?.goldDate,
            fetchedAt = System.currentTimeMillis(),
        )
        runCatching { file.writeText(RatesJson.encode(rates)) }
        rates to errors
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "Butcem/1.1 (Android)")
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        const val TCMB = "https://www.tcmb.gov.tr/kurlar/today.xml"
        const val TRUNCGIL = "https://finans.truncgil.com/v4/today.json"
    }
}
