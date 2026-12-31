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
import kotlin.math.abs
import kotlin.math.floor
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.drawscope.DrawScope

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

private const val TAU = 6.2831855f

private fun frac(x: Float): Float = x - floor(x)

private fun bounce(f: Float): Float = abs(cos(PI.toFloat() * f))

private fun ambientBase(accent: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
    hsv[1] = (hsv[1] * 0.55f).coerceIn(0f, 1f)
    hsv[2] = 0.07f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

@Composable
private fun ambientLoop(periodSec: Float): State<Float> {
    val transition = rememberInfiniteTransition(label = "ambientLoop")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (periodSec * 1000f).toInt().coerceAtLeast(1),
                easing = LinearEasing
            )
        ),
        label = "ambientLoop"
    )
}

private fun DrawScope.scrimBawah(alfa: Float = 1f) {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f * alfa)),
            startY = size.height * 0.55f,
            endY = size.height
        )
    )
}

private const val PANTUL_N = 26

private fun hshD(n: Int): Float = frac(sin(n * 127.1f) * 43758.547f)

@Composable
fun BolaAcak(accent: Color, periodSec: Float = 28f, alfa: Float = 1f) {
    val clock = ambientLoop(periodSec)
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val t = clock.value
        drawRect(ambientBase(accent))
        val lantai = h * 0.92f
        for (i in 0 until PANTUL_N) {
            for (bola in 0..1) {
            val warna = if (bola == 0) accent else hueShift(accent, 180f)
            val biji = i * 7 + bola * 101
            val r = w * if (bola == 0) 0.042f else 0.028f
            val tinggi = h * (0.28f + 0.58f * hshD(biji + 2))
            val siklus = 5 + (hshD(biji + 3) * 6f).toInt()
            val durasi = 1f / siklus
            val xAwal = hshD(biji + 4)
            val geser = hshD(biji + 5) + bola * (siklus / 2f)
            val arah = if (hshD(biji + 6) < 0.5f) -1f else 1f
            val laju = arah * (0.015f + 0.045f * hshD(biji + 7))
            fun posisi(tt: Float): Offset {
                val waktu = frac(tt / durasi + geser)
                val x = w * frac(xAwal + tt * laju + sin(tt * TAU + geser * TAU) * 0.01f)
                val y = lantai - r - tinggi * bounce(waktu)
                return Offset(x, y)
            }
            val pos = posisi(t)
            val waktu = frac(t / durasi + geser)
            val dekat = 1f - bounce(waktu)
            val urutan = floor(t / durasi + geser).toInt()
            val pantulan = ((urutan % siklus) + siklus) % siklus
            val skala = 0.55f + 0.95f * pantulan / (siklus - 1).coerceAtLeast(1)
            val rTumbuh = r * skala
            val warnaLawan = if (bola == 0) hueShift(accent, 180f) else accent
            val meledak = pantulan == siklus - 1 && waktu >= 0.5f
            val ledakF = if (meledak) (waktu - 0.5f) / 0.5f else 0f
            val lebarBayangan = rTumbuh * (1.2f + 1.6f * dekat)
            drawOval(
                color = Color.Black.copy(alpha = 0.38f * alfa * dekat * (1f - ledakF)),
                topLeft = Offset(pos.x - lebarBayangan / 2f, lantai - rTumbuh * 0.16f),
                size = Size(lebarBayangan, rTumbuh * 0.32f)
            )
            if (!meledak) {
            for (j in 28 downTo 1) {
                val k = j / 28f
                drawCircle(
                    color = warna.copy(alpha = 0.32f * (1f - k) * alfa),
                    radius = rTumbuh * (1f - 0.72f * k),
                    center = posisi(t - j * 0.0035f)
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(warna.copy(alpha = 0.38f * alfa), Color.Transparent),
                    center = pos,
                    radius = rTumbuh * 4.2f
                ),
                radius = rTumbuh * 4.2f,
                center = pos
            )
            drawCircle(
                color = lerp(warna, Color.White, 0.55f).copy(alpha = alfa),
                radius = rTumbuh,
                center = pos
            )
            } else {
                for (p in 0 until 24) {
                    val sudut = TAU * p / 24f + hshD(biji + 40 + p) * 0.35f
                    val jarak = rTumbuh * (1.5f + 9f * ledakF) * (0.55f + 0.75f * hshD(biji + 80 + p))
                    val pusat = Offset(pos.x + cos(sudut) * jarak, lantai - r + sin(sudut) * jarak + ledakF * ledakF * h * 0.05f)
                    drawCircle(
                        color = (if (p % 2 == 0) warna else warnaLawan).copy(alpha = (1f - ledakF) * alfa),
                        radius = rTumbuh * 0.16f * (1f - 0.6f * ledakF),
                        center = pusat
                    )
                }
            }
        }

        }
        scrimBawah(alfa)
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
