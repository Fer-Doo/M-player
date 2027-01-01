package com.m.player

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.IInterface
import android.util.Log
import moe.shizuku.api.BinderContainer
import moe.shizuku.server.IShizukuApplication
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Jalur Shevery native (utama bila Shevery terdeteksi), legacy Shizuku cadangan.
 * Protokol Shevery-API: pull binder via provider manager (requestBinder),
 * lalu attachApplication(IShizukuApplication, Bundle channel shevery_native)
 * lewat AIDL IShizukuService yang sama dengan Shizuku
 * (TRANSACTION_attachApplication_v13 = 18; kode 1 adalah
 * transactRemote(targetBinder, ...) — memakainya untuk attach membuat server
 * membaca targetBinder null). Binder diteruskan ke Shizuku.onBinderReceived
 * agar bindUserService/izin tetap lewat API Shizuku; attach native sesudahnya
 * menaikkan channel klien di server. Tanpa dependensi baru karena artefak
 * Shevery-API memuat shim rikka.shizuku.Shizuku yang bentrok dengan
 * dev.rikka.shizuku:api. Gagal native: backoff 5/15/45/120 detik, maks 4x
 * per binder, lalu menyerah ke legacy tanpa spam log. Label UI tetap Shizuku.
 */
object SheveryNative {
    const val MANAGER = "com.hamondev.shevery"
    const val PERMISSION = "com.hamondev.shevery.permission.PRIVILEGED_API"
    private const val TAG = "MplayerSystemEq"
    private val AUTHORITIES = listOf("com.hamondev.shevery.shevery", "com.hamondev.shevery.shizuku")
    private val BACKOFF_MS = longArrayOf(5_000L, 15_000L, 45_000L, 120_000L)
    private val inFlight = AtomicBoolean(false)
    @Volatile private var nextAttemptMs = 0L
    @Volatile private var failures = 0
    @Volatile private var upgradedBinder: IBinder? = null
    @Volatile private var failedBinder: IBinder? = null

    fun installed(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo(MANAGER, 0); true
    } catch (_: Throwable) { false }

    /** Aman dipanggil tiap detik dari polling status: throttle + backoff di sini. */
    fun tryConnectAsync(ctx: Context) {
        val app = ctx.applicationContext
        if (!installed(app)) return
        val binder = try { if (Shizuku.pingBinder()) Shizuku.getBinder() else null } catch (_: Throwable) { null }
        if (binder != null && (binder === upgradedBinder || binder === failedBinder)) return
        if (binder != null && failedBinder == null && nextAttemptMs == Long.MAX_VALUE) { failures = 0; nextAttemptMs = 0L }; if (System.currentTimeMillis() < nextAttemptMs) return
        if (!inFlight.compareAndSet(false, true)) return
        Thread {
            try { connect(app) } catch (t: Throwable) { noteFailure(null, "gagal: ${t.message}") }
            finally { inFlight.set(false) }
        }.start()
    }

    private fun connect(ctx: Context) {
        val existing = try { if (Shizuku.pingBinder()) Shizuku.getBinder() else null } catch (_: Throwable) { null }
        if (existing != null) { attachNative(ctx, existing); return }
        val binder = pullBinder(ctx)
        if (binder == null) { noteFailure(null, "binder belum didapat"); return }
        onBinder(ctx, binder, "pull")
    }

    fun onBinder(ctx: Context, binder: IBinder, source: String) {
        if (binder === upgradedBinder || binder === failedBinder) return
        Log.i(TAG, "shevery native: binder diterima ($source)")
        Shizuku.onBinderReceived(binder, MANAGER)
        attachNative(ctx, binder)
    }

    private fun noteFailure(binder: IBinder?, msg: String) {
        failures++
        if (failures >= BACKOFF_MS.size) {
            failedBinder = binder
            nextAttemptMs = Long.MAX_VALUE
            Log.w(TAG, "shevery native: menyerah ($msg), lanjut jalur legacy")
        } else {
            nextAttemptMs = System.currentTimeMillis() + BACKOFF_MS[failures - 1]
            Log.w(TAG, "shevery native: $msg, coba lagi ${BACKOFF_MS[failures - 1] / 1000} dtk, legacy tetap jalan")
        }
    }

    private fun pullBinder(ctx: Context): IBinder? {
        val pkg = ctx.packageName
        for (authority in AUTHORITIES) {
            val info = try { ctx.packageManager.resolveContentProvider(authority, 0) } catch (_: Throwable) { null } ?: continue
            if (info.packageName != MANAGER) continue
            for (method in listOf("requestBinder", "getBinder")) {
                val extras = Bundle().apply {
                    putString("shizuku:attach-package-name", pkg)
                    putString("shevery:attach-client-channel", "shevery_native")
                }
                val reply = try {
                    ctx.contentResolver.call(Uri.parse("content://$authority"), method, pkg, extras)
                } catch (_: Throwable) { null } ?: continue
                extractBinder(reply)?.let { return it }
            }
        }
        return null
    }

    fun extractBinder(bundle: Bundle?): IBinder? {
        if (bundle == null) return null
        try { bundle.classLoader = BinderContainer::class.java.classLoader } catch (_: Throwable) {}
        for (key in listOf("com.hamondev.shevery.intent.extra.BINDER", "moe.shizuku.privileged.api.intent.extra.BINDER")) {
            if (Build.VERSION.SDK_INT >= 29) try { bundle.getBinder(key)?.let { return it } } catch (_: Throwable) {}
            try {
                @Suppress("DEPRECATION")
                (bundle.getParcelable<android.os.Parcelable>(key) as? BinderContainer)?.binder?.let { return it }
            } catch (_: Throwable) {}
        }
        return null
    }

    /** Binder callback klien milik Shizuku API (field privat, dicari via descriptor). */
    private fun clientApplication(): IShizukuApplication? {
        for (f in Shizuku::class.java.declaredFields) {
            try {
                f.isAccessible = true
                val v = f.get(null) as? IInterface ?: continue
                if (v.asBinder()?.interfaceDescriptor == "moe.shizuku.server.IShizukuApplication")
                    return IShizukuApplication.Stub.asInterface(v.asBinder())
            } catch (_: Throwable) {}
        }
        return null
    }

    private fun attachNative(ctx: Context, binder: IBinder) {
        if (binder === upgradedBinder || binder === failedBinder) return
        try {
            val app = clientApplication() ?: throw IllegalStateException("IShizukuApplication klien tidak ditemukan")
            val args = Bundle().apply {
                putInt("shizuku:attach-api-version", 14)
                putString("shizuku:attach-package-name", ctx.packageName)
                putString("shevery:attach-client-channel", "shevery_native")
                putString("shevery:attach-requested-permission", PERMISSION)
            }
            val reply = IShizukuService.Stub.asInterface(binder).attachApplication(app, args)
            val granted = reply?.getBoolean("shizuku:attach-reply-permission-granted", false) ?: false
            upgradedBinder = binder; failures = 0; nextAttemptMs = 0L
            Log.i(TAG, "shevery native: attach channel=native permissionGranted=$granted")
        } catch (t: Throwable) { noteFailure(binder, "attach gagal: ${t.message}") }
    }

    fun permissionGranted(ctx: Context?): Boolean = try {
        ctx?.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }
}

/** Provider penerima push binder Shevery native (authorities <pkg>.shevery). */
class SheveryProvider : ContentProvider() {
    override fun onCreate(): Boolean = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method == "sendBinder") {
            val ctx = context ?: return null
            SheveryNative.extractBinder(extras)?.let { SheveryNative.onBinder(ctx, it, "push") }
        }
        return null
    }
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
