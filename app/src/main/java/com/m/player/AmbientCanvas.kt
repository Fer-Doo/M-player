package com.m.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

// ---------- YumaAmbientCanvas: Gelombang Titik & DotGrid ----------
// Dua background ambient untuk latar utama aplikasi (layar daftar dan
// pengaturan), dipilih di Pengaturan > Tampilan > Background utama.
// Aturannya sama dengan ambient lain di app ini: dasar gelap, warna ikut
// aksen cover/dynamic color, gerak pelan (satu putaran puluhan detik),
// tanpa partikel ramai atau kilau terang. Pemanggil boleh menghentikan
// animasi dengan playing=false; untuk latar layar nilainya selalu true
// supaya latar tetap hidup walau lagu dijeda.

/**
 * Geser hue aksen sedikit tanpa keluar dari keluarga warnanya, supaya
 * gelombang titik punya dua nada. Saturasi dan kecerahan diturunkan agar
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

@Composable
fun Sirkuit(accent: Color, playing: Boolean = true) {
    val clock = ambientPhase(playing, 16f)
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val t = clock.floatValue
        drawRect(Color.Black)
        val l = w * 0.18f
        for (s in listOf(1f, -1f)) {
            val x = if (s > 0f) 0f else w
            for (i in 1..9) {
                val a = Offset(x, h * i / 11f)
                val b = a + Offset(s * l, 0f)
                val c = b + Offset(0f, l)
                drawLine(accent.copy(alpha = 0.3f), a, b, 2f)
                drawLine(accent.copy(alpha = 0.3f), b, c, 2f)
                drawCircle(accent, 2f, c)
                val p = ((t + i / 9f) % 1f) * 2f
                val d = if (p < 1f) Offset(s, 0f) else Offset(0f, 1f)
                val q = if (p < 1f) a + Offset(s * l * p, 0f) else b + Offset(0f, l * (p - 1f))
                val n = Offset(-d.y, d.x) * 3f
                drawLine(accent, q - d * 5f + n, q, 2f)
                drawLine(accent, q - d * 5f - n, q, 2f)
            }
        }
        for (ix in 0..4) for (iy in 0..4) {
            val p = Offset(16f + ix * 9f, 16f + iy * 9f)
            drawRect(accent.copy(alpha = 0.5f), p, Size(3f, 3f))
            drawRect(accent.copy(alpha = 0.5f), Offset(w - p.x - 3f, h - p.y - 3f), Size(3f, 3f))
        }
    }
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

/**
 * Gelombang titik di kiri-kanan layar; kolom tengah (10..22) dibiarkan
 * hitam supaya area isi tetap tenang dan terbaca.
 */
@Composable
fun GelombangTitik(accent: Color, playing: Boolean = true) {
    val kedua = remember(accent) { hueShift(accent, 26f) }
    val transisi = rememberInfiniteTransition(label = "gelombangTitik")
    val faseAnim by transisi.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing)
        ),
        label = "faseGelombangTitik"
    )
    val fase = if (playing) faseAnim else 0f
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color.Black)
        val d = size.width / 32f
        if (d <= 0f) return@Canvas
        val baris = ceil(size.height / d).toInt()
        for (kolom in 0 until 32) {
            if (kolom in 10..22) continue
            for (barisKe in 0 until baris) {
                val t = 0.5f + 0.5f * sin(fase + kolom * 0.45f + barisKe * 0.45f)
                drawCircle(
                    color = lerp(accent, kedua, t),
                    radius = d * (0.05f + 0.27f * t),
                    center = Offset((kolom + 0.5f) * d, (barisKe + 0.5f) * d)
                )
            }
        }
    }
}

/** Kisi titik halus dengan cahaya aksen yang bergerak pelan di belakangnya. */
@Composable
fun DotGridBg(accent: Color, playing: Boolean, dark: Int = 70) {
    val clock = ambientPhase(playing, 18f)
    val density = LocalDensity.current
    val step = with(density) { 22.dp.toPx() }
    val dotWidth = with(density) { 2.6.dp.toPx() }
    val dotColor = remember(accent) { lerp(Color.White, accent, 0.32f) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        // Titik dihitung sekali per ukuran kanvas, bukan tiap frame.
        val dots = remember(wPx, hPx, step) {
            buildList {
                var y = 0f
                while (y <= hPx) {
                    var x = 0f
                    while (x <= wPx) {
                        add(Offset(x, y))
                        if (x >= wPx) break; x = minOf(x + step, wPx)
                    }
                    if (y >= hPx) break; y = minOf(y + step, hPx)
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(lerp(Color(0xFF2A2C33), Color.Black, (dark.coerceIn(2, 100) - 2) / 98f))
            val ang = clock.floatValue * 2f * PI.toFloat()
            fun reflect(v: Float, m: Float): Float { if (m <= 0f) return 0f; val p = 2f * m; var t = v % p; if (t < 0f) t += p; return if (t <= m) t else p - t }; val gx = reflect(w * (0.5f + 0.42f * sin(ang * 0.71f) + 0.22f * sin(ang * 1.93f + 1.3f)), w)
            val gy = reflect(h * (0.5f + 0.38f * cos(ang * 0.53f + 0.7f) + 0.20f * sin(ang * 1.47f)), h)
            val gr = minOf(w, h) * 0.55f
            val glow = Offset(gx, gy)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.30f), Color.Transparent),
                    center = glow,
                    radius = gr
                ),
                radius = gr,
                center = glow
            )
            // Satu panggilan untuk semua titik; alfa bernapas pelan.
            val breathe = 0.08f + 0.04f * (0.5f + 0.5f * sin(ang * 0.5f))
            for (d in dots) {
                val dx = d.x - gx; val dy = d.y - gy
                val k = kotlin.math.exp(-(dx * dx + dy * dy) / (gr * gr * 0.35f))
                drawCircle(
                    color = lerp(dotColor, accent, k).copy(alpha = (breathe + 0.55f * k).coerceIn(0f, 1f)),
                    radius = dotWidth * (0.5f + 0.5f * k),
                    center = d
                )
            }
            drawRect(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.03f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.34f)
                    )
                )
            )
        }
    }
}
