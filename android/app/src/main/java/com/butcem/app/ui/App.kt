package com.butcem.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcem.app.BudgetViewModel
import com.butcem.app.data.Income
import com.butcem.app.data.Expense
import androidx.compose.runtime.CompositionLocalProvider
import com.butcem.app.data.Recurring
import com.butcem.app.data.Reminder
import com.butcem.app.data.Tx
import com.butcem.app.data.computeStats
import kotlinx.coroutines.launch

/** Alt menü sekmeleri. Ayarlar menüde değil, sağ üstteki ⚙️ ile açılır. */
enum class Tab(val label: String, val emoji: String, val inNav: Boolean = true) {
    Ozet("Özet", "📊"),
    Islemler("İşlemler", "🧾"),
    Hatirlat("Hatırlat", "🔔"),
    Kurlar("Kurlar", "💱"),
    Butce("Bütçe", "🎯"),
    Ayarlar("Ayarlar", "⚙️", inNav = false),
}

private sealed interface Editing {
    data class NewTx(val income: Boolean, val scan: Boolean = false) : Editing
    data class EditTx(val tx: Tx) : Editing
    data class Rec(val rec: Recurring?) : Editing
    data class Rem(val rem: Reminder?, val kind: String = "bill", val title: String = "") : Editing
    data class Pay(val rem: Reminder) : Editing
    data class CardEdit(val card: com.butcem.app.data.Card?) : Editing
}

