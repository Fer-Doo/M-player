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
import android.os.SystemClock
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

/**
 * Klien allEQ via API Shizuku: listener sekali daftar, debounce slider, dedupe kiriman.
 *
 * Binder Shizuku dikirim asinkron lewat ShizukuProvider dan bindUserService kadang
 * tidak pernah memanggil onServiceConnected (RikkaApps/Shizuku #475). Karena itu
 * SETIAP fase connecting (menunggu binder, menunggu izin, bind, jeda retry) punya
 * watchdog: timeout -> retry/rebind terbatas (MAX_ATTEMPTS per ronde, MAX_ROUNDS
 * ronde, jeda COOLDOWN_MS) -> connecting dimatikan, tidak pernah nyangkut permanen.
 * Saat binder+izin siap (listener sticky, hasil izin, connect(), atau polling
 * status()) MEQ langsung jalan sesuai pending terakhir.
 */
object SystemWide {
    private data class Pending(val gains: FloatArray, val enabled: Boolean, val bass: Int, val preampMb: Int) {
        fun key() = gains.joinToString(",") { "%.2f".format(it) } + "|$enabled|$bass|$preampMb"
    }

    private const val TAG = "MplayerSystemEq"
    private const val BINDER_TIMEOUT_MS = 6_000L
    private const val BIND_TIMEOUT_MS = 35_000L // di atas starting timeout server Shizuku (30 dtk)
    private const val PERMISSION_TIMEOUT_MS = 15_000L
    private const val COOLDOWN_MS = 15_000L
    private const val MAX_ATTEMPTS = 3
    private const val MAX_ROUNDS = 2

    private var service: ISystemEq? = null
    private var binding = false
    private var connecting = false
    private var connectRequested = false
    private var permissionRequested = false
    private var bindAttempts = 0
    private var rounds = 0
    private var nextRetryAt = 0L
    private var lastArgs: Shizuku.UserServiceArgs? = null
    // Flag per-listener, hanya true SETELAH registrasi sukses; kegagalan dicoba
    // lagi pada init berikutnya (dulu satu flag diset sebelum try).
    private var binderReceivedAdded = false
    private var binderDeadAdded = false
    private var permissionAdded = false
    private var pending: Pending? = null
    private var lastKey: String? = null
    private var appCtx: Context? = null
    private var bypass = false
    private var lastSettings: Settings? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sendRunnable = Runnable { sendNow() }
    private val retryRunnable = Runnable { ensureBound() }
    private val watchdogRunnable = Runnable { onWatchdog() }
    private var watchdogPhase = ""

    private fun desired() = pending?.enabled == true || connectRequested

