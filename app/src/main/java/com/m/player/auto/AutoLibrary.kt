package com.m.player.auto

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.m.player.Song
import com.m.player.albumArtUri
import com.m.player.data.LibraryStore
import com.m.player.mediaItem

// ---------- Pohon pustaka untuk Android Auto (Tahap 4) ----------
// Semua isi dibaca dari Room (tabel songs + playlists tahap 2), bukan dari
// MediaStore, jadi browse tetap jalan tanpa memindai ulang. Daftar lagu
// di-cache singkat supaya membuka beberapa folder tidak menembak Room
// berkali-kali.
object AutoLibrary {
    const val ROOT = "mplayer_root"
    const val ALBUMS = "mplayer_albums"
    const val ARTISTS = "mplayer_artists"
    const val PLAYLISTS = "mplayer_playlists"
    const val SONGS = "mplayer_songs"

    private const val ALBUM = "album:"
    private const val ARTIST = "artist:"
    private const val PLAYLIST = "playlist:"

    private const val CACHE_MS = 30_000L
    @Volatile private var cacheAt = 0L
    @Volatile private var cached: List<Song> = emptyList()

    fun songs(ctx: Context): List<Song> {
        val now = System.currentTimeMillis()
        val c = cached
        if (c.isNotEmpty() && now - cacheAt < CACHE_MS) return c
        val loaded = runCatching { LibraryStore.songs() }.getOrDefault(emptyList())
        cached = loaded
        cacheAt = now
        return loaded
    }

