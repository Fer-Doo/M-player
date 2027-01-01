package com.m.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.media.audiofx.PresetReverb
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import kotlin.math.exp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.sky70.garamplayer.RustEngine

/**
 * Jalur putar alternatif Engine Garam (Rust: Symphonia decode -> DSP ->
 * AAudio), dipasang dari libgaram_engine.so Garam Player 16.136.
 *
 * Pola Garam asli: engine mandiri, bukan sisipan ExoPlayer. ExoPlayer
 * tetap memegang antrean/MediaSession/notifikasi/lirik sebagai cermin
 * (volume 0) selama Garam aktif; transport UI diarahkan ke sini.
 * Gagal open/error di tengah = failover ke ExoPlayer (lihat App).
 * Toggle default OFF; OFF = perilaku persis 11.13.
 */
object Garam {
    private const val TAG = "MplayerGaram"
    private val engine = RustEngine()
    private val main = Handler(Looper.getMainLooper())

    val available: Boolean get() = RustEngine.isAvailable()
    /** True bila lagu saat ini benar-benar diputar Garam. */
    var active by mutableStateOf(false); private set
    var playing by mutableStateOf(false); private set
    var songId by mutableStateOf(-1L); private set
    var durationMs by mutableStateOf(0L); private set
    var streamInfo by mutableStateOf(""); private set
    var lastError by mutableStateOf("")
    // True kalau lagu terakhir ditolak karena codec/format tidak didukung
    // engine. Itu bukan kegagalan: jalur ExoPlayer dipakai dan statusnya
    // netral, bukan "Garam gagal".
    var unsupportedFormat by mutableStateOf(false); private set
    // Ekstensi yang sudah terbukti tidak didukung sesi ini: tidak dicoba
    // lagi supaya tidak buang waktu dan tidak memunculkan status berulang.
    private val unsupportedExts = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    /** Rantai gain terakhir yang dikirim ke native, untuk status UI. */
    var gainInfo by mutableStateOf(""); private set

    /** Dipanggil di main thread saat lagu selesai / engine error. */
    /** Guard seek cermin ExoPlayer agar tidak memantul ke Garam. */
    @Volatile var syncing = false
    var onCompletion: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    init {
        engine.setListener(object : RustEngine.Listener {
            override fun onCompletion() {
                Log.w(TAG, "completion songId=$songId")
                main.post { playing = false; onCompletion?.invoke() }
            }
            override fun onError(message: String) {
                Log.w(TAG, "error: $message")
                main.post { lastError = message; onError?.invoke(message) }
            }
        })
    }

    private val freqs = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    // Aset AutoEQ Garam: nama \t preamp \t 10 gain band (oratory1990).
    private var autoEq: Map<String, Pair<Float, List<Float>>>? = null
    /** Kurva AutoEQ (preamp + 10 gain) untuk preset, dipakai juga jalur Exo. */
    fun autoEqCurve(ctx: Context, name: String): Pair<Float, List<Float>>? = autoEqOf(ctx, name)
    private fun autoEqOf(ctx: Context, name: String): Pair<Float, List<Float>>? {
        if (autoEq == null) {
            autoEq = try {
                ctx.assets.open("autoeq_index.txt").bufferedReader().useLines { lines ->
                    lines.mapNotNull { line ->
                        val p = line.split("\t")
                        if (p.size < 3) null else {
                            val pre = p[1].toFloatOrNull() ?: return@mapNotNull null
                            val gains = p[2].split(",").mapNotNull { it.toFloatOrNull() }
                            if (gains.size < 10) null else p[0] to (pre to gains.take(10))
                        }
                    }.toMap()
                }
            } catch (e: Exception) {
                Log.w(TAG, "aset AutoEQ gagal dibaca", e); emptyMap()
            }
            Log.w(TAG, "AutoEQ termuat ${autoEq?.size} preset")
        }
        return autoEq?.get(name)
    }

