package com.m.player

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import rikka.shizuku.Shizuku
import kotlin.math.ln

/** Layanan Shizuku allEQ: jalan di proses shell, memasang efek ke sesi audio global 0. */
class SystemEqService : ISystemEq.Stub() {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var loud: LoudnessEnhancer? = null
    private val freqs = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    // Interpolasi log-frekuensi: band perangkat (sering 5) mengikuti kurva 10 band panel.
    private fun gainAt(gainsDb: FloatArray, hz: Float): Float {
        if (hz <= freqs.first()) return gainsDb.getOrElse(0) { 0f }
        if (hz >= freqs.last()) return gainsDb.getOrElse(freqs.lastIndex) { 0f }
        val i = freqs.indexOfLast { it <= hz }.coerceIn(0, freqs.lastIndex - 1)
        val t = (ln(hz / freqs[i]) / ln(freqs[i + 1] / freqs[i])).coerceIn(0f, 1f)
        val a = gainsDb.getOrElse(i) { 0f }
        val b = gainsDb.getOrElse(i + 1) { a }
        return a + (b - a) * t
    }

    @Synchronized
    override fun apply(gainsDb: FloatArray, enabled: Boolean, bassStrength: Int, preampMb: Int) {
        try {
            if (!enabled) { eq?.enabled = false; bass?.enabled = false; loud?.enabled = false; return }
            val e = eq ?: Equalizer(1000, 0).also { eq = it }
            val range = e.bandLevelRange
            for (band in 0 until e.numberOfBands.toInt()) {
                val hz = e.getCenterFreq(band.toShort()) / 1000f
                val mb = (gainAt(gainsDb, hz) * 100f).toInt().coerceIn(range[0].toInt(), range[1].toInt())
                e.setBandLevel(band.toShort(), mb.toShort())
            }
            e.enabled = true
            try {
                val b = bass ?: BassBoost(1000, 0).also { bass = it }
                if (b.strengthSupported) b.setStrength(bassStrength.coerceIn(0, 1000).toShort())
                b.enabled = bassStrength > 0
            } catch (t: Throwable) { Log.w(TAG, "BassBoost gagal", t) }
            try {
                val l = loud ?: LoudnessEnhancer(0).also { loud = it }
                l.setTargetGain(preampMb.coerceIn(-1200, 1200))
                l.enabled = preampMb != 0
            } catch (t: Throwable) { Log.w(TAG, "LoudnessEnhancer gagal", t) }
        } catch (t: Throwable) { Log.w(TAG, "apply gagal", t) }
    }

    override fun destroy() {
        try { eq?.release(); bass?.release(); loud?.release() } catch (_: Throwable) {}
        eq = null; bass = null; loud = null
        System.exit(0)
    }

    companion object { private const val TAG = "MplayerSystemEq" }
}

/** Klien allEQ via API Shizuku: listener sekali daftar, debounce slider, dedupe kiriman. */
object SystemWide {
    private data class Pending(val gains: FloatArray, val enabled: Boolean, val bass: Int, val preampMb: Int) {
        fun key() = gains.joinToString(",") { "%.2f".format(it) } + "|$enabled|$bass|$preampMb"
    }

    private var service: ISystemEq? = null
    private var binding = false; private var bindAttempts = 0; private var lastArgs: Shizuku.UserServiceArgs? = null
    private var listenersAdded = false
    private var pending: Pending? = null
    private var lastKey: String? = null
    private var appCtx: Context? = null; private var bypass = false; private var lastSettings: Settings? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sendRunnable = Runnable { sendNow() }; private val bindTimeout: Runnable = Runnable { if (binding && service == null) { binding = false; try { lastArgs?.let { Shizuku.unbindUserService(it, connection, true) } } catch (_: Throwable) {}; if (pending?.enabled == true && bindAttempts < 5) handler.postDelayed({ ensureBound() }, 1000L) } }

