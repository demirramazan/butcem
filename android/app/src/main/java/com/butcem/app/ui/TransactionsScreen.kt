package com.butcem.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcem.app.data.CATEGORIES
import com.butcem.app.data.Expense
import com.butcem.app.data.Fmt
import com.butcem.app.data.Income
import com.butcem.app.data.MonthStats
import com.butcem.app.data.Tx
import com.butcem.app.data.category
import java.time.YearMonth

@Composable
fun TransactionsScreen(st: MonthStats, month: YearMonth, onMonth: (YearMonth) -> Unit, onEdit: (Tx) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") } // "" = tümü, "inc" = gelirler, yoksa kategori id

    val items = remember(st, query, filter) {
        val base: List<Tx> = when (filter) {
            "" -> buildList { addAll(st.expenses); addAll(st.incomes) }
            "inc" -> st.incomes
            else -> st.expenses.filter { it.cat == filter }
        }
        val q = query.trim().lowercase(Fmt.TR)
        base.withIndex()
            .filter { (_, t) ->
                q.isEmpty() || when (t) {
                    is Expense -> "${t.note} ${category(t.cat).name} ${t.receipt?.merchant.orEmpty()} " + t.receipt?.items.orEmpty().joinToString(" ") { it.name }
                    is Income -> "${t.name} gelir"
                }.lowercase(Fmt.TR).contains(q)
            }
            .sortedWith(compareByDescending<IndexedValue<Tx>> { it.value.date }.thenByDescending { it.index })
            .map { it.value }
    }
    val groups = items.groupBy { it.date }
    val net = items.sumOf { if (it is Income) it.amount else -it.amount }

    ScreenColumn {
        item { MonthNav(month, onMonth) }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("🔍  Ara (not, kategori…)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = filter == "", onClick = { filter = "" }, label = { Text("Tümü") }) }
                item { FilterChip(selected = filter == "inc", onClick = { filter = "inc" }, label = { Text("💵 Gelirler") }) }
                items(CATEGORIES, key = { it.id }) { c ->
                    FilterChip(selected = filter == c.id, onClick = { filter = c.id }, label = { Text("${c.emoji} ${c.name}") })
                }
            }
        }
        if (items.isEmpty()) {
            item { SectionCard { Muted("Bu ay için gösterilecek işlem yok.", Modifier.padding(vertical = 12.dp)) } }
        } else {
            item { Muted("${items.size} işlem · Net ${Fmt.money(net)}", Modifier.padding(horizontal = 4.dp)) }
            // Fiş detaylarında aranan ürün: "peynir" -> kaç tane, toplam ne kadar
            val qn = query.trim().lowercase(Fmt.TR)
            val hits = if (qn.isEmpty()) emptyList() else items.filterIsInstance<Expense>()
                .flatMap { e -> e.receipt?.items.orEmpty().filter { it.amount > 0 && it.name.lowercase(Fmt.TR).contains(qn) } }
            if (hits.isNotEmpty()) item {
                TipCard(Level.Info) {
                    Text(rich("🧾 Fişlerde \"${query.trim()}\": ", "${hits.size} ürün", " · toplam ", Fmt.money(hits.sumOf { it.amount })))
                }
            }
            groups.forEach { (date, txs) ->
                item(key = date) {
                    val dayExp = txs.filterIsInstance<Expense>().sumOf { it.amount }
                    SectionCard {
                        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                            Text(
                                Fmt.dayLabel(date).replaceFirstChar { it.titlecase(Fmt.TR) },
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                            )
                            if (dayExp > 0) Text("-${Fmt.money(dayExp)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                        txs.forEach { TxRow(it) { onEdit(it) } }
                    }
                }
            }
        }
    }
}
