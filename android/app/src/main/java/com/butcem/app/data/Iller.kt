package com.butcem.app.data

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Türkiye'nin 81 ili ve il merkezlerinin koordinatları. "Konumumdan bul" cihazda hesaplanır. */
object Iller {
    val LIST: List<Triple<String, Double, Double>> = listOf(
        Triple("Adana", 37.00, 35.32), Triple("Adıyaman", 37.76, 38.28), Triple("Afyonkarahisar", 38.76, 30.54), Triple("Ağrı", 39.72, 43.05),
        Triple("Aksaray", 38.37, 34.03), Triple("Amasya", 40.65, 35.83), Triple("Ankara", 39.93, 32.86), Triple("Antalya", 36.89, 30.71),
        Triple("Ardahan", 41.11, 42.70), Triple("Artvin", 41.18, 41.82), Triple("Aydın", 37.85, 27.84), Triple("Balıkesir", 39.65, 27.88),
        Triple("Bartın", 41.63, 32.34), Triple("Batman", 37.89, 41.13), Triple("Bayburt", 40.26, 40.23), Triple("Bilecik", 40.14, 29.98),
        Triple("Bingöl", 38.88, 40.50), Triple("Bitlis", 38.40, 42.11), Triple("Bolu", 40.74, 31.61), Triple("Burdur", 37.72, 30.29),
        Triple("Bursa", 40.19, 29.06), Triple("Çanakkale", 40.15, 26.41), Triple("Çankırı", 40.60, 33.62), Triple("Çorum", 40.55, 34.95),
        Triple("Denizli", 37.78, 29.09), Triple("Diyarbakır", 37.91, 40.24), Triple("Düzce", 40.84, 31.16), Triple("Edirne", 41.68, 26.56),
        Triple("Elazığ", 38.68, 39.22), Triple("Erzincan", 39.75, 39.49), Triple("Erzurum", 39.90, 41.27), Triple("Eskişehir", 39.78, 30.52),
        Triple("Gaziantep", 37.07, 37.38), Triple("Giresun", 40.91, 38.39), Triple("Gümüşhane", 40.46, 39.48), Triple("Hakkari", 37.58, 43.74),
        Triple("Hatay", 36.20, 36.16), Triple("Iğdır", 39.92, 44.04), Triple("Isparta", 37.76, 30.55), Triple("İstanbul", 41.01, 28.98),
        Triple("İzmir", 38.42, 27.14), Triple("Kahramanmaraş", 37.58, 36.94), Triple("Karabük", 41.20, 32.62), Triple("Karaman", 37.18, 33.22),
        Triple("Kars", 40.60, 43.10), Triple("Kastamonu", 41.38, 33.78), Triple("Kayseri", 38.72, 35.49), Triple("Kilis", 36.72, 37.12),
        Triple("Kırıkkale", 39.85, 33.51), Triple("Kırklareli", 41.73, 27.22), Triple("Kırşehir", 39.15, 34.16), Triple("Kocaeli", 40.77, 29.92),
        Triple("Konya", 37.87, 32.49), Triple("Kütahya", 39.42, 29.98), Triple("Malatya", 38.35, 38.31), Triple("Manisa", 38.61, 27.43),
        Triple("Mardin", 37.31, 40.74), Triple("Mersin", 36.81, 34.64), Triple("Muğla", 37.22, 28.36), Triple("Muş", 38.75, 41.51),
        Triple("Nevşehir", 38.62, 34.71), Triple("Niğde", 37.97, 34.68), Triple("Ordu", 40.98, 37.88), Triple("Osmaniye", 37.07, 36.25),
        Triple("Rize", 41.02, 40.52), Triple("Sakarya", 40.76, 30.40), Triple("Samsun", 41.29, 36.33), Triple("Siirt", 37.93, 41.94),
        Triple("Sinop", 42.03, 35.15), Triple("Sivas", 39.75, 37.02), Triple("Şanlıurfa", 37.17, 38.79), Triple("Şırnak", 37.52, 42.46),
        Triple("Tekirdağ", 40.98, 27.51), Triple("Tokat", 40.31, 36.55), Triple("Trabzon", 41.00, 39.72), Triple("Tunceli", 39.11, 39.55),
        Triple("Uşak", 38.68, 29.41), Triple("Van", 38.50, 43.38), Triple("Yalova", 40.65, 29.27), Triple("Yozgat", 39.82, 34.81),
        Triple("Zonguldak", 41.45, 31.79),
    )
    val NAMES = LIST.map { it.first }

    /** En yakın il merkezi ve mesafesi (km) */
    fun nearest(lat: Double, lon: Double): Pair<String, Double> {
        fun rad(d: Double) = Math.toRadians(d)
        return LIST.map { (name, la, lo) ->
            val a = sin(rad(la - lat) / 2).pow(2) + cos(rad(lat)) * cos(rad(la)) * sin(rad(lo - lon) / 2).pow(2)
            name to 6371 * 2 * asin(sqrt(a))
        }.minBy { it.second }
    }

    /** Türkçe bulunma eki + "ki": Ankara'daki, İzmir'deki, Sinop'taki, Muş'taki */
    fun locKi(name: String): String {
        val low = name.lowercase(Fmt.TR)
        val last = low.lastOrNull { it in "aeıioöuü" } ?: 'a'
        val back = last in "aıou"
        val hard = low.lastOrNull()?.let { it in "fstkçşhp" } ?: false
        return "$name'${if (hard) 't' else 'd'}${if (back) 'a' else 'e'}ki"
    }
}
