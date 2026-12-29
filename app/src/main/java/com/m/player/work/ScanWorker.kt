package com.m.player.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.m.player.data.AppData
import com.m.player.data.ScanRepository
import com.m.player.hasPerm
import java.util.concurrent.TimeUnit

// ---------- Scan berkala ----------
// Menjaga cache Room tetap dekat dengan MediaStore walau berkas lagu
// ditambah/dihapus dari luar app (file manager, unduhan, sinkronisasi).
// Menghormati toggle "Scan media" di Pengaturan dan izin baca media;
// tanpa keduanya worker selesai tanpa melakukan apa pun.
class ScanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        AppData.init(app)
        val prefs = app.getSharedPreferences("mplayer", 0)
        if (!prefs.getBoolean("scanMedia", true)) return Result.success()
        if (!hasPerm(app)) return Result.success()
        return try {
            ScanRepository.sync(app)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val NAME = "mplayer-scan-berkala"
        private const val EVERY_HOURS = 6L

        fun schedule(ctx: Context) {
            val request = PeriodicWorkRequestBuilder<ScanWorker>(EVERY_HOURS, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder().setRequiresBatteryNotLow(true).build()
                )
                .build()
            runCatching {
                WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                    NAME, ExistingPeriodicWorkPolicy.KEEP, request
                )
            }
        }

        fun cancel(ctx: Context) {
            runCatching { WorkManager.getInstance(ctx).cancelUniqueWork(NAME) }
        }
    }
}
