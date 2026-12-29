package com.m.player.data

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

// ---------- AutoEq online (Tahap 4) ----------
// Sumber: https://github.com/jaakkopasanen/AutoEq (MIT). Database TIDAK
// dibundel: daftar model diambil dari results/README.md (satu berkas,
// 6033 model) saat pengguna mencari, lalu ParametricEQ.txt model yang
// dipilih diunduh satu berkas. Hasilnya dipetakan ke kurva EQ yang sudah
// ada (eqGains + preamp), jadi jalur DSP tidak berubah.
//
// Atribusi pengukuran diambil dari segmen pertama/kedua path hasil AutoEq
// (mis. "oratory1990" / "over-ear"), itulah sumber rig pengukurannya.
object AutoEqOnline {
    private const val INDEX_URL =
        "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/README.md"
    private const val RAW_BASE =
        "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/"
    private const val UA = "Mplayer/11.53 (Android)"
    private const val CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000

    /** Satu model headphone di indeks AutoEq. */
    data class Entry(val name: String, val rig: String, val rigDetail: String, val path: List<String>)

    /** Satu filter biquad dari ParametricEQ.txt. */
    data class Filter(val type: String, val freqHz: Float, val gainDb: Float, val q: Float)

    data class Preset(val name: String, val rig: String, val rigDetail: String,
                      val preampDb: Float, val filters: List<Filter>)

    // Indeks disimpan di memori sesi ini saja (bukan aset aplikasi).
    @Volatile private var memory: List<Entry>? = null

    private fun get(url: String, timeoutMs: Int = 15000): String? {
        var c: HttpURLConnection? = null
        return try {
            c = (URL(url).openConnection() as HttpURLConnection)
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.requestMethod = "GET"
            c.setRequestProperty("User-Agent", UA)
            if (c.responseCode !in 200..299) return null
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { c?.disconnect() }
        }
    }

    private fun indexFile(ctx: Context) = File(ctx.cacheDir, "autoeq_index.md")

    /** Indeks model AutoEq; diunduh sekali lalu di-cache 7 hari di cacheDir. */
    fun index(ctx: Context): List<Entry> {
        memory?.let { return it }
        val f = indexFile(ctx)
        val fresh = f.isFile && f.length() > 100_000L &&
            System.currentTimeMillis() - f.lastModified() < CACHE_TTL_MS
        val text = if (fresh) runCatching { f.readText() }.getOrNull() else null
        val parsed = parseIndex(text ?: run {
            val raw = get(INDEX_URL) ?: return emptyList()
            runCatching {
                f.parentFile?.mkdirs()
                f.writeText(raw)
            }
            raw
        })
        memory = parsed
        return parsed
    }

    private val lineRe = Regex("""^- \[(.+?)]\((.+?)\)\s*$""")

    private fun parseIndex(text: String): List<Entry> {
        val out = ArrayList<Entry>(6400)
        for (raw in text.lineSequence()) {
            val m = lineRe.find(raw.trim()) ?: continue
            val name = m.groupValues[1]
            val rel = m.groupValues[2].removePrefix("./")
            val segs = rel.split("/").map { decode(it) }
            if (segs.size < 3) continue
            out += Entry(name, segs[0], segs[1], segs)
        }
        return out
    }

    private fun decode(s: String): String = try {
        java.net.URLDecoder.decode(s, "UTF-8")
    } catch (e: Exception) {
        s
    }

    private fun quote(s: String): String = try {
        URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    } catch (e: Exception) {
        s
    }

