@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.butcem.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcem.app.data.ASSETS
import com.butcem.app.data.BudgetData
import com.butcem.app.data.CATEGORIES
import com.butcem.app.data.Fmt
import com.butcem.app.data.Rates
import com.butcem.app.data.Rem
import com.butcem.app.data.RemStatus
import com.butcem.app.data.Reminder
import com.butcem.app.data.asset
import com.butcem.app.data.newId
import com.butcem.app.data.Card as CreditCard
import com.butcem.app.data.Cards
import com.butcem.app.data.Statement
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.DropdownMenuItem
import com.butcem.app.data.reminderLeft
import com.butcem.app.data.reminderStatement
import com.butcem.app.data.qty
import com.butcem.app.notify.Notifier
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt

/** TL toplamı: borç satış, alacak alış kuruyla. second=true ise kuru olmayan varlık var */
fun sumTL(list: List<Reminder>, rates: Rates?, sell: Boolean, d: BudgetData? = null): Pair<Double, Boolean> {
    var total = 0.0
    var missing = false
    list.forEach { r ->
        val left = d?.let { reminderLeft(it, r) } ?: Rem.remaining(r)
        val v = if (r.asset == "TRY") left else rates?.toTRY(left, r.asset, sell)
        if (v == null) missing = true else total += v
    }
    return total to missing
}

private fun tlOf(r: Reminder, rates: Rates?, amount: Double = Rem.remaining(r)) =
    if (r.asset == "TRY") amount else rates?.toTRY(amount, r.asset, sell = r.kind != "receivable")

@Composable
fun RemRow(r: Reminder, rates: Rates?, today: LocalDate, onClick: () -> Unit, onPay: () -> Unit) {
    val k = Rem.kind(r.kind)
    val st = Rem.status(r, today)
    val stmt = reminderStatement(LocalData.current, r)
    val rem = stmt?.amount ?: Rem.remaining(r)
    val tl = if (r.asset != "TRY") tlOf(r, rates) else null
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val stripe = when (st) {
        RemStatus.OVERDUE -> BadRed
        RemStatus.TODAY -> WarnAmber
        RemStatus.SOON -> Color(0xFFEAB308)
        RemStatus.DONE -> GoodGreen
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
    }
    val subColor = when (st) { RemStatus.OVERDUE -> BadRed; RemStatus.TODAY -> WarnAmber; else -> muted }
    val person = r.person.takeIf { it.isNotBlank() && !r.title.contains(it) }
    val sub = listOfNotNull(person, Rem.dueLabel(r, today), Rem.repeatLabel(r).ifBlank { null }).joinToString(" · ")
    val wide = LocalConfiguration.current.screenWidthDp >= 420

    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).alpha(if (st == RemStatus.DONE) 0.6f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(vertical = 10.dp).width(4.dp).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(stripe))
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) { Text(k.emoji, fontSize = 18.sp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(r.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    sub, color = subColor, fontSize = 12.sp, lineHeight = 15.sp,
                    fontWeight = if (st == RemStatus.OVERDUE || st == RemStatus.TODAY) FontWeight.SemiBold else FontWeight.Normal,
                )
                val pct = if (r.isMoney && r.amount > 0) (Rem.paid(r) / r.amount).coerceIn(0.0, 1.0) else 0.0
                if (pct > 0 && !r.done) {
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(140.dp)) { ProgressBar(pct.toFloat(), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surfaceContainerHighest, 6.dp) }
                    Text("%${(pct * 100).roundToInt()} ödendi", fontSize = 11.sp, color = muted)
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (r.amount > 0 || stmt != null) Text(qty(rem, r.asset), fontWeight = FontWeight.Bold)
                if (tl != null) Text("≈ ${Fmt.money(tl)}", fontSize = 11.sp, color = muted)
            }
        }
        if (!r.done) {
            FilledTonalButton(
                onClick = onPay,
                contentPadding = PaddingValues(horizontal = 12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = GoodGreen.copy(alpha = 0.14f), contentColor = GoodGreen),
            ) { Text(if (wide) "✓ ${k.pay}" else "✓", fontWeight = FontWeight.Bold, fontSize = if (wide) 13.sp else 16.sp) }
        }
    }
}

