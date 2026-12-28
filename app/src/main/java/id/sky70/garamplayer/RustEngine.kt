package id.sky70.garamplayer

/**
 * Bridge JNI Engine Garam (libgaram_engine.so).
 *
 * Nama package/kelas/metode WAJIB persis seperti ini: simbol native-nya
 * `Java_id_sky70_garamplayer_RustEngine_*` (43 metode, diverifikasi dari
 * .so + smali Garam Player 16.136). Jangan rename, jangan obfuscate
 * (lihat proguard-rules.pro). Callback dari native masuk lewat
 * [onNativeCompletion]/[onNativeError] — nama itu juga terikat.
 *
 * Engine: Symphonia decode -> DSP (EQ grafis/parametrik, tone, balance,
 * stereo width, crossfeed, compressor, limiter, ReplayGain, convolver IR)
 * -> AAudio (output target 0) atau USB DAC UAC2 (target 1).
 */
class RustEngine {
    interface Listener {
        fun onCompletion()
        fun onError(message: String)
    }

    class Info {
        var ok: Boolean = false
        var errorCode: Int = ERR_GENERIC
        var sampleRate: Int = 0
        var channels: Int = 0
        var bitsPerSample: Int = 0
        var durationMs: Long = 0
        var detail: String? = null
        fun shortReason(): String = detail ?: describeError(errorCode, null)
    }

    @Volatile private var listener: Listener? = null
    fun setListener(l: Listener?) { listener = l }

    // Dipanggil dari thread native; nama persis.
    private fun onNativeCompletion() { listener?.onCompletion() }
    private fun onNativeError(message: String) {
        lastErrorText = message
        listener?.onError(message)
    }

    fun open(path: String): Info {
        val info = Info()
        if (!AVAILABLE || path.isEmpty()) {
            info.errorCode = ERR_GENERIC
            info.detail = if (!AVAILABLE) loadError else "Path kosong"
            return info
        }
        val code = try { nativeOpen(path) } catch (e: Throwable) { ERR_GENERIC }
        info.errorCode = code
        info.ok = code == OK
        if (info.ok) {
            lastErrorText = null
            info.sampleRate = safeInt { nativeSampleRate() }
            info.channels = safeInt { nativeChannels() }
            info.bitsPerSample = safeInt { nativeBitsPerSample() }
            info.durationMs = safeLong { nativeDurationMs() }
        } else {
            val detail = try { nativeLastOpenError() } catch (e: Throwable) { null }
            info.detail = describeError(code, detail)
            lastErrorText = info.detail
        }
        return info
    }

    fun play() = safe { nativePlay() }
    fun pause() = safe { nativePause() }
    fun stop() = safe { nativeStop() }
    fun seekTo(ms: Long) = safe { nativeSeek(ms) }
    fun positionMs(): Long = safeLong { nativePositionMs() }
    fun durationMs(): Long = safeLong { nativeDurationMs() }
    fun isPlaying(): Boolean = AVAILABLE && try { nativeIsPlaying() } catch (e: Throwable) { false }
    fun isDspActive(): Boolean = AVAILABLE && try { nativeIsDspActive() } catch (e: Throwable) { false }

