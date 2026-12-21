@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.butcem.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.butcem.app.ocr.ReceiptScanner
import com.butcem.app.ocr.GeminiClient
import com.butcem.app.data.Confidence
import com.butcem.app.data.ReceiptDetail
import com.butcem.app.data.Card
import com.butcem.app.data.Cards
import java.time.YearMonth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.butcem.app.data.Expense
import com.butcem.app.data.Fmt
import com.butcem.app.data.Income
import com.butcem.app.data.Recurring
import com.butcem.app.data.Tx
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Son seçilen kart: bir sonraki harcamada hazır gelsin (uygulama açık kaldıkça) */
private var lastCardChoice: String? = null

/** Gelir/gider ekleme ve düzenleme alt penceresi. */
@Composable
fun TxSheet(
    initial: Tx?,
    startAsIncome: Boolean,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (isIncome: Boolean, amount: Double, cat: String, date: LocalDate, note: String, receipt: ReceiptDetail?, card: String?, installments: Int) -> Unit,
    /** all=true: taksitli alışverişin bütün taksitleri */
    onDelete: ((all: Boolean) -> Unit)?,
    autoScan: Boolean = false,
    cards: List<Card> = emptyList(),
    /** Düzenlenen taksitin grubundaki ilk ve son taksit tarihi */
    instRange: Pair<String, String>? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var income by remember { mutableStateOf(initial?.let { it is Income } ?: startAsIncome) }
    /** Fiş detayı: okutulan fişin tüm ürünleri (düzenlenen harcamada kayıtlı olan) */
    var receipt by remember { mutableStateOf((initial as? Expense)?.receipt) }
    /** Toplamdan emin değilse diğer olası tutarlar */
    var alternatives by remember { mutableStateOf<List<Double>>(emptyList()) }
    var amount by remember { mutableStateOf(initial?.let { Fmt.amountText(it.amount) } ?: "") }
    var cat by remember { mutableStateOf((initial as? Expense)?.cat ?: "market") }
    var date by remember { mutableStateOf(initial?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() } ?: defaultDate) }
    var note by remember {
        mutableStateOf(when (initial) { is Expense -> initial.note; is Income -> initial.name; null -> "" })
    }
    var error by remember { mutableStateOf<String?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val inst = (initial as? Expense)?.inst
    var card by remember {
        mutableStateOf(if (initial != null) (initial as? Expense)?.card else lastCardChoice?.takeIf { c -> cards.any { it.id == c } })
    }
    var installments by remember { mutableStateOf(1) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // ---- Fiş okuma (kamera veya galeri -> ML Kit -> formu doldur) ----
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(false) }
    var scanInfo by remember { mutableStateOf<Pair<Boolean, String>?>(null) } // (başarılı mı, mesaj)
    var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var ocrRows by remember { mutableStateOf<List<String>>(emptyList()) }
    var showOcr by remember { mutableStateOf(false) }

    fun handleReceipt(uri: Uri, deleteAfter: Boolean) {
        scanning = true
        scanInfo = null
        scope.launch {
            // Önce yapay zekâ (anahtar girildiyse), olmazsa telefondaki okuyucu
            var aiErr: String? = null
            val result = if (GeminiClient.hasKey(ctx)) {
                scanInfo = true to "🤖 Yapay zekâ fişi okuyor…"
                runCatching { GeminiClient.read(ctx, uri) }.recoverCatching { e ->
                    aiErr = e.message ?: "bilinmeyen hata"
                    scanInfo = true to "Telefonda okunuyor…"
                    ReceiptScanner.scan(ctx, uri)
                }
            } else runCatching { ReceiptScanner.scan(ctx, uri) }
            if (deleteAfter) runCatching { ctx.contentResolver.delete(uri, null, null) }
            scanning = false
            result.onSuccess { r ->
                income = false
                r.total?.let { amount = Fmt.cleanAmountInput(Fmt.amountText(it)); error = null }
                r.date?.let { date = it }
                r.category?.let { cat = it }
                // Sadece alt kısmı çekilmiş fişte mağaza adı olmaz: önceki notu silme
                r.noteText().takeIf { it.isNotBlank() && (r.merchant != null || note.isBlank()) }?.let { note = it }
                ocrRows = r.rows
                r.detail().takeIf { it.items.isNotEmpty() || it.vat != null || it.pay != null }?.let { receipt = it }
                alternatives = if (r.confidence == Confidence.HIGH) emptyList() else r.alternatives
                scanInfo = when {
                    r.total == null -> false to "Toplam bulunamadı. Fişin TOPLAM yazan alt kısmını yakından tekrar çek ya da tutarı elle yaz."
                    r.confidence == Confidence.HIGH -> true to "✓ Toplam doğrulandı: fişin toplamı, ödeme ve ürünler birbirini tutuyor."
                    r.confidence == Confidence.MEDIUM -> true to "✓ Fiş okundu. Tutarı fişle bir kez karşılaştır."
                    else -> false to "⚠️ Toplamdan emin değilim, en olası tutarı yazdım. Fişe bakıp kontrol et."
                }.let { (ok, m) ->
                    when {
                        r.ai -> ok to "🤖 Yapay zekâ okudu · $m"
                        aiErr != null -> ok to "$m (Yapay zekâ kullanılamadı: $aiErr)"
                        else -> ok to m
                    }
                }
            }.onFailure {
                scanInfo = false to "Fiş okunamadı. Daha aydınlık ve düz bir fotoğraf dene."
            }
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = photoUri
        if (ok && u != null) handleReceipt(u, deleteAfter = true)
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) handleReceipt(u, deleteAfter = false)
    }

    fun startCamera() {
        runCatching {
            val dir = File(ctx.cacheDir, "receipts").apply { mkdirs() }
            val file = File(dir, "fis_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            photoUri = uri
            takePicture.launch(uri)
        }.onFailure { scanInfo = false to "Kamera açılamadı. Galeriden seçmeyi dene." }
    }

    fun submit() {
        var a = Fmt.parseAmount(amount)
        var n = note.trim()
        // Tutar yanlışlıkla not kutusuna yazıldıysa onu tutar olarak al
        if (a <= 0 && n.isNotEmpty() && n.all { it.isDigit() || it in ".,₺ " }) {
            a = Fmt.parseAmount(n); n = ""
        }
        if (a <= 0) {
            error = "Lütfen Tutar kutusuna bir tutar yaz"
            runCatching { focus.requestFocus(); keyboard?.show() }
            return
        }
        if (!income) lastCardChoice = card
        onSave(income, a, cat, date, n, if (income) null else receipt, if (income) null else card, if (income || inst != null) 1 else installments)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (initial == null) "Yeni işlem" else "İşlemi düzenle", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (initial == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { startCamera() }, enabled = !scanning, modifier = Modifier.weight(1f)) {
                        Text("📷  Fiş çek")
                    }
                    FilledTonalButton(
                        onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !scanning, modifier = Modifier.weight(1f),
                    ) { Text("🖼️  Galeriden") }
                }
                if (scanning) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("   Fiş okunuyor…", fontSize = 14.sp)
                    }
                }
                scanInfo?.let { (ok, msg) ->
                    Text(msg, color = if (ok) GoodGreen else WarnAmber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                if (scanInfo == null && !scanning) {
                    Muted("İpucu: fiş düz ve aydınlık olsun. Uzun fişte TOPLAM yazan alt kısmı yakından çekmen yeterli.")
                }
                if (alternatives.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                        Text("Başka tutar mı? ", fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterVertically))
                        alternatives.forEach { alt ->
                            AssistChip(onClick = { amount = Fmt.cleanAmountInput(Fmt.amountText(alt)); error = null }, label = { Text(Fmt.money(alt)) })
                        }
                    }
                }
                if (ocrRows.isNotEmpty()) {
                    TextButton(onClick = { showOcr = !showOcr }, contentPadding = PaddingValues(0.dp)) {
                        Text(if (showOcr) "Okunan metni gizle" else "Okunan metni göster")
                    }
                    if (showOcr) {
                        Text(
                            ocrRows.joinToString("\n"),
                            fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(10.dp),
                        )
                    }
                }
            }
            KindToggle(income) { income = it }
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = Fmt.cleanAmountInput(it); error = null },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("Tutar") },
                visualTransformation = AmountTransformation,
                textStyle = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End),
                placeholder = { Text("0", fontSize = 32.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End) },
                suffix = { Text(" ₺", fontSize = 26.sp, fontWeight = FontWeight.Bold) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { e -> { Text(e) } },
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            )
            if (!income) CategoryChips(cat) { cat = it }
            if (!income && cards.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = card == null, onClick = { card = null }, label = { Text("💵 Nakit / banka kartı") })
                    cards.forEach { c -> FilterChip(selected = card == c.id, onClick = { card = c.id }, label = { Text("💳 ${c.name}") }) }
                }
            }
            if (!income) {
                if (inst != null) {
                    TipCard(Level.Info) {
                        Text(rich("📅 ", "Taksit ${inst.no}/${inst.of}", " · toplam ", Fmt.money(inst.total)))
                        instRange?.let { (a, b) -> Muted("${Fmt.monthName(YearMonth.parse(a.take(7)))} – ${Fmt.monthName(YearMonth.parse(b.take(7)))}") }
                        Muted("Kategori, not ve kart değişikliği tüm taksitlere uygulanır; tutar ve tarih sadece bu taksite.")
                    }
                } else {
                    InstallmentPicker(installments) { installments = it }
                    if (installments > 1) {
                        val a = Fmt.parseAmount(amount)
                        val parts = if (a > 0) Cards.split(a, installments) else null
                        val range = "${Fmt.monthName(YearMonth.from(date))} – ${Fmt.monthName(YearMonth.from(Cards.addMonths(date, installments - 1)))}"
                        Muted(
                            (parts?.let { "${installments} × ${Fmt.money(it[0])}" + (if (it.last() != it[0]) " (son taksit ${Fmt.money(it.last())})" else "") + " · " } ?: "Toplam tutarı yaz. ") +
                                "$range. Her taksit kendi ayının bütçesine yazılır.",
                        )
                    }
                }
            }
            OutlinedButton(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text("📅  ${Fmt.shortDate(date)}")
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(60) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (income) "Gelir adı (Maaş…)" else "Not (isteğe bağlı)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            if (!income) receipt?.let { rc -> ReceiptDetailCard(rc, startOpen = initial == null) { receipt = null } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onDelete != null) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BadRed),
                        modifier = Modifier.width(100.dp),
                    ) { Text("Sil") }
                }
                Button(onClick = { submit() }, modifier = Modifier.weight(1f)) { Text("Kaydet", fontWeight = FontWeight.Bold) }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (initial == null && autoScan) {
            delay(200)
            startCamera()
        } else if (initial == null) {
            delay(350)
            runCatching { focus.requestFocus(); keyboard?.show() }
        }
    }

    if (showDate) {
        val dp = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    dp.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showDate = false
                }) { Text("Tamam") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Vazgeç") } },
        ) { DatePicker(state = dp) }
    }

    if (confirmDelete && onDelete != null) {
        if (inst != null) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Taksitli alışveriş") },
                text = { Text("Toplam ${Fmt.money(inst.total)} · ${inst.of} taksit. Hepsini mi, sadece bu taksiti mi silmek istersin?") },
                confirmButton = {
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { confirmDelete = false; onDelete(true) }) { Text("Tüm taksitleri sil", color = BadRed) }
                        TextButton(onClick = { confirmDelete = false; onDelete(false) }) { Text("Sadece bu taksiti (${inst.no}/${inst.of}) sil") }
                        TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") }
                    }
                },
            )
        } else {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("İşlem silinsin mi?") },
                confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete(false) }) { Text("Sil", color = BadRed) } },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } },
            )
        }
    }
}

