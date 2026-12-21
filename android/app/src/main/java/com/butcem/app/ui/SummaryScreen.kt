package com.butcem.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcem.app.data.BudgetData
import com.butcem.app.data.CATEGORIES
import com.butcem.app.data.Category
import com.butcem.app.data.Fmt
import com.butcem.app.data.MonthStats
import com.butcem.app.data.Tx
import java.time.YearMonth
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun SummaryScreen(
    data: BudgetData,
    st: MonthStats,
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    onEdit: (Tx) -> Unit,
    onAddIncome: () -> Unit,
    onTab: (Tab) -> Unit,
    rates: com.butcem.app.data.Rates? = null,
    today: java.time.LocalDate = java.time.LocalDate.now(),
    onEditRem: (com.butcem.app.data.Reminder) -> Unit = {},
    onPayRem: (com.butcem.app.data.Reminder) -> Unit = {},
) {
    val cats = CATEGORIES
        .filter { (st.byCat[it.id] ?: 0.0) > 0 || (data.limits[it.id] ?: 0.0) > 0 }
        .sortedByDescending { st.byCat[it.id] ?: 0.0 }
    val nearLimit = CATEGORIES.filter { c ->
        val l = data.limits[c.id] ?: 0.0
        l > 0 && (st.byCat[c.id] ?: 0.0) >= l * 0.8
    }
    val recent = buildList<Tx> { addAll(st.expenses); addAll(st.incomes) }
        .withIndex().sortedWith(compareByDescending<IndexedValue<Tx>> { it.value.date }.thenByDescending { it.index })
        .map { it.value }.take(5)

    ScreenColumn {
        item { MonthNav(month, onMonth) }
        item { HeroCard(st) }

        // ---- Yaklaşan ödemeler, borç/alacak ----
        if (data.reminders.any { !it.done }) item {
            UpcomingCard(data.reminders, rates, today, onEditRem, onPayRem, onTab)
        }

        // ---- Akıllı öneriler ----
        if (st.income == 0.0) item {
            TipCard(if (st.carry > 0) Level.Info else Level.Warn) {
                Text(
                    if (st.carry > 0) rich("Geçen aydan ", Fmt.money(st.carry), " devretti. Bu ayın gelirini (maaş vb.) girmeyi unutma.")
                    else rich("Bu ay için henüz gelir girmedin.")
                )
                TextButton(onClick = onAddIncome, contentPadding = PaddingValues(0.dp)) { Text("Gelir ekle →") }
            }
        }
        if (st.daysLeft > 0 && st.pool > 0) item {
            if (st.available > 0) {
                TipCard(Level.Good) {
                    Text(Fmt.money(st.available / st.daysLeft), color = GoodGreen, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(rich("Ay sonuna kadar ", "günlük", " harcayabileceğin tutar"))
                    Muted("${st.daysLeft} gün kaldı" + (if (st.carry != 0.0) " · devreden dahil" else "") +
                        if (data.goal > 0) " · ${Fmt.money(data.goal)} tasarruf hedefi ayrıldı" else "")
                }
            } else {
                TipCard(Level.Bad) {
                    Text(
                        if (data.goal > 0 && st.remaining > 0)
                            rich("Tasarruf hedefine ulaşmak için bu ay artık harcama yapmaman gerekiyor. Hedefin ", Fmt.money(-st.available), " gerisindesin.")
                        else rich(if (st.carry != 0.0) "Bütçeni (gelir + devreden) " else "Gelirini ", Fmt.money(st.spent - st.pool), " aştın. Harcamaları kısmayı düşünmelisin.")
                    )
                }
            }
        }
        val projected = st.projected
        if (projected != null && st.pool > 0) item {
            val plan = st.pool - data.goal
            TipCard(if (projected > plan) Level.Warn else Level.Good) {
                Text(
                    if (projected > plan)
                        rich("Bu hızla gidersen ay sonunda toplam ", Fmt.money(projected), " harcamış olacaksın, bu da planından ", Fmt.money(projected - plan), " fazla.")
                    else rich("Bu hızla gidersen ay sonunda toplam ", Fmt.money(projected), " harcamış olacaksın. Planın içindesin 👍")
                )
            }
        }
        // ---- Gelecek aylara kalan taksitler ----
        if (st.isCurrent) {
            val end = month.atEndOfMonth().toString()
            val later = data.expenses.filter { it.inst != null && it.date > end }
            if (later.isNotEmpty()) item {
                val nextMonth = month.plusMonths(1)
                val next = later.filter { it.date.startsWith(nextMonth.toString()) }.sumOf { it.amount }
                TipCard(Level.Info) {
                    Text(rich("📅 Gelecek aylara kalan taksit: ", Fmt.money(later.sumOf { it.amount })))
                    if (next > 0) Muted("${Fmt.monthName(nextMonth)}: ${Fmt.money(next)}")
                }
            }
        }
        nearLimit.forEach { c ->
            item(key = "limit-${c.id}") {
                val s = st.byCat[c.id] ?: 0.0
                val l = data.limits[c.id] ?: 0.0
                TipCard(if (s > l) Level.Bad else Level.Warn) {
                    Text(
                        if (s > l) rich("${c.emoji} ", c.name, ": limitin ", Fmt.money(s - l), " aşıldı (${Fmt.money(s)} / ${Fmt.money(l)})")
                        else rich("${c.emoji} ", c.name, ": limitin %${(s / l * 100).roundToInt()}'ine ulaştın (${Fmt.money(s)} / ${Fmt.money(l)})")
                    )
                }
            }
        }

        // ---- Grafikler ----
        if (st.spent > 0) item { DonutCard(st) }
        if (cats.isNotEmpty()) item {
            SectionCard("Kategoriler", action = { TextButton(onClick = { onTab(Tab.Butce) }) { Text("Limitleri düzenle") } }) {
                cats.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CategoryRow(c, st.byCat[c.id] ?: 0.0, data.limits[c.id] ?: 0.0)
                }
            }
        }
        if (st.spent > 0) item { DailyBarsCard(st) }

        // ---- Son işlemler ----
        item {
            SectionCard(
                "Son işlemler",
                action = if (recent.isNotEmpty()) ({ TextButton(onClick = { onTab(Tab.Islemler) }) { Text("Tümü") } }) else null,
            ) {
                if (recent.isEmpty()) {
                    Muted("Henüz işlem yok. Sağ alttaki + ile ilk harcamanı ekle.", Modifier.padding(vertical = 12.dp))
                } else recent.forEach { TxRow(it) { onEdit(it) } }
            }
        }
    }
}

