package com.sentinelx.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.sentinelx.R
import com.sentinelx.domain.ScanDiff
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class ScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repository = ScanRepository(applicationContext)
        val outcome = try {
            repository.runScan() // records its own failures
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            return Result.failure() // retrying cannot grant access; the next period still runs
        } catch (e: Exception) {
            return if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
        // A notification problem must not rerun the scan.
        try {
            val changed = outcome.changes.filter(ScanDiff::needsAlert).map { it.packageName }
            val packages = (changed + outcome.pendingAlerts).distinct()
            if (packages.isNotEmpty()) {
                if (notify(packages.size)) repository.markNotified(outcome.pendingAlerts)
                else repository.recordError("تعذر عرض الإشعار", "الإشعارات معطلة أو غير مسموحة")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { repository.recordError("خطأ في الإشعارات", e.javaClass.simpleName) }
        }
        return Result.success()
    }

    private fun notify(count: Int): Boolean {
        val c = applicationContext
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return false
        val manager = c.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(NotificationChannel("alerts", "Sentinel Alert", NotificationManager.IMPORTANCE_HIGH))
        if (manager.getNotificationChannel("alerts")?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val open = c.packageManager.getLaunchIntentForPackage(c.packageName) ?: Intent()
        manager.notify(1, NotificationCompat.Builder(c, "alerts")
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("مؤشرات تستدعي المراجعة")
            .setContentText("عدد التطبيقات: $count")
            .setContentIntent(PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true).build())
        return true
    }

    companion object {
        /** Android may delay runs (Doze, battery saver); 24h is a target, not a guarantee. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "periodic_scan", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ScanWorker>(24, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build()
            )
        }
    }
}