    fun setDspEnabled(on: Boolean) = safe { nativeSetDspEnabled(on) }
    fun setEqMode(mode: Int) = safe { nativeSetEqMode(mode) }
    fun setGraphicBand(index: Int, gainDb: Float) = safe { nativeSetGraphicBand(index, gainDb) }
    fun setParametricBand(index: Int, enabled: Boolean, type: Int, freq: Float, gainDb: Float, q: Float) =
        safe { nativeSetParametricBand(index, enabled, type, freq, gainDb, q) }
    fun setPreampDb(db: Float) = safe { nativeSetPreampDb(db) }
    fun setToneDb(bass: Float, mid: Float, treble: Float) = safe { nativeSetToneDb(bass, mid, treble) }
    fun setBalance(v: Float) = safe { nativeSetBalance(v) }
    fun setStereoWidth(v: Float) = safe { nativeSetStereoWidth(v) }
    fun setCrossfeed(on: Boolean, level: Float) = safe { nativeSetCrossfeed(on, level) }
    fun setCompressor(on: Boolean, thresholdDb: Float, ratio: Float, attackMs: Float, releaseMs: Float, makeupDb: Float) =
        safe { nativeSetCompressor(on, thresholdDb, ratio, attackMs, releaseMs, makeupDb) }
    fun setLimiter(on: Boolean, inputDb: Float, ceilingDb: Float, releaseMs: Float) =
        safe { nativeSetLimiter(on, inputDb, ceilingDb, releaseMs) }
    fun setReplayGain(on: Boolean, gainDb: Float, peak: Float) = safe { nativeSetReplayGain(on, gainDb, peak) }
    fun setReplayGainPrefs(preampDb: Float, preventClipping: Boolean) =
        safe { nativeSetReplayGainPrefs(preampDb, preventClipping) }
    fun resetDsp() = safe { nativeResetDsp() }

    fun loadIr(path: String): Int =
        if (!AVAILABLE) ERR_GENERIC else try { nativeLoadIr(path) } catch (e: Throwable) { ERR_GENERIC }
    fun setConvolver(on: Boolean, mix: Float) = safe { nativeSetConvolver(on, mix) }
    fun clearIr() = safe { nativeClearIr() }
    fun irInfo(): String? = if (!AVAILABLE) null else try { nativeIrInfo() } catch (e: Throwable) { null }
    fun irError(): String? = if (!AVAILABLE) null else try { nativeIrError() } catch (e: Throwable) { null }

    /** 0 = AAudio, 1 = USB DAC (semantik Garam Player). */
    fun setOutputTarget(target: Int) = safe { nativeSetOutputTarget(target) }
    fun setOutputVolume(v: Float) = safe { nativeSetOutputVolume(v) }
    fun streamRate(): Int = safeInt(-1) { nativeStreamRate() }
    fun streamFormat(): Int = safeInt(-1) { nativeStreamFormat() }
    fun streamSharing(): Int = safeInt(-1) { nativeStreamSharing() }
    fun streamAttempt(): Int = safeInt(-1) { nativeStreamAttempt() }

    fun usbSetDevice(fd: Int, descriptor: ByteArray, name: String): Int =
        if (!AVAILABLE) ERR_GENERIC else try { nativeUsbSetDevice(fd, descriptor, name) } catch (e: Throwable) { ERR_GENERIC }
    fun usbClearDevice() = safe { nativeUsbClearDevice() }
    fun usbRates(): IntArray =
        if (!AVAILABLE) IntArray(0) else try { nativeUsbRates() ?: IntArray(0) } catch (e: Throwable) { IntArray(0) }
    fun usbStatus(): String? = if (!AVAILABLE) null else try { nativeUsbStatus() } catch (e: Throwable) { null }
    fun usbDeviceName(): String? = if (!AVAILABLE) null else try { nativeUsbDeviceName() } catch (e: Throwable) { null }
    fun usbDevicePresent(): Boolean = usbDeviceName() != null

    private inline fun safe(block: () -> Unit) {
        if (!AVAILABLE) return
        try { block() } catch (e: Throwable) { lastErrorText = e.message }
    }
    private inline fun safeInt(def: Int = 0, block: () -> Int): Int =
        if (!AVAILABLE) def else try { block() } catch (e: Throwable) { def }
    private inline fun safeLong(block: () -> Long): Long =
        if (!AVAILABLE) 0L else try { block() } catch (e: Throwable) { 0L }

