package com.butcem.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcem.app.BudgetViewModel
import com.butcem.app.data.BudgetData
import com.butcem.app.data.CATEGORIES
import com.butcem.app.data.Fmt
import com.butcem.app.data.MonthStats
import com.butcem.app.data.Recurring
import com.butcem.app.data.category
import java.time.YearMonth

@Composable
fun BudgetScreen(data: BudgetData, st: MonthStats, month: YearMonth, vm: BudgetViewModel, onRecurring: (Recurring?) -> Unit) {
    val totalLimit = data.limits.values.sum()
    ScreenColumn {
        item {
            SectionCard("🎯 Aylık tasarruf hedefi") {
                Muted("Her ay kenara koymak istediğin tutar. Günlük harcama önerisi bu tutar ayrıldıktan sonra hesaplanır.")
                Spacer(Modifier.height(10.dp))
                AmountField(data.goal, "Örn. 3000") { vm.setGoal(it) }
            }
        }
        item {
            var confirmFrom by remember { mutableStateOf(false) }
            SectionCard("↪️ Ay sonu devri") {
                Muted("Ay sonunda kalan para (artı ya da eksi) sonraki aya devreder ve \"Bu ay kalan\"a eklenir. Eksi kaldıysa sonraki ayın bütçesinden düşülür.")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { vm.setCarryOff(!data.carryOff) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Kalan bütçeyi sonraki aya aktar", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Switch(checked = !data.carryOff, onCheckedChange = { vm.setCarryOff(!it) })
                }
                if (!data.carryOff) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text("${Fmt.monthName(month)} ayına devreden", modifier = Modifier.weight(1f))
                        Text(Fmt.money(st.carry), fontWeight = FontWeight.Bold, color = if (st.carry < 0) BadRed else MaterialTheme.colorScheme.onSurface)
                    }
                    Muted(
                        if (data.carryFrom.isNotBlank()) "Devir ${Fmt.monthName(YearMonth.parse(data.carryFrom))} ayından itibaren hesaplanıyor."
                        else "Devir tüm geçmiş aylardan hesaplanıyor."
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { confirmFrom = true }, contentPadding = PaddingValues(0.dp)) { Text("Devri ${Fmt.monthName(month)} ayından başlat") }
                        if (data.carryFrom.isNotBlank()) TextButton(onClick = { vm.setCarryFrom("") }) { Text("Tüm geçmişi say") }
                    }
                }
            }
            if (confirmFrom) AlertDialog(
                onDismissRequest = { confirmFrom = false },
                title = { Text("Devir bu aydan başlatılsın mı?") },
                text = { Text("${Fmt.monthName(month)} öncesindeki ayların kalanı artık devretmez. Kayıtların silinmez.") },
                confirmButton = { TextButton(onClick = { vm.setCarryFrom(month.toString()); confirmFrom = false }) { Text("Başlat") } },
                dismissButton = { TextButton(onClick = { confirmFrom = false }) { Text("Vazgeç") } },
            )
        }
        item {
            SectionCard("🔁 Sabit gelir ve giderler", action = { TextButton(onClick = { onRecurring(null) }) { Text("+ Ekle") } }) {
                Muted("Maaş, kira, faturalar, abonelikler… Her ay otomatik olarak eklenir.")
                Spacer(Modifier.height(6.dp))
                if (data.recurring.isEmpty()) {
                    Muted("Henüz sabit işlem yok. Örneğin maaşını ve kiranı ekle.", Modifier.padding(vertical = 12.dp))
                } else {
                    data.recurring.forEach { r -> RecurringRow(r) { onRecurring(r) } }
                    val inc = data.recurring.filter { it.isIncome }.sumOf { it.amount }
                    val exp = data.recurring.filterNot { it.isIncome }.sumOf { it.amount }
                    Spacer(Modifier.height(6.dp))
                    Muted("Aylık sabit gelir ${Fmt.money(inc)} · sabit gider ${Fmt.money(exp)}")
                }
            }
        }
        item {
            SectionCard("📦 Kategori limitleri") {
                Muted("Her kategori için aylık en fazla ne kadar harcamak istediğini yaz. %80'e gelince ve aşınca uyarılırsın. Boş bırakırsan limit uygulanmaz.")
                Spacer(Modifier.height(6.dp))
                CATEGORIES.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${c.emoji} ${c.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Muted("${Fmt.monthName(month)}: ${Fmt.money(st.byCat[c.id] ?: 0.0)}")
                        }
                        Spacer(Modifier.width(8.dp))
                        AmountField(data.limits[c.id] ?: 0.0, "—", Modifier.width(132.dp)) { vm.setLimit(c.id, it) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val warn = st.income > 0 && totalLimit + data.goal > st.income
                Text(
                    rich(
                        "Toplam limit: ", Fmt.money(totalLimit),
                        if (st.income > 0) " · Bu ayın geliri: " else "", if (st.income > 0) Fmt.money(st.income) else "",
                        if (warn) " ⚠️ Limitler ve hedef gelirini aşıyor" else "",
                    ),
                    fontSize = 13.sp,
                    color = if (warn) WarnAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RecurringRow(r: Recurring, onClick: () -> Unit) {
    val c = if (r.isIncome) null else category(r.cat)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background((c?.color ?: GoodGreen).copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Text(c?.emoji ?: "💵", fontSize = 19.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(r.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Muted("Her ayın ${r.day}. günü · ${c?.name ?: "Gelir"}")
        }
        Text(
            (if (r.isIncome) "+" else "-") + Fmt.money(r.amount),
            fontWeight = FontWeight.Bold,
            color = if (r.isIncome) GoodGreen else MaterialTheme.colorScheme.onSurface,
        )
    }
}