    /** Cari model; nama yang diawali kata kunci didahulukan. */
    fun search(ctx: Context, query: String, limit: Int = 30): List<Entry> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val all = index(ctx)
        val exact = ArrayList<Entry>()
        val loose = ArrayList<Entry>()
        for (e in all) {
            if (e.name.contains(q, true)) {
                if (e.name.startsWith(q, true)) exact += e else loose += e
            }
            if (exact.size >= limit) break
        }
        return (exact + loose).take(limit)
    }

    /** Unduh + parse ParametricEQ.txt untuk satu model. */
    fun preset(entry: Entry): Preset? {
        val model = entry.path.last()
        val url = RAW_BASE + entry.path.map { quote(it) }.joinToString("/") + "/" +
            quote("$model ParametricEQ.txt")
        val body = get(url) ?: return null
        return parsePreset(body, model, entry.rig, entry.rigDetail)
    }

    private val preampRe = Regex("""Preamp:\s*(-?[\d.]+)\s*dB""", RegexOption.IGNORE_CASE)
    private val filterRe = Regex(
        """Filter\s*\d+:\s*(ON|OFF)\s+(\w+)\s+Fc\s+([\d.]+)\s*Hz\s+Gain\s+(-?[\d.]+)\s*dB\s+Q\s+([\d.]+)""",
        RegexOption.IGNORE_CASE
    )

    fun parsePreset(text: String, name: String, rig: String, rigDetail: String): Preset? {
        val preamp = preampRe.find(text)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
        val filters = ArrayList<Filter>(10)
        for (m in filterRe.findAll(text)) {
            if (!m.groupValues[1].equals("ON", true)) continue
            val type = m.groupValues[2].uppercase()
            if (type !in setOf("PK", "LS", "LSC", "HS", "HSC")) continue
            val f = m.groupValues[3].toFloatOrNull() ?: continue
            val g = m.groupValues[4].toFloatOrNull() ?: continue
            val q = m.groupValues[5].toFloatOrNull() ?: continue
            if (f <= 0f || q <= 0f) continue
            filters += Filter(type, f, g, q)
        }
        if (filters.isEmpty()) return null
        return Preset(name, rig, rigDetail, preamp, filters)
    }

    /**
     * Gabungan respons filter (dB) pada frekuensi tertentu. Filter AutoEq
     * dirangkai seri, jadi magnitudonya dikalikan = dB-nya dijumlahkan.
     * Biquad RBJ cookbook, sample rate evaluasi 48 kHz.
     */
    fun curveDb(filters: List<Filter>, freqs: FloatArray, sampleRate: Float = 48000f): List<Float> =
        freqs.map { f ->
            var db = 0.0
            for (flt in filters) db += filterDb(flt, f, sampleRate)
            db.toFloat()
        }

    private fun filterDb(f: Filter, atHz: Float, fs: Float): Double {
        val a = Math.pow(10.0, f.gainDb / 40.0)
        val w0 = 2.0 * Math.PI * f.freqHz / fs
        val cw = cos(w0)
        val sw = sin(w0)
        val type = f.type
        val alpha = if (type == "PK") sw / (2.0 * f.q)
        else sw / 2.0 * sqrt((a + 1.0 / a) * (1.0 / 1.0 - 1.0) + 2.0)
        val b0: Double; val b1: Double; val b2: Double
        val a0: Double; val a1: Double; val a2: Double
        when (type) {
            "PK" -> {
                b0 = 1 + alpha * a; b1 = -2 * cw; b2 = 1 - alpha * a
                a0 = 1 + alpha / a; a1 = -2 * cw; a2 = 1 - alpha / a
            }
            "LS", "LSC" -> {
                val s = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1) - (a - 1) * cw + s)
                b1 = 2 * a * ((a - 1) - (a + 1) * cw)
                b2 = a * ((a + 1) - (a - 1) * cw - s)
                a0 = (a + 1) + (a - 1) * cw + s
                a1 = -2 * ((a - 1) + (a + 1) * cw)
                a2 = (a + 1) + (a - 1) * cw - s
            }
            else -> { // HS / HSC
                val s = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1) + (a - 1) * cw + s)
                b1 = -2 * a * ((a - 1) + (a + 1) * cw)
                b2 = a * ((a + 1) + (a - 1) * cw - s)
                a0 = (a + 1) - (a - 1) * cw + s
                a1 = 2 * ((a - 1) - (a + 1) * cw)
                a2 = (a + 1) - (a - 1) * cw - s
            }
        }
        val w = 2.0 * Math.PI * atHz / fs
        val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
        val numRe = b0 + b1 * c1 + b2 * c2
        val numIm = -(b1 * s1 + b2 * s2)
        val denRe = a0 + a1 * c1 + a2 * c2
        val denIm = -(a1 * s1 + a2 * s2)
        val num = sqrt(numRe * numRe + numIm * numIm)
        val den = sqrt(denRe * denRe + denIm * denIm)
        if (den <= 0.0 || num <= 0.0) return 0.0
        return 20.0 * log10(num / den)
    }

    /** Frekuensi titik EQ yang sudah dipakai aplikasi (eqFreqLabels). */
    fun bandFreqs(bands: Int): FloatArray = when (bands) {
        15 -> floatArrayOf(25f, 40f, 63f, 100f, 160f, 250f, 400f, 630f, 1000f, 1600f,
            2500f, 4000f, 6300f, 10000f, 16000f)
        31 -> floatArrayOf(20f, 25f, 31f, 40f, 50f, 63f, 80f, 100f, 125f, 160f,
            200f, 250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f,
            2000f, 2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f,
            16000f, 20000f)
        else -> floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    }

    /** Kurva EQ siap pakai untuk titik EQ aktif (dibatasi -12..12 dB). */
    fun gains(preset: Preset, bands: Int): List<Float> =
        curveDb(preset.filters, bandFreqs(bands)).map { it.coerceIn(-12f, 12f) }
}