@Composable
fun ButcemApp(vm: BudgetViewModel, openTab: String? = null, onTabOpened: () -> Unit = {}) {
    val data by vm.data.collectAsState()
    val month by vm.month.collectAsState()
    val today by vm.today.collectAsState()
    val rawRates by vm.rates.collectAsState()
    val ratesUi by vm.ratesUi.collectAsState()
    // Seçili ilin kuyumcu ayarı uygulanmış kurlar: tüm ekranlar ve TL karşılıkları bunu kullanır
    val rates = remember(rawRates, data.goldCal, data.city) { rawRates?.calibrated(data.goldCal[data.city].orEmpty()) }
    val st = remember(data, month, today) { computeStats(data, month, today) }

    var tab by rememberSaveable { mutableStateOf(Tab.Ozet) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val msg: (String) -> Unit = { m ->
        scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(m) }
    }
    // Silme gibi işlemlerden sonra: mesajın yanında birkaç saniye "Geri al" butonu
    val undoMsg: (String) -> Unit = { m ->
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            if (snack.showSnackbar(m, actionLabel = "Geri al", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                msg(if (vm.undo()) "Geri alındı ↩️" else "Arada başka bir değişiklik yapıldığı için geri alınamadı")
            }
        }
    }

    // Bildirime dokunarak açıldıysa ilgili sekmeye git ("hatirlat", "kurlar"…)
    LaunchedEffect(openTab) {
        Tab.entries.firstOrNull { it.name.equals(openTab, ignoreCase = true) }?.let { tab = it; onTabOpened() }
    }
    // Kurlar ekranında ya da döviz/altın borç-alacak varsa kurları güncel tut (en fazla saatte bir)
    val needsRates = tab == Tab.Kurlar || data.reminders.any { !it.done && it.asset != "TRY" }
    LaunchedEffect(tab, needsRates) { if (needsRates) vm.refreshRates() }

    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val showAdd = tab == Tab.Ozet || tab == Tab.Islemler || tab == Tab.Hatirlat
    val showScan = tab == Tab.Ozet || tab == Tab.Islemler
    val onAdd = { editing = if (tab == Tab.Hatirlat) Editing.Rem(null) else Editing.NewTx(false) }
    val onScan = { editing = Editing.NewTx(false, scan = true) }
    val navTabs = Tab.entries.filter { it.inNav }

    // Kart adları her ekranda (işlem satırları) gerekli
    CompositionLocalProvider(LocalCards provides data.cards, LocalData provides data) {
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (wide) {
            NavigationRail(
                modifier = Modifier.fillMaxHeight(),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                header = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showAdd) AddButton(onAdd)
                        if (showScan) ScanButton(onScan)
                    }
                },
            ) {
                navTabs.forEach { t ->
                    NavigationRailItem(selected = tab == t, onClick = { tab = t }, icon = { Text(t.emoji, fontSize = 20.sp) }, label = { Text(t.label) })
                }
            }
        }
        Scaffold(
            modifier = Modifier.weight(1f),
            topBar = {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 10.dp, top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (tab == Tab.Ayarlar) "⚙️ Ayarlar" else "💰 Bütçem", fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    FilledTonalIconButton(
                        onClick = { tab = if (tab == Tab.Ayarlar) Tab.Ozet else Tab.Ayarlar },
                        colors = if (tab == Tab.Ayarlar) IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        else IconButtonDefaults.filledTonalIconButtonColors(),
                    ) { Text(if (tab == Tab.Ayarlar) "✕" else "⚙️", fontSize = 18.sp) }
                }
            },
            bottomBar = {
                if (!wide) NavigationBar {
                    navTabs.forEach { t ->
                        NavigationBarItem(selected = tab == t, onClick = { tab = t }, icon = { Text(t.emoji, fontSize = 20.sp) }, label = { Text(t.label, maxLines = 1) })
                    }
                }
            },
            floatingActionButton = {
                if (!wide && showAdd) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (showScan) ScanButton(onScan)
                    AddButton(onAdd)
                }
            },
            snackbarHost = { SnackbarHost(snack) },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (tab) {
                    Tab.Ozet -> SummaryScreen(
                        data, st, month, vm::setMonth,
                        onEdit = { editing = Editing.EditTx(it) },
                        onAddIncome = { editing = Editing.NewTx(true) },
                        onTab = { tab = it },
                        rates = rates, today = today,
                        onEditRem = { editing = Editing.Rem(it) },
                        onPayRem = { editing = Editing.Pay(it) },
                    )
                    Tab.Islemler -> TransactionsScreen(st, month, vm::setMonth) { editing = Editing.EditTx(it) }
                    Tab.Hatirlat -> RemindersScreen(
                        data, rates, today,
                        onNew = { k, t -> editing = Editing.Rem(null, k, t) },
                        onEdit = { editing = Editing.Rem(it) },
                        onPay = { editing = Editing.Pay(it) },
                        onCard = { editing = Editing.CardEdit(it) },
                    )
                    Tab.Kurlar -> RatesScreen(
                        data, rates, ratesUi,
                        onRefresh = { vm.refreshRates(force = true, onDone = msg) },
                        onNewRem = { k -> editing = Editing.Rem(null, k) },
                        onCity = vm::setCity,
                        onSaveCal = vm::saveGoldCal,
                        onClearCal = vm::clearGoldCal,
                        msg = msg,
                    )
                    Tab.Butce -> BudgetScreen(data, st, month, vm) { editing = Editing.Rec(it) }
                    Tab.Ayarlar -> SettingsScreen(data, vm, msg, undoMsg)
                }
            }
        }
    }

    when (val e = editing) {
        is Editing.NewTx -> TxSheet(
            initial = null, startAsIncome = e.income, defaultDate = vm.defaultDate(),
            onDismiss = { editing = null },
            onSave = { inc, a, c, d, n, rc, card, k -> msg(vm.saveTx(null, inc, a, c, d, n, rc, card, k)); editing = null },
            onDelete = null,
            autoScan = e.scan,
            cards = data.cards,
        )
        is Editing.EditTx -> TxSheet(
            initial = e.tx, startAsIncome = e.tx is Income, defaultDate = vm.defaultDate(),
            onDismiss = { editing = null },
            onSave = { inc, a, c, d, n, rc, card, k -> msg(vm.saveTx(e.tx, inc, a, c, d, n, rc, card, k)); editing = null },
            onDelete = { all ->
                vm.deleteTx(e.tx.id, all); editing = null
                undoMsg(if (all) "Tüm taksitler silindi" else if ((e.tx as? Expense)?.inst != null) "Taksit silindi" else "Silindi")
            },
            cards = data.cards,
            instRange = (e.tx as? Expense)?.inst?.let { i ->
                data.expenses.filter { it.inst?.id == i.id }.map { it.date }.sorted().let { d -> if (d.isEmpty()) null else d.first() to d.last() }
            },
        )
        is Editing.Rec -> RecurringSheet(
            initial = e.rec,
            onDismiss = { editing = null },
            onSave = { inc, name, a, c, day ->
                val isNew = vm.saveRecurring(e.rec, inc, name, a, c, day)
                editing = null
                msg(if (isNew) "Eklendi. Bu aydan itibaren her ay otomatik eklenecek." else "Güncellendi. Değişiklik sonraki aylara uygulanır.")
            },
            onDelete = e.rec?.let { r -> { vm.deleteRecurring(r.id); editing = null; undoMsg("Sabit işlem silindi (geçmiş kayıtlar duruyor)") } },
        )
        is Editing.Rem -> ReminderSheet(
            initial = e.rem, presetKind = e.kind, presetTitle = e.title, rates = rates,
            onDismiss = { editing = null },
            onSave = { r ->
                vm.saveReminder(r); editing = null
                if (tab != Tab.Kurlar && tab != Tab.Ozet) tab = Tab.Hatirlat
                msg(if (e.rem == null) "Hatırlatma eklendi 🔔" else "Güncellendi")
            },
            onDelete = e.rem?.let { r -> { vm.deleteReminder(r.id); editing = null; undoMsg("Hatırlatma silindi") } },
            onReopen = e.rem?.let { r -> { vm.reopenReminder(r.id); editing = null; msg("Yeniden açıldı") } },
        )
        is Editing.CardEdit -> CardSheet(
            initial = e.card, hasReminder = e.card != null && data.reminders.any { it.cardId == e.card.id },
            onDismiss = { editing = null },
            onSave = { name, cut, due, remind ->
                vm.saveCard(e.card, name, cut, due, remind); editing = null
                msg(if (e.card == null) "Kart eklendi 💳 Harcama eklerken ödeme olarak seçebilirsin" else "Kart güncellendi")
            },
            onDelete = e.card?.let { c -> { vm.deleteCard(c.id); editing = null; undoMsg("Kart silindi (harcamalar duruyor)") } },
        )
        is Editing.Pay -> PaySheet(
            r = e.rem, rates = rates, today = today,
            stmt = com.butcem.app.data.reminderStatement(data, e.rem),
            onDismiss = { editing = null },
            onPay = { a, d, book ->
                val (ok, m) = vm.payReminder(e.rem.id, a, d, book)
                if (ok) { editing = null; undoMsg(m) } else msg(m)
            },
        )
        null -> Unit
    }
    }
}

/** Fişi doğrudan kamerayla okutup yeni gider formunu doldurur. */
@Composable
private fun ScanButton(onClick: () -> Unit) {
    SmallFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(14.dp),
    ) { Text("📷", fontSize = 20.sp) }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    FloatingActionButton(
        onClick = onClick,
        containerColor = Indigo,
        contentColor = Color.White,
        shape = RoundedCornerShape(20.dp),
    ) { Text("+", fontSize = 30.sp) }
}
