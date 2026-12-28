@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.m.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import android.util.Log
import java.nio.ByteBuffer

/**
 * Mesin DSP Rust (native/dsp): EQ parametrik rantai biquad RBJ, 10 band,
 * preamp, koefisien dihaluskan per sampel. Default OFF; saat ON kurva EQ
 * pengguna dipetakan ke band parametrik dan Equalizer Android dimatikan
 * (lihat AudioFx.apply) agar tidak dobel. Bit-perfect mematikan semuanya.
 */
object RustDsp {
    @Volatile var available: Boolean = false
        private set
    /** True hanya bila EQ Rust benar-benar harus memproses sampel. */
    @Volatile var active: Boolean = false
        private set
    /** Fail-open: sekali native gagal, processor jadi passthrough permanen. */
    @Volatile var broken: Boolean = false
    private var shared: Long = 0

    init {
        try {
            System.loadLibrary("mplayer_dsp")
            shared = nativeCreateShared()
            available = shared != 0L
        } catch (e: Throwable) {
            available = false
        }
    }

    external fun nativeCreateShared(): Long
    external fun nativeDestroyShared(handle: Long)
    external fun nativeSetParams(handle: Long, enabled: Boolean, preampDb: Float, bands: FloatArray)
    external fun nativeCreateEngine(shared: Long): Long
    external fun nativeDestroyEngine(handle: Long)
    external fun nativeReset(handle: Long)
    external fun nativeProcess(
        handle: Long, buffer: ByteBuffer, offset: Int, length: Int,
        channels: Int, encoding: Int, sampleRate: Int
    )

    fun createEngine(): Long = if (available) nativeCreateEngine(shared) else 0

    private val freqs = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    /** Terapkan setting ke snapshot Rust. Dipanggil dari AudioFx.apply. */
    fun applySettings(s: Settings, effGains: List<Float> = s.eqGains, effPreamp: Float = s.preamp) {
        if (!available) return
        // Toggle Rust sendiri berarti EQ parametrik jalan, walau saklar
        // Equalizer lama mati (kasus screenshot Surat: Rust ON, EQ OFF).
        val active = s.rustDsp && !s.bitPerfect && (s.eqOn || s.autoEqOn)
        this.active = active && !broken
        val gains = resample(effGains, 10)
        // Headroom limiter sama seperti jalur Equalizer Android lama.
        val peak = gains.maxOfOrNull { it + effPreamp } ?: 0f
        val headroom = if (s.limiter) (peak + s.loudnessDb + s.bass / 20f).coerceAtLeast(0f) else 0f
        val bands = FloatArray(40)
        for (i in 0 until 10) {
            bands[i * 4] = when (i) {
                0 -> 1f // low shelf
                9 -> 2f // high shelf
                else -> 0f // peaking
            }
            bands[i * 4 + 1] = freqs[i]
            bands[i * 4 + 2] = gains[i].coerceIn(-15f, 15f)
            bands[i * 4 + 3] = 1.41f // Q ~1 oktaf, jarak antar band
        }
        Log.w("MplayerDsp", "applySettings rustDsp=${s.rustDsp} bitPerfect=${s.bitPerfect} active=$active broken=$broken preamp=${effPreamp - headroom}")
        nativeSetParams(shared, active, effPreamp - headroom, bands)
    }
}

/** AudioProcessor Media3 yang menjalankan EQ Rust di tempat (in-place).
 *
 * Kontrak BaseAudioProcessor 1.5.1 (diverifikasi dari AAR asli +
 * simulasi pipeline di JVM): input SELALU dikonsumsi habis, output
 * SELALU persis sebesar input, getOutput mengembalikan buffer yang
 * disiapkan replaceOutputBuffer. Kegagalan apa pun di jalur native
 * tidak boleh melempar ke pipeline: fail-open jadi passthrough.
 *
 * Pelajaran 11.12: JANGAN sentuh output buffer di onConfigure.
 * configure() boleh dipanggil saat stream lama masih mengalir
 * (format lagu berikutnya), dan replaceOutputBuffer di sana menghapus
 * pending output yang masih dirujuk pipeline lama.
 */
class RustEqProcessor : BaseAudioProcessor() {
    private var engine: Long = RustDsp.createEngine()
    private var loggedFirstActive = false
    private var bytesSinceLog = 0L
    private var maxNativeMs = 0L

    override fun onConfigure(input: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (engine == 0L) engine = RustDsp.createEngine()
        Log.w("MplayerDsp", "configure sr=${input.sampleRate} ch=${input.channelCount} enc=${input.encoding} engine=$engine active=${RustDsp.active}")
        if (engine == 0L || input.channelCount <= 0 || input.sampleRate <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return when (input.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_FLOAT -> input
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val out = replaceOutputBuffer(remaining)
        if (out === inputBuffer) {
            // put(ByteBuffer) melempar bila sumber == tujuan; data sudah
            // di tempatnya, tegaskan jendela output dan konsumsi input.
            out.position(0)
            out.limit(remaining)
            inputBuffer.position(inputBuffer.limit())
            return
        }
        out.clear()
        out.put(inputBuffer) // mengonsumsi input habis, syarat pipeline
        out.flip()
        if (!RustDsp.active || RustDsp.broken || engine == 0L || !out.isDirect) return
        val encoding = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> 0
            C.ENCODING_PCM_24BIT -> 1
            C.ENCODING_PCM_32BIT -> 2
            C.ENCODING_PCM_FLOAT -> 3
            else -> -1
        }
        if (encoding < 0) return
        val bytesPerSample = if (encoding == 0) 2 else if (encoding == 1) 3 else 4
        val frameSize = bytesPerSample * inputAudioFormat.channelCount
        val wholeFrames = if (frameSize > 0) remaining / frameSize * frameSize else 0
        if (wholeFrames == 0) return
        try {
            if (!loggedFirstActive) {
                loggedFirstActive = true
                Log.w("MplayerDsp", "queueInput aktif pertama bytes=$remaining sr=${inputAudioFormat.sampleRate} ch=${inputAudioFormat.channelCount} enc=$encoding")
            }
            val t0 = System.nanoTime()
            RustDsp.nativeProcess(
                engine, out, 0, wholeFrames,
                inputAudioFormat.channelCount, encoding, inputAudioFormat.sampleRate
            )
            val ms = (System.nanoTime() - t0) / 1_000_000
            if (ms > maxNativeMs) maxNativeMs = ms
            bytesSinceLog += remaining
            // Bukti berkala tanpa spam: tiap ~5 detik audio stereo 44.1k.
            if (bytesSinceLog >= 882_000L) {
                Log.w("MplayerDsp", "mengalir bytes=$bytesSinceLog maxNativeMs=$maxNativeMs broken=${RustDsp.broken}")
                bytesSinceLog = 0
                maxNativeMs = 0
            }
        } catch (e: Throwable) {
            Log.w("MplayerDsp", "nativeProcess gagal, fail-open passthrough", e)
            RustDsp.broken = true
        } finally {
            out.position(0)
            out.limit(remaining)
        }
    }

    override fun onFlush() {
        loggedFirstActive = false
        bytesSinceLog = 0
        if (engine != 0L) try { RustDsp.nativeReset(engine) } catch (e: Throwable) {
            Log.w("MplayerDsp", "nativeReset flush gagal", e); RustDsp.broken = true
        }
    }

    override fun onReset() {
        if (engine != 0L) try { RustDsp.nativeReset(engine) } catch (e: Throwable) {
            Log.w("MplayerDsp", "nativeReset reset gagal", e); RustDsp.broken = true
        }
    }
}
