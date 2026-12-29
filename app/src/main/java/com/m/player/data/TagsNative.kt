package com.m.player.data

import org.json.JSONObject

// ---------- lofty (Rust) sebagai pelengkap kedua (Tahap 5) ----------
// native/tags dibangun CI jadi libmplayer_tags.so dan dimuat di sini.
// Kalau pustaka tidak ada (mis. build lokal tanpa Rust), semua fungsi
// mengembalikan null dan TagEngine jatuh ke TagLib/jaudiotagger. Tidak
// pernah melempar ke pemanggil.
object TagsNative {
    @Volatile private var loaded: Boolean? = null

    fun available(): Boolean {
        loaded?.let { return it }
        val ok = runCatching {
            System.loadLibrary("mplayer_tags")
            true
        }.getOrDefault(false)
        loaded = ok
        return ok
    }

    private external fun nativeProbe(path: String): String?
    private external fun nativeRead(path: String): String?
    private external fun nativeReadCover(path: String): ByteArray?
    private external fun nativeWrite(
        path: String,
        json: String,
        cover: ByteArray?,
        coverMime: String?,
        dropCover: Boolean
    ): String?

    data class Tags(
        val format: String?,
        val title: String?,
        val artist: String?,
        val album: String?,
        val year: String?,
        val track: String?,
        val lyrics: String?,
        val coverMime: String?,
        val coverSize: Int
    )

    /** Nama format menurut isi berkas, mis. "mp3", "flac", "opus". */
    fun probe(path: String): String? {
        if (!available()) return null
        return runCatching { nativeProbe(path) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun read(path: String): Tags? {
        if (!available()) return null
        val raw = runCatching { nativeRead(path) }.getOrNull() ?: return null
        return runCatching {
            val o = JSONObject(raw)
            fun str(key: String): String? = o.optString(key, "").takeIf { it.isNotBlank() && !o.isNull(key) }
            Tags(
                format = str("format"),
                title = str("title"),
                artist = str("artist"),
                album = str("album"),
                year = str("year"),
                track = str("track"),
                lyrics = str("lyrics"),
                coverMime = str("coverMime"),
                coverSize = o.optInt("coverSize", 0)
            )
        }.getOrNull()
    }

    fun readCover(path: String): ByteArray? {
        if (!available()) return null
        return runCatching { nativeReadCover(path) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Tulis field/sampul ke berkas `path` (selalu salinan sementara milik
     * TagEngine, bukan berkas asli pengguna).
     * null = berhasil, selain itu pesan galat.
     */
    fun write(
        path: String,
        title: String?,
        artist: String?,
        album: String?,
        year: String?,
        track: String?,
        lyrics: String?,
        cover: ByteArray?,
        coverMime: String?,
        dropCover: Boolean
    ): String? {
        if (!available()) return "lofty tidak tersedia"
        val o = JSONObject()
        fun put(key: String, value: String?) {
            if (value != null) o.put(key, value)
        }
        put("title", title)
        put("artist", artist)
        put("album", album)
        put("year", year)
        put("track", track)
        put("lyrics", lyrics)
        return runCatching {
            nativeWrite(path, o.toString(), cover, coverMime, dropCover)
        }.getOrElse { it.message ?: "lofty gagal menulis" }
    }
}
