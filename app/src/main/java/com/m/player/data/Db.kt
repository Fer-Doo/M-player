package com.m.player.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

// ---------- Skema Room (fondasi data Tahap 2) ----------
// Satu database untuk data yang harus awet: cache hasil scan MediaStore,
// antrean, daftar putar, favorit, jumlah putar, dan lagu tersembunyi.
// Skema diekspor ke app/schemas supaya migrasi versi berikutnya bisa
// ditulis manual dan diuji, bukan destructive fallback.

@Entity(tableName = "songs")
data class SongRow(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val path: String,
    val albumId: Long,
    val year: Int,
    val size: Long,
    val dateAdded: Long,
    val dateModified: Long,
    val uri: String
)

// Proyeksi ringan untuk pembanding scan incremental: cuma id + stempel
// berubah, jadi diff tidak perlu membaca kolom teks yang besar.
data class SongStamp(
    val id: Long,
    val dateModified: Long,
    val size: Long
)

@Entity(tableName = "queue")
data class QueueRow(
    @PrimaryKey val position: Int,
    val songId: Long
)

// Satu baris saja (id = 0): posisi lagu terakhir dan titik waktunya.
@Entity(tableName = "queue_state")
data class QueueStateRow(
    @PrimaryKey val id: Int = 0,
    val songIndex: Int,
    val positionMs: Long,
    val playing: Boolean
)

@Entity(tableName = "playlists")
data class PlaylistRow(
    @PrimaryKey val name: String,
    val position: Int
)

@Entity(tableName = "playlist_items", primaryKeys = ["playlist", "position"])
data class PlaylistItemRow(
    val playlist: String,
    val position: Int,
    val songId: String
)

@Entity(tableName = "play_counts")
data class PlayCountRow(
    @PrimaryKey val songId: Long,
    val plays: Int
)

@Entity(tableName = "hidden_songs")
data class HiddenRow(
    @PrimaryKey val songId: String
)

// Cache lirik hasil provider jaringan, satu baris per lagu. Format LRC
// atau TTML (per kata) disimpan apa adanya supaya bisa diparse ulang.
@Entity(tableName = "lyrics")
data class LyricsRow(
    @PrimaryKey val songId: Long,
    val provider: String,
    val format: String,
    val body: String,
    val durationSec: Int,
    val fetchedAt: Long
)

@Entity(tableName = "favorites")
data class FavoriteRow(
    @PrimaryKey val songId: Long,
    val addedAt: Long
)

@Dao
interface LibraryDao {
    // songs
    @Query("SELECT * FROM songs ORDER BY title ASC")
    suspend fun songs(): List<SongRow>

    @Query("SELECT id, dateModified, size FROM songs")
    suspend fun stamps(): List<SongStamp>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSongs(rows: List<SongRow>)

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun dropSongs(ids: List<Long>)

    // queue
    @Query("SELECT * FROM queue ORDER BY position ASC")
    suspend fun queue(): List<QueueRow>

    @Query("DELETE FROM queue")
    suspend fun clearQueue()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putQueue(rows: List<QueueRow>)

    @Query("SELECT * FROM queue_state WHERE id = 0")
    suspend fun queueState(): QueueStateRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putQueueState(row: QueueStateRow)

    // playlists
    @Query("SELECT * FROM playlists ORDER BY position ASC")
    suspend fun playlists(): List<PlaylistRow>

    @Query("SELECT * FROM playlist_items ORDER BY position ASC")
    suspend fun playlistItems(): List<PlaylistItemRow>

    @Query("DELETE FROM playlists")
    suspend fun clearPlaylists()

    @Query("DELETE FROM playlist_items")
    suspend fun clearPlaylistItems()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlaylists(rows: List<PlaylistRow>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlaylistItems(rows: List<PlaylistItemRow>)

    @Transaction
    suspend fun replacePlaylists(rows: List<PlaylistRow>, items: List<PlaylistItemRow>) {
        clearPlaylists()
        clearPlaylistItems()
        putPlaylists(rows)
        putPlaylistItems(items)
    }

    // play counts
    @Query("SELECT * FROM play_counts")
    suspend fun playCounts(): List<PlayCountRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlayCounts(rows: List<PlayCountRow>)

    @Query("SELECT plays FROM play_counts WHERE songId = :songId")
    suspend fun plays(songId: Long): Int?

    @Transaction
    suspend fun bumpPlay(songId: Long) {
        putPlayCounts(listOf(PlayCountRow(songId, (plays(songId) ?: 0) + 1)))
    }

    // hidden
    @Query("SELECT * FROM hidden_songs")
    suspend fun hidden(): List<HiddenRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putHidden(rows: List<HiddenRow>)

    @Query("DELETE FROM hidden_songs")
    suspend fun clearHidden()

    // favorites
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    suspend fun favorites(): List<FavoriteRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putFavorite(row: FavoriteRow)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun dropFavorite(songId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    suspend fun isFavorite(songId: Long): Boolean

    // lyrics
    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    suspend fun lyrics(songId: Long): LyricsRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putLyrics(row: LyricsRow)

    @Query("DELETE FROM lyrics WHERE songId = :songId")
    suspend fun dropLyrics(songId: Long)
}

@Database(
    entities = [
        SongRow::class, QueueRow::class, QueueStateRow::class, PlaylistRow::class,
        PlaylistItemRow::class, PlayCountRow::class, HiddenRow::class, FavoriteRow::class,
        LyricsRow::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao

    companion object {
        // Migrasi manual ditambahkan di sini tiap versi skema naik. Tidak ada
        // fallbackToDestructiveMigration: data pengguna tidak boleh dibuang
        // hanya karena versi database berubah.
        // 1 -> 2: tabel lyrics (cache lirik multi-provider). Migrasi aditif,
        // tidak ada tabel lama yang disentuh atau dihapus.
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lyrics` (" +
                        "`songId` INTEGER NOT NULL, `provider` TEXT NOT NULL, " +
                        "`format` TEXT NOT NULL, `body` TEXT NOT NULL, " +
                        "`durationSec` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`songId`))"
                )
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        @Volatile
        private var instance: AppDatabase? = null

        fun get(ctx: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                ctx.applicationContext, AppDatabase::class.java, "mplayer.db"
            ).addMigrations(*MIGRATIONS).build().also { instance = it }
        }
    }
}

// Konteks aplikasi untuk pemanggil sinkron dari UI (pola lama tetap
// dipertahankan supaya kode tampilan tidak perlu diubah).
object AppData {
    lateinit var app: Context

    fun init(ctx: Context) {
        if (!this::app.isInitialized) app = ctx.applicationContext
    }

    // Tulis database tidak boleh menahan UI: semua penulisan lewat scope ini.
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun db(): AppDatabase = AppDatabase.get(app)
}
