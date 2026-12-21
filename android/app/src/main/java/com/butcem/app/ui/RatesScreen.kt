@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.butcem.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.butcem.app.RatesUi
import com.butcem.app.data.ASSETS
import com.butcem.app.data.BudgetData
import com.butcem.app.data.CityLocator
import com.butcem.app.data.Fmt
import com.butcem.app.data.GoldCalc
import com.butcem.app.data.Iller
import com.butcem.app.data.Quote
import com.butcem.app.data.Rates
import com.butcem.app.data.Rem
import com.butcem.app.data.asset
import com.butcem.app.data.qty
import kotlinx.coroutines.launch
import java.text.NumberFormat
import kotlin.math.abs

private val rate2 = NumberFormat.getNumberInstance(Fmt.TR).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }
private val rate4 = NumberFormat.getNumberInstance(Fmt.TR).apply { minimumFractionDigits = 2; maximumFractionDigits = 4 }
private fun rateText(v: Double) = (if (v < 100) rate4 else rate2).format(v) + " ₺"
private val CalYellow = Color(0xFFEAB308)

private const val ZERGER_ANDROID = "https://play.google.com/store/search?q=Zerger%20App&c=apps"

/** Kuyumcu ayarı yapılabilen altınlar */
private val CAL_CODES = listOf("CEYREK", "YARIM", "TAM", "CUMHURIYET", "GA", "G22", "GUMUS")

