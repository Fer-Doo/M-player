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
import android.os.Parcel
import android.util.Log
import moe.shizuku.api.BinderContainer
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Jalur Shevery native (jalur utama bila Shevery terdeteksi), legacy Shizuku
 * tetap cadangan. Protokol mengikuti Shevery-API (HmnDev-Tech/Shevery-API):
 * pull binder lewat provider manager (requestBinder), lalu attachApplication
 * dengan channel shevery_native. Binder server Shevery memakai descriptor
 * yang sama dengan Shizuku (moe.shizuku.server.IShizukuService), jadi binder
 * diteruskan ke Shizuku.onBinderReceived dan bindUserService/izin tetap lewat
 * API Shizuku yang sudah ada; attach native sesudahnya menaikkan channel
 * klien di server dari legacy ke native. Tanpa dependensi baru karena
 * artefak Shevery-API memuat shim rikka.shizuku.Shizuku yang bentrok dengan
 * dev.rikka.shizuku:api. Label UI tetap "Shizuku".
 */
object SheveryNative {
    const val MANAGER = "com.hamondev.shevery"
    const val PERMISSION = "com.hamondev.shevery.permission.PRIVILEGED_API"
    private const val TAG = "MplayerSystemEq"
    private val AUTHORITIES = listOf(
        "com.hamondev.shevery.shevery",
        "com.hamondev.shevery.shizuku"
    )
    private val inFlight = AtomicBoolean(false)
    @Volatile private var lastAttemptMs = 0L
    @Volatile private var upgradedBinder: IBinder? = null

    fun installed(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo(MANAGER, 0); true
    } catch (_: Throwable) { false }

    /** Coba sambung jalur native di thread latar; aman dipanggil berulang. */
    fun tryConnectAsync(ctx: Context) {
        val app = ctx.applicationContext
        if (!installed(app)) return
        val binderReady = try { Shizuku.pingBinder() } catch (_: Throwable) { false }
        if (binderReady && upgradedBinder === (try { Shizuku.getBinder() } catch (_: Throwable) { null })) return
        val now = System.currentTimeMillis()
        if (!binderReady && now - lastAttemptMs < 8_000L) return
        if (!inFlight.compareAndSet(false, true)) return
        lastAttemptMs = now
        Thread {
            try { connect(app) } catch (t: Throwable) {
                Log.w(TAG, "shevery native gagal: ${t.message}")
            } finally { inFlight.set(false) }
        }.start()
    }

    private fun connect(ctx: Context) {
        if (try { Shizuku.pingBinder() } catch (_: Throwable) { false }) {
            // Binder sudah datang (mis. push legacy): naikkan channel ke native.
            Shizuku.getBinder()?.let { attachNative(ctx, it) }
            return
        }
        val binder = pullBinder(ctx)
        if (binder == null) {
            Log.i(TAG, "shevery native: binder belum didapat, legacy jadi cadangan")
            return
        }
        onBinder(ctx, binder, "pull")
    }

    fun onBinder(ctx: Context, binder: IBinder, source: String) {
        Log.i(TAG, "shevery native: binder diterima ($source)")
        Shizuku.onBinderReceived(binder, MANAGER)
        attachNative(ctx, binder)
    }

    private fun pullBinder(ctx: Context): IBinder? {
        val pkg = ctx.packageName
        for (authority in AUTHORITIES) {
            val info = try {
                ctx.packageManager.resolveContentProvider(authority, 0)
            } catch (_: Throwable) { null } ?: continue
            if (info.packageName != MANAGER) continue
            for (method in listOf("requestBinder", "getBinder")) {
                val extras = Bundle().apply {
                    putString("shizuku:attach-package-name", pkg)
                    putString("shevery:attach-client-channel", "shevery_native")
                }
                val reply = try {
                    ctx.contentResolver.call(Uri.parse("content://$authority"), method, pkg, extras)
                } catch (t: Throwable) {
                    Log.w(TAG, "shevery native: call $authority/$method gagal: ${t.message}"); null
                } ?: continue
                extractBinder(reply)?.let { return it }
            }
        }
        return null
    }

    fun extractBinder(bundle: Bundle?): IBinder? {
        if (bundle == null) return null
        try { bundle.classLoader = BinderContainer::class.java.classLoader } catch (_: Throwable) {}
        for (key in listOf(
            "com.hamondev.shevery.intent.extra.BINDER",
            "moe.shizuku.privileged.api.intent.extra.BINDER"
        )) {
            if (Build.VERSION.SDK_INT >= 29) {
                try { bundle.getBinder(key)?.let { return it } } catch (_: Throwable) {}
            }
            try {
                @Suppress("DEPRECATION")
                (bundle.getParcelable<android.os.Parcelable>(key) as? BinderContainer)?.binder?.let { return it }
            } catch (_: Throwable) {}
        }
        return null
    }

    /** attachApplication ulang dengan channel native; server memperbarui record klien. */
    private fun attachNative(ctx: Context, binder: IBinder): Boolean {
        if (upgradedBinder === binder) return true
        val data = Parcel.obtain(); val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken("moe.shizuku.server.IShizukuService")
            val args = Bundle().apply {
                putInt("shizuku:attach-api-version", 14)
                putString("shizuku:attach-package-name", ctx.packageName)
                putString("shevery:attach-client-channel", "shevery_native")
                putString("shevery:attach-requested-permission", PERMISSION)
            }
            data.writeInt(1); args.writeToParcel(data, 0)
            if (!binder.transact(1, data, reply, 0)) return false
            reply.readException()
            val granted = if (reply.readInt() != 0) {
                Bundle.CREATOR.createFromParcel(reply)
                    .getBoolean("shizuku:attach-reply-permission-granted", false)
            } else false
            upgradedBinder = binder
            Log.i(TAG, "shevery native: attach channel=native permissionGranted=$granted")
            true
        } catch (t: Throwable) {
            Log.w(TAG, "shevery native: attach gagal: ${t.message}"); false
        } finally { data.recycle(); reply.recycle() }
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
