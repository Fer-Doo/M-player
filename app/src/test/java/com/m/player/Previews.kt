package com.m.player

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.m.player.data.AppData
import androidx.media3.exoplayer.ExoPlayer

/**
 * @Preview layar utama untuk Roborazzi auto-generate
 * (generateComposePreviewRobolectricTests + ComposablePreviewScanner).
 * Berada di src/test agar tidak menambah dependensi runtime ke APK dan
 * tidak mengubah UI/logika aplikasi. Popup warna ada di ScreenshotTest.kt.
 */
private val accent = Color(0xFFE08A5A)

@Composable
private fun PreviewHost(content: @Composable (Context) -> Unit) {
    val ctx = LocalContext.current
    remember { runCatching { AppData.init(ctx) }; true }
    MaterialTheme(colorScheme = darkColorScheme(primary = accent)) {
        Surface(Modifier.fillMaxSize()) { content(ctx) }
    }
}

@Composable
private fun SettingsPreview(section: String) = PreviewHost { ctx ->
    val prefs = remember { ctx.getSharedPreferences("mplayer", Context.MODE_PRIVATE) }
    val player = remember { ExoPlayer.Builder(ctx).build() }
    SettingsScreen(
        ctx, prefs, Settings(), {}, player, accent, null, emptyList(), -1,
        Actions({ _, _ -> }, {}, {}, {}, {}, {}, {}, { _ -> }, { _, _ -> }, {}, {}, {}, {}), 0L, false, section, {}, {},
    )
}

@Preview(name = "01-pengaturan", widthDp = 411, heightDp = 891, showBackground = true)
@Composable fun PengaturanPreview() = SettingsPreview("home")

@Preview(name = "03-tampilan-pemutar", widthDp = 411, heightDp = 891, showBackground = true)
@Composable fun TampilanPemutarPreview() = SettingsPreview("display")

@Preview(name = "02-sumber-media", widthDp = 411, heightDp = 891, showBackground = true)
@Composable
fun SumberMediaPreview() = PreviewHost { ctx ->
    val prefs = remember { ctx.getSharedPreferences("mplayer", Context.MODE_PRIVATE) }
    val actions = remember {
        Actions({ _, _ -> }, {}, {}, {}, {}, {}, {}, { _ -> }, { _, _ -> }, {}, {}, {}, {})
    }
    ScanScreen(ctx, prefs, emptyList(), true, {}, Settings(), {}, actions, {})
}

@Preview(name = "05-engine", widthDp = 411, heightDp = 891, showBackground = true)
@Composable
fun EnginePreview() = PreviewHost { ctx ->
    val prefs = remember { ctx.getSharedPreferences("mplayer", Context.MODE_PRIVATE) }
    val player = remember { ExoPlayer.Builder(ctx).build() }
    // Di aplikasi Aurora hidup di dalam LazyColumn; tanpa itu Column
    // GroupCard kepres setinggi layar dan teksnya saling timpa.
    LazyColumn(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 124.dp),
    ) {
        item { Aurora(ctx, prefs, Settings(), {}, player, accent, null, emptyList(), -1) }
    }
}