@Composable
private fun HeroCard(st: MonthStats) {
    val rem = st.remaining
    val brush = if (rem < 0) Brush.linearGradient(listOf(Color(0xFFDC2626), Color(0xFF9F1239)))
    else Brush.linearGradient(listOf(Indigo, Violet))
    val big = Fmt.money(rem)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(brush).padding(20.dp)) {
        Text(if (rem < 0) "Bütçe aşıldı" else "Bu ay kalan", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        Text(
            big, color = Color.White, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            fontSize = if (big.length > 14) 28.sp else 36.sp,
        )
        if (st.carry != 0.0) {
            Text(
                rich("↪️ Geçen aydan devreden ", (if (st.carry > 0) "+" else "") + Fmt.money(st.carry)),
                color = Color.White, fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        ProgressBar((st.usedPercent / 100).toFloat(), Color.White, Color.White.copy(alpha = 0.25f), 10.dp)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroStat("Gelir", Fmt.money(st.income), Modifier.weight(1f))
            HeroStat("Harcanan", Fmt.money(st.spent), Modifier.weight(1f))
            HeroStat("Kullanım", "%${st.usedPercent.roundToInt()}", Modifier.weight(0.7f))
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun CategoryRow(c: Category, spent: Double, limit: Double) {
    Column(Modifier.padding(vertical = 9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${c.emoji} ${c.name}", modifier = Modifier.weight(1f))
            Text(Fmt.money(spent), fontWeight = FontWeight.Bold)
            if (limit > 0) Muted(" / ${Fmt.money(limit)}")
        }
        if (limit > 0) {
            val p = spent / limit
            val color = when { p >= 1 -> BadRed; p >= 0.8 -> WarnAmber; else -> c.color }
            Spacer(Modifier.height(6.dp))
            ProgressBar(p.toFloat(), color, MaterialTheme.colorScheme.surfaceContainerHighest, 7.dp)
            Spacer(Modifier.height(3.dp))
            Muted(if (spent <= limit) "${Fmt.money(limit - spent)} kaldı" else "${Fmt.money(spent - limit)} fazla")
        }
    }
}

@Composable
private fun DonutCard(st: MonthStats) {
    val entries = CATEGORIES.mapNotNull { c -> st.byCat[c.id]?.takeIf { it > 0 }?.let { c to it } }
        .sortedByDescending { it.second }
    SectionCard("Harcama dağılımı") {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 340.dp
            if (narrow) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Donut(st, entries)
                    Spacer(Modifier.height(14.dp))
                    Legend(st, entries)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Donut(st, entries)
                    Spacer(Modifier.width(18.dp))
                    Box(Modifier.weight(1f)) { Legend(st, entries) }
                }
            }
        }
    }
}

@Composable
private fun Donut(st: MonthStats, entries: List<Pair<Category, Double>>) {
    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(150.dp)) {
            val stroke = 22.dp.toPx()
            val d = size.minDimension - stroke
            var start = -90f
            entries.forEach { (c, v) ->
                val sweep = (v / st.spent * 360).toFloat()
                drawArc(
                    color = c.color, startAngle = start, sweepAngle = sweep, useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2), size = Size(d, d), style = Stroke(stroke),
                )
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Muted("Toplam")
            Text(Fmt.money(st.spent), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun Legend(st: MonthStats, entries: List<Pair<Category, Double>>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        entries.forEach { (c, v) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c.color))
                Spacer(Modifier.width(8.dp))
                Text("${c.emoji} ${c.name}", fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("%${(v / st.spent * 100).roundToInt()}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DailyBarsCard(st: MonthStats) {
    val barColor = MaterialTheme.colorScheme.primary
    val maxV = max(st.daily.maxOrNull() ?: 0.0, 1.0)
    val avg = st.spent / (if (st.isCurrent) st.today else st.daysInMonth)
    SectionCard("Günlük harcamalar") {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val n = st.daysInMonth
            val w = size.width / n
            val h = size.height
            st.daily.forEachIndexed { i, v ->
                if (v > 0) {
                    val bh = max(2f, (v / maxV * h).toFloat())
                    val today = st.isCurrent && i + 1 == st.today
                    drawRoundRect(
                        color = if (today) Violet else barColor.copy(alpha = 0.55f),
                        topLeft = Offset(i * w + w * 0.15f, h - bh),
                        size = Size(w * 0.7f, bh),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                }
            }
            val ay = h - (avg / maxV * h).toFloat().coerceAtMost(h)
            drawLine(
                WarnAmber, Offset(0f, ay), Offset(size.width, ay), strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Muted("1"); Muted("${(st.daysInMonth + 1) / 2}"); Muted("${st.daysInMonth}")
        }
        Spacer(Modifier.height(6.dp))
        Muted("Kesikli çizgi: günlük ortalama ${Fmt.money(avg)} · En yüksek gün ${Fmt.money(maxV)}")
    }
}
