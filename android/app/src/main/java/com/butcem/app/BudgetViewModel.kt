package com.butcem.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.butcem.app.data.BudgetData
import com.butcem.app.data.BudgetJson
import com.butcem.app.data.Card
import com.butcem.app.data.Cards
import com.butcem.app.data.Installment
import com.butcem.app.data.reminderLeft
import com.butcem.app.data.Expense
import com.butcem.app.data.Fmt
import com.butcem.app.data.GoldCal
import com.butcem.app.data.Income
import com.butcem.app.data.Payment
import com.butcem.app.data.Rates
import com.butcem.app.data.RatesRepository
import com.butcem.app.data.ReceiptDetail
import com.butcem.app.data.Recurring
import com.butcem.app.data.Rem
import com.butcem.app.data.Reminder
import com.butcem.app.data.Repository
import com.butcem.app.data.Tx
import com.butcem.app.data.category
import com.butcem.app.data.newId
import com.butcem.app.data.pendingRecurringMonths
import com.butcem.app.data.qty
import com.butcem.app.data.Backups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.min

/** Kurlar ekranının durumu */
data class RatesUi(val loading: Boolean = false, val message: String? = null)

class BudgetViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    private val ratesRepo = RatesRepository(app)
    /** Otomatik yedek: geri yükleme noktaları ve yedek klasörü */
    val backups = Backups(app)

    private val _rates = MutableStateFlow(ratesRepo.cached())
    val rates: StateFlow<Rates?> = _rates.asStateFlow()
    private val _ratesUi = MutableStateFlow(RatesUi())
    val ratesUi: StateFlow<RatesUi> = _ratesUi.asStateFlow()
    private var lastRatesAttempt = 0L

    private val _data = MutableStateFlow(repo.load())
    val data: StateFlow<BudgetData> = _data.asStateFlow()

    private val _month = MutableStateFlow(YearMonth.now())
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    init {
        // Önce bugünün geri yükleme noktası (açılıştaki hâl), sonra bu ayın sabit işlemleri
        val start = _data.value
        viewModelScope.launch(Dispatchers.IO) { runCatching { backups.dailySnapshot(start) } }
        ensureRecurring(YearMonth.now())
    }

    private fun update(f: (BudgetData) -> BudgetData) {
        val n = f(_data.value)
        _data.value = n
        repo.saveAsync(n) // diske arka planda yazılır, ekran beklemez
    }

    /** Uygulama arka plana geçerken bekleyen kaydı hemen diske yazar */
    fun flush() = repo.flush()

    /* ---------- geri al ---------- */

    // Son geri alınabilir işlemden önceki ve sonraki veri. Arada başka değişiklik olduysa (after değiştiyse) geri alınmaz,
    // yoksa sonradan yapılan değişiklik de kaybolurdu.
    private var undoBefore: BudgetData? = null
    private var undoAfter: BudgetData? = null

    private fun markUndo(before: BudgetData) {
        undoBefore = before
        undoAfter = _data.value
    }

    private fun undoable(f: (BudgetData) -> BudgetData) {
        val before = _data.value
        update(f)
        markUndo(before)
    }

    /** @return geri alındıysa true; arada başka değişiklik yapıldıysa false */
    fun undo(): Boolean {
        val before = undoBefore ?: return false
        val ok = _data.value === undoAfter
        undoBefore = null
        undoAfter = null
        if (ok) update { before }
        return ok
    }

    /** Uygulama öne geldiğinde çağrılır: gün/ay değiştiyse ekranı ve sabit işlemleri günceller. */
    fun refreshDay() {
        val now = LocalDate.now()
        if (now != _today.value) {
            val wasOnCurrentMonth = _month.value == YearMonth.from(_today.value)
            _today.value = now
            if (wasOnCurrentMonth) _month.value = YearMonth.from(now)
            val d = _data.value // yeni günün geri yükleme noktası
            viewModelScope.launch(Dispatchers.IO) { runCatching { backups.dailySnapshot(d, now) } }
        }
        ensureRecurring(YearMonth.from(now))
    }

    fun setMonth(m: YearMonth) {
        _month.value = m
        ensureRecurring(m)
    }

    fun defaultDate(): LocalDate =
        if (_month.value == YearMonth.now()) LocalDate.now() else _month.value.atDay(1)

    /* ---------- sabit işlemler ---------- */

    private fun ensureRecurring(m: YearMonth) {
        val now = YearMonth.now()
        if (m > now) return
        // Uygulama bir ay hiç açılmadıysa o ayın maaş/kira gibi sabit işlemleri de eklenir (yoksa devir eksik hesaplanır)
        val todo = (pendingRecurringMonths(_data.value, now) + m).distinct().filter { it.toString() !in _data.value.applied }
        if (todo.isEmpty()) return
        update { d ->
            todo.fold(d) { acc, month ->
                val key = month.toString()
                acc.recurring.filter { it.since <= key }
                    .fold(acc) { a, r -> withRecurringEntry(a, r, month) }
                    .copy(applied = acc.applied + key)
            }
        }
    }

    private fun withRecurringEntry(d: BudgetData, r: Recurring, m: YearMonth): BudgetData {
        val date = m.atDay(min(r.day, m.lengthOfMonth())).toString()
        return if (r.isIncome) d.copy(incomes = d.incomes + Income(newId(), date, r.amount, r.name, r.id))
        else d.copy(expenses = d.expenses + Expense(newId(), date, r.amount, r.cat ?: "diger", r.name, r.id))
    }

    /** @return yeni eklendiyse true */
    fun saveRecurring(existing: Recurring?, isIncome: Boolean, name: String, amount: Double, cat: String, day: Int): Boolean {
        val type = if (isIncome) "inc" else "exp"
        val c = if (isIncome) null else cat
        if (existing != null) {
            update { d ->
                d.copy(recurring = d.recurring.map {
                    if (it.id == existing.id) it.copy(type = type, name = name, amount = amount, cat = c, day = day) else it
                })
            }
            return false
        }
        val now = YearMonth.now()
        val r = Recurring(newId(), type, name, amount, c, day, now.toString())
        update { d ->
            val withR = d.copy(recurring = d.recurring + r)
            // Bu ayın sabit işlemleri zaten işlendiyse yenisini bu aya da hemen ekle
            if (now.toString() in d.applied) withRecurringEntry(withR, r, now) else withR
        }
        return true
    }

    fun deleteRecurring(id: String) = undoable { d -> d.copy(recurring = d.recurring.filterNot { it.id == id }) }

    /* ---------- gelir / gider ---------- */

    /**
     * Gelir/gider kaydeder. card: kredi kartı kimliği (nakitse null). installments > 1 ise toplam tutar taksitlere
     * bölünür ve her taksit kendi ayına ayrı harcama olarak yazılır. Taksit düzenlenirken tutar/tarih sadece o taksite,
     * kategori/not/kart bütün taksitlere uygulanır.
     * @return kullanıcıya gösterilecek mesaj
     */
    fun saveTx(
        existing: Tx?, isIncome: Boolean, amount: Double, cat: String, date: LocalDate, note: String,
        receipt: ReceiptDetail? = null, card: String? = null, installments: Int = 1,
    ): String {
        val id = existing?.id ?: newId()
        val ds = date.toString()
        val validCard = card?.takeIf { c -> _data.value.cards.any { it.id == c } }
        val oldInst = (existing as? Expense)?.inst
        var msg = if (existing != null) "Güncellendi" else "Eklendi ✓"
        update { d ->
            val inc = d.incomes.filterNot { it.id == id }
            val exp = d.expenses.filterNot { it.id == id }
            when {
                isIncome -> d.copy(incomes = inc + Income(id, ds, amount, note.ifBlank { "Gelir" }, existing?.recurId), expenses = exp)
                oldInst != null -> {
                    val group = exp.map { if (it.inst?.id == oldInst.id) it.copy(cat = cat, note = note, card = validCard) else it }
                    d.copy(expenses = group + Expense(id, ds, amount, cat, note, null, receipt, validCard, oldInst), incomes = inc)
                }
                installments > 1 -> {
                    val gid = newId()
                    val parts = Cards.split(amount, installments)
                    val list = parts.mapIndexed { i, a ->
                        Expense(
                            if (i == 0) id else newId(), Cards.addMonths(date, i).toString(), a, cat, note, null,
                            if (i == 0) receipt else null, validCard, Installment(gid, i + 1, installments, amount),
                        )
                    }
                    msg = "$installments taksit eklendi: ayda ${Fmt.money(parts[0])} ✓"
                    d.copy(expenses = exp + list, incomes = inc)
                }
                else -> d.copy(expenses = exp + Expense(id, ds, amount, cat, note, existing?.recurId, receipt, validCard), incomes = inc)
            }
        }
        setMonth(YearMonth.from(date))
        return msg
    }

    /** allInstallments: taksitli alışverişin bütün taksitlerini siler */
    fun deleteTx(id: String, allInstallments: Boolean = false) = undoable { d ->
        val group = if (allInstallments) d.expenses.firstOrNull { it.id == id }?.inst?.id else null
        d.copy(
            incomes = d.incomes.filterNot { it.id == id },
            expenses = d.expenses.filterNot { it.id == id || (group != null && it.inst?.id == group) },
        )
    }

    /* ---------- kredi kartları ---------- */

    /** Kartı kaydeder; remind=true ise ekstre tutarıyla aylık son ödeme hatırlatması kurar/günceller */
    fun saveCard(existing: Card?, name: String, cut: Int, due: Int, remind: Boolean) {
        val c = existing?.copy(name = name, cut = cut, due = due) ?: Card(newId(), name, cut, due)
        val today = LocalDate.now()
        update { d ->
            val cards = if (d.cards.any { it.id == c.id }) d.cards.map { if (it.id == c.id) c else it } else d.cards + c
            val nextDue = Cards.nextDue(c, today).toString()
            val reminders = when {
                !remind -> d.reminders.filterNot { it.cardId == c.id }
                d.reminders.any { it.cardId == c.id } -> d.reminders.map {
                    if (it.cardId == c.id) it.copy(title = "${c.name} son ödeme", anchor = c.due, due = nextDue, repeat = "monthly", done = false, doneAt = null) else it
                }
                else -> d.reminders + Reminder(
                    newId(), "card", "${c.name} son ödeme", due = nextDue, repeat = "monthly", anchor = c.due,
                    before = 3, cat = "borc", created = today.toString(), cardId = c.id,
                )
            }
            d.copy(cards = cards, reminders = reminders)
        }
    }

    /** Kartı siler; harcamalar kalır, sadece kart bilgisi ve son ödeme hatırlatması kalkar */
    fun deleteCard(id: String) = undoable { d ->
        d.copy(
            cards = d.cards.filterNot { it.id == id },
            reminders = d.reminders.filterNot { it.cardId == id },
            expenses = d.expenses.map { if (it.card == id) it.copy(card = null) else it },
        )
    }

    /* ---------- bütçe ayarları ---------- */

    fun setGoal(v: Double) = update { it.copy(goal = v) }

    /** Ay sonu devri: kalan bütçe sonraki aya aktarılsın mı */
    fun setCarryOff(off: Boolean) = update { it.copy(carryOff = off) }

    /** Devrin hesaplanmaya başladığı ay ("" = tüm geçmiş) */
    fun setCarryFrom(month: String) = update { it.copy(carryFrom = month) }

    fun setLimit(cat: String, v: Double) = update { d ->
        d.copy(limits = if (v > 0) d.limits + (cat to v) else d.limits - cat)
    }

    fun setTheme(t: String) = update { it.copy(theme = t) }

    /* ---------- yedekleme ---------- */

    fun exportJson(): String = BudgetJson.encode(_data.value)

    fun importJson(text: String): Boolean = try {
        restore(BudgetJson.decode(text))
        true
    } catch (e: Exception) {
        false
    }

    /** Veriyi verilen hâle döndürür (yedekten / geri yükleme noktasından); hemen ardından "Geri al" ile vazgeçilebilir */
    fun restore(d: BudgetData) {
        val before = _data.value
        update { _ -> d }
        ensureRecurring(YearMonth.now())
        markUndo(before)
    }

    /** Günün geri yükleme noktası (yoksa) + seçili klasöre yedek (veri değiştiyse). Arka planda çalışır. */
    fun autoBackup() {
        val d = _data.value
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { backups.dailySnapshot(d) }
            runCatching { backups.toFolder(d) }
        }
    }

    /** "Şimdi yedekle": seçili klasöre hemen yazar */
    suspend fun backupNow(): Backups.Result = withContext(Dispatchers.IO) { backups.toFolder(_data.value, force = true) }

    /** Elle yedek dosyası kaydedildi */
    fun markManualBackup() = backups.markManual(_data.value)

    fun exportCsv(): String {
        val d = _data.value
        val all = buildList<Tx> { addAll(d.expenses); addAll(d.incomes) }.sortedBy { it.date }
        val rows = mutableListOf(listOf("Tarih", "Tür", "Kategori", "Açıklama", "Tutar", "Kart", "Taksit"))
        all.forEach { t ->
            rows += when (t) {
                is Expense -> listOf(t.date, "Gider", category(t.cat).name, t.note, csvAmount(-t.amount), d.cards.firstOrNull { it.id == t.card }?.name.orEmpty(), t.inst?.let { "${it.no}/${it.of}" }.orEmpty())
                is Income -> listOf(t.date, "Gelir", "", t.name, csvAmount(t.amount), "", "")
            }
        }
        // Excel (Türkçe) için: BOM + noktalı virgül ayırıcı
        return "﻿" + rows.joinToString("\r\n") { r -> r.joinToString(";") { "\"" + it.replace("\"", "\"\"") + "\"" } }
    }

    private fun csvAmount(v: Double) = String.format(Locale.US, "%.2f", v).replace('.', ',')

    fun reset() = undoable { _ -> BudgetData() }

    /* ---------- kurlar ---------- */

    /** Kurlar 1 saatten eskiyse (ya da force) internetten yeniler. onDone: kullanıcıya gösterilecek mesaj */
    fun refreshRates(force: Boolean = false, onDone: ((String) -> Unit)? = null) {
        val now = System.currentTimeMillis()
        val stale = _rates.value.let { it == null || now - it.fetchedAt > 60 * 60 * 1000 }
        if (_ratesUi.value.loading) return
        if (!force && (!stale || now - lastRatesAttempt < 60 * 1000)) return
        lastRatesAttempt = now
        _ratesUi.value = RatesUi(loading = true)
        viewModelScope.launch {
            try {
                val (r, errors) = ratesRepo.fetch(_rates.value)
                _rates.value = r
                _ratesUi.value = RatesUi(message = if (errors.isEmpty()) null else errors.joinToString(", ") + " alınamadı")
                if (force) onDone?.invoke(if (errors.isEmpty()) "Kurlar güncellendi ✓" else "Bazı kurlar alınamadı")
            } catch (e: Exception) {
                _ratesUi.value = RatesUi(message = "İnternet yok, son kurlar gösteriliyor")
                if (force || _rates.value == null) onDone?.invoke("Kurlar alınamadı. İnternet bağlantını kontrol et.")
            }
        }
    }

    /** Kuyumcu ayarı uygulanmış kurlar (seçili ile göre) */
    private fun shownRates(): Rates? = _rates.value?.calibrated(_data.value.goldCal[_data.value.city].orEmpty())

    /** Hatırlatmanın kalanının TL karşılığı (borç satış, alacak alış kuruyla; altında kuyumcu ayarı varsa o fiyatla) */
    fun toTRY(r: Reminder, amount: Double = reminderLeft(_data.value, r)): Double? =
        if (r.asset == "TRY") amount else shownRates()?.toTRY(amount, r.asset, sell = r.kind != "receivable")

    /* ---------- il ve kuyumcu ayarı ---------- */

    fun setCity(name: String) = update { it.copy(city = name) }

    /** Kuyumcunun fiyatını kaydeder (seçili il için). @return hata mesajı ya da null */
    fun saveGoldCal(code: String, buyPrice: Double?, sellPrice: Double?): String? {
        val q = _rates.value?.gold?.get(code) ?: return "Altın fiyatı yok: önce kurları güncelle"
        if (_data.value.city.isBlank()) return "Önce ilini seç"
        if ((buyPrice ?: 0.0) <= 0 && (sellPrice ?: 0.0) <= 0) return "Kuyumcunun en az bir fiyatını yaz"
        val c = GoldCal(
            buy = buyPrice?.takeIf { it > 0 }?.let { it / q.buy - 1 },
            sell = sellPrice?.takeIf { it > 0 }?.let { it / q.sell - 1 },
            date = LocalDate.now().toString(),
        )
        update { d -> d.copy(goldCal = d.goldCal + (d.city to (d.goldCal[d.city].orEmpty() + (code to c)))) }
        return null
    }

    /** code=null: seçili ilin tüm ayarlarını siler */
    fun clearGoldCal(code: String?) = update { d ->
        val m = if (code == null) emptyMap() else d.goldCal[d.city].orEmpty() - code
        d.copy(goldCal = if (m.isEmpty()) d.goldCal - d.city else d.goldCal + (d.city to m))
    }

    /* ---------- hatırlatmalar ---------- */

    fun saveReminder(r: Reminder) = update { d ->
        d.copy(reminders = if (d.reminders.any { it.id == r.id }) d.reminders.map { if (it.id == r.id) r else it } else d.reminders + r)
    }

    fun deleteReminder(id: String) = undoable { d -> d.copy(reminders = d.reminders.filterNot { it.id == id }) }

    fun reopenReminder(id: String) = update { d ->
        d.copy(reminders = d.reminders.map { if (it.id == id) it.copy(done = false, doneAt = null) else it })
    }

    /**
     * Ödendi / tahsil edildi. book=true ise harcama (veya alacakta gelir) olarak da kaydeder.
     * Tekrarlayan faturada son tarih sonraki döneme kayar; borç/alacak kalan sıfırlanınca kapanır.
     * @return (başarılı mı, kullanıcıya mesaj)
     */
    fun payReminder(id: String, amount: Double, date: LocalDate, book: Boolean): Pair<Boolean, String> {
        val r = _data.value.reminders.firstOrNull { it.id == id } ?: return false to "Hatırlatma bulunamadı"
        val k = Rem.kind(r.kind)
        val ds = date.toString()
        val tl = toTRY(r, amount)
        if (book && tl == null) return false to "Kur bilgisi yok: önce Kurlar ekranından güncelle"

        var updated = r.copy(payments = r.payments + Payment(ds, amount, r.due))
        val msg = when {
            r.isMoney && Rem.remaining(updated) <= 0.0001 -> {
                updated = updated.copy(done = true, doneAt = ds)
                if (r.kind == "debt") "Borç kapandı 🎉" else "Alacak tahsil edildi 🎉"
            }
            r.isMoney -> "Kaydedildi. Kalan: ${qty(Rem.remaining(updated), r.asset)}"
            r.repeat != "none" && r.due != null -> {
                updated = updated.copy(due = Rem.nextDue(r))
                "Ödendi ✓ Sonraki: ${Fmt.dayLabel(updated.due!!)}"
            }
            else -> {
                updated = updated.copy(done = true, doneAt = ds)
                "Tamamlandı ✓"
            }
        }
        val label = r.title + if (r.person.isNotBlank() && !r.title.contains(r.person)) " (${r.person})" else ""
        undoable { d ->
            var nd = d.copy(reminders = d.reminders.map { if (it.id == id) updated else it })
            if (book && tl != null && tl > 0) {
                val v = Math.round(tl * 100) / 100.0
                nd = if (r.kind == "receivable") nd.copy(incomes = nd.incomes + Income(newId(), ds, v, label))
                else nd.copy(expenses = nd.expenses + Expense(newId(), ds, v, r.cat ?: k.cat ?: "diger", label))
            }
            nd
        }
        return true to msg + if (book) " · bütçeye eklendi" else ""
    }
}
