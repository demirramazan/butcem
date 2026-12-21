package com.butcem.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Row
import com.butcem.app.notify.Notifier
import com.butcem.app.notify.ReminderScheduler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.butcem.app.BudgetViewModel
import com.butcem.app.data.BudgetData
import com.butcem.app.ocr.GeminiClient
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(data: BudgetData, vm: BudgetViewModel, msg: (String) -> Unit) {
    val ctx = LocalContext.current
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    val today = LocalDate.now().toString()
    var canNotify by remember { mutableStateOf(Notifier.canNotify(ctx)) }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        canNotify = ok
        if (ok) { Notifier.showTest(ctx); msg("Bildirimler açıldı ✓") } else msg("İzin verilmedi. Telefon ayarlarından açabilirsin.")
    }

    fun writeTo(uri: android.net.Uri?, text: String, ok: String) {
        if (uri == null) return
        runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
            .onSuccess { msg(ok) }.onFailure { msg("Dosya kaydedilemedi") }
    }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        writeTo(it, vm.exportJson(), "Yedek kaydedildi ✓")
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        writeTo(it, vm.exportCsv(), "CSV kaydedildi ✓")
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
        if (text == null) msg("Dosya okunamadı") else pendingImport = text
    }

    ScreenColumn {
        item {
            SectionCard("🎨 Görünüm") {
                val options = listOf("auto" to "Otomatik", "light" to "Açık", "dark" to "Koyu")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { i, (v, label) ->
                        SegmentedButton(
                            selected = data.theme == v,
                            onClick = { vm.setTheme(v) },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        ) { Text(label) }
                    }
                }
            }
        }
        item { GeminiCard(msg) }
        item {
            SectionCard("🔔 Bildirimler") {
                Muted("Her sabah 09:00 civarında ödemesi yaklaşan veya geciken hatırlatmalar için bildirim gönderilir. Kaç gün önce hatırlatılacağını her hatırlatmada seçebilirsin.")
                Spacer(Modifier.height(10.dp))
                if (canNotify) {
                    Text("✓ Bildirimler açık", color = GoodGreen, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { Notifier.showTest(ctx); msg("Test bildirimi gönderildi") }) { Text("Test bildirimi") }
                        FilledTonalButton(onClick = { ReminderScheduler.runNow(ctx); msg("Hatırlatmalar kontrol ediliyor…") }) { Text("Şimdi kontrol et") }
                    }
                } else {
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= 33) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }, modifier = Modifier.fillMaxWidth()) { Text("🔔 Bildirimlere izin ver") }
                }
            }
        }
        item {
            SectionCard("💾 Yedekleme") {
                Muted("Verilerin yalnızca bu telefonda saklanır ve Android'in otomatik yedeklemesiyle Google hesabına da yedeklenir. Telefon değiştirirken elle yedek almak en garantisi.")
                Spacer(Modifier.height(4.dp))
                Muted("Yedek dosyası web sürümüyle aynı biçimdedir: web'den indirdiğin yedeği buraya, buradakini web'e yükleyebilirsin.")
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { exportJson.launch("butcem-yedek-$today.json") }, modifier = Modifier.fillMaxWidth()) {
                        Text("⬇️  Yedek kaydet (JSON)")
                    }
                    FilledTonalButton(onClick = { importJson.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("⬆️  Yedekten yükle")
                    }
                    FilledTonalButton(onClick = { exportCsv.launch("butcem-$today.csv") }, modifier = Modifier.fillMaxWidth()) {
                        Text("📄  Excel için CSV")
                    }
                }
            }
        }
        item {
            SectionCard("🗑️ Sıfırla") {
                Button(
                    onClick = { confirmReset = true },
                    colors = ButtonDefaults.buttonColors(containerColor = BadRed.copy(alpha = 0.12f), contentColor = BadRed),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Tüm verileri sil") }
            }
        }
        item {
            Muted(
                "Bütçem 1.3 · ${data.expenses.size} gider, ${data.incomes.size} gelir, ${data.reminders.size} hatırlatma",
                Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }

    pendingImport?.let { text ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Yedek yüklensin mi?") },
            text = { Text("Telefondaki mevcut verilerin yedekteki verilerle değiştirilecek.") },
            confirmButton = {
                TextButton(onClick = {
                    msg(if (vm.importJson(text)) "Yedek yüklendi ✓" else "Geçersiz yedek dosyası")
                    pendingImport = null
                }) { Text("Yükle") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Vazgeç") } },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Tüm veriler silinsin mi?") },
            text = { Text("Bütün gelir, gider, limit ve sabit işlemler kalıcı olarak silinir. Bu işlem geri alınamaz. Önce yedek almak isteyebilirsin.", textAlign = TextAlign.Start) },
            confirmButton = {
                TextButton(onClick = { vm.reset(); confirmReset = false; msg("Tüm veriler silindi") }) { Text("Sil", color = BadRed) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Vazgeç") } },
        )
    }
}

/** Yapay zekâ ile fiş okuma: Gemini API anahtarı (sadece bu telefonda saklanır, yedeğe girmez) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GeminiCard(msg: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    var key by remember { mutableStateOf(GeminiClient.key(ctx)) }
    var model by remember { mutableStateOf(GeminiClient.model(ctx)) }
    var saved by remember { mutableStateOf(GeminiClient.hasKey(ctx)) }
    var testing by remember { mutableStateOf(false) }
    var showKey by remember { mutableStateOf(false) }
    var modelOpen by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) } // (başarılı mı, mesaj)

    SectionCard("🤖 Yapay zekâ ile fiş okuma (Gemini)") {
        Muted("Fiş fotoğrafını Google Gemini okur: toplamı, ürünleri, KDV'yi ve mağazayı çok daha doğru bulur. Ücretsizdir ama kendi anahtarını alman gerekir. Anahtar sadece bu telefonda saklanır; fotoğraf okunmak için Google'a gönderilir.")
        Spacer(Modifier.height(8.dp))
        Muted("1) Aşağıdaki bağlantıyı aç, Google hesabınla gir.\n2) \"Create API key\" (API anahtarı oluştur) de.\n3) Çıkan anahtarı (AQ.… ya da AIza… ile başlar) kopyalayıp buraya yapıştır, Kaydet'e bas.")
        TextButton(onClick = { uri.openUri("https://aistudio.google.com/apikey") }) { Text("🔗 aistudio.google.com/apikey") }
        OutlinedTextField(
            value = key, onValueChange = { key = GeminiClient.cleanKey(it); status = null },
            label = { Text("Gemini API anahtarı") }, singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Gizle" else "Göster") } },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        ExposedDropdownMenuBox(expanded = modelOpen, onExpandedChange = { modelOpen = it }) {
            OutlinedTextField(
                value = model, onValueChange = {}, readOnly = true, label = { Text("Model") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(modelOpen) },
                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(expanded = modelOpen, onDismissRequest = { modelOpen = false }) {
                GeminiClient.MODELS.forEachIndexed { i, m ->
                    DropdownMenuItem(
                        text = { Text(if (i == 0) "$m (önerilen, en hızlı)" else m) },
                        onClick = { model = m; modelOpen = false },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        /** Kaydeder; sorun varsa kartta yazar. Kaydedildiyse true */
        fun doSave(): Boolean {
            if (key.length < 20) { status = false to "Anahtar çok kısa (${key.length} karakter). AI Studio'daki anahtarın tamamını kopyalayıp yapıştır."; return false }
            GeminiClient.save(ctx, key, model); saved = true
            status = true to if (key.startsWith("AIza") || key.startsWith("AQ.")) "✓ Kaydedildi. Şimdi \"Bağlantıyı dene\"ye bas."
            else "Kaydedildi ama anahtar genelde AIza… ya da AQ. ile başlar. \"Bağlantıyı dene\" ile kontrol et."
            return true
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { doSave() }, enabled = key.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("💾 Kaydet") }
            FilledTonalButton(enabled = key.isNotBlank() && !testing, modifier = Modifier.fillMaxWidth(), onClick = {
                if (!doSave()) return@FilledTonalButton
                testing = true
                status = true to "Deneniyor…"
                scope.launch {
                    runCatching { GeminiClient.test(ctx) }
                        .onSuccess { status = true to "✓ Gemini çalışıyor ($it). Artık fişler yapay zekâyla okunacak."; msg("✓ Gemini çalışıyor") }
                        .onFailure { status = false to "✗ " + (it.message ?: "Bağlanılamadı") }
                    testing = false
                }
            }) { Text(if (testing) "Deneniyor…" else "🔌 Bağlantıyı dene") }
            if (saved) TextButton(onClick = { GeminiClient.clear(ctx); key = ""; model = GeminiClient.MODELS[0]; saved = false; status = null; msg("Anahtar silindi") }, modifier = Modifier.fillMaxWidth()) {
                Text("Anahtarı sil", color = BadRed)
            }
        }
        status?.let { (ok, m) ->
            Spacer(Modifier.height(6.dp))
            Text(m, color = if (ok) GoodGreen else BadRed, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        Muted(if (saved) "✓ Açık: fişler önce yapay zekâyla okunur, olmazsa telefondaki okuyucu devreye girer." else "Kapalı: fişler telefondaki okuyucuyla (internetsiz) okunur.")
    }
}