/** Taksit sayısı seçimi: Tek çekim, 2 … 36 taksit */
@Composable
private fun InstallmentPicker(value: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = if (value == 1) "Tek çekim" else "$value taksit", onValueChange = {}, readOnly = true,
            label = { Text("Taksit") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Cards.INSTALLMENTS.forEach { n ->
                DropdownMenuItem(text = { Text(if (n == 1) "Tek çekim" else "$n taksit") }, onClick = { onChange(n); open = false })
            }
        }
    }
}

/** Sabit (her ay tekrarlayan) gelir/gider ekleme ve düzenleme. */
@Composable
fun RecurringSheet(
    initial: Recurring?,
    onDismiss: () -> Unit,
    onSave: (isIncome: Boolean, name: String, amount: Double, cat: String, day: Int) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var income by remember { mutableStateOf(initial?.isIncome ?: false) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var amount by remember { mutableStateOf(initial?.let { Fmt.amountText(it.amount) } ?: "") }
    var cat by remember { mutableStateOf(initial?.cat ?: "kira") }
    var day by remember { mutableStateOf((initial?.day ?: LocalDate.now().dayOfMonth).toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (initial == null) "Sabit işlem ekle" else "Sabit işlemi düzenle", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            KindToggle(income) { income = it }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40); error = null },
                modifier = Modifier.fillMaxWidth(), label = { Text("Ad (Maaş, Kira, İnternet…)") },
                singleLine = true, shape = RoundedCornerShape(12.dp),
            )
            OutlinedTextField(
                value = amount, onValueChange = { amount = Fmt.cleanAmountInput(it); error = null },
                modifier = Modifier.fillMaxWidth(), label = { Text("Tutar") }, suffix = { Text("₺") },
                visualTransformation = AmountTransformation,
                singleLine = true, shape = RoundedCornerShape(12.dp),
                textStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            if (!income) CategoryChips(cat) { cat = it }
            OutlinedTextField(
                value = day, onValueChange = { v -> day = v.filter { it.isDigit() }.take(2) },
                modifier = Modifier.fillMaxWidth(), label = { Text("Her ayın kaçıncı günü? (1-31)") },
                singleLine = true, shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = { Text(error ?: "Ay 31 çekmiyorsa ayın son günü kullanılır.") },
                isError = error != null,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onDelete != null) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BadRed),
                        modifier = Modifier.width(100.dp),
                    ) { Text("Sil") }
                }
                Button(onClick = {
                    val a = Fmt.parseAmount(amount)
                    when {
                        name.isBlank() -> error = "Lütfen bir ad gir"
                        a <= 0 -> error = "Lütfen bir tutar gir"
                        else -> onSave(income, name.trim(), a, cat, (day.toIntOrNull() ?: 1).coerceIn(1, 31))
                    }
                }, modifier = Modifier.weight(1f)) { Text("Kaydet", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Sabit işlem silinsin mi?") },
            text = { Text("Geçmiş aylara eklenmiş kayıtlar silinmez, sadece bundan sonra eklenmez.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Sil", color = BadRed) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } },
        )
    }
}

