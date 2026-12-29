package com.m.player.image

import android.content.Context
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.toBitmap
import com.m.player.Song
import com.m.player.coverBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath

// ---------- Coil 3 untuk semua sampul ----------
// Satu model (CoverModel) dipakai sampul album, artis, miniplayer, layar
// putar, dan notifikasi. Fetcher-nya memakai jalur sampul yang sudah ada
// (embedded picture -> thumbnail MediaStore -> albumart -> berkas
// cover/folder), jadi piksel yang tampil tetap sama, sementara Coil yang
// mengurus cache memori + disk, pembatalan, dan downsampling sesuai
// ukuran tampil (target px per pemanggil).
data class CoverModel(val song: Song, val target: Int)

// Kunci cache: satu album cukup sekali decode per bucket ukuran.
class CoverKeyer : Keyer<CoverModel> {
    override fun key(data: CoverModel, options: Options): String =
        "cover-${data.song.albumId}-${data.song.id}-${data.target}"
}

class CoverFetcher(private val data: CoverModel, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        val bmp = withContext(Dispatchers.IO) {
            runCatching { coverBitmap(options.context, data.song, data.target) }.getOrNull()
        } ?: return null
        return ImageFetchResult(bmp.asImage(), false, DataSource.MEMORY)
    }

    class Factory : Fetcher.Factory<CoverModel> {
        override fun create(data: CoverModel, options: Options, imageLoader: ImageLoader): Fetcher =
            CoverFetcher(data, options)
    }
}

object Covers {
    @Volatile
    private var ready = false

    fun init(ctx: Context) {
        if (ready) return
        ready = true
        val app = ctx.applicationContext
        runCatching {
            SingletonImageLoader.setSafe { context ->
                ImageLoader.Builder(context)
                    .memoryCache {
                        MemoryCache.Builder().maxSizePercent(context, 0.20).build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(context.cacheDir.resolve("sampul").toOkioPath())
                            .maxSizePercent(0.02)
                            .build()
                    }
                    .components {
                        add(CoverKeyer())
                        add(CoverFetcher.Factory())
                    }
                    .build()
            }
        }
    }

    // Bitmap untuk pemakai yang butuh piksel langsung (aksen warna dinamis
    // dan artwork notifikasi). Tetap lewat Coil, jadi cache-nya sama.
    suspend fun bitmap(ctx: Context, song: Song, target: Int): Bitmap? {
        init(ctx)
        val request = ImageRequest.Builder(ctx)
            .data(CoverModel(song, target))
            .size(target)
            .build()
        val result = runCatching { SingletonImageLoader.get(ctx).execute(request) }.getOrNull()
        return (result as? SuccessResult)?.image?.toBitmap()
    }
}
