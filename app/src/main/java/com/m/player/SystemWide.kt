package com.m.player

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.IBinder
import android.util.Log
import rikka.shizuku.Shizuku

/** Layanan Shizuku: jalan di proses shell, memasang efek ke sesi audio global 0 (system-wide, pola allEQ). */
class SystemEqService : ISystemEq.Stub() {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private val freqs = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    override fun apply(gainsDb: FloatArray, enabled: Boolean, viper: Boolean) {
        try {
            if (!enabled) { eq?.enabled = false; bass?.enabled = false; virt?.enabled = false; return }
            val e = eq ?: Equalizer(1000, 0).also { eq = it }
            val range = e.bandLevelRange
            for (band in 0 until e.numberOfBands.toInt()) {
                val hz = e.getCenterFreq(band.toShort()) / 1000f
                var best = 0; var bestDist = Float.MAX_VALUE
                for (i in freqs.indices) { val d = kotlin.math.abs(kotlin.math.ln(hz / freqs[i])); if (d < bestDist) { bestDist = d; best = i } }
                val mb = ((gainsDb.getOrElse(best) { 0f }) * 100f).toInt().coerceIn(range[0].toInt(), range[1].toInt())
                e.setBandLevel(band.toShort(), mb.toShort())
            }
            e.enabled = true
            val b = bass ?: BassBoost(1000, 0).also { bass = it }
            if (b.strengthSupported) b.setStrength(if (viper) 600 else 0)
            b.enabled = viper
            val v = virt ?: Virtualizer(1000, 0).also { virt = it }
            if (v.strengthSupported) v.setStrength(if (viper) 500 else 0)
            v.enabled = viper
        } catch (t: Throwable) { Log.w("MplayerSystemEq", "apply gagal", t) }
    }

    override fun destroy() {
        try { eq?.release(); bass?.release(); virt?.release() } catch (_: Throwable) {}
        eq = null; bass = null; virt = null
        System.exit(0)
    }
}

/** Klien system-wide: toggle sederhana, izin + bind Shizuku, kirim kurva EQ + Viper. */
object SystemWide {
    private var service: ISystemEq? = null
    private var binding = false
    private var pending: Triple<FloatArray, Boolean, Boolean>? = null
    private var listenerAdded = false
    private var appCtx: Context? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = ISystemEq.Stub.asInterface(binder); binding = false
            pending?.let { service?.apply(it.first, it.second, it.third) }
        }
        override fun onServiceDisconnected(name: ComponentName?) { service = null; binding = false }
    }

    fun apply(ctx: Context, s: Settings) {
        appCtx = ctx.applicationContext
        val viperCurve = floatArrayOf(5f, 4.5f, 3f, 1.5f, 0f, 1f, 1.5f, 2f, 3.5f, 4f)
        val gains = FloatArray(10) { i ->
            val src = if (s.eqGains.isEmpty()) 0f else s.eqGains[(i * s.eqGains.size / 10).coerceAtMost(s.eqGains.size - 1)]
            ((if (s.eqOn) src else 0f) + (if (s.viper) viperCurve[i] else 0f) + (if (s.smartDynamicBass) floatArrayOf(3f, 2.5f, 1.5f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0f)[i] else 0f) + s.bass.coerceIn(0f, 100f) / 100f * floatArrayOf(6f, 5f, 3.5f, 2f, 0.5f, 0f, 0f, 0f, 0f, 0f)[i]).coerceIn(-15f, 15f)
        }
        pending = Triple(gains, s.systemWide, s.viper || s.smartDynamicBass)
        if (!s.systemWide) { try { service?.apply(gains, false, s.viper) } catch (_: Throwable) {}; return }
        ensureBound(ctx)
        try { service?.apply(gains, true, s.viper || s.smartDynamicBass) } catch (_: Throwable) { service = null; ensureBound(ctx) }
    }

    private fun ensureBound(ctx: Context) {
        if (service != null || binding) return
        try {
            if (!Shizuku.pingBinder()) return
            if (!listenerAdded) {
                listenerAdded = true
                Shizuku.addRequestPermissionResultListener { _, result ->
                    if (result == PackageManager.PERMISSION_GRANTED) appCtx?.let { ensureBound(it) }
                }
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) { Shizuku.requestPermission(283); return }
            binding = true
            val args = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, SystemEqService::class.java.name))
                .daemon(false).processNameSuffix("systemeq").debuggable(false).version(1)
            Shizuku.bindUserService(args, connection)
        } catch (t: Throwable) { binding = false; Log.w("MplayerSystemEq", "bind Shizuku gagal", t) }
    }
}
