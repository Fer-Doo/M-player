package com.m.player.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.room.withTransaction
import com.m.player.Playlist
import com.m.player.Song
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

// ---------- Jembatan data lama -> Room ----------
// Semua data pengguna (antrean, daftar putar, jumlah putar, lagu
// tersembunyi) dulu tersimpan sebagai JSON di SharedPreferences. Sekali
// saat versi ini pertama jalan, isinya disalin ke Room lalu ditandai
// roomMigrated supaya tidak menimpa data baru di peluncuran berikutnya.
// Kunci prefs lama sengaja TIDAK dihapus: kalau ada masalah, data asli
// masih utuh untuk rollback.
object LibraryStore {
    private const val PREFS = "mplayer"
    private const val FLAG = "roomMigrated"

    private fun <T> read(block: suspend (LibraryDao) -> T): T =
        runBlocking { block(AppData.db().library()) }

    // ---------- migrasi ----------
    fun migrateIfNeeded(ctx: Context) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(FLAG, false)) return
        runBlocking {
            val db = AppData.db()
            db.withTransaction {
                val dao = db.library()
                // antrean
                val ids = prefs.getString("queueIds", "").orEmpty()
                    .split(",").mapNotNull { it.trim().toLongOrNull() }
                if (ids.isNotEmpty()) {
                    dao.clearQueue()
                    dao.putQueue(ids.mapIndexed { i, id -> QueueRow(i, id) })
                    dao.putQueueState(
                        QueueStateRow(
                            0,
                            prefs.getInt("queueIndex", 0),
                            prefs.getLong("queuePos", 0L),
                            prefs.getBoolean("queuePlaying", false)
                        )
                    )
                }
                // daftar putar
                val playlists = parsePlaylists(prefs.getString("playlists", "[]").orEmpty())
                if (playlists.isNotEmpty()) {
                    dao.replacePlaylists(
                        playlists.mapIndexed { i, pl -> PlaylistRow(pl.name, i) },
                        playlists.flatMap { pl ->
                            pl.ids.mapIndexed { i, id -> PlaylistItemRow(pl.name, i, id) }
                        }
                    )
                }
                // jumlah putar
                val counts = parseCounts(prefs.getString("playCounts", "{}").orEmpty())
                if (counts.isNotEmpty()) dao.putPlayCounts(counts.map { PlayCountRow(it.key, it.value) })
                // lagu tersembunyi
                val hidden = prefs.getStringSet("hidden", emptySet()).orEmpty()
                if (hidden.isNotEmpty()) {
                    dao.clearHidden()
                    dao.putHidden(hidden.map { HiddenRow(it) })
                }
            }
            prefs.edit().putBoolean(FLAG, true).apply()
        }
    }

    private fun parsePlaylists(raw: String): List<Playlist> = try {
        val a = JSONArray(raw)
        val seen = mutableSetOf<String>()
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val idsArr = o.optJSONArray("ids") ?: JSONArray()
            var name = o.optString("name", "Daftar Putar").ifBlank { "Daftar Putar" }
            var k = 2
            val base = name
            while (!seen.add(name)) {
                name = "$base $k"
                k++
            }
            Playlist(name, (0 until idsArr.length()).map { idsArr.optString(it) })
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun parseCounts(raw: String): Map<Long, Int> = try {
        val o = JSONObject(raw)
        buildMap {
            o.keys().forEach { key ->
                val id = key.toLongOrNull() ?: return@forEach
                put(id, o.optInt(key, 0))
            }
        }
    } catch (e: Exception) {
        emptyMap()
    }

    // ---------- daftar putar ----------
    fun playlists(prefs: SharedPreferences): List<Playlist> = read { dao ->
        val names = dao.playlists()
        val items = dao.playlistItems().groupBy { it.playlist }
        names.map { row ->
            Playlist(row.name, items[row.name].orEmpty().sortedBy { it.position }.map { it.songId })
        }
    }

    fun savePlaylists(list: List<Playlist>) {
        AppData.scope.launchWrite {
            AppData.db().library().replacePlaylists(
                list.mapIndexed { i, pl -> PlaylistRow(pl.name, i) },
                list.flatMap { pl -> pl.ids.mapIndexed { i, id -> PlaylistItemRow(pl.name, i, id) } }
            )
        }
    }

    // ---------- jumlah putar ----------
    fun playCounts(): Map<Long, Int> = read { dao ->
        dao.playCounts().associate { it.songId to it.plays }
    }

    /** Dipakai pemulihan backup: tulis jumlah putar langsung, bukan +1. */
    fun setPlayCounts(map: Map<Long, Int>) {
        if (map.isEmpty()) return
        runBlocking {
            runCatching {
                AppData.db().library().putPlayCounts(map.map { PlayCountRow(it.key, it.value) })
            }
        }
    }

    fun bumpPlay(songId: Long) {
        AppData.scope.launchWrite { AppData.db().library().bumpPlay(songId) }
    }

    // ---------- lagu tersembunyi ----------
    fun hidden(): Set<String> = read { dao -> dao.hidden().map { it.songId }.toSet() }

    fun saveHidden(set: Set<String>) {
        AppData.scope.launchWrite {
            val dao = AppData.db().library()
            dao.clearHidden()
            if (set.isNotEmpty()) dao.putHidden(set.map { HiddenRow(it) })
        }
    }

    // ---------- antrean ----------
    data class QueueSnapshot(val ids: List<Long>, val index: Int, val positionMs: Long, val playing: Boolean)

    fun queueSnapshot(): QueueSnapshot? = read { dao ->
        val rows = dao.queue()
        if (rows.isEmpty()) return@read null
        val st = dao.queueState()
        QueueSnapshot(
            rows.sortedBy { it.position }.map { it.songId },
            st?.songIndex ?: 0,
            st?.positionMs ?: 0L,
            st?.playing ?: false
        )
    }

    // Posisi disimpan tiap ~2 detik saat memutar. Baris antrean hanya
    // ditulis ulang kalau isi atau indeksnya berubah; selebihnya cuma satu
    // baris queue_state, dan paling sering sekali per detik, supaya Room
    // tidak diajak menulis 500 baris tiap dua detik.
    private var lastQueueSignature = ""
    private var lastQueueWriteAt = 0L

    fun saveQueue(list: List<Song>, index: Int, positionMs: Long, playing: Boolean) {
        if (list.isEmpty()) return
        val snapshot = list.take(500).map { it.id }
        val signature = snapshot.joinToString(",") + "#" + index
        val now = System.currentTimeMillis()
        val rowsChanged = signature != lastQueueSignature
        if (!rowsChanged && now - lastQueueWriteAt < 1000L) return
        lastQueueSignature = signature
        lastQueueWriteAt = now
        AppData.scope.launchWrite {
            val db = AppData.db()
            db.withTransaction {
                val dao = db.library()
                if (rowsChanged) {
                    dao.clearQueue()
                    dao.putQueue(snapshot.mapIndexed { i, id -> QueueRow(i, id) })
                }
                dao.putQueueState(QueueStateRow(0, index, positionMs.coerceAtLeast(0L), playing))
            }
        }
    }

    // ---------- lagu (dibaca pohon pustaka Android Auto) ----------
    fun songs(): List<Song> = read { dao -> dao.songs().map { it.toSong() } }

    // ---------- lirik (cache provider) ----------
    fun lyrics(songId: Long): LyricsRow? = read { dao -> dao.lyrics(songId) }

    fun saveLyrics(songId: Long, provider: String, format: String, body: String, durationSec: Int) {
        runBlocking {
            runCatching {
                AppData.db().library().putLyrics(
                    LyricsRow(songId, provider, format, body, durationSec, System.currentTimeMillis())
                )
            }
        }
    }

    // ---------- favorit ----------
    // M-player belum punya UI favorit; tabel dan DAO-nya disiapkan di
    // fondasi data supaya fitur nanti tidak perlu migrasi skema baru.
    fun favorites(): Set<Long> = read { dao -> dao.favorites().map { it.songId }.toSet() }

    fun setFavorite(songId: Long, on: Boolean) {
        AppData.scope.launchWrite {
            val dao = AppData.db().library()
            if (on) dao.putFavorite(FavoriteRow(songId, System.currentTimeMillis()))
            else dao.dropFavorite(songId)
        }
    }
}

// Penulisan database tidak pernah menahan thread UI.
private fun kotlinx.coroutines.CoroutineScope.launchWrite(block: suspend () -> Unit) {
    launch { try { block() } catch (e: Exception) { } }
}

// Pemetaan Song <-> baris Room dipakai juga oleh ScanRepository.
fun Song.toRow() = SongRow(
    id, title, artist, album, duration, path, albumId, year, size, dateAdded, dateModified, uri.toString()
)

fun SongRow.toSong() = Song(
    id, title, artist, album, duration, Uri.parse(uri), path, albumId, year, size, dateAdded, dateModified
)