    private val connection: ServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = ISystemEq.Stub.asInterface(binder)
            binding = false; connecting = false; connectRequested = false
            bindAttempts = 0; rounds = 0; nextRetryAt = 0L; permissionRequested = false
            handler.removeCallbacks(watchdogRunnable); handler.removeCallbacks(retryRunnable)
            Log.i(TAG, "onServiceConnected"); lastKey = null; sendNow()
        }
        override fun onServiceDisconnected(name: ComponentName?) = onConnectionLost()
        override fun onBindingDied(name: ComponentName?) = onConnectionLost()
    }

    private fun onConnectionLost() {
        if (service == null && !binding && !connecting) return
        service = null; binding = false; lastKey = null
        handler.removeCallbacks(watchdogRunnable)
        if (desired()) retryOrExhaust("koneksi terputus") else connecting = false
    }

    /** Daftarkan listener sticky sedini mungkin; aman dipanggil berulang. */
    fun init(ctx: Context) {
        appCtx = ctx.applicationContext; SheveryNative.tryConnectAsync(ctx)
        addListenersOnce()
    }

    private fun allowed(ctx: Context?): Boolean =
        try { ctx?.checkSelfPermission("moe.shizuku.manager.permission.API_V23") == PackageManager.PERMISSION_GRANTED || SheveryNative.permissionGranted(ctx) }
        catch (_: Throwable) { false }

    fun status(ctx: Context? = appCtx): String {
        if (ctx != null) init(ctx)
        // Polling status ikut menyembuhkan: MEQ diinginkan tapi belum terhubung
        // dan jatah retry/cooldown memungkinkan -> coba lagi dari sini.
        if (desired() && service == null && !binding && !connecting) ensureBound()
        return try {
            when {
                service != null -> "Shizuku terhubung"
                binding || connecting -> "Menghubungkan Shizuku..."
                !Shizuku.pingBinder() ->
                    if (allowed(ctx)) "Shizuku diizinkan — menunggu koneksi" else "Shizuku tidak aktif"
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED && !allowed(ctx) ->
                    "Izin Shizuku belum diberikan"
                else -> "Shizuku siap"
            }
        } catch (_: Throwable) {
            if (allowed(ctx)) "Shizuku diizinkan — menunggu koneksi" else "Shizuku tidak aktif"
        }
    }

    fun setBypass(b: Boolean) {
        if (bypass == b) return
        bypass = b
        val ctx = appCtx; val s = lastSettings
        if (ctx != null && s != null) apply(ctx, s)
    }

    fun apply(ctx: Context, s: Settings) {
        lastSettings = s
        init(ctx)
        val smart = floatArrayOf(3f, 2.5f, 1.5f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0f)
        val smartScale = if (s.smartDynamicBass) s.smartBassLevel.coerceIn(0f, 100f) / 100f else 0f
        val eqActive = s.eqOn || s.autoEqOn
        val gains = FloatArray(10) { i ->
            (if (eqActive) s.eqGains.getOrElse(i) { 0f } else 0f) + smart[i] * smartScale
        }
        pending = Pending(
            gains = gains,
            enabled = s.systemWide && !s.bitPerfect && !bypass && (eqActive || smartScale > 0f || s.bass > 0f), // v47: preset/EQ off semua = MEQ tidak masuk DSP
            bass = (s.bass.coerceIn(0f, 100f) * 10f).toInt(),
            preampMb = if (eqActive) (s.preamp.coerceIn(-12f, 12f) * 100f).toInt() else 0
        )
        if (pending?.enabled == true) ensureBound()
        else if (!s.systemWide) {
            connectRequested = false
            handler.removeCallbacks(retryRunnable)
            if (!binding) { connecting = false; handler.removeCallbacks(watchdogRunnable) }
        }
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
            Log.w(TAG, "kirim ke layanan gagal", t)
            service = null; binding = false; lastKey = null
            if (desired()) retryOrExhaust("kirim gagal")
        }
    }

    private fun addListenersOnce() {
        if (!binderReceivedAdded) try {
            // sticky: binder yang sudah dikirim ShizukuProvider sebelum listener
            // terdaftar tetap memanggil callback ini seketika.
            Shizuku.addBinderReceivedListenerSticky {
                bindAttempts = 0; rounds = 0; nextRetryAt = 0L; permissionRequested = false
                if (watchdogPhase == "binder") handler.removeCallbacks(watchdogRunnable)
                // Termasuk connect() dari halaman Shizuku saat MEQ masih mati:
                // dulu jalur ini berhenti karena pending belum enabled.
                if (desired()) ensureBound()
            }
            binderReceivedAdded = true
        } catch (t: Throwable) { Log.w(TAG, "daftar binderReceived gagal", t) }
        if (!binderDeadAdded) try {
            Shizuku.addBinderDeadListener {
                service = null; binding = false; connecting = false; lastKey = null
                permissionRequested = false; bindAttempts = 0; rounds = 0; nextRetryAt = 0L
                handler.removeCallbacks(watchdogRunnable); handler.removeCallbacks(retryRunnable)
            }
            binderDeadAdded = true
        } catch (t: Throwable) { Log.w(TAG, "daftar binderDead gagal", t) }
        if (!permissionAdded) try {
            Shizuku.addRequestPermissionResultListener { _, grantResult ->
                permissionRequested = false
                if (watchdogPhase == "permission") handler.removeCallbacks(watchdogRunnable)
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindAttempts = 0; rounds = 0; nextRetryAt = 0L
                    if (desired()) ensureBound()
                } else connecting = false
            }
            permissionAdded = true
        } catch (t: Throwable) { Log.w(TAG, "daftar permission gagal", t) }
    }

    fun connect(ctx: Context) {
        init(ctx)
        connectRequested = true; permissionRequested = false
        bindAttempts = 0; rounds = 0; nextRetryAt = 0L
        handler.removeCallbacks(retryRunnable)
        if (service == null && binding) {
            binding = false
            handler.removeCallbacks(watchdogRunnable)
            try { lastArgs?.let { Shizuku.unbindUserService(it, connection, false) } } catch (_: Throwable) {}
        }
        ensureBound()
    }

    private fun scheduleWatchdog(phase: String, timeoutMs: Long) {
        if (watchdogPhase == phase && connecting) return
        handler.removeCallbacks(watchdogRunnable)
        watchdogPhase = phase
        handler.postDelayed(watchdogRunnable, timeoutMs)
    }

    private fun onWatchdog() {
        val phase = watchdogPhase; watchdogPhase = ""
        if (service != null || !connecting) return
        when (phase) {
            "permission" -> {
                permissionRequested = false; connecting = false
                if (desired()) ensureBound()
            }
            "bind" -> {
                binding = false
                try { lastArgs?.let { Shizuku.unbindUserService(it, connection, false) } } catch (_: Throwable) {}
                if (desired()) retryOrExhaust("bind timeout") else connecting = false
            }
            else -> if (desired()) retryOrExhaust("timeout fase $phase") else connecting = false
        }
    }

    /** Retry terbatas; bila jatah habis connecting dimatikan (tidak permanen). */
    private fun retryOrExhaust(reason: String) {
        bindAttempts++
        handler.removeCallbacks(retryRunnable)
        if (bindAttempts > MAX_ATTEMPTS) {
            binding = false; connecting = false; watchdogPhase = ""
            handler.removeCallbacks(watchdogRunnable)
            rounds++
            nextRetryAt = SystemClock.elapsedRealtime() + COOLDOWN_MS
            Log.w(TAG, "connecting menyerah ($reason), ronde $rounds/$MAX_ROUNDS")
            if (rounds < MAX_ROUNDS) handler.postDelayed(retryRunnable, COOLDOWN_MS)
            return
        }
        val backoff = 1_000L * bindAttempts
        connecting = true
        Log.w(TAG, "retry connecting ($reason) $bindAttempts/$MAX_ATTEMPTS dalam ${backoff}ms")
        handler.postDelayed(retryRunnable, backoff)
        watchdogPhase = ""
        scheduleWatchdog("retry", backoff + BINDER_TIMEOUT_MS)
    }

    private fun ensureBound() {
        val ctx = appCtx ?: return
        if (service != null || binding || !desired()) return
        val now = SystemClock.elapsedRealtime()
        if (bindAttempts > MAX_ATTEMPTS) {
            if (rounds < MAX_ROUNDS && now >= nextRetryAt) { bindAttempts = 0; nextRetryAt = 0L }
            else { connecting = false; return }
        }
        if (now < nextRetryAt) { connecting = false; return }
        try {
            if (!Shizuku.pingBinder()) {
                // Dulu return diam-diam: status menunggu koneksi selamanya.
                connecting = true
                scheduleWatchdog("binder", BINDER_TIMEOUT_MS)
                return
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED && !allowed(ctx)) {
                if (!permissionRequested) {
                    permissionRequested = true
                    connecting = true
                    scheduleWatchdog("permission", PERMISSION_TIMEOUT_MS)
                    Shizuku.requestPermission(284)
                }
                return
            }
            binding = true; connecting = true
            watchdogPhase = ""
            scheduleWatchdog("bind", BIND_TIMEOUT_MS)
            val args = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, SystemEqService::class.java.name))
                .daemon(true).debuggable(false).processNameSuffix("alleq").tag("alleq").version(1) // tag+versi stabil antar-rilis; naikkan versi hanya bila kontrak AIDL berubah
            lastArgs = args
            Log.i(TAG, "bindUserService tag=alleq version=1 peek=" + runCatching { Shizuku.peekUserService(args, connection) }.getOrDefault(-99) + " shevery=" + runCatching { ctx.packageManager.getPackageInfo("com.hamondev.shevery", 0); true }.getOrDefault(false) + " shizukuPkg=" + runCatching { ctx.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0); true }.getOrDefault(false)); Shizuku.bindUserService(args, connection)
        } catch (t: Throwable) {
            binding = false
            handler.removeCallbacks(watchdogRunnable); watchdogPhase = ""
            Log.w(TAG, "bind Shizuku gagal", t)
            if (desired()) retryOrExhaust("bind gagal") else connecting = false
        }
    }
}
