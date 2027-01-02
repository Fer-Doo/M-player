package com.m.player.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.ParcelFileDescriptor
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import com.m.player.CoverCache
import com.m.player.LyricCache
import com.m.player.Song
import org.json.JSONObject
import java.io.File

// ---------- Mesin tag pelengkap (Tahap 5) ----------
// jaudiotagger tetap jalur utama untuk MP3/FLAC/M4A dan tidak diubah.
// Format yang tidak ditangani jaudiotagger dilayani di sini:
//   TagLib (Kyant0)  -> OGG/Opus/WAV/AIFF/APE/WavPack/DSF/DFF/MPC/Speex
//   lofty  (Rust)    -> cadangan yang sama plus AAC ADTS, dipakai kalau
//                       TagLib tidak bisa membuka berkasnya
//
// Disiplin tulis untuk semua format di sini: SALIN ke berkas sementara di
// folder yang sama, tulis tag di salinan itu, BACA BALIK untuk verifikasi,
// baru cadangkan asli ke backup-metadata dan ganti secara atomik. Kalau
// salah satu langkah gagal, berkas asli tidak pernah tersentuh setengah.
object TagEngine {

    enum class Backend(val label: String) { TAGLIB("TagLib"), LOFTY("lofty") }

    /** null = field tidak disentuh. String kosong = field dihapus. */
    data class Patch(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val year: String? = null,
        val track: String? = null,
        val lyrics: String? = null
    )

    data class Tags(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val year: String? = null,
        val track: String? = null,
        val lyrics: String? = null,
        val cover: ByteArray? = null,
        val coverMime: String? = null,
        val backend: Backend? = null
    )

    // TagLib: PropertyMap-nya memakai kunci baku ini untuk semua format.
    private const val K_TITLE = "TITLE"
    private const val K_ARTIST = "ARTIST"
    private const val K_ALBUM = "ALBUM"
    private const val K_DATE = "DATE"
    private const val K_TRACK = "TRACKNUMBER"
    private const val K_LYRICS = "LYRICS"

    private val TAGLIB_EXT = setOf(
        "ogg", "oga", "opus", "wav", "aif", "aiff", "ape", "wv",
        "dsf", "dff", "mpc", "spx", "m4b"
    )
    private val LOFTY_EXT = TAGLIB_EXT + setOf("aac", "adts")

    /** Format yang dilayani mesin ini (di luar MP3/FLAC/M4A jaudiotagger). */
    fun handlesExt(ext: String): Boolean = ext.lowercase() in LOFTY_EXT

    fun handles(path: String): Boolean = handlesExt(File(path).extension)

    private fun backendsFor(ext: String): List<Backend> {
        val e = ext.lowercase()
        val out = ArrayList<Backend>(2)
        if (e in TAGLIB_EXT) out += Backend.TAGLIB
        if (e in LOFTY_EXT) out += Backend.LOFTY
        return out
    }

    // ---------- baca ----------

    fun read(path: String): Tags? {
        val f = File(path)
        if (!f.isFile) return null
        for (b in backendsFor(f.extension)) {
            val t = when (b) {
                Backend.TAGLIB -> runCatching { readTagLib(f) }.getOrNull()
                Backend.LOFTY -> runCatching { readLofty(path) }.getOrNull()
            }
            if (t != null && t.hasAnything()) return t.copy(backend = b)
        }
        return null
    }

    /** Lirik tersemat untuk format yang dilayani mesin ini. */
    fun lyrics(path: String): String? =
        read(path)?.lyrics?.takeIf { it.isNotBlank() }

    /** Sampul tersemat; null kalau tidak ada. */
    fun cover(path: String): ByteArray? {
        val f = File(path)
        if (!f.isFile) return null
        for (b in backendsFor(f.extension)) {
            val c = when (b) {
                Backend.TAGLIB -> runCatching { readTagLib(f)?.cover }.getOrNull()
                Backend.LOFTY -> runCatching { TagsNative.readCover(path) }.getOrNull()
            }
            if (c != null && c.isNotEmpty()) return c
        }
        return null
    }

    private fun Tags.hasAnything(): Boolean =
        !title.isNullOrBlank() || !artist.isNullOrBlank() || !album.isNullOrBlank() ||
            !lyrics.isNullOrBlank() || (cover?.isNotEmpty() == true)

