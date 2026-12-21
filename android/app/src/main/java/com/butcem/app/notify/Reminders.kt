package com.butcem.app.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.butcem.app.MainActivity
import com.butcem.app.R
import com.butcem.app.data.Rem
import com.butcem.app.data.Reminder
import com.butcem.app.data.Repository
import com.butcem.app.data.qty
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Her sabah çalışır: ödemesi yaklaşan / geciken hatırlatma varsa bildirim gösterir. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val today = LocalDate.now()
        val due = Repository(applicationContext).load().reminders
            .filter { Rem.isDueForAlert(it, today) }
            .sortedBy { it.due }
        if (due.isNotEmpty()) Notifier.showDue(applicationContext, due, today)
        return Result.success()
    }
}

object Notifier {
    private const val CHANNEL = "reminders"
    private const val ID_DUE = 1001
    private const val ID_TEST = 1002

    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Hatırlatmalar", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Fatura, kart, borç ve alacak hatırlatmaları"
            }
        )
    }

    private fun openApp(ctx: Context): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_TAB, "hatirlat")
        }
        return PendingIntent.getActivity(ctx, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    @SuppressLint("MissingPermission") // canNotify ile kontrol ediliyor
    fun showDue(ctx: Context, due: List<Reminder>, today: LocalDate) {
        if (!canNotify(ctx)) return
        ensureChannel(ctx)
        val lines = due.take(6).map { r ->
            val amount = if (r.amount > 0) " · " + qty(Rem.remaining(r), r.asset) else ""
            "${Rem.kind(r.kind).emoji} ${r.title} – ${Rem.dueLabel(r, today)}$amount"
        }
        val overdue = due.count { (Rem.daysLeft(it, today) ?: 0) < 0 }
        val title = when {
            overdue > 0 -> "Bütçem: $overdue gecikmiş ödeme var"
            due.size == 1 -> "Bütçem: ödeme yaklaşıyor"
            else -> "Bütçem: ${due.size} ödeme yaklaşıyor"
        }
        val style = NotificationCompat.InboxStyle().also { s -> lines.forEach { s.addLine(it) } }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(style)
            .setContentIntent(openApp(ctx))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_DUE, n)
    }

    @SuppressLint("MissingPermission")
    fun showTest(ctx: Context) {
        if (!canNotify(ctx)) return
        ensureChannel(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("Bütçem bildirimleri çalışıyor ✓")
            .setContentText("Ödemesi yaklaşan hatırlatmalar her sabah burada görünecek.")
            .setContentIntent(openApp(ctx))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_TEST, n)
    }
}

object ReminderScheduler {
    /** Her gün ~09:00'da kontrol (telefon yeniden başlasa da WorkManager kendisi devam ettirir) */
    fun schedule(ctx: Context) {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(9, 0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("butcem-reminders", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Hemen bir kez kontrol et (Ayarlar'daki "şimdi kontrol et") */
    fun runNow(ctx: Context) {
        WorkManager.getInstance(ctx).enqueue(OneTimeWorkRequestBuilder<ReminderWorker>().build())
    }
}
