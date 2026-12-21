@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.butcem.app.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.butcem.app.data.Card as CreditCard
import com.butcem.app.data.BudgetData

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcem.app.data.CATEGORIES
import com.butcem.app.data.Expense
import com.butcem.app.data.Fmt
import com.butcem.app.data.Income
import com.butcem.app.data.Tx
import com.butcem.app.data.category
import java.time.YearMonth

/** Telefonda tam genişlik, tablette ortalanmış en fazla 720dp genişliğinde kaydırılabilir sütun. */
@Composable
fun ScreenColumn(content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun SectionCard(
    title: String? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    action?.invoke()
                }
            }
            content()
        }
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
}

@Composable
fun ProgressBar(fraction: Float, color: Color, track: Color, height: Dp = 8.dp) {
    Box(
        Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(track)
    ) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight()
                .clip(RoundedCornerShape(50)).background(color)
        )
    }
}

@Composable
fun MonthNav(month: YearMonth, onMonth: (YearMonth) -> Unit) {
    val now = YearMonth.now()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { onMonth(month.minusMonths(1)) }) { Text("‹", fontSize = 24.sp) }
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onMonth(now) }.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(Fmt.monthName(month), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (month != now) Text("↺ bu aya dön", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
        }
        FilledTonalIconButton(onClick = { onMonth(month.plusMonths(1)) }) { Text("›", fontSize = 24.sp) }
    }
}

enum class Level { Good, Warn, Bad, Info }

@Composable
fun TipCard(level: Level, content: @Composable ColumnScope.() -> Unit) {
    val c = when (level) { Level.Good -> GoodGreen; Level.Warn -> WarnAmber; Level.Bad -> BadRed; Level.Info -> MaterialTheme.colorScheme.primary }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(c))
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), content = content)
    }
}

/** Tek indisli parçaları kalın yazar: rich("Kalan ", "500 ₺", " oldu") */
fun rich(vararg parts: String): AnnotatedString = buildAnnotatedString {
    parts.forEachIndexed { i, p ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(p) } else append(p)
    }
}

/** Kredi kartları: işlem satırında kart adını göstermek için (App.kt sağlar) */
val LocalCards = staticCompositionLocalOf<List<CreditCard>> { emptyList() }

/** Tüm veri: karta bağlı hatırlatmalarda ekstre tutarı için (App.kt sağlar) */
val LocalData = staticCompositionLocalOf { BudgetData() }

@Composable
fun TxRow(t: Tx, onClick: () -> Unit) {
    val cards = LocalCards.current
    val cat = (t as? Expense)?.let { category(it.cat) }
    val tint = cat?.color ?: GoodGreen
    val title = when (t) { is Expense -> t.note.ifBlank { cat!!.name }; is Income -> t.name }
    val sub = buildString {
        append(cat?.name ?: "Gelir")
        if (t.recurId != null) append(" · 🔁 sabit")
        if ((t as? Expense)?.receipt != null) append(" · 🧾 fiş")
        (t as? Expense)?.card?.let { id -> cards.firstOrNull { it.id == id }?.let { append(" · 💳 ").append(it.name) } }
        (t as? Expense)?.inst?.let { append(" · ${it.no}/${it.of} taksit") }
        append(" · ").append(Fmt.dayLabel(t.date))
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Text(cat?.emoji ?: "💵", fontSize = 20.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            (if (t is Income) "+" else "-") + Fmt.money(t.amount),
            fontWeight = FontWeight.Bold,
            color = if (t is Income) GoodGreen else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Tutarı ekranda binlik noktalı gösterir (45000 -> 45.000) ama alanın ham değeri noktasız kalır.
 * İmleç konumu nokta eklenmiş metne göre doğru eşlenir.
 */
object AmountTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val out = Fmt.groupAmount(text.text)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                var seen = 0
                var i = 0
                while (i < out.length && seen < offset) {
                    if (out[i] != '.') seen++
                    i++
                }
                return i
            }

            override fun transformedToOriginal(offset: Int): Int =
                out.take(offset.coerceIn(0, out.length)).count { it != '.' }
        }
        return TransformedText(AnnotatedString(out), mapping)
    }
}

/** Tutar alanı: her değişiklikte değeri bildirir (anında kaydedilir). */
@Composable
fun AmountField(value: Double, placeholder: String, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (Double) -> Unit) {
    var text by remember { mutableStateOf(Fmt.amountText(value)) }
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = Fmt.cleanAmountInput(t); onChange(Fmt.parseAmount(text)) },
        modifier = modifier,
        visualTransformation = AmountTransformation,
        placeholder = { Text(placeholder, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End) },
        suffix = { Text("₺") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun KindToggle(income: Boolean, onChange: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(selected = !income, onClick = { onChange(false) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
            Text("− Gider")
        }
        SegmentedButton(selected = income, onClick = { onChange(true) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
            Text("+ Gelir")
        }
    }
}

/** Açılır seçim kutusu: üstte küçük etiket, altta seçili değer */
@Composable
fun <T> Picker(label: String, options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    options.firstOrNull { it.first == selected }?.second ?: "",
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text("▾", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (v, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(v); open = false })
            }
        }
    }
}

@Composable
fun CategoryChips(selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CATEGORIES.forEach { c ->
            FilterChip(selected = c.id == selected, onClick = { onSelect(c.id) }, label = { Text("${c.emoji} ${c.name}") })
        }
    }
}