    private fun readTagLib(f: File): Tags? {
        val md = withFd(f, false) { fd -> TagLib.getMetadata(fd, true) } ?: return null
        val map = md.propertyMap
        fun first(key: String): String? =
            map[key]?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        val front = md.pictures.firstOrNull { it.pictureType == "Front Cover" }
            ?: md.pictures.firstOrNull()
        return Tags(
            title = first(K_TITLE),
            artist = first(K_ARTIST),
            album = first(K_ALBUM),
            year = first(K_DATE)?.take(4)?.takeIf { it.all(Char::isDigit) },
            track = first(K_TRACK),
            lyrics = first(K_LYRICS),
            cover = front?.data?.takeIf { it.isNotEmpty() },
            coverMime = front?.mimeType?.takeIf { it.isNotBlank() }
        )
    }

    private fun readLofty(path: String): Tags? {
        val t = TagsNative.read(path) ?: return null
        return Tags(
            title = t.title,
            artist = t.artist,
            album = t.album,
            year = t.year,
            track = t.track,
            lyrics = t.lyrics,
            cover = if (t.coverSize > 0) TagsNative.readCover(path) else null,
            coverMime = t.coverMime
        )
    }

    private fun <T> withFd(f: File, write: Boolean, block: (Int) -> T): T? {
        val mode = if (write) ParcelFileDescriptor.MODE_READ_WRITE else ParcelFileDescriptor.MODE_READ_ONLY
        return runCatching {
            ParcelFileDescriptor.open(f, mode).use { pfd -> block(pfd.dup().detachFd()) }
        }.getOrNull()
    }

    // ---------- tulis ----------

    private fun writeTagLib(f: File, patch: Patch, cover: ByteArray?, coverMime: String?, dropCover: Boolean) {
        val md = withFd(f, true) { fd -> TagLib.getMetadata(fd, true) }
            ?: throw IllegalStateException("TagLib tidak bisa membaca tag berkas ini")
        // PropertyMap dibaca utuh lalu ditambal: field yang tidak diminta
        // tetap utuh, bukan terhapus oleh penulisan.
        val map = HashMap<String, Array<String>>(md.propertyMap)
        fun set(key: String, value: String?) {
            if (value == null) return
            if (value.isBlank()) map.remove(key) else map[key] = arrayOf(value.trim())
        }
        set(K_TITLE, patch.title)
        set(K_ARTIST, patch.artist)
        set(K_ALBUM, patch.album)
        set(K_DATE, patch.year)
        set(K_TRACK, patch.track)
        set(K_LYRICS, patch.lyrics)
        val ok = withFd(f, true) { fd -> TagLib.savePropertyMap(fd, map) } ?: false
        if (!ok) throw IllegalStateException("TagLib gagal menyimpan tag")
        if (cover != null || dropCover) {
            val others = md.pictures.filter { it.pictureType != "Front Cover" }
            val list = if (cover != null && cover.isNotEmpty())
                others + Picture(cover, "", "Front Cover", coverMime?.takeIf { it.isNotBlank() }
                    ?: guessMime(cover))
            else others
            val saved = withFd(f, true) { fd -> TagLib.savePictures(fd, list.toTypedArray()) } ?: false
            if (!saved) throw IllegalStateException("TagLib gagal menyimpan sampul")
        }
    }

    private fun writeLofty(f: File, patch: Patch, cover: ByteArray?, coverMime: String?, dropCover: Boolean) {
        val err = TagsNative.write(
            f.absolutePath, patch.title, patch.artist, patch.album, patch.year, patch.track,
            patch.lyrics, cover, coverMime, dropCover
        )
        if (err != null) throw IllegalStateException(err)
    }