    // Hall -> convolver IR Garam: IR sintetis (noise meluruh eksponensial,
    // deterministik) ditulis ke cache lalu dimuat native. Gagal muat =
    // convolver mati, playback tetap jalan (fail-open).
    private var irKey = ""
    private fun hallIr(ctx: Context, preset: Int): String? {
        val (name, secs, decay) = when (preset) {
            PresetReverb.PRESET_SMALLROOM.toInt() -> Triple("kecil", 0.8f, 6f)
            PresetReverb.PRESET_MEDIUMROOM.toInt() -> Triple("sedang", 1.4f, 4.5f)
            PresetReverb.PRESET_MEDIUMHALL.toInt() -> Triple("aula", 2.2f, 3.5f)
            PresetReverb.PRESET_LARGEHALL.toInt() -> Triple("besar", 3.2f, 2.8f)
            else -> return null
        }
        val f = File(ctx.cacheDir, "garam-ir-$name.wav")
        if (f.isFile && f.length() > 1000) return f.absolutePath
        return try {
            val sr = 44100; val frames = (sr * secs).toInt()
            val data = ByteArray(frames * 4)
            var seed = 0x2545F491
            fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 9) and 0xFFFF) / 32768f - 1f }
            var lpL = 0f; var lpR = 0f
            for (i in 0 until frames) {
                val env = exp(-decay * i / frames.toFloat()) * (1f - exp(-i / 220f))
                lpL += 0.35f * (rnd() - lpL); lpR += 0.35f * (rnd() - lpR)
                val l = (lpL * env * 0.7f * 32767).toInt().coerceIn(-32768, 32767)
                val r = (lpR * env * 0.7f * 32767).toInt().coerceIn(-32768, 32767)
                data[i * 4] = (l and 0xFF).toByte(); data[i * 4 + 1] = (l shr 8).toByte()
                data[i * 4 + 2] = (r and 0xFF).toByte(); data[i * 4 + 3] = (r shr 8).toByte()
            }
            FileOutputStream(f).use { out ->
                fun w32(v: Int) { out.write(v and 0xFF); out.write(v shr 8 and 0xFF); out.write(v shr 16 and 0xFF); out.write(v shr 24 and 0xFF) }
                fun w16(v: Int) { out.write(v and 0xFF); out.write(v shr 8 and 0xFF) }
                out.write("RIFF".toByteArray()); w32(36 + data.size); out.write("WAVEfmt ".toByteArray())
                w32(16); w16(1); w16(2); w32(sr); w32(sr * 4); w16(4); w16(16)
                out.write("data".toByteArray()); w32(data.size); out.write(data)
            }
            f.absolutePath
        } catch (e: Exception) { Log.w(TAG, "IR hall gagal dibuat", e); null }
    }

    /**
     * Teruskan kurva EQ + preset AutoEQ + ReplayGain Mplayer ke DSP Garam.
     * Bila nama preset cocok dengan aset AutoEQ, kurva+preamp AutoEQ asli
     * yang dipakai (bukan pendekatan 5 anchor preset perangkat lama).
     */
    private var lastCtx: Context? = null
    private var lastSettings: Settings? = null
    private var lastRgDb: Float? = null
    private var bypass = false
    // A/B hold-press: bypass MEQ di jalur Garam juga (bukan cuma SystemWide).
    fun setBypass(b: Boolean) { bypass = b; val c = lastCtx ?: return; val s = lastSettings ?: return; applySettings(c, s, lastRgDb) }
    fun applySettings(ctx: Context, s0: Settings, rgDb: Float?) {
        lastCtx = ctx.applicationContext; lastSettings = s0; lastRgDb = rgDb
        // Preset hanya bila toggle-nya on; bypass A/B mematikan semua MEQ.
        val s = if (bypass) s0.copy(eqOn=false, autoEqOn=false, smartDynamicBass=false, viper=false, engineTone=false, reverbPreset=-1, compressor=false, limiter=false, bass=0f, virt=0f, preamp=0f) else s0; SystemWide.apply(ctx, s)
        if (!available) return
        val auto = if (s.autoEqOn) autoEqOf(ctx, s.presetName) else null
        val gains = auto?.second ?: if (s.eqOn) resample(s.eqGains, 10) else List(10) { 0f } // preset off = gains preset tidak masuk DSP
        val eqActive = (s.eqOn || auto != null) && !s.bitPerfect
        // 11.17 akar "Garam pelan" setting Surat (EQ manual OFF, AutoEQ
        // OFF, Bass/Virt/Keras 0): preamp setting -3 dB (sisa preset
        // HD 600) tetap dikirim ke Garam walau tidak ada EQ yang hidup,
        // sedangkan jalur Exo + DSP Rust sisipan saat itu passthrough
        // 0 dB. Preamp hanya milik kurva yang hidup: dua-duanya mati =
        // preamp 0 di kedua jalur.
        val basePreamp = when {
            auto != null -> auto.first
            s.eqOn -> s.preamp
            else -> 0f
        }
        // Samakan loudness dengan jalur ExoPlayer: preamp AutoEQ HD 600
        // -7,5 dB vs referensi Exo -3 dB (s.preamp), slider Keras suara
        // (loudnessDb, s.d. +10 dB LoudnessEnhancer di Exo) diteruskan.
        // Kompensasi = selisih preamp AutoEQ thd referensi (maks +6 dB)
        // + loudnessDb; total maks +12 dB (cap lama +8 memotong Keras
        // suara di atas +3,5 dB saat AutoEQ hidup) dijaga limiter.
        val makeup = if (s.bitPerfect) 0f else
            ((if (auto != null) (s.preamp - basePreamp).coerceIn(0f, 6f) else 0f) +
                s.loudnessDb.coerceIn(0f, 10f)).coerceAtMost(12f)
        val preamp = basePreamp + makeup
        val viper = s.viper && s.garamEngine && !s.bitPerfect; /* Viper terpisah dari DSP+ */ val smart = s.smartDynamicBass && !s.bitPerfect; val viperCurve = floatArrayOf(5f, 4.5f, 3f, 1.5f, 0f, 1f, 1.5f, 2f, 3.5f, 4f).mapIndexed { i, v -> (if (viper) v else 0f) + if (smart) floatArrayOf(3f, 2.5f, 1.5f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0f)[i] else 0f }.toFloatArray(); val dspOn = !s.bitPerfect &&
            (eqActive || preamp != 0f || s.bass > 0f || s.virt > 0f ||
                s.reverbPreset >= 0 || s.limiter || s.compressor || s.engineTone || viper || s.smartDynamicBass)
        engine.setPreampDb(if (s.bitPerfect) 0f else preamp - if (viper) 3f else 0f)
        // Slider Bass = trim anti-tumpuk di Garam: 0..100 -> 0..+6 dB,
        // dikurangi separuh boost bass kurva aktif (AutoEQ HD 600 +6,9 dB
        // @31 Hz -> bass 100 efektif +6-3,5=+2,5 dB, bukan +10 dB dobel).
        val curveBass = if (eqActive) (gains.firstOrNull() ?: 0f).coerceAtLeast(0f) else 0f
        val bassTrimDb = (s.bass.coerceIn(0f, 100f) * 0.06f - curveBass * 0.5f)
            .coerceIn(0f, 6f)
        // EngineTone: auto balance bass-treble bening, treble mengikuti bass dan anti-tumpuk kurva AutoEQ perangkat.
        val curveTreble = if (eqActive) (gains.lastOrNull() ?: 0f) else 0f; val engineToneTrebleDb = ((if (s.engineTone) 0.8f else 0f) + bassTrimDb * 0.35f - curveTreble.coerceAtLeast(0f) * 0.5f + (-curveTreble).coerceAtLeast(0f) * 0.25f).coerceIn(0f, 2.5f); engine.setToneDb(if (s.bitPerfect) 0f else bassTrimDb, 0f, if (s.bitPerfect || !s.engineTone) 0f else engineToneTrebleDb)
        engine.setEqMode(RustEngine.EQ_MODE_PARAMETRIC)
        for (i in 0 until 10) {
            val type = when (i) {
                0 -> RustEngine.FILTER_LOW_SHELF
                9 -> RustEngine.FILTER_HIGH_SHELF
                else -> RustEngine.FILTER_PEAKING
            }
            engine.setParametricBand(
                i, eqActive || viper || smart, type, freqs[i],
                ((if (eqActive) gains.getOrElse(i) { 0f } else 0f) + if (viper || smart) viperCurve[i] else 0f).coerceIn(-20f, 20f), 1.41f
            )
        }
        // Compressor Garam tidak ada padanannya di Exo (chip Pembatas
        // puncak di Exo hanya headroom + cap volume). Threshold -18
        // ratio 3 menekan program tipikal ~3-4 dB; makeup +4,5 dB
        // mengembalikan loudness rata-rata, limiter menjaga puncak.
        engine.setCompressor((s.compressor || viper || smart) && !s.bitPerfect, if (smart) -24f else if (viper) -20f else -18f, if (smart) 2f else if (viper) 2.5f else 3f, if (viper || smart) 10f else 12f, if (smart) 220f else if (viper) 180f else 140f, if (viper || smart) 5f else 4.5f)
        // Limiter wajib aktif bila ada makeup gain, sebagai pengaman
        // clipping puncak EQ; tanpa makeup ikuti setting pengguna.
        // Ceiling -0,3 dB (sebelumnya -0,8) menyamai cap volume Exo
        // 0,95 (-0,45 dB) agar limiter tidak ikut mengecilkan loudness.
        engine.setLimiter((s.limiter || makeup > 0f || viper || smart) && !s.bitPerfect, 0f, -0.3f, 80f)
        engine.setBalance(0f)
        // Virtualizer Mplayer -> stereo width Garam: 0..100 -> 100..200%.
        engine.setStereoWidth(if (s.bitPerfect) 100f else 100f + maxOf(s.virt.coerceIn(0f, 100f), if (viper) 60f else 0f))
        engine.setCrossfeed(false, 0.5f)
        // Suasana Hall / Preset Ruang -> convolver IR Garam (IR sintetis).
        val hallOn = !s.bitPerfect && (s.reverbPreset >= 0 || viper); val firPreset = if (s.reverbPreset >= 0) s.reverbPreset else when (s.viperFir) { "hall" -> PresetReverb.PRESET_MEDIUMHALL.toInt(); "club" -> PresetReverb.PRESET_MEDIUMROOM.toInt(); else -> PresetReverb.PRESET_SMALLROOM.toInt() }
        if (hallOn) {
            val key = "fir-$firPreset-${if (viper) s.viperFir else ""}"
            if (key != irKey) {
                val path = hallIr(ctx, firPreset)
                val rc = if (path != null) engine.loadIr(path) else -1
                Log.w(TAG, "convolver hall preset=${s.reverbPreset} loadIr rc=$rc info=${engine.irInfo()} err=${engine.irError()}")
                irKey = if (rc == 0 || !engine.irInfo().isNullOrBlank()) key else ""
            }
            engine.setConvolver(irKey.isNotEmpty(),
                (if (s.convName.isNotBlank()) s.convMix / 100f else if (viper) when (s.viperFir) { "hall" -> 0.30f; "club" -> 0.25f; "vocal" -> 0.12f; else -> 0.18f } else 0.35f).coerceIn(0f, 1f))
        } else { irKey = ""; engine.setConvolver(false, 0f) } // Viper/hall off = mati total, mix 0
        val rgOn = s.replayGain && !s.bitPerfect && rgDb != null
        // Prefs RG eksplisit seperti Garam asli (preamp 0, anti-clip):
        // sebelumnya tidak pernah diset, default native tidak diketahui.
        engine.setReplayGainPrefs(0f, true)
        // Selaraskan dengan Exo: faktor volume Exo hanya meredam
        // (gain RG positif dibatasi 0 dB), jadi Garam pun hanya
        // menerima gain RG negatif agar A/B tidak beda loudness.
        val rgApplied = if (rgOn) (rgDb ?: 0f).coerceAtMost(0f) else null
        engine.setReplayGain(rgOn, rgApplied ?: Float.NaN, Float.NaN)
        engine.setDspEnabled(dspOn)
        gainInfo = "preamp ${signedDb(basePreamp)} + makeup ${signedDb(makeup)} = " +
            "${signedDb(preamp)} dB · Keras ${signedDb(s.loudnessDb)} dB · " +
            "bass trim ${signedDb(bassTrimDb)} dB · RG ${rgApplied?.let { signedDb(it) + " dB" } ?: "—"} · " +
            "limiter ${if ((s.limiter || makeup > 0f) && !s.bitPerfect) "−0,3 dB" else "mati"} · output 100%"
        Log.w(TAG, "applySettings dsp=$dspOn eqOn=${s.eqOn} preset=${s.presetName} " +
            "autoEq=${auto != null} eqManual=${s.eqOn} bassTrim=$bassTrimDb virt=${s.virt} hall=${s.reverbPreset} preamp=$basePreamp+$makeup=$preamp loud=${s.loudnessDb} " +
            "comp=${s.compressor}(makeup+4.5) limiter=${s.limiter || makeup > 0f}(ceil-0.3) " +
            "rg=$rgApplied bitPerfect=${s.bitPerfect}")
    }

    /**
     * Buka + putar lagu lokal lewat Garam. False = pemanggil failover
     * ke ExoPlayer. [startMs] untuk pindah jalur di tengah lagu.
     */
    fun openAndPlay(ctx: Context, song: Song, s: Settings, rgDb: Float?, startMs: Long = 0): Boolean {
        if (!available) { lastError = RustEngine.lastError() ?: "library Garam tidak tersedia"; return false }
        if (song.path.isBlank()) { lastError = "path file kosong"; return false }
        val ext = extOf(song)
        if (ext in unsupportedExts) {
            unsupportedFormat = true
            lastError = "Format/codec tidak didukung DSP+"
            active = false; playing = false
            return false
        }
        engine.setOutputTarget(0) // AAudio; USB DAC menyusul
        // Skala native PERSEN, bukan 0..1: Garam asli default
        // rust_ext_volume=100 (AppPrefs), seekbar UI +100, nilai int
        // itu yang dikirim ke setOutputVolume (smali RustEq.pushAll).
        // 11.14-11.17 mengirim 1f = output 1% (-40 dB): akar Garam
        // pelan walau makeup +10 dB.
        engine.setOutputVolume(100f)
        val info = engine.open(song.path)
        if (!info.ok) {
            lastError = info.shortReason()
            unsupportedFormat = info.errorCode == RustEngine.ERR_UNSUPPORTED
            if (unsupportedFormat) unsupportedExts.add(ext)
            Log.w(TAG, "open gagal id=${song.id} code=${info.errorCode} ${info.shortReason()}")
            active = false; playing = false
            return false
        }
        unsupportedFormat = false
        applySettings(ctx, s, rgDb)
        if (startMs > 0) engine.seekTo(startMs)
        engine.play()
        active = true; playing = true; songId = song.id
        durationMs = if (info.durationMs > 0) info.durationMs else song.duration
        val rate = engine.streamRate()
        streamInfo = buildString {
            append("DSP+")
            if (info.sampleRate > 0) append(" · ${info.sampleRate} Hz")
            if (info.channels > 0) append(" · ${info.channels} kanal")
            if (info.bitsPerSample > 0) append(" · ${info.bitsPerSample}-bit")
            if (rate > 0) append(" · stream $rate Hz")
        }
        lastError = ""
        Log.w(TAG, "open ok id=${song.id} sr=${info.sampleRate} ch=${info.channels} " +
            "bits=${info.bitsPerSample} dur=$durationMs startMs=$startMs")
        return true
    }

    fun play() { if (active) { engine.play(); playing = true } }
    fun pause() { if (active) { engine.pause(); playing = false } }
    fun seekTo(ms: Long) { if (active) engine.seekTo(ms.coerceAtLeast(0)) }
    fun positionMs(): Long = if (active) engine.positionMs().coerceAtLeast(0) else 0L
    fun isPlayingNative(): Boolean = active && engine.isPlaying()

    /** Hentikan jalur Garam total (toggle OFF / failover). */
    fun stop() {
        if (active || playing) Log.w(TAG, "stop songId=$songId pos=${positionMs()}")
        engine.stop()
        active = false; playing = false; songId = -1L; durationMs = 0L; streamInfo = ""
    }
}
