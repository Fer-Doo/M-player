package com.m.player.data

import com.m.player.LyricDoc
import com.m.player.LyricLine
import com.m.player.Song
import com.m.player.lyricClock
import com.m.player.parseLyrics
import com.m.player.repairMojibake
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

// ---------- Lirik multi-provider (Tahap 3) ----------
// Susunan prioritas: berkas .lrc/.spl/.ttml lokal, lalu lirik embedded,
// baru kemudian cache Room, dan terakhir jaringan. Lokal selalu menang,
// jadi hasil unduhan tidak pernah menimpa lirik yang sudah ada di berkas.
//
// Provider mengikuti modul rukamori/lyrics (ArchiveTune):
//   lrclib      -> lrclib.net, LRC tersinkron, pencocokan durasi
//   kugou       -> krcs.kugou.com + lyrics.kugou.com, LRC base64
//   betterlyrics-> lyrics-api.boidu.dev, TTML Apple Music per kata
// Setiap hasil dicocokkan durasinya dengan lagu; kalau beda terlalu jauh
// hasilnya dibuang supaya tidak dapat lirik lagu lain.
object LyricsProviders {
    private const val UA = "Mplayer/11.52 (Android)"
    private const val CONNECT_MS = 6000
    private const val READ_MS = 8000

    // Toleransi durasi. LRCLIB sudah mencocokkan sendiri di sisi server,
    // KuGou hanya kasih daftar kandidat, jadi ambangnya lebih longgar.
    const val TOL_LRCLIB_MS = 3000L
    const val TOL_KUGOU_MS = 5000L
    const val TOL_TTML_MS = 5000L

