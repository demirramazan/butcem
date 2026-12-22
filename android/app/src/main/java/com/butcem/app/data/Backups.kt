package com.butcem.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.time.LocalDate

/**
 * Otomatik yedek.
 * 1) Geri yükleme noktaları: her gün ilk açılışta verinin o anki hâli uygulamanın içine kopyalanır, son 14 gün tutulur.
 *    Yanlış silme / yanlış yedek yükleme gibi durumlarda geri dönmek için. (Uygulama silinirse bunlar da gider.)
 * 2) Klasöre yedek: kullanıcının seçtiği klasöre (ör. Belgeler/Bütçem) veri değiştikçe günde bir dosya yazılır
 *    (aynı gün tekrar yazılırsa üzerine yazar), son 10 gün tutulur. Uygulama silinse de telefonda kalır.
 */
class Backups(private val ctx: Context) {
    private val snapDir = File(ctx.filesDir, "geri-yukleme")
    private val prefs = ctx.getSharedPreferences("yedek", Context.MODE_PRIVATE)

    data class Snapshot(val day: String, val savedAt: Long, val expenses: Int, val incomes: Int, val reminders: Int, val file: File)

    enum class Result { OK, NO_FOLDER, UNCHANGED, NO_ACCESS }

    /* ---------- geri yükleme noktaları ---------- */

    /** Bugünün kopyası yoksa alır (boş veride almaz). @return alındıysa true */
    fun dailySnapshot(d: BudgetData, today: LocalDate = LocalDate.now()): Boolean = synchronized(lock) {
        if (d.expenses.isEmpty() && d.incomes.isEmpty() && d.reminders.isEmpty()) return false
        snapDir.mkdirs()
        val f = File(snapDir, "$today.json")
        if (f.exists()) return false
        val tmp = File(snapDir, "$today.json.tmp")
        tmp.writeText(BudgetJson.encode(d))
        tmp.renameTo(f)
        snapFiles().drop(KEEP_SNAPSHOTS).forEach { it.delete() }
        true
    }

    /** En yeniden eskiye; bozuk dosyalar atlanır. Dosya okuduğu için arka planda çağrılmalı. */
    fun snapshots(): List<Snapshot> = snapFiles().mapNotNull { f ->
        runCatching {
            val d = BudgetJson.decode(f.readText())
            Snapshot(f.name.removeSuffix(".json"), f.lastModified(), d.expenses.size, d.incomes.size, d.reminders.size, f)
        }.getOrNull()
    }

    fun load(s: Snapshot): BudgetData = BudgetJson.decode(s.file.readText())

    private fun snapFiles(): List<File> =
        snapDir.listFiles { f -> SNAP_RE.matches(f.name) }.orEmpty().sortedByDescending { it.name }

    /* ---------- klasöre yedek ---------- */

    val folder: Uri? get() = prefs.getString("dir", null)?.let(Uri::parse)

    /** Seçilen klasöre kalıcı yazma izni alır (telefon yeniden başlasa da geçerli kalır) */
    fun setFolder(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        ctx.contentResolver.takePersistableUriPermission(uri, flags)
        folder?.takeIf { it != uri }?.let { old -> runCatching { ctx.contentResolver.releasePersistableUriPermission(old, flags) } }
        prefs.edit().putString("dir", uri.toString()).remove("sig").apply()
    }

    fun clearFolder() {
        folder?.let { runCatching { ctx.contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } }
        prefs.edit().remove("dir").apply()
    }

    fun folderName(): String? = folder?.let { runCatching { DocumentFile.fromTreeUri(ctx, it)?.name }.getOrNull() ?: "seçilen klasör" }

    /** Klasöre yazar. force=false ise sadece son yedekten beri veri değiştiyse yazar. Dosya işi: arka planda çağır. */
    fun toFolder(d: BudgetData, today: LocalDate = LocalDate.now(), force: Boolean = false): Result = synchronized(lock) {
        val uri = folder ?: return Result.NO_FOLDER
        val json = BudgetJson.encode(d)
        if (!force && prefs.getString("sig", null) == sig(json)) return Result.UNCHANGED
        try {
            val tree = DocumentFile.fromTreeUri(ctx, uri)
            if (tree == null || !tree.canWrite()) return Result.NO_ACCESS
            val name = "butcem-yedek-$today.json"
            // Aynı günün dosyası varsa silinip yeniden yazılır (bazı klasör sağlayıcıları üzerine yazarken eski içeriği kısaltmıyor)
            tree.findFile(name)?.delete()
            val f = tree.createFile("application/json", name) ?: return Result.NO_ACCESS
            ctx.contentResolver.openOutputStream(f.uri)?.use { it.write(json.toByteArray()) } ?: return Result.NO_ACCESS
            tree.listFiles().filter { FILE_RE.matches(it.name.orEmpty()) }
                .sortedByDescending { it.name }.drop(KEEP_FILES).forEach { it.delete() }
        } catch (e: Exception) {
            return Result.NO_ACCESS // klasör silinmiş ya da izin kaldırılmış
        }
        mark("klasor", json)
        Result.OK
    }

    /* ---------- son yedek bilgisi ---------- */

    /** Elle "Yedek kaydet" yapıldığında çağrılır */
    fun markManual(d: BudgetData) = mark("dosya", BudgetJson.encode(d))

    private fun mark(how: String, json: String) =
        prefs.edit().putLong("at", System.currentTimeMillis()).putString("how", how).putString("sig", sig(json)).apply()

    /** (zaman ms, "klasor" | "dosya") ya da hiç yedek alınmadıysa null */
    fun last(): Pair<Long, String>? = prefs.getLong("at", 0L).takeIf { it > 0 }?.let { it to (prefs.getString("how", null) ?: "dosya") }

    companion object {
        const val KEEP_SNAPSHOTS = 14
        const val KEEP_FILES = 10
        private val SNAP_RE = Regex("""\d{4}-\d{2}-\d{2}\.json""")
        private val FILE_RE = Regex("""butcem-yedek-\d{4}-\d{2}-\d{2}\.json""")
        private val lock = Any()
        private fun sig(json: String) = "${json.length}:${json.hashCode()}"
    }
}