/** Özet ekranındaki "Yaklaşan ödemeler" kartı */
@Composable
fun UpcomingCard(
    reminders: List<Reminder>, rates: Rates?, today: LocalDate,
    onEdit: (Reminder) -> Unit, onPay: (Reminder) -> Unit, onTab: (Tab) -> Unit,
) {
    val open = reminders.filter { !it.done }
    val urgent = open.filter { Rem.status(it, today) in setOf(RemStatus.OVERDUE, RemStatus.TODAY, RemStatus.SOON) }
        .sortedBy { it.due ?: "9999" }.take(4)
    val d = LocalData.current
    val debt = sumTL(open.filter { it.kind == "debt" }, rates, true, d).first
    val rec = sumTL(open.filter { it.kind == "receivable" }, rates, false, d).first
    if (urgent.isEmpty() && debt == 0.0 && rec == 0.0) return
    SectionCard("🔔 Yaklaşan ödemeler", action = { TextButton(onClick = { onTab(Tab.Hatirlat) }) { Text("Tümü") } }) {
        if (urgent.isEmpty()) Muted("Önümüzdeki 7 günde ödeme yok 👍")
        else urgent.forEach { r -> RemRow(r, rates, today, { onEdit(r) }, { onPay(r) }) }
        if (debt > 0 || rec > 0) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                if (debt > 0) AssistChip(onClick = { onTab(Tab.Kurlar) }, label = { Text("🔴 Borçlarım ${Fmt.money(debt)}") })
                if (rec > 0) AssistChip(onClick = { onTab(Tab.Kurlar) }, label = { Text("🟢 Alacaklarım ${Fmt.money(rec)}") })
            }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, sub: String, modifier: Modifier, bad: Boolean = false, onClick: () -> Unit) {
    Card(
        onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (bad) BadRed else MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun RemindersScreen(
    data: BudgetData, rates: Rates?, today: LocalDate,
    onNew: (kind: String, title: String) -> Unit, onEdit: (Reminder) -> Unit, onPay: (Reminder) -> Unit,
    onCard: (CreditCard?) -> Unit = {},
) {
    var filter by rememberSaveable { mutableStateOf("all") }
    val ctx = LocalContext.current
    var canNotify by remember { mutableStateOf(Notifier.canNotify(ctx)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }
    val all = data.reminders
    val open = all.filter { !it.done }

    ScreenColumn {
        if (!canNotify && Build.VERSION.SDK_INT >= 33 && open.isNotEmpty()) item {
            TipCard(Level.Warn) {
                Text(rich("Ödemeleri zamanında hatırlatabilmem için ", "bildirim izni", " vermelisin."))
                TextButton(onClick = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) }, contentPadding = PaddingValues(0.dp)) {
                    Text("🔔 Bildirimlere izin ver")
                }
            }
        }

        if (all.isEmpty() && data.cards.isEmpty()) {
            item {
                SectionCard("🔔 Hatırlatmalar") {
                    Muted("Faturalarını, kredi kartı son ödeme tarihlerini, borç ve alacaklarını ekle. Zamanı gelince her sabah bildirim gönderirim. Borç ve alacaklar TL, döviz veya altın olabilir.")
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Rem.TEMPLATES.take(8).forEach { (k, t) ->
                            AssistChip(onClick = { onNew(k, t) }, label = { Text("${Rem.kind(k).emoji} $t") })
                        }
                        AssistChip(onClick = { onNew("debt", "") }, label = { Text("🔴 Borç ekle") })
                        AssistChip(onClick = { onNew("receivable", "") }, label = { Text("🟢 Alacak ekle") })
                        AssistChip(onClick = { onCard(null) }, label = { Text("💳 Kredi kartı ekle") })
                    }
                }
            }
            return@ScreenColumn
        }

        val monthKey = today.toString().substring(0, 7)
        val monthPays = open.filter { !it.isMoney && it.due != null && it.due.substring(0, 7) <= monthKey }
        val overdue = open.count { Rem.status(it, today) == RemStatus.OVERDUE }
        val (debt, debtMissing) = sumTL(open.filter { it.kind == "debt" }, rates, true, data)
        val (rec, recMissing) = sumTL(open.filter { it.kind == "receivable" }, rates, false, data)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("📆 Bu ay ödenecek", Fmt.money(sumTL(monthPays, rates, true, data).first), "${monthPays.size} ödeme", Modifier.weight(1f)) { filter = "pay" }
                    Tile("⚠️ Gecikmiş", "$overdue", if (overdue > 0) "hemen bak" else "yok 👍", Modifier.weight(1f), bad = overdue > 0) { filter = "all" }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("🔴 Borçlarım", Fmt.money(debt), if (debtMissing) "kur bekleniyor" else "TL karşılığı", Modifier.weight(1f)) { filter = "debt" }
                    Tile("🟢 Alacaklarım", Fmt.money(rec), if (recMissing) "kur bekleniyor" else "TL karşılığı", Modifier.weight(1f)) { filter = "receivable" }
                }
            }
        }
        item { CardsSection(data, today, onCard) }
        item {
            val filters = listOf("all" to "Tümü", "pay" to "Ödemeler", "debt" to "Borçlarım", "receivable" to "Alacaklarım", "done" to "Biten")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                filters.forEach { (v, n) -> item { FilterChip(selected = filter == v, onClick = { filter = v }, label = { Text(n) }) } }
            }
        }

        var list = if (filter == "done") all.filter { it.done } else open
        list = when (filter) {
            "pay" -> list.filter { !it.isMoney }
            "debt", "receivable" -> list.filter { it.kind == filter }
            else -> list
        }
        if (list.isEmpty()) {
            item { SectionCard { Muted("Bu listede kayıt yok.", Modifier.padding(vertical = 10.dp)) } }
        } else if (filter == "done") {
            item {
                SectionCard("Tamamlananlar") {
                    list.sortedByDescending { it.doneAt ?: "" }.forEach { r -> RemRow(r, rates, today, { onEdit(r) }, { onPay(r) }) }
                }
            }
        } else {
            listOf(
                RemStatus.OVERDUE to "⚠️ Gecikmiş", RemStatus.TODAY to "⏰ Bugün", RemStatus.SOON to "📌 Bu hafta",
                RemStatus.LATER to "🗓️ Daha sonra", RemStatus.OPEN to "📝 Tarihsiz",
            ).forEach { (st, label) ->
                val items = list.filter { Rem.status(it, today) == st }.sortedBy { it.due ?: "9999" }
                if (items.isNotEmpty()) item(key = st.name) {
                    SectionCard("$label  ·  ${items.size}") {
                        items.forEach { r -> RemRow(r, rates, today, { onEdit(r) }, { onPay(r) }) }
                    }
                }
            }
        }
    }
}