    data class Hit(val provider: String, val format: String, val body: String)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String): String? {
        var c: HttpURLConnection? = null
        return try {
            c = (URL(url).openConnection() as HttpURLConnection)
            c.connectTimeout = CONNECT_MS
            c.readTimeout = READ_MS
            c.requestMethod = "GET"
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "application/json, text/plain, */*")
            if (c.responseCode !in 200..299) return null
            c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { c?.disconnect() }
        }
    }

    /** Semua provider dicoba berurutan; yang pertama cocok menang. */
    fun fetch(song: Song): Hit? =
        lrclib(song) ?: kugou(song) ?: betterLyrics(song)

    // ---------- LRCLIB ----------
    private fun lrclib(song: Song): Hit? {
        val durSec = (song.duration / 1000L).toInt()
        val direct = get(
            "https://lrclib.net/api/get?artist_name=${enc(song.artist)}" +
                "&track_name=${enc(song.title)}&album_name=${enc(song.album)}&duration=$durSec"
        )
        direct?.let { body ->
            runCatching {
                val o = JSONObject(body)
                val synced = o.optString("syncedLyrics", "")
                val d = (o.optDouble("duration", -1.0) * 1000).toLong()
                if (synced.isNotBlank() && durationOk(d, song.duration, TOL_LRCLIB_MS)) {
                    return Hit("LRCLIB", "LRC", synced)
                }
            }
        }
        // Cadangan: pencarian longgar, pilih yang durasinya paling dekat.
        val list = get(
            "https://lrclib.net/api/search?track_name=${enc(song.title)}" +
                "&artist_name=${enc(song.artist)}"
        ) ?: return null
        return runCatching {
            val arr = org.json.JSONArray(list)
            var best: Hit? = null
            var bestDiff = Long.MAX_VALUE
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val synced = o.optString("syncedLyrics", "")
                if (synced.isBlank()) continue
                val d = (o.optDouble("duration", -1.0) * 1000).toLong()
                if (d <= 0 || !durationOk(d, song.duration, TOL_LRCLIB_MS)) continue
                val diff = abs(d - song.duration)
                if (diff < bestDiff) {
                    bestDiff = diff
                    best = Hit("LRCLIB", "LRC", synced)
                }
            }
            best
        }.getOrNull()
    }

    // ---------- KuGou ----------
    private fun kugou(song: Song): Hit? {
        val kw = enc("${song.artist} - ${song.title}")
        val search = get(
            "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi" +
                "&keyword=$kw&duration=${song.duration}"
        ) ?: return null
        val pick = runCatching {
            val cands = JSONObject(search).optJSONArray("candidates") ?: return@runCatching null
            var best: JSONObject? = null
            var bestDiff = Long.MAX_VALUE
            for (i in 0 until cands.length()) {
                val c = cands.optJSONObject(i) ?: continue
                val d = c.optLong("duration", 0L)
                if (d <= 0L) continue
                val diff = abs(d - song.duration)
                if (diff <= TOL_KUGOU_MS && diff < bestDiff) {
                    bestDiff = diff
                    best = c
                }
            }
            best
        }.getOrNull() ?: return null
        val id = pick.optString("id", "")
        val accesskey = pick.optString("accesskey", "")
        if (id.isBlank() || accesskey.isBlank()) return null
        val dl = get(
            "https://lyrics.kugou.com/download?ver=1&client=pc&id=$id" +
                "&accesskey=$accesskey&fmt=lrc&charset=utf8"
        ) ?: return null
        return runCatching {
            val content = JSONObject(dl).optString("content", "")
            if (content.isBlank()) return@runCatching null
            val lrc = String(android.util.Base64.decode(content, android.util.Base64.DEFAULT), Charsets.UTF_8)
            if (!lrc.contains("[")) return@runCatching null
            Hit("KuGou", "LRC", lrc)
        }.getOrNull()
    }

    // ---------- BetterLyrics (TTML Apple Music, per kata) ----------
    private fun betterLyrics(song: Song): Hit? {
        val body = get(
            "https://lyrics-api.boidu.dev/getLyrics?song=${enc(song.title)}" +
                "&artist=${enc(song.artist)}&album=${enc(song.album)}" +
                "&duration=${(song.duration / 1000L).toInt()}"
        ) ?: return null
        return runCatching {
            val ttml = JSONObject(body).optString("ttml", "")
            if (ttml.isBlank()) return@runCatching null
            val d = ttmlDurationMs(ttml)
            if (d > 0 && song.duration > 0 && !durationOk(d, song.duration, TOL_TTML_MS)) {
                return@runCatching null
            }
            Hit("BetterLyrics", "TTML", ttml)
        }.getOrNull()
    }

    private fun durationOk(found: Long, actual: Long, tol: Long): Boolean =
        actual <= 0L || found <= 0L || abs(found - actual) <= tol

    // ---------- TTML ----------
    // Parsing TTML-nya sudah ada di aplikasi (parseTtmlLyrics lewat
    // parseLyrics, termasuk span per kata). Di sini hanya perlu durasi
    // body untuk pencocokan.
    private val attrDur = Regex("\\bdur\\s*=\\s*\"([^\"]+)\"")

    fun ttmlDurationMs(ttml: String): Long {
        val body = Regex("<body\\b([^>]*)>").find(ttml)?.groupValues?.get(1) ?: return 0L
        val raw = attrDur.find(body)?.groupValues?.get(1) ?: return 0L
        return lyricClock(raw)
    }
}

// ---------- Cache Room + jaringan ----------
object LyricsMulti {
    private val attempted = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    // parseLyrics sudah mendeteksi TTML/LRC/VTT/ASS sendiri, termasuk
    // span per kata, jadi semua format provider lewat jalur yang sama
    // dengan lirik lokal.
    fun parse(body: String): List<LyricLine> = try {
        parseLyrics(repairMojibake(body))
    } catch (e: Exception) {
        emptyList()
    }

    /** Baris lirik dari cache Room untuk lagu ini (tanpa jaringan). */
    fun cached(song: Song): LyricDoc? {
        val row = LibraryStore.lyrics(song.id) ?: return null
        val lines = parse(row.body)
        if (lines.isEmpty()) return null
        return LyricDoc(lines, row.provider.uppercase())
    }

    /**
     * Unduh sekali per lagu per sesi. Hasil disimpan ke Room supaya
     * pemutaran berikutnya tidak menyentuh jaringan lagi.
     */
    fun fetch(song: Song): LyricDoc? {
        if (!attempted.add(song.id)) return null
        val hit = LyricsProviders.fetch(song) ?: return null
        val lines = parse(hit.body)
        if (lines.isEmpty()) return null
        LibraryStore.saveLyrics(song.id, hit.provider, hit.format, hit.body, (song.duration / 1000L).toInt())
        return LyricDoc(lines, hit.provider.uppercase())
    }
}
