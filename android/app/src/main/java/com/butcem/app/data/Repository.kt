package com.butcem.app.data

import android.content.Context
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Veriler telefonun içinde, uygulamaya özel bir JSON dosyasında tutulur. İnternet gerekmez. */
class Repository(context: Context) {
    private val dir = context.filesDir
    private val file = File(dir, "butcem.json")

    fun load(): BudgetData {
        if (!file.exists()) return BudgetData()
        return try {
            BudgetJson.decode(file.readText())
        } catch (e: Exception) {
            // Bozuk dosyayı silmek yerine kenara al, böylece veri kaybolmaz.
            file.copyTo(File(dir, "butcem-bozuk-${System.currentTimeMillis()}.json"), overwrite = true)
            BudgetData()
        }
    }

    /** Hemen (çağıran iş parçacığında) yazar */
    fun save(d: BudgetData) = synchronized(lock) {
        val tmp = File(dir, "butcem.json.tmp")
        tmp.writeText(BudgetJson.encode(d))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    /**
     * Arka planda yazar, ekranı bekletmez. Art arda gelen kayıtlarda sadece en sonuncusu yazılır.
     * Dosya önce geçici dosyaya yazılıp yerine taşındığı için yarım kalmış dosya oluşmaz.
     */
    fun saveAsync(d: BudgetData) {
        val v = Versioned(seq.incrementAndGet(), d)
        if (pending.getAndSet(v) == null) writer.execute { pending.getAndSet(null)?.let { write(it) } }
    }

    /** Bekleyen kayıt varsa hemen yazar (uygulama arka plana geçerken) */
    fun flush() {
        pending.getAndSet(null)?.let { write(it) }
    }

    /** Eski bir kayıt, daha yenisi yazıldıktan sonra üstüne yazılmasın diye sıra numarası kontrol edilir */
    private fun write(v: Versioned) = synchronized(lock) {
        if (v.seq <= written) return@synchronized
        save(v.data)
        written = v.seq
    }

    private class Versioned(val seq: Long, val data: BudgetData)
    private val pending = AtomicReference<Versioned?>(null)
    private val seq = AtomicLong(0)
    private var written = 0L

    companion object {
        private val lock = Any()
        private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "butcem-kayit").apply { isDaemon = true } }
    }
}
