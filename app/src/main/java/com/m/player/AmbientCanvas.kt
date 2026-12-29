package com.m.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ---------- YumaAmbientCanvas: Aurora & DotGrid ----------
// Dua background ambient untuk latar utama aplikasi (layar daftar dan
// pengaturan), dipilih di Pengaturan > Tampilan > Background utama.
// Aturannya sama dengan ambient lain di app ini: dasar gelap, warna ikut
// aksen cover/dynamic color, gerak pelan (satu putaran puluhan detik),
// tanpa partikel ramai atau kilau terang. Pemanggil boleh menghentikan
// animasi dengan playing=false; untuk latar layar nilainya selalu true
// supaya latar tetap hidup walau lagu dijeda.

private val AmbientBaseDark = Color(0xFF121316)

/**
 * Dasar ambient mengikuti tema. Dulu selalu #121316, jadi di tema Terang
 * latar jadi abu gelap kusam di belakang kartu kaca terang, dan header
 * gelap hampir hilang. Terang: pastel dari aksen. Gelap: tetap gelap.
 */
private fun ambientBase(accent: Color, dark: Boolean): Color =
    if (dark) AmbientBaseDark else lerp(Color.White, accent, 0.10f)

/**
 * Geser hue aksen sedikit tanpa keluar dari keluarga warnanya, supaya
 * pita aurora punya dua nada. Saturasi dan kecerahan diturunkan agar
 * tetap tenang di layar gelap.
 */
private fun hueShift(c: Color, deg: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[0] = (hsv[0] + deg + 360f) % 360f
    hsv[1] = (hsv[1] * 0.80f).coerceIn(0f, 1f)
    hsv[2] = (hsv[2] * 0.92f).coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * Fase 0..1 yang hanya maju selama lagu diputar. Satu putaran
 * [periodSec] detik; dijeda = gambar diam di posisi terakhir.
 * Dikembalikan sebagai State supaya nilainya dibaca di dalam blok gambar:
 * tiap frame cuma menggambar ulang kanvas, komposisi tidak diulang.
 */
@Composable
private fun ambientPhase(playing: Boolean, periodSec: Float): FloatState {
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last) / 1_000_000_000f
            last = now
            phase.floatValue = (phase.floatValue + dt / periodSec) % 1f
        }
    }
    return phase
}

/** Pita cahaya lembut yang bergerak pelan, warna dari aksen cover. */
@Composable
fun AuroraBg(accent: Color, playing: Boolean) {
    val clock = ambientPhase(playing, 32f)
    val tintA = remember(accent) { hueShift(accent, -24f) }
    val tintB = remember(accent) { hueShift(accent, 26f) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val base = remember(accent, dark) { ambientBase(accent, dark) }
    // Terang butuh pita lebih pekat supaya terbaca di atas dasar pastel.
    val gain = if (dark) 1f else 1.45f
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val phase = clock.floatValue
        drawRect(base)

        fun band(turn: Float, yBase: Float, radiusF: Float, color: Color, alpha: Float) {
            val ang = turn * 2f * PI.toFloat()
            val cx = w * (0.5f + 0.32f * sin(ang))
            val cy = h * (yBase + 0.09f * cos(ang * 0.7f))
            val r = w * radiusF
            val c = Offset(cx, cy)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                    center = c,
                    radius = r
                ),
                radius = r,
                center = c
            )
        }

        band(phase, 0.30f, 0.82f, tintA, (0.30f * gain).coerceAtMost(0.6f))
        band(phase + 0.33f, 0.46f, 0.70f, accent, (0.26f * gain).coerceAtMost(0.6f))
        band(phase + 0.66f, 0.36f, 0.60f, tintB, (0.21f * gain).coerceAtMost(0.6f))

        // Satu lapis penjaga kontras, bukan dua. Dulu gradasi bawah .34 dan
        // vignette .30 ditumpuk lagi dengan scrim tema, jadi aksen tenggelam
        // dan latar butek. Gelap: vignette tipis .16. Terang: kabut putih.
        if (dark) {
            drawRect(
                Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)),
                    center = Offset(w / 2f, h * 0.45f),
                    radius = h * 0.78f
                )
            )
        } else {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.22f))
                )
            )
        }
    }
}

/** Kisi titik halus dengan cahaya aksen yang bergerak pelan di belakangnya. */
@Composable
fun DotGridBg(accent: Color, playing: Boolean) {
    val clock = ambientPhase(playing, 38f)
    val density = LocalDensity.current
    val step = with(density) { 22.dp.toPx() }
    val dotWidth = with(density) { 2.6.dp.toPx() }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val base = remember(accent, dark) { ambientBase(accent, dark) }
    // Titik: terang di latar gelap, aksen gelap di latar pastel.
    val dotColor = remember(accent, dark) {
        if (dark) lerp(Color.White, accent, 0.32f) else lerp(Color.Black, accent, 0.55f)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        // Titik dihitung sekali per ukuran kanvas, bukan tiap frame.
        val dots = remember(wPx, hPx, step) {
            buildList {
                var y = step * 0.5f
                while (y < hPx) {
                    var x = step * 0.5f
                    while (x < wPx) {
                        add(Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(base)
            val ang = clock.floatValue * 2f * PI.toFloat()
            val gx = w * (0.5f + 0.28f * sin(ang))
            val gy = h * (0.42f + 0.14f * cos(ang))
            val gr = maxOf(w, h) * 0.55f
            val glow = Offset(gx, gy)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = if (dark) 0.22f else 0.30f), Color.Transparent),
                    center = glow,
                    radius = gr
                ),
                radius = gr,
                center = glow
            )
            // Satu panggilan untuk semua titik; alfa bernapas pelan.
            val breathe = 0.13f + 0.05f * (0.5f + 0.5f * sin(ang * 0.5f))
            drawPoints(
                points = dots,
                pointMode = PointMode.Points,
                color = dotColor.copy(alpha = breathe),
                strokeWidth = dotWidth,
                cap = StrokeCap.Round
            )
            // Cuma satu lapis tipis di bawah, bukan .34 hitam.
            drawRect(
                Brush.verticalGradient(
                    listOf(
                        Color.Transparent,
                        if (dark) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.18f)
                    )
                )
            )
        }
    }
}