    private val connection: ServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = ISystemEq.Stub.asInterface(binder); binding = false; bindAttempts = 0; handler.removeCallbacks(bindTimeout); lastKey = null; sendNow()
        }
        override fun onServiceDisconnected(name: ComponentName?) { service = null; binding = false; handler.removeCallbacks(bindTimeout); if (pending?.enabled == true) handler.postDelayed({ ensureBound() }, 1000L) } override fun onBindingDied(name: ComponentName?) { service = null; binding = false; handler.removeCallbacks(bindTimeout); if (pending?.enabled == true) handler.postDelayed({ ensureBound() }, 1000L) }
    }

    private fun allowed(ctx: Context?): Boolean = try { ctx?.checkSelfPermission("moe.shizuku.manager.permission.API_V23") == PackageManager.PERMISSION_GRANTED } catch (_: Throwable) { false } fun status(ctx: Context? = appCtx): String { if (ctx != null) { appCtx = ctx.applicationContext; addListenersOnce() }; return try {
        when {
            !Shizuku.pingBinder() -> if (allowed(ctx)) "Shizuku diizinkan — menunggu koneksi" else "Shizuku tidak aktif"
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED && !allowed(ctx) -> "Izin Shizuku belum diberikan"
            service != null -> "Shizuku terhubung"
            binding -> "Menghubungkan Shizuku..."
            else -> "Shizuku siap"
        }
    } catch (_: Throwable) { if (allowed(ctx)) "Shizuku diizinkan — menunggu koneksi" else "Shizuku tidak aktif" } }

    fun setBypass(b: Boolean) { if (bypass == b) return; bypass = b; val ctx = appCtx; val s = lastSettings; if (ctx != null && s != null) apply(ctx, s) } fun apply(ctx: Context, s: Settings) { lastSettings = s
        appCtx = ctx.applicationContext
        addListenersOnce()
        val smart = floatArrayOf(3f, 2.5f, 1.5f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0f)
        val smartScale = if (s.smartDynamicBass) s.smartBassLevel.coerceIn(0f, 100f) / 100f else 0f
        val eqActive = s.eqOn || s.autoEqOn
        val gains = FloatArray(10) { i ->
            (if (eqActive) s.eqGains.getOrElse(i) { 0f } else 0f) + smart[i] * smartScale
        }
        pending = Pending(
            gains = gains,
            enabled = s.systemWide && !s.bitPerfect && !bypass,
            bass = (s.bass.coerceIn(0f, 100f) * 10f).toInt(),
            preampMb = (s.preamp.coerceIn(-12f, 12f) * 100f).toInt()
        )
        if (pending?.enabled == true) ensureBound()
        handler.removeCallbacks(sendRunnable)
        // Matikan langsung; geser slider dikoalesi 60 ms agar binder tidak dibanjiri.
        if (pending?.enabled != true) sendNow() else handler.postDelayed(sendRunnable, 60L)
    }

    private fun sendNow() {
        val p = pending ?: return
        val svc = service ?: return
        val key = p.key()
        if (key == lastKey) return
        try {
            svc.apply(p.gains, p.enabled, p.bass, p.preampMb)
            lastKey = key
        } catch (t: Throwable) {
            Log.w("MplayerSystemEq", "kirim ke layanan gagal", t)
            service = null; binding = false; lastKey = null
            if (p.enabled) ensureBound()
        }
    }

    private fun addListenersOnce() {
        if (listenersAdded) return
        listenersAdded = true
        try {
            Shizuku.addBinderReceivedListenerSticky {
                if (pending?.enabled == true) ensureBound()
            }
            Shizuku.addBinderDeadListener { service = null; binding = false; lastKey = null }
            Shizuku.addRequestPermissionResultListener { _, grantResult ->
                if (grantResult == PackageManager.PERMISSION_GRANTED && pending?.enabled == true) ensureBound()
            }
        } catch (t: Throwable) { Log.w("MplayerSystemEq", "daftar listener gagal", t) }
    }

    fun connect(ctx: Context) { appCtx = ctx.applicationContext; addListenersOnce(); bindAttempts = 0; if (service == null && binding) { binding = false; handler.removeCallbacks(bindTimeout); try { lastArgs?.let { Shizuku.unbindUserService(it, connection, true) } } catch (_: Throwable) {} }; ensureBound() } private fun ensureBound() {
        val ctx = appCtx ?: return
        if (service != null || binding) return
        try {
            if (!Shizuku.pingBinder()) return
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED && !allowed(ctx)) {
                Shizuku.requestPermission(284)
                return
            }
            binding = true; bindAttempts++; handler.removeCallbacks(bindTimeout); handler.postDelayed(bindTimeout, 8000L)
            val args = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, SystemEqService::class.java.name))
                .daemon(true).debuggable(false).processNameSuffix("alleq").version(286); lastArgs = args
            Shizuku.bindUserService(args, connection)
        } catch (t: Throwable) {
            binding = false
            Log.w("MplayerSystemEq", "bind Shizuku gagal", t)
        }
    }
}
