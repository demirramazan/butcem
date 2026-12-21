package com.butcem.app.data

import androidx.compose.ui.graphics.Color
import java.util.UUID

data class Category(val id: String, val name: String, val emoji: String, val color: Color)

val CATEGORIES = listOf(
    Category("market", "Market", "🛒", Color(0xFF22C55E)),
    Category("fatura", "Fatura", "💡", Color(0xFFF59E0B)),
    Category("kira", "Kira / Aidat", "🏠", Color(0xFF6366F1)),
    Category("ulasim", "Ulaşım", "🚌", Color(0xFF0EA5E9)),
    Category("yemek", "Yeme-İçme", "🍽️", Color(0xFFEF4444)),
    Category("saglik", "Sağlık", "💊", Color(0xFFEC4899)),
    Category("giyim", "Giyim", "👕", Color(0xFFA855F7)),
    Category("eglence", "Eğlence", "🎬", Color(0xFF14B8A6)),
    Category("egitim", "Eğitim", "📚", Color(0xFF84CC16)),
    Category("borc", "Borç / Kredi", "💳", Color(0xFFF97316)),
    Category("cocuk", "Çocuk", "🧸", Color(0xFFEAB308)),
    Category("diger", "Diğer", "🧾", Color(0xFF64748B)),
)

fun category(id: String?): Category = CATEGORIES.firstOrNull { it.id == id } ?: CATEGORIES.last()

/** Gelir ve giderlerin ortak arayüzü. Tarihler web sürümüyle uyumlu olsun diye "yyyy-MM-dd" metni. */
sealed interface Tx {
    val id: String
    val date: String
    val amount: Double
    val recurId: String?
}

data class Expense(
    override val id: String,
    override val date: String,
    override val amount: Double,
    val cat: String,
    val note: String = "",
    override val recurId: String? = null,
    /** Fiş okutulduysa: tüm ürünler fiyatlarıyla, KDV, ödeme şekli */
    val receipt: ReceiptDetail? = null,
    /** Kredi kartıyla ödendiyse kartın kimliği (ekstre hesabı için) */
    val card: String? = null,
    /** Taksitli alışverişin bir taksitiyse */
    val inst: Installment? = null,
) : Tx

/** Harcamaya kaydedilen fiş detayı */
data class ReceiptDetail(
    val merchant: String? = null,
    val items: List<ReceiptLine> = emptyList(),
    val vat: Double? = null,
    val pay: String? = null,
)

data class Income(
    override val id: String,
    override val date: String,
    override val amount: Double,
    val name: String,
    override val recurId: String? = null,
) : Tx

/** Her ay otomatik eklenen sabit gelir/gider (maaş, kira, fatura...). */
data class Recurring(
    val id: String,
    val type: String, // "inc" veya "exp"
    val name: String,
    val amount: Double,
    val cat: String?,
    val day: Int,
    val since: String, // "yyyy-MM"
) {
    val isIncome get() = type == "inc"
}

/** Hatırlatmaya yapılan ödeme / tahsilat (borç-alacakta kısmi ödeme, faturada geçmiş) */
data class Payment(val date: String, val amount: Double, val due: String? = null)

/**
 * Hatırlatma: fatura, kart/kredi, borç, alacak, diğer.
 * amount/asset: TL, döviz (USD, EUR…) veya altın (GA, CEYREK…). Borç/alacakta kalan = amount − ödemeler.
 */
data class Reminder(
    val id: String,
    val kind: String,           // bill | card | debt | receivable | other
    val title: String,
    val person: String = "",
    val amount: Double = 0.0,
    val asset: String = "TRY",
    val due: String? = null,    // "yyyy-MM-dd", borç/alacakta boş olabilir
    val repeat: String = "none", // none | weekly | monthly | yearly
    val anchor: Int? = null,    // aylık/yıllık tekrarda ayın günü (31 -> kısa aylarda son gün)
    val before: Int = 3,        // kaç gün önce hatırlatılsın
    val cat: String? = null,    // ödeyince harcamanın kategorisi
    val note: String = "",
    val payments: List<Payment> = emptyList(),
    val done: Boolean = false,
    val doneAt: String? = null,
    val created: String? = null,
    /** Kredi kartının son ödeme hatırlatmasıysa kartın kimliği (tutar ekstreden hesaplanır) */
    val cardId: String? = null,
) {
    val isMoney get() = kind == "debt" || kind == "receivable"
}

/** Kuyumcu ayarı: kuyumcunun fiyatının piyasaya göre farkı (oran, ör. 0.027 = %2,7 yüksek) */
data class GoldCal(val buy: Double? = null, val sell: Double? = null, val date: String? = null)

data class BudgetData(
    val incomes: List<Income> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val limits: Map<String, Double> = emptyMap(),
    val recurring: List<Recurring> = emptyList(),
    val applied: Set<String> = emptySet(), // sabit işlemlerin işlendiği aylar
    val goal: Double = 0.0,
    val theme: String = "auto",
    val reminders: List<Reminder> = emptyList(),
    /** Seçili il (kuyumcu ayarı ile göre tutulur) */
    val city: String = "",
    /** İl -> (altın kodu -> kuyumcu ayarı) */
    val goldCal: Map<String, Map<String, GoldCal>> = emptyMap(),
    /** Ay sonu devri kapalı mı (varsayılan: açık, kalan sonraki aya aktarılır) */
    val carryOff: Boolean = false,
    /** Devrin hesaplanmaya başladığı ay "yyyy-MM" ("" = tüm geçmiş) */
    val carryFrom: String = "",
    /** Kredi kartları (kesim ve son ödeme günü) */
    val cards: List<Card> = emptyList(),
)

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)