    private fun folder(id: String, title: String, subtitle: String?, type: Int, artwork: android.net.Uri? = null,
                       playable: Boolean = false): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(true)
                    .setIsPlayable(playable)
                    .setMediaType(type)
                    .setArtworkUri(artwork)
                    .build()
            )
            .build()

    fun root(): MediaItem = folder(
        ROOT, "Mplayer", null, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, playable = false
    )

    private fun albums(ctx: Context): List<Pair<String, List<Song>>> =
        songs(ctx).groupBy { it.album.ifBlank { "Tanpa album" } }
            .entries.sortedBy { it.key.lowercase() }.map { it.key to it.value }

    private fun artists(ctx: Context): List<Pair<String, List<Song>>> =
        songs(ctx).groupBy { it.artist.ifBlank { "Artis tidak dikenal" } }
            .entries.sortedBy { it.key.lowercase() }.map { it.key to it.value }

    private fun playlists(ctx: Context): List<Pair<String, List<Song>>> {
        val all = songs(ctx).associateBy { it.id }
        val prefs = ctx.getSharedPreferences("mplayer", 0)
        return runCatching { LibraryStore.playlists(prefs) }.getOrDefault(emptyList())
            .map { pl -> pl.name to pl.ids.mapNotNull { all[it.toLongOrNull() ?: -1L] } }
    }

    fun children(ctx: Context, parentId: String): List<MediaItem> = when {
        parentId == ROOT -> listOf(
            folder(ALBUMS, "Album", "${albums(ctx).size} album",
                MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
            folder(ARTISTS, "Artis", "${artists(ctx).size} artis",
                MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
            folder(PLAYLISTS, "Daftar Putar", "${playlists(ctx).size} daftar",
                MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
            folder(SONGS, "Semua Lagu", "${songs(ctx).size} lagu",
                MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, playable = true)
        )
        parentId == ALBUMS -> albums(ctx).map { (name, list) ->
            folder(ALBUM + name, name, "${list.size} lagu", MediaMetadata.MEDIA_TYPE_ALBUM,
                list.firstOrNull()?.let { albumArtUri(it) }, playable = true)
        }
        parentId == ARTISTS -> artists(ctx).map { (name, list) ->
            folder(ARTIST + name, name, "${list.size} lagu", MediaMetadata.MEDIA_TYPE_ARTIST,
                list.firstOrNull()?.let { albumArtUri(it) }, playable = true)
        }
        parentId == PLAYLISTS -> playlists(ctx).map { (name, list) ->
            folder(PLAYLIST + name, name, "${list.size} lagu", MediaMetadata.MEDIA_TYPE_PLAYLIST,
                list.firstOrNull()?.let { albumArtUri(it) }, playable = true)
        }
        parentId == SONGS -> songs(ctx).map { mediaItem(it) }
        parentId.startsWith(ALBUM) -> songsFor(ctx, parentId).map { mediaItem(it) }
        parentId.startsWith(ARTIST) -> songsFor(ctx, parentId).map { mediaItem(it) }
        parentId.startsWith(PLAYLIST) -> songsFor(ctx, parentId).map { mediaItem(it) }
        else -> emptyList()
    }

    fun songsFor(ctx: Context, id: String): List<Song> = when {
        id == SONGS -> songs(ctx)
        id.startsWith(ALBUM) -> {
            val name = id.removePrefix(ALBUM)
            songs(ctx).filter { it.album.ifBlank { "Tanpa album" } == name }
        }
        id.startsWith(ARTIST) -> {
            val name = id.removePrefix(ARTIST)
            songs(ctx).filter { it.artist.ifBlank { "Artis tidak dikenal" } == name }
        }
        id.startsWith(PLAYLIST) -> {
            val name = id.removePrefix(PLAYLIST)
            val all = songs(ctx).associateBy { it.id }
            val prefs = ctx.getSharedPreferences("mplayer", 0)
            runCatching { LibraryStore.playlists(prefs) }.getOrDefault(emptyList())
                .firstOrNull { it.name == name }
                ?.ids?.mapNotNull { all[it.toLongOrNull() ?: -1L] } ?: emptyList()
        }
        else -> emptyList()
    }

    private fun groupNode(ctx: Context, id: String): MediaItem? = when {
        id.startsWith(ALBUM) -> {
            val name = id.removePrefix(ALBUM)
            val list = songsFor(ctx, id)
            folder(id, name, "${list.size} lagu", MediaMetadata.MEDIA_TYPE_ALBUM,
                list.firstOrNull()?.let { albumArtUri(it) }, playable = true)
        }
        id.startsWith(ARTIST) -> {
            val name = id.removePrefix(ARTIST)
            val list = songsFor(ctx, id)
            folder(id, name, "${list.size} lagu", MediaMetadata.MEDIA_TYPE_ARTIST,
                list.firstOrNull()?.let { albumArtUri(it) }, playable = true)
        }
        id.startsWith(PLAYLIST) -> {
            val name = id.removePrefix(PLAYLIST)
            val list = songsFor(ctx, id)
            folder(id, name, "${list.size} lagu", MediaMetadata.MEDIA_TYPE_PLAYLIST,
                list.firstOrNull()?.let { albumArtUri(it) }, playable = true)
        }
        else -> null
    }

    fun item(ctx: Context, mediaId: String): MediaItem? {
        mediaId.toLongOrNull()?.let { id ->
            songs(ctx).firstOrNull { it.id == id }?.let { return mediaItem(it) }
        }
        groupNode(ctx, mediaId)?.let { return it }
        return when (mediaId) {
            ROOT -> root()
            ALBUMS -> folder(ALBUMS, "Album", null, MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS)
            ARTISTS -> folder(ARTISTS, "Artis", null, MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS)
            PLAYLISTS -> folder(PLAYLISTS, "Daftar Putar", null, MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
            SONGS -> folder(SONGS, "Semua Lagu", null, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, playable = true)
            else -> null
        }
    }

    /** Ubah daftar item dari Auto menjadi lagu nyata (folder ikut dijabarkan). */
    fun resolve(ctx: Context, items: List<MediaItem>): List<MediaItem> {
        val out = ArrayList<MediaItem>(items.size)
        for (mi in items) {
            val id = mi.mediaId
            if (mi.localConfiguration != null) {
                out += mi
                continue
            }
            val list = songsFor(ctx, id)
            if (list.isNotEmpty()) {
                list.forEach { out += mediaItem(it) }
            } else if (id.toLongOrNull() != null) {
                songs(ctx).firstOrNull { it.id == id.toLongOrNull() }?.let { out += mediaItem(it) }
            }
        }
        return out
    }
}