@Composable
fun RatesScreen(
    data: BudgetData, rates: Rates?, ui: RatesUi,
    onRefresh: () -> Unit, onNewRem: (String) -> Unit,
    onCity: (String) -> Unit,
    onSaveCal: (code: String, buy: Double?, sell: Double?) -> String?,
    onClearCal: (code: String?) -> Unit,
    msg: (String) -> Unit,
) {
    var showCity by remember { mutableStateOf(false) }
    var cityThenCal by remember { mutableStateOf(false) }
    var calCode by remember { mutableStateOf<String?>(null) }
    val uri = LocalUriHandler.current
    val city = data.city
    val hasCal = data.goldCal[city].orEmpty().isNotEmpty()
    fun openCal(code: String) { if (city.isBlank()) { cityThenCal = true; showCity = true } else calCode = code }

    ScreenColumn {
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (rates == null) "Kurlar yükleniyor…" else "Döviz: ${rates.fxSource ?: "—"} · ${rates.fxDate ?: ""}",
                            fontWeight = FontWeight.Bold,
                        )
                        val sub = listOfNotNull(rates?.goldDate?.let { "Altın: Kapalıçarşı (Truncgil) · ${it.take(16)}" }, ui.message).joinToString(" · ")
                        if (sub.isNotBlank()) Muted(sub)
                    }
                    if (ui.loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    else FilledTonalIconButton(onClick = onRefresh) { Text("🔄", fontSize = 18.sp) }
                }
                Spacer(Modifier.height(6.dp))
                AssistChip(
                    onClick = { cityThenCal = false; showCity = true },
                    label = { Text("📍 " + if (city.isBlank()) "İlini seç" else "$city · " + if (hasCal) "🏪 kuyumcu ayarlı" else "ayar yok") },
                    trailingIcon = { Text("değiştir", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp) },
                )
            }
        }
        if (rates == null) {
            item { SectionCard { Muted("İnternetten kurlar alınıyor…", Modifier.padding(vertical = 10.dp)) } }
            return@ScreenColumn
        }
        val golds = listOf(
            "GA" to "Gram altın", "CEYREK" to "Çeyrek", "YARIM" to "Yarım", "TAM" to "Tam", "CUMHURIYET" to "Cumhuriyet",
            "G22" to "22 ayar (gr)", "HAS" to "Has altın (gr)", "GUMUS" to "Gümüş (gr)",
        )
        item {
            SectionCard("🥇 Altın", action = { TextButton(onClick = { openCal("CEYREK") }) { Text("🏪 Kuyumcuma göre") } }) {
                val list = golds.mapNotNull { (c, n) -> rates.gold[c]?.let { Tile(c, n, it, rates.market(c), c in rates.calibratedCodes) } }
                if (list.isEmpty()) Muted("Altın fiyatı alınamadı.")
                else QuoteGrid(list) { code -> if (code in CAL_CODES) openCal(code) }
                Spacer(Modifier.height(10.dp))
                if (hasCal) {
                    Muted("🏪 ${Iller.locKi(city)} kuyumcu ayarlı: sarı çerçeveli altınlarda büyük yazan fiyat kuyumcunun tahmini fiyatıdır, altında piyasa fiyatı yazar. Borç/alacak hesapları da bu fiyatla yapılır.")
                    TextButton(onClick = { onClearCal(null); msg("$city kuyumcu ayarı silindi") }, contentPadding = PaddingValues(0.dp)) {
                        Text("Bu ilin ayarını sıfırla", color = BadRed)
                    }
                } else {
                    Muted(
                        "Buradaki fiyatlar İstanbul Kapalıçarşı serbest piyasa fiyatıdır; internetteki \"il il altın fiyatı\" sayfaları da aynı fiyatı gösterir. " +
                            "Kuyumcular bunun üzerine kendi işçilik ve kârlarını ekler, bu yüzden fiyat ile ve kuyumcuya göre biraz değişir. " +
                            if (city.isBlank()) "Önce ilini seç, sonra kuyumcunun fiyatını bir kez gir."
                            else "${Iller.locKi(city)} kuyumcunun fiyatına en yakın sonucu görmek için 🏪 Kuyumcuma göre'ye dokunup fiyatı bir kez gir."
                    )
                }
                Spacer(Modifier.height(4.dp))
                Muted("İl ve ilçedeki üye kuyumcuların güncel fiyatlarını İstanbul Kuyumcular Odası'nın Zerger App uygulamasında görebilirsin.")
                TextButton(onClick = { runCatching { uri.openUri(ZERGER_ANDROID) } }, contentPadding = PaddingValues(0.dp)) { Text("Zerger App'i aç (Google Play)") }
            }
        }
        val main = listOf("USD", "EUR", "GBP", "CHF")
        item {
            var showAll by rememberSaveable { mutableStateOf(false) }
            SectionCard("💵 Döviz") {
                QuoteGrid(main.mapNotNull { c -> rates.fx[c]?.let { Tile(c, "${asset(c).short} ${it.name}", it, null, false) } }) {}
                val others = rates.fx.filterKeys { it !in main }.toSortedMap()
                if (others.isNotEmpty()) {
                    TextButton(onClick = { showAll = !showAll }, contentPadding = PaddingValues(0.dp)) {
                        Text(if (showAll) "Diğer kurları gizle" else "Diğer kurlar (${others.size})")
                    }
                    if (showAll) others.forEach { (k, q) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Text("$k · ${q.name}", fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(rateText(q.sell), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        item { ConverterCard(rates) }
        item { HoldingsCard(data, rates, onNewRem) }
        item {
            Muted("Döviz: TCMB gösterge kurları (döviz alış/satış). Altın: serbest piyasa fiyatları. Bilgi amaçlıdır, yatırım tavsiyesi değildir.",
                Modifier.fillMaxWidth().padding(horizontal = 4.dp))
        }
    }

    if (showCity) CitySheet(
        current = city, calibratedCities = data.goldCal.keys,
        onDismiss = { showCity = false },
        onPick = { name ->
            onCity(name); showCity = false
            msg("📍 $name seçildi" + if (data.goldCal[name].orEmpty().isNotEmpty()) " · kuyumcu ayarı var 🏪" else "")
            if (cityThenCal) { cityThenCal = false; calCode = "CEYREK" }
        },
        msg = msg,
    )
    calCode?.let { code ->
        if (rates != null) GoldCalSheet(
            city = city, startCode = code, rates = rates, saved = data.goldCal[city].orEmpty(),
            onDismiss = { calCode = null },
            onSave = { c, b, s ->
                val err = onSaveCal(c, b, s)
                if (err == null) { calCode = null; msg("$city kuyumcu ayarı kaydedildi 🏪") }
                err
            },
            onClear = { c -> onClearCal(c); calCode = null; msg("Kuyumcu ayarı silindi") },
        )
    }
}

private data class Tile(val code: String, val name: String, val q: Quote, val market: Quote?, val calibrated: Boolean)

@Composable
private fun QuoteGrid(items: List<Tile>, onClick: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = if (maxWidth >= 520.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t -> QuoteTile(t, Modifier.weight(1f)) { onClick(t.code) } }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun QuoteTile(t: Tile, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    var m = modifier.clip(shape)
        .background(if (t.calibrated) CalYellow.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHighest)
    if (t.calibrated) m = m.border(1.5.dp, CalYellow.copy(alpha = 0.6f), shape)
    Column(m.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(t.name + if (t.calibrated) " 🏪" else "", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(rateText(t.q.sell), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row {
            Text("Alış ${rateText(t.q.buy)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            t.q.change?.let { c ->
                Text(" ${if (c >= 0) "▲" else "▼"} %${"%.2f".format(abs(c)).replace('.', ',')}",
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (c >= 0) GoodGreen else BadRed)
            }
        }
        if (t.calibrated && t.market != null) {
            Text("Piyasa ${rateText(t.market.sell)} / ${rateText(t.market.buy)}", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** İl seçimi: listeden ya da konumdan. Konum cihazdan çıkmaz. */
@Composable
private fun CitySheet(current: String, calibratedCities: Set<String>, onDismiss: () -> Unit, onPick: (String) -> Unit, msg: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var locating by remember { mutableStateOf(false) }
    fun locate() {
        locating = true
        scope.launch {
            val name = runCatching { CityLocator.currentCity(ctx) }.getOrNull()
            locating = false
            if (name != null) onPick(name) else msg("Konum bulunamadı – konumun açık mı? Listeden de seçebilirsin.")
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) locate() else msg("Konum izni verilmedi – listeden seçebilirsin")
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("📍 İl seç", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Muted("Kuyumcu fiyatları ile göre biraz değişir. İlini seç; o ildeki kuyumcunun fiyatını bir kez girersen uygulama o ile özel farkı öğrenir. Her il için ayrı ayar tutulur.")
            FilledTonalButton(onClick = {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate()
                else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }, enabled = !locating, modifier = Modifier.fillMaxWidth()) {
                Text(if (locating) "📍 Konum alınıyor…" else "📍 Konumumdan bul")
            }
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("🔍 İl ara") }, singleLine = true, shape = RoundedCornerShape(12.dp))
            val n = q.trim().lowercase(Fmt.TR)
            val names = Iller.NAMES.filter { n.isEmpty() || it.lowercase(Fmt.TR).contains(n) }
            FlowRow(
                Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                names.forEach { name ->
                    FilterChip(selected = name == current, onClick = { onPick(name) },
                        label = { Text(name + if (name in calibratedCities) " 🏪" else "") })
                }
                if (names.isEmpty()) Muted("Bulunamadı")
            }
        }
    }
}

/** Kuyumcunun fiyatını girip ile özel farkı öğretme */
@Composable
private fun GoldCalSheet(
    city: String, startCode: String, rates: Rates, saved: Map<String, com.butcem.app.data.GoldCal>,
    onDismiss: () -> Unit, onSave: (code: String, buy: Double?, sell: Double?) -> String?, onClear: (String) -> Unit,
) {
    val options = CAL_CODES.filter { rates.market(it) != null }
    var code by remember { mutableStateOf(if (startCode in options) startCode else options.firstOrNull() ?: "CEYREK") }
    fun prefill(c: String, sell: Boolean): String {
        val m = rates.market(c) ?: return ""
        val o = saved[c]?.let { if (sell) it.sell else it.buy } ?: return ""
        return Math.round((if (sell) m.sell else m.buy) * (1 + o)).toString()
    }
    var sellText by remember { mutableStateOf(prefill(code, true)) }
    var buyText by remember { mutableStateOf(prefill(code, false)) }
    var error by remember { mutableStateOf<String?>(null) }
    val m = rates.market(code)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("🏪 $city kuyumcuna göre ayarla", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Muted("${Iller.locKi(city)} kuyumcunun bugün söylediği fiyatı yaz (ya da Zerger App'te yakındaki kuyumcunun fiyatına bak). Uygulama piyasa fiyatıyla arasındaki farkı yüzde olarak öğrenir; fiyatlar değiştikçe kuyumcunun fiyatını aynı oranla tahmin eder. Çeyreği girersen yarım, tam ve Cumhuriyet de; gram altını girersen 22 ayar da aynı oranla ayarlanır.")
            Picker("Altın", options.map { it to asset(it).name }, code, Modifier.fillMaxWidth()) {
                code = it; sellText = prefill(it, true); buyText = prefill(it, false); error = null
            }
            if (m != null) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    @Composable fun line(label: String, value: String) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    line("Piyasa satış (Kapalıçarşı)", rateText(m.sell))
                    line("Piyasa alış", rateText(m.buy))
                    GoldCalc.WEIGHT[code]?.let { line("Ağırlık", it) }
                    rates.pureValue(code)?.let { v -> line("İçindeki saf altın (işçiliksiz)", "${rate2.format(GoldCalc.PURE_GR[code])} gr ≈ ${Fmt.money(v)}") }
                    saved[code]?.date?.let { Muted("Kayıtlı ayar: ${Fmt.dayLabel(it)}") }
                }
            }
            @Composable fun priceField(label: String, value: String, onChange: (String) -> Unit) {
                OutlinedTextField(
                    value, { onChange(Fmt.cleanAmountInput(it)); error = null }, Modifier.fillMaxWidth(),
                    label = { Text(label) }, suffix = { Text("₺") }, visualTransformation = AmountTransformation, singleLine = true,
                    textStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(12.dp),
                )
            }
            priceField("Kuyumcu satıyor (sen alırsan)", sellText) { sellText = it }
            priceField("Kuyumcu alıyor (sen bozdurursan)", buyText) { buyText = it }
            val s = Fmt.parseAmount(sellText)
            val b = Fmt.parseAmount(buyText)
            if (m != null) {
                fun part(v: Double, mk: Double, label: String): String? {
                    if (v <= 0) return null
                    val p = (v / mk - 1) * 100
                    return "$label: piyasadan %${"%.1f".format(abs(p)).replace('.', ',')} ${if (p >= 0) "yüksek" else "düşük"}"
                }
                val diff = listOfNotNull(part(s, m.sell, "Satış"), part(b, m.buy, "Alış")).joinToString(" · ")
                if (diff.isNotBlank()) Muted(diff)
            }
            error?.let { Text(it, color = BadRed, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (saved.containsKey(code)) OutlinedButton(onClick = { onClear(code) }, colors = ButtonDefaults.outlinedButtonColors(contentColor = BadRed)) { Text("Ayarı sil") }
                Button(onClick = { error = onSave(code, b.takeIf { it > 0 }, s.takeIf { it > 0 }) }, modifier = Modifier.weight(1f)) {
                    Text("Kaydet", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ResultBox(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ConverterCard(rates: Rates) {
    var amount by rememberSaveable { mutableStateOf("100") }
    var code by rememberSaveable { mutableStateOf("USD") }
    var toTry by rememberSaveable { mutableStateOf(true) }
    SectionCard("🧮 Çevirici") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                amount, { amount = Fmt.cleanAmountInput(it) }, Modifier.weight(1f),
                suffix = { Text(if (toTry) asset(code).short else "₺") }, visualTransformation = AmountTransformation, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(12.dp),
            )
            FilledTonalIconButton(onClick = { toTry = !toTry }) { Text("⇄", fontSize = 18.sp) }
        }
        Spacer(Modifier.height(8.dp))
        Picker("Birim", ASSETS.filter { it.code != "TRY" }.map { it.code to it.name }, code, Modifier.fillMaxWidth()) { code = it }
        Spacer(Modifier.height(4.dp))
        Muted(if (toTry) "Döviz/altın → TL" else "TL → döviz/altın" + if (code in rates.calibratedCodes) " · 🏪 kuyumcu ayarlı" else "")
        Spacer(Modifier.height(8.dp))
        val a = Fmt.parseAmount(amount)
        val buy = rates.price(code, sell = false)
        val sell = rates.price(code, sell = true)
        if (buy == null || sell == null) Muted("Kur bilgisi yok.")
        else if (toTry) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ResultBox("Bozdurursan (alış)", Fmt.money(a * buy), Modifier.weight(1f))
            ResultBox("Satın alırsan (satış)", Fmt.money(a * sell), Modifier.weight(1f))
        } else ResultBox("${Fmt.money(a)} ile alınabilecek", qty(a / sell, code), Modifier.fillMaxWidth())
    }
}

/** Döviz/altın cinsinden borç ve alacakların güncel TL karşılığı */
@Composable
private fun HoldingsCard(data: BudgetData, rates: Rates, onNewRem: (String) -> Unit) {
    val open = data.reminders.filter { !it.done && it.isMoney }
    fun group(kind: String) = open.filter { it.kind == kind }.groupBy { it.asset }
        .mapValues { (_, rs) -> rs.sumOf { Rem.remaining(it) } }.filterValues { it > 0 }
    val debts = group("debt")
    val recs = group("receivable")
    if (debts.isEmpty() && recs.isEmpty()) {
        SectionCard("💼 Borç ve alacaklarım") {
            Muted("Dolar, euro veya altın cinsinden borç/alacak eklersen TL karşılığını burada güncel kurla görürsün.")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onNewRem("debt") }) { Text("🔴 Borç ekle") }
                OutlinedButton(onClick = { onNewRem("receivable") }) { Text("🟢 Alacak ekle") }
            }
        }
        return
    }
    SectionCard("💼 Borç ve alacaklarımın TL karşılığı") {
        @Composable
        fun block(title: String, m: Map<String, Double>, sell: Boolean): Double {
            if (m.isEmpty()) return 0.0
            var tot = 0.0
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
            m.forEach { (code, q) ->
                val tl = rates.toTRY(q, code, sell)
                if (tl != null) tot += tl
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(qty(q, code) + if (code in rates.calibratedCodes) " 🏪" else "", modifier = Modifier.weight(1f))
                    Text(tl?.let { Fmt.money(it) } ?: "—", fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text("Toplam", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(Fmt.money(tot), fontWeight = FontWeight.Bold)
            }
            return tot
        }
        val d = block("🔴 Borçlarım", debts, sell = true)
        val r = block("🟢 Alacaklarım", recs, sell = false)
        if (debts.isNotEmpty() && recs.isNotEmpty()) {
            HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.outlineVariant)
            val net = r - d
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text("Net durum", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(Fmt.money(net), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = if (net < 0) BadRed else GoodGreen)
            }
        }
        Muted("Borçlar satış, alacaklar alış kuruyla hesaplanır." + if (rates.calibratedCodes.isNotEmpty()) " 🏪 işaretli altınlar kuyumcu ayarlı fiyatla." else "")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onNewRem("debt") }) { Text("+ Borç") }
            OutlinedButton(onClick = { onNewRem("receivable") }) { Text("+ Alacak") }
        }
    }
}
