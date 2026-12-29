package com.m.player.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.room.withTransaction
import com.m.player.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

// ---------- Cache scan MediaStore (incremental) ----------
// Scan penuh MediaStore itu mahal, jadi hasilnya disimpan di Room dan
// disinkronkan per baris: yang baru atau yang dateModified/ukuran-nya
// berubah saja yang ditulis, yang hilang dari MediaStore dihapus. Tidak
// ada perubahan = tidak ada penulisan sama sekali.
object ScanRepository {
    fun songs(ctx: Context): List<Song> = runBlocking(Dispatchers.IO) { sync(ctx) }

    suspend fun sync(ctx: Context): List<Song> {
        val live = scanMediaStore(ctx)
        val db = AppData.db()
        val dao = db.library()
        val known = dao.stamps().associateBy { it.id }
        val liveIds = live.mapTo(HashSet()) { it.id }
        val changed = live.filter { s ->
            val k = known[s.id]
            k == null || k.dateModified != s.dateModified || k.size != s.size
        }
        val gone = known.keys.filter { it !in liveIds }
        if (changed.isNotEmpty() || gone.isNotEmpty()) {
            db.withTransaction {
                if (changed.isNotEmpty()) dao.putSongs(changed.map { it.toRow() })
                if (gone.isNotEmpty()) dao.dropSongs(gone)
            }
        }
        // Sumber urutan tetap satu: isi Room.
        return dao.songs().map { it.toSong() }
    }

    private fun scanMediaStore(ctx: Context): List<Song> {
        val out = mutableListOf<Song>()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val cols = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DATE_MODIFIED
        )
        try {
            ctx.contentResolver.query(
                uri, cols, "${MediaStore.Audio.Media.IS_MUSIC}!=0", null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    out += Song(
                        id,
                        c.getString(1)?.ifBlank { null } ?: "Tanpa Judul",
                        c.getString(2)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                            ?: "Artis Tidak Diketahui",
                        c.getString(3)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                            ?: "Album Tidak Diketahui",
                        c.getLong(4), ContentUris.withAppendedId(uri, id), c.getString(5) ?: "",
                        c.getLong(6), c.getInt(7), c.getLong(8), c.getLong(9), c.getLong(10)
                    )
                }
            }
        } catch (e: Exception) {
        }
        return out
    }
}

// Uri album untuk pemanggil lama yang masih memakainya langsung.
fun albumUriOf(albumId: Long): Uri? =
    if (albumId > 0) ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
    else null