    // 43 metode native — tanda tangan persis dari smali Garam 16.136.
    private external fun nativeOpen(path: String): Int
    private external fun nativePlay()
    private external fun nativePause()
    private external fun nativeStop()
    private external fun nativeSeek(ms: Long)
    private external fun nativePositionMs(): Long
    private external fun nativeDurationMs(): Long
    private external fun nativeIsPlaying(): Boolean
    private external fun nativeSampleRate(): Int
    private external fun nativeChannels(): Int
    private external fun nativeBitsPerSample(): Int
    private external fun nativeLastOpenError(): String?
    private external fun nativeSetDspEnabled(on: Boolean)
    private external fun nativeSetEqMode(mode: Int)
    private external fun nativeSetGraphicBand(index: Int, gainDb: Float)
    private external fun nativeSetParametricBand(index: Int, enabled: Boolean, type: Int, freq: Float, gainDb: Float, q: Float)
    private external fun nativeSetPreampDb(db: Float)
    private external fun nativeSetToneDb(bass: Float, mid: Float, treble: Float)
    private external fun nativeSetBalance(v: Float)
    private external fun nativeSetStereoWidth(v: Float)
    private external fun nativeSetCrossfeed(on: Boolean, level: Float)
    private external fun nativeSetCompressor(on: Boolean, thresholdDb: Float, ratio: Float, attackMs: Float, releaseMs: Float, makeupDb: Float)
    private external fun nativeSetLimiter(on: Boolean, inputDb: Float, ceilingDb: Float, releaseMs: Float)
    private external fun nativeSetReplayGain(on: Boolean, gainDb: Float, peak: Float)
    private external fun nativeSetReplayGainPrefs(preampDb: Float, preventClipping: Boolean)
    private external fun nativeResetDsp()
    private external fun nativeIsDspActive(): Boolean
    private external fun nativeLoadIr(path: String): Int
    private external fun nativeSetConvolver(on: Boolean, mix: Float)
    private external fun nativeClearIr()
    private external fun nativeIrInfo(): String?
    private external fun nativeIrError(): String?
    private external fun nativeSetOutputTarget(target: Int)
    private external fun nativeSetOutputVolume(v: Float)
    private external fun nativeStreamRate(): Int
    private external fun nativeStreamFormat(): Int
    private external fun nativeStreamSharing(): Int
    private external fun nativeStreamAttempt(): Int
    private external fun nativeUsbSetDevice(fd: Int, descriptor: ByteArray, name: String): Int
    private external fun nativeUsbClearDevice()
    private external fun nativeUsbRates(): IntArray?
    private external fun nativeUsbStatus(): String?
    private external fun nativeUsbDeviceName(): String?

    companion object {
        const val OK = 0
        const val ERR_GENERIC = 1
        const val ERR_RATE_UNSUPPORTED = 2
        const val ERR_UNSUPPORTED = 3
        const val ERR_IO = 4
        const val EQ_MODE_GRAPHIC = 0
        const val EQ_MODE_PARAMETRIC = 1
        const val FILTER_PEAKING = 0
        const val FILTER_LOW_SHELF = 1
        const val FILTER_HIGH_SHELF = 2
        const val FILTER_LOW_PASS = 3
        const val FILTER_HIGH_PASS = 4

        @Volatile private var loadError: String? = null
        @Volatile private var lastErrorText: String? = null

        val AVAILABLE: Boolean = try {
            System.loadLibrary("garam_engine")
            true
        } catch (e: Throwable) {
            loadError = e.message
            false
        }

        fun isAvailable(): Boolean = AVAILABLE
        fun lastError(): String? = lastErrorText ?: loadError

        private fun describeError(code: Int, detail: String?): String {
            val base = when (code) {
                ERR_RATE_UNSUPPORTED -> "Rate file tidak didukung engine Garam"
                ERR_UNSUPPORTED -> "Format/codec tidak didukung engine Garam"
                ERR_IO -> "File tidak bisa dibaca engine Garam"
                else -> "Engine Garam gagal membuka stream"
            }
            return if (detail.isNullOrEmpty()) base else "$base — $detail"
        }
    }
}