    /**
     * Tulis tag + sampul dengan disiplin backup-temp-verify.
     * @return backend yang berhasil dipakai.
     */
    fun writeFile(
        ctx: Context,
        song: Song,
        patch: Patch,
        cover: ByteArray?,
        coverMime: String? = null,
        dropCover: Boolean = false
    ): Backend {
        val src = File(song.path)
        if (!src.isFile) throw IllegalStateException("File lagu tidak ditemukan di ${song.path}")
        val ext = src.extension.lowercase()
        val backends = backendsFor(ext)
        if (backends.isEmpty())
            throw IllegalStateException("Format .$ext belum didukung, file tidak disentuh.")

        // 1. Salinan kerja di folder yang sama bila bisa, supaya ganti berkas
        //    bisa atomik (rename). Kalau tidak bisa, pakai cache.
        var tmp = if (src.parentFile?.canWrite() == true)
            File(src.parentFile, ".mplayer-edit-${song.id}.$ext")
        else File(ctx.cacheDir, "editmeta-${song.id}.$ext")
        try {
            try {
                src.inputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            } catch (e: Exception) {
                if (tmp.parentFile == ctx.cacheDir) throw e
                runCatching { tmp.delete() }
                tmp = File(ctx.cacheDir, "editmeta-${song.id}.$ext")
                src.inputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            }

            // 2. Tulis ke salinan, lalu verifikasi baca-balik. Backend kedua
            //    dipakai kalau backend pertama tidak bisa membuka berkasnya.
            var used: Backend? = null
            var lastError: String? = null
            for (b in backends) {
                try {
                    when (b) {
                        Backend.TAGLIB -> writeTagLib(tmp, patch, cover, coverMime, dropCover)
                        Backend.LOFTY -> writeLofty(tmp, patch, cover, coverMime, dropCover)
                    }
                    verify(b, tmp, patch, cover, dropCover)
                    used = b
                    break
                } catch (e: Exception) {
                    lastError = e.message ?: "gagal menulis tag"
                }
            }
            if (used == null)
                throw IllegalStateException(lastError ?: "Tag tidak bisa ditulis, file asli tidak disentuh.")

            // 3. Cadangkan asli, baru ganti. Gagal ganti = pulihkan backup.
            val backupDir = File(ctx.getExternalFilesDir(null), "backup-metadata").apply { mkdirs() }
            val backup = File(backupDir, "${src.nameWithoutExtension}-${System.currentTimeMillis()}.$ext")
            src.inputStream().use { input -> backup.outputStream().use { input.copyTo(it) } }
            backupDir.listFiles()?.filter {
                it.name.startsWith(src.nameWithoutExtension + "-") && it != backup
            }?.forEach { runCatching { it.delete() } }
            try {
                if (tmp.parentFile == src.parentFile && tmp.renameTo(src)) {
                    // beres atomik
                } else try {
                    tmp.inputStream().use { input -> src.outputStream().use { input.copyTo(it) } }
                } catch (e: Exception) {
                    val out = ctx.contentResolver.openOutputStream(song.uri, "wt")
                        ?: throw IllegalStateException("Tidak ada izin tulis. Aktifkan akses semua file.")
                    tmp.inputStream().use { input -> out.use { input.copyTo(it) } }
                }
            } catch (e: Exception) {
                runCatching { backup.inputStream().use { input -> src.outputStream().use { input.copyTo(it) } } }
                throw e
            }

            // 4. Metadata asli berkas yang sekarang tampil; override lama dibuang.
            val prefs = ctx.getSharedPreferences("mplayer", 0)
            runCatching {
                val obj = JSONObject(prefs.getString("tagOverrides", "{}"))
                obj.remove(song.id.toString())
                prefs.edit().putString("tagOverrides", obj.toString()).apply()
            }
            LyricCache.remove(song.id)
            CoverCache.clear()
            MediaScannerConnection.scanFile(ctx, arrayOf(src.absolutePath), null, null)
            return used
        } finally {
            runCatching { tmp.delete() }
        }
    }

    private fun verify(backend: Backend, f: File, patch: Patch, cover: ByteArray?, dropCover: Boolean) {
        val check = when (backend) {
            Backend.TAGLIB -> readTagLib(f)
            Backend.LOFTY -> readLofty(f.absolutePath)
        } ?: throw IllegalStateException("Verifikasi gagal, file asli tidak disentuh.")
        fun same(want: String?, got: String?): Boolean {
            if (want == null) return true
            if (want.isBlank()) return got.isNullOrBlank()
            return got?.trim().equals(want.trim(), ignoreCase = true)
        }
        if (!same(patch.title, check.title) || !same(patch.artist, check.artist) ||
            !same(patch.album, check.album)
        ) throw IllegalStateException("Verifikasi metadata gagal, file asli tidak disentuh.")
        if (!same(patch.lyrics, check.lyrics))
            throw IllegalStateException("Verifikasi lirik gagal, file asli tidak disentuh.")
        if (patch.year != null && patch.year.isNotBlank() &&
            check.year?.trim() != patch.year.trim()
        ) throw IllegalStateException("Verifikasi tahun gagal, file asli tidak disentuh.")
        if (patch.track != null && patch.track.isNotBlank()) {
            val want = patch.track.filter(Char::isDigit).trimStart('0')
            val got = check.track?.filter(Char::isDigit)?.trimStart('0')
            if (want != got) throw IllegalStateException("Verifikasi nomor lagu gagal, file asli tidak disentuh.")
        }
        if (cover != null && cover.isNotEmpty() && (check.cover?.size ?: 0) == 0)
            throw IllegalStateException("Verifikasi sampul gagal, file asli tidak disentuh.")
        if (dropCover && cover == null && check.cover != null)
            throw IllegalStateException("Verifikasi hapus sampul gagal, file asli tidak disentuh.")
    }

    private fun guessMime(data: ByteArray): String =
        if (data.size > 3 && data[0] == 0x89.toByte() && data[1] == 'P'.code.toByte()) "image/png"
        else "image/jpeg"
}