/** Fiş detayı: okutulan fişin tüm ürünleri fiyatlarıyla, indirimler, KDV ve ödeme şekli */
@Composable
fun ReceiptDetailCard(rc: ReceiptDetail, startOpen: Boolean = false, onRemove: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(startOpen) }
    val products = rc.items.filter { it.amount > 0 }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Text("🧾 Fiş detayı", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Muted("${products.size} ürün" + (rc.pay?.let { " · $it" } ?: "") + if (open) "  ▴" else "  ▾")
        }
        if (open) {
            Spacer(Modifier.height(6.dp))
            if (rc.items.isEmpty()) Muted("Ürün satırı okunamadı.")
            rc.items.forEach { l ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(l.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(Fmt.money(l.amount), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = if (l.amount < 0) GoodGreen else MaterialTheme.colorScheme.onSurface)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
            @Composable fun line(label: String, value: String) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Muted(label, Modifier.weight(1f)); Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (rc.items.isNotEmpty()) line("Ürünler toplamı", Fmt.money(rc.items.sumOf { it.amount }))
            rc.vat?.let { line("Toplam KDV", Fmt.money(it)) }
            rc.pay?.let { line("Ödeme", it) }
            rc.merchant?.let { line("Mağaza", it) }
            if (onRemove != null) {
                TextButton(onClick = onRemove, contentPadding = PaddingValues(0.dp)) { Text("Fiş detayını sil", color = BadRed) }
            }
        }
    }
}