/* ---------------- formlar ---------------- */

@Composable
private fun DateField(label: String, date: LocalDate?, modifier: Modifier = Modifier, onPick: (LocalDate) -> Unit) {
    var show by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }, modifier = modifier, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(date?.let { "📅  " + Fmt.shortDate(it) } ?: "📅  Tarih seç", color = MaterialTheme.colorScheme.onSurface)
        }
    }
    if (show) {
        val st = rememberDatePickerState(initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    show = false
                }) { Text("Tamam") }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text("Vazgeç") } },
        ) { DatePicker(state = st) }
    }
}

@Composable
private fun KindSelector(selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Rem.KINDS.forEach { k ->
            val on = k.id == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable { onSelect(k.id) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(k.emoji, fontSize = 20.sp)
                Text(k.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 13.sp)
            }
        }
    }
}

@Composable
fun ReminderSheet(
    initial: Reminder?, presetKind: String, presetTitle: String, rates: Rates?,
    onDismiss: () -> Unit, onSave: (Reminder) -> Unit, onDelete: (() -> Unit)?, onReopen: (() -> Unit)?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var kind by remember { mutableStateOf(initial?.kind ?: presetKind) }
    var title by remember { mutableStateOf(initial?.title ?: presetTitle) }
    var person by remember { mutableStateOf(initial?.person ?: "") }
    var amount by remember { mutableStateOf(initial?.let { Fmt.amountText(it.amount) } ?: "") }
    var code by remember { mutableStateOf(initial?.asset ?: "TRY") }
    var due by remember { mutableStateOf(initial?.let { Rem.dueDate(it) }) }
    var repeat by remember { mutableStateOf(initial?.repeat ?: Rem.defaultRepeat(presetKind, presetTitle)) }
    var before by remember { mutableStateOf(initial?.before ?: 3) }
    var cat by remember { mutableStateOf(initial?.cat ?: Rem.defaultCat(presetKind, presetTitle)) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val isMoney = kind == "debt" || kind == "receivable"

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (initial == null) "Yeni hatırlatma" else "Hatırlatmayı düzenle", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            KindSelector(kind) { k ->
                kind = k
                if (initial == null) { repeat = Rem.defaultRepeat(k, title); cat = Rem.defaultCat(k, title) }
            }
            Muted(Rem.kind(kind).hint)
            if (initial == null) {
                val tpl = Rem.TEMPLATES.filter { it.first == kind }
                if (tpl.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tpl.forEach { (_, t) ->
                        FilterChip(selected = title == t, onClick = { title = t; repeat = Rem.defaultRepeat(kind, t); cat = Rem.defaultCat(kind, t) },
                            label = { Text(t, fontSize = 12.sp) })
                    }
                }
            }
            OutlinedTextField(title, { title = it.take(50); error = null }, Modifier.fillMaxWidth(), label = { Text("Başlık") },
                placeholder = { Text("ör. Elektrik faturası") }, singleLine = true, shape = RoundedCornerShape(12.dp))
            if (isMoney) {
                OutlinedTextField(person, { person = it.take(40) }, Modifier.fillMaxWidth(),
                    label = { Text(if (kind == "debt") "Kime borçlusun?" else "Kimden alacaklısın?") }, singleLine = true, shape = RoundedCornerShape(12.dp))
            }
            OutlinedTextField(
                amount, { amount = Fmt.cleanAmountInput(it); error = null }, Modifier.fillMaxWidth(),
                label = { Text(if (isMoney) "Tutar" else "Tutar (bilmiyorsan boş bırak)") },
                suffix = { Text(asset(code).short) }, visualTransformation = AmountTransformation, singleLine = true,
                textStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(12.dp),
            )
            Picker("Birim", ASSETS.map { it.code to it.name }, code, Modifier.fillMaxWidth()) { code = it }
            val a = Fmt.parseAmount(amount)
            if (code != "TRY" && a > 0) {
                val tl = rates?.toTRY(a, code, sell = kind != "receivable")
                Muted(if (tl == null) "Kur bilgisi yok – Kurlar ekranından güncelle." else "≈ ${Fmt.money(tl)} (${if (kind == "receivable") "alış" else "satış"} kuruyla)")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DateField(if (isMoney) "Son tarih (isteğe bağlı)" else "Son ödeme tarihi", due, Modifier.weight(1f)) { due = it; error = null }
                if (due != null && isMoney) TextButton(onClick = { due = null }) { Text("Temizle") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Picker("Tekrar", Rem.REPEATS, repeat, Modifier.weight(1f)) { repeat = it }
                Picker("Hatırlat", Rem.BEFORE, before, Modifier.weight(1f)) { before = it }
            }
            if (kind != "receivable") {
                Picker("Ödeyince kategori", CATEGORIES.map { it.id to "${it.emoji} ${it.name}" }, cat, Modifier.fillMaxWidth()) { cat = it }
            }
            OutlinedTextField(note, { note = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Not (abone no, IBAN…)") },
                singleLine = true, shape = RoundedCornerShape(12.dp))
            if (initial != null && initial.payments.isNotEmpty()) {
                Text("Ödeme geçmişi", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                initial.payments.asReversed().forEach { p ->
                    Row(Modifier.fillMaxWidth()) {
                        Muted(Fmt.dayLabel(p.date), Modifier.weight(1f))
                        Text(qty(p.amount, initial.asset), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            error?.let { Text(it, color = BadRed, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) OutlinedButton(onClick = { confirmDelete = true }, colors = ButtonDefaults.outlinedButtonColors(contentColor = BadRed)) { Text("Sil") }
                if (onReopen != null && initial?.done == true) OutlinedButton(onClick = onReopen) { Text("Yeniden aç") }
                Button(onClick = {
                    val t = title.trim().ifBlank {
                        if (isMoney) (if (kind == "debt") "Borç" else "Alacak") + (person.trim().takeIf { it.isNotBlank() }?.let { " – $it" } ?: "") else ""
                    }
                    when {
                        t.isBlank() -> error = "Lütfen bir başlık yaz"
                        isMoney && a <= 0 -> error = "Borç/alacak için tutar gerekli"
                        !isMoney && due == null -> error = "Lütfen son ödeme tarihini seç"
                        else -> {
                            val base = initial ?: Reminder(id = newId(), kind = kind, title = t, created = LocalDate.now().toString())
                            var r = base.copy(
                                kind = kind, title = t, person = if (isMoney) person.trim() else "", amount = a, asset = code,
                                due = due?.toString(), repeat = if (due != null) repeat else "none", anchor = due?.dayOfMonth,
                                before = before, cat = if (kind == "receivable") null else cat, note = note.trim(),
                            )
                            if (r.isMoney && r.done && Rem.remaining(r) > 0) r = r.copy(done = false, doneAt = null)
                            onSave(r)
                        }
                    }
                }, modifier = Modifier.weight(1f)) { Text("Kaydet", fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hatırlatma silinsin mi?") },
            text = { Text("Bütçeye eklenmiş ödemeler silinmez.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Sil", color = BadRed) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } },
        )
    }
}

/** "Ödendi / Öde / Tahsil et" formu */
@Composable
fun PaySheet(
    r: Reminder, rates: Rates?, today: LocalDate,
    onDismiss: () -> Unit, onPay: (amount: Double, date: LocalDate, book: Boolean) -> Unit,
    /** Karta bağlı hatırlatmada ödenecek ekstre */
    stmt: Statement? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val k = Rem.kind(r.kind)
    var amount by remember { mutableStateOf(Fmt.amountText(stmt?.amount ?: Rem.remaining(r))) }
    var date by remember { mutableStateOf(today) }
    // Kartla yapılan harcamalar zaten bütçede: kart ödemesini tekrar harcama yazmak iki kez saydırır
    var book by remember { mutableStateOf(!r.isMoney && stmt == null) }
    var error by remember { mutableStateOf<String?>(null) }
    val bookLabel = when (r.kind) {
        "receivable" -> "Gelir olarak kaydet"
        "debt" -> "Harcama olarak kaydet"
        else -> "Harcamalara ekle (${com.butcem.app.data.category(r.cat).name})"
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("${k.emoji} ${r.title}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Muted(listOfNotNull(r.person.ifBlank { null }, Rem.dueLabel(r, today)).joinToString(" · "))
            if (r.isMoney) Text(rich("Kalan: ", qty(Rem.remaining(r), r.asset)))
            stmt?.let { s ->
                TipCard(Level.Info) {
                    Text(rich("💳 Ekstre (${Fmt.shortDay(s.start)} – ${Fmt.shortDay(s.end)}): ", Fmt.money(s.amount)))
                    Muted("Bu kartla girdiğin harcamalardan hesaplandı. Bankanın ekstresi farklıysa tutarı düzelt. Kartla yaptığın harcamalar zaten bütçende olduğu için ödemeyi ayrıca harcama yazma (iki kez sayılır).")
                }
            }
            OutlinedTextField(
                amount, { amount = Fmt.cleanAmountInput(it); error = null }, Modifier.fillMaxWidth(),
                label = { Text(if (r.kind == "receivable") "Alınan" else "Ödenen") }, suffix = { Text(asset(r.asset).short) },
                visualTransformation = AmountTransformation, singleLine = true, isError = error != null,
                textStyle = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(12.dp),
            )
            val a = Fmt.parseAmount(amount)
            if (r.asset != "TRY") {
                val tl = tlOf(r, rates, a)
                Muted(if (tl == null) "Kur bilgisi yok: TL karşılığı hesaplanamıyor." else "≈ ${Fmt.money(tl)}")
            }
            DateField("Tarih", date, Modifier.fillMaxWidth()) { date = it }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { book = !book }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = book, onCheckedChange = { book = it })
                Text(bookLabel, fontWeight = FontWeight.SemiBold)
            }
            if (!r.isMoney && r.repeat != "none" && r.due != null) {
                Muted("Kaydedince sonraki son tarih: ${Rem.nextDue(r)?.let { Fmt.dayLabel(it) }}")
            }
            error?.let { Text(it, color = BadRed, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
            Button(onClick = {
                when {
                    r.isMoney && a <= 0 -> error = "Lütfen tutar yaz"
                    book && a <= 0 -> error = "Harcamalara eklemek için tutar yaz (ya da işareti kaldır)"
                    else -> onPay(a, date, book)
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("✓ ${k.pay}", fontWeight = FontWeight.Bold) }
        }
    }
}

/* ---------------- kredi kartları ---------------- */

/** Hatırlat ekranındaki "Kartlarım": kesilmiş ekstre, devam eden dönem, sonraki dönemlere kalan taksitler */
@Composable
private fun CardsSection(data: BudgetData, today: LocalDate, onCard: (CreditCard?) -> Unit) {
    if (data.cards.isEmpty()) {
        SectionCard {
            TextButton(onClick = { onCard(null) }, contentPadding = PaddingValues(0.dp)) { Text("💳 Kredi kartını ekle", fontWeight = FontWeight.SemiBold) }
            Muted("Kesim ve son ödeme gününe göre ekstreni ve taksitlerini hesaplarım.")
        }
        return
    }
    SectionCard("💳 Kartlarım", action = { TextButton(onClick = { onCard(null) }) { Text("+ Kart") } }) {
        data.cards.forEachIndexed { i, c ->
            val s = remember(data.expenses, c, today) { Cards.status(c, data.expenses, today) }
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onCard(c) }.padding(vertical = 6.dp, horizontal = 2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("💳 ${c.name}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Muted("kesim ${c.cut} · son ödeme ${c.due}")
                }
                if (!s.last.due.isBefore(today)) {
                    CardLine("Ekstre", "${Fmt.shortDay(s.last.start)} – ${Fmt.shortDay(s.last.end)}", s.last.amount)
                    Muted("Son ödeme: ${Fmt.dayLabel(s.last.due.toString())}")
                }
                CardLine("Bu dönem", "${Fmt.shortDay(s.current.start)} – ${Fmt.shortDay(s.current.end)}", s.current.amount)
                Muted("Kesim ${Fmt.dayLabel(s.current.end.toString())} · son ödeme ${Fmt.dayLabel(s.current.due.toString())}")
                if (s.future > 0) CardLine("Sonraki dönemlere taksit", "${s.futureCount} alışveriş", s.future)
            }
        }
        Muted("Ekstre, bu kartla girdiğin harcamalardan hesaplanır: harcama eklerken ödeme olarak kartı seç.", Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun CardLine(label: String, sub: String, amount: Double) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text("  $sub", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(Fmt.money(amount), fontWeight = FontWeight.Bold)
    }
}

/** Kredi kartı ekleme / düzenleme */
@Composable
fun CardSheet(
    initial: CreditCard?, hasReminder: Boolean,
    onDismiss: () -> Unit, onSave: (name: String, cut: Int, due: Int, remind: Boolean) -> Unit, onDelete: (() -> Unit)?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var cut by remember { mutableStateOf(initial?.cut ?: 10) }
    var due by remember { mutableStateOf(initial?.due ?: 20) }
    var remind by remember { mutableStateOf(initial == null || hasReminder) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (initial == null) "Kredi kartı ekle" else "Kartı düzenle", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                name, { name = it.take(30); error = null }, Modifier.fillMaxWidth(),
                label = { Text("Kart adı (ör. Bonus, World, Axess)") }, singleLine = true, isError = error != null,
                supportingText = error?.let { e -> { Text(e) } }, shape = RoundedCornerShape(12.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DayPicker("Hesap kesim günü", cut, Modifier.weight(1f)) { cut = it }
                DayPicker("Son ödeme günü", due, Modifier.weight(1f)) { due = it }
            }
            Muted("İkisi de ekstrede yazar. Son ödeme günü genelde kesimden 10 gün sonradır; kesimden önceki bir gün seçersen sonraki ay sayılır.")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { remind = !remind }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = remind, onCheckedChange = { remind = it })
                Text("Son ödeme gününden önce hatırlat (ekstre tutarıyla)", fontWeight = FontWeight.SemiBold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onDelete != null) {
                    OutlinedButton(onClick = { confirmDelete = true }, colors = ButtonDefaults.outlinedButtonColors(contentColor = BadRed)) { Text("Sil") }
                }
                Button(onClick = {
                    if (name.isBlank()) error = "Kartına bir ad ver (ör. Bonus)" else onSave(name.trim(), cut, due, remind)
                }, modifier = Modifier.weight(1f)) { Text("Kaydet", fontWeight = FontWeight.Bold) }
            }
        }
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Kart silinsin mi?") },
            text = { Text("Harcamaların silinmez, sadece kart bilgisi ve son ödeme hatırlatması kalkar.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Sil", color = BadRed) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } },
        )
    }
}

@Composable
private fun DayPicker(label: String, value: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value = value.toString(), onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) }, shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (1..31).forEach { n -> DropdownMenuItem(text = { Text("$n") }, onClick = { onChange(n); open = false }) }
        }
    }
}
