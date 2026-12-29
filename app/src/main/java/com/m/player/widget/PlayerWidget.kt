package com.m.player.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.m.player.PlaybackService
import com.m.player.R
import java.io.File

// ---------- Widget pemutar (Tahap 4) ----------
// Glance 1.1.1. Hemat baterai: tidak ada polling sama sekali.
// updatePeriodMillis=0 di player_widget_info.xml, dan widget hanya
// digambar ulang saat layanan pemutaran melaporkan perubahan (lagu
// berganti atau play/pause berubah). Sampul 256 px ditulis ke cache saat
// lagu berganti, jadi proses widget hanya membaca satu JPEG kecil.
data class NowPlaying(
    val hasSong: Boolean,
    val title: String,
    val artist: String,
    val playing: Boolean,
    val coverPath: String?
)

object NowPlayingWidget {
    private const val PREFS = "widget_state"
    const val COVER_FILE = "widget_cover.jpg"

    fun read(ctx: Context): NowPlaying {
        val p = ctx.getSharedPreferences(PREFS, 0)
        val has = p.getBoolean("hasSong", false)
        val cover = File(ctx.cacheDir, COVER_FILE)
        return NowPlaying(
            hasSong = has,
            title = p.getString("title", "").orEmpty().ifBlank { "Mplayer" },
            artist = p.getString("artist", "").orEmpty().ifBlank { "Belum ada lagu diputar" },
            playing = p.getBoolean("playing", false),
            coverPath = if (has && cover.isFile) cover.absolutePath else null
        )
    }

    fun write(ctx: Context, title: String, artist: String, playing: Boolean) {
        ctx.getSharedPreferences(PREFS, 0).edit()
            .putBoolean("hasSong", true)
            .putString("title", title)
            .putString("artist", artist)
            .putBoolean("playing", playing)
            .apply()
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, 0).edit()
            .putBoolean("hasSong", false)
            .putString("title", "")
            .putString("artist", "")
            .putBoolean("playing", false)
            .apply()
        runCatching { File(ctx.cacheDir, COVER_FILE).delete() }
    }

    /** Digambar ulang hanya saat keadaan pemutaran berubah. */
    suspend fun refresh(ctx: Context) {
        runCatching { PlayerWidget().updateAll(ctx) }
    }
}

class PlayerWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val st = NowPlayingWidget.read(context)
        val cover: Bitmap? = st.coverPath?.let { path ->
            runCatching {
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 2 })
            }.getOrNull()
        }
        provideContent { Body(context, st, cover) }
    }
}

class PlayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PlayerWidget()
}

private val bgColor = ColorProvider(0xFF15181F.toInt())
private val fgColor = ColorProvider(0xFFF2F3F5.toInt())
private val dimColor = ColorProvider(0xB3FFFFFF.toInt())

private fun service(ctx: Context, action: String) =
    actionStartService(Intent(ctx, PlaybackService::class.java).setAction(action), true)

@Composable
private fun Body(ctx: Context, st: NowPlaying, cover: Bitmap?) {
    Column(
        modifier = GlanceModifier.fillMaxSize().background(bgColor).padding(12.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Image(
                provider = if (cover != null) ImageProvider(cover)
                else ImageProvider(R.drawable.ic_launcher_image),
                contentDescription = "Sampul",
                modifier = GlanceModifier.size(52.dp).cornerRadius(12.dp)
            )
            Column(modifier = GlanceModifier.defaultWeight().padding(start = 12.dp)) {
                Text(
                    text = st.title,
                    maxLines = 1,
                    style = TextStyle(color = fgColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                )
                Text(
                    text = st.artist,
                    maxLines = 1,
                    style = TextStyle(color = dimColor, fontSize = 12.sp, fontWeight = FontWeight.Normal)
                )
            }
            if (st.hasSong) {
                Image(
                    provider = ImageProvider(R.drawable.widget_prev),
                    contentDescription = "Sebelumnya",
                    modifier = GlanceModifier.size(34.dp)
                        .clickable(service(ctx, "com.m.player.PREV"))
                )
                Image(
                    provider = ImageProvider(
                        if (st.playing) R.drawable.widget_pause else R.drawable.widget_play
                    ),
                    contentDescription = if (st.playing) "Jeda" else "Putar",
                    modifier = GlanceModifier.size(38.dp).padding(2.dp)
                        .clickable(service(ctx, "com.m.player.TOGGLE"))
                )
                Image(
                    provider = ImageProvider(R.drawable.widget_next),
                    contentDescription = "Berikutnya",
                    modifier = GlanceModifier.size(34.dp)
                        .clickable(service(ctx, "com.m.player.NEXT"))
                )
            }
        }
    }
}
