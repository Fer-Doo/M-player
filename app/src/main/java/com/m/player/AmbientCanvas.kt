package com.m.player

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

// ---------- YumaAmbientCanvas: DotGrid & Baso ----------
// Dua background ambient untuk latar utama aplikasi (layar daftar dan
// pengaturan), dipilih di Pengaturan > Tampilan > Background utama.
// Aturannya sama dengan ambient lain di app ini: dasar gelap, warna ikut
// aksen cover/dynamic color, gerak pelan (satu putaran puluhan detik),
// tanpa partikel ramai atau kilau terang. Pemanggil boleh menghentikan
// animasi dengan playing=false; untuk latar layar nilainya selalu true
// supaya latar tetap hidup walau lagu dijeda.

/**
 * Geser hue aksen sedikit tanpa keluar dari keluarga warnanya, supaya
 * background ambient punya dua nada. Saturasi dan kecerahan diturunkan agar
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

private fun ambientBase(accent: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
    hsv[1] = (hsv[1] * 0.55f).coerceIn(0f, 1f)
    hsv[2] = 0.07f
    return Color(android.graphics.Color.HSVToColor(hsv))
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

// ---------- Baso: fisika bebas + paralaks sensor ----------
// Tiga bola neon (aksen, lawan hue 180 derajat, dan hue tengah 90 derajat;// ukuran bertingkat berbeda) bergerak
// bebas di bawah gravitasi. Arah gravitasi mengikuti kemiringan ponsel dari
// akselerometer (dihaluskan), jadi memiringkan ponsel menggeser jatuhnya
// bola seperti paralaks. Bola memantul di dinding, langit-langit, dan lantai
// dengan squash, membesar tiap pantulan, dan setelah 50 pantulan total
// pecah menjadi bola-bola kecil yang ikut memantul sendiri lalu memudar;
// bola induk lahir lagi di posisi acak. Bukan partikel kembang api: pecahan
// adalah bola padat bergravitasi yang memantul, bukan percikan.

private const val BASO_PANTUL_MAKS = 50

private class BasoBall(val baseFrac: Float, var hueDeg: Float) {
    var pos: Offset = Offset.Zero
    var vel: Offset = Offset.Zero
    var pantulan: Int = 0
    var squash: Float = 0f
    var squashVertikal: Boolean = true
    var hidup: Boolean = false; var lahir: Float = 1f; var jedaLahir: Float = 0f
    val ekor: ArrayDeque<Offset> = ArrayDeque()

    fun radius(w: Float): Float =
        w * baseFrac * (0.55f + 0.95f * pantulan / BASO_PANTUL_MAKS)
}

private class BasoPecahan(
    var pos: Offset,
    var vel: Offset,
    val r: Float,
    val hueDeg: Float
) {
    var umur: Float = 0f
    var squash: Float = 0f
    var squashVertikal: Boolean = true
    val ekor: ArrayDeque<Offset> = ArrayDeque()
}

private fun basoRespawn(b: BasoBall, w: Float, h: Float, jeda: Float = 0f) {
    b.pantulan = 0
    b.squash = 0f; b.lahir = 0f; b.jedaLahir = jeda; b.hueDeg = Random.nextFloat() * 240f - 120f
    b.pos = Offset(
        w * (0.15f + Random.nextFloat() * 0.70f),
        h * (0.10f + Random.nextFloat() * 0.25f)
    )
    b.vel = Offset(
        w * (Random.nextFloat() * 0.50f - 0.25f),
        h * 0.05f * Random.nextFloat()
    )
    b.ekor.clear()
    b.hidup = true
}

/**
 * [periodSec] dipertahankan untuk kompatibilitas pemanggil lama; gerak Baso
 * sekarang fisika real-time per frame, bukan putaran berperiode.
 */
private fun DrawScope.titikHalusBaso(accent: Color, tick: Long) { val w = size.width; val h = size.height; val langkah = minOf(w, h) / 30f; val warna = lerp(Color.White, accent, 0.32f); var baris = 0; var y = langkah / 2f; while (y < h) { var x = if (baris % 2 == 0) langkah / 2f else langkah; while (x < w) { val denyut = 0.5f + 0.5f * sin(tick * 0.03f - (x + y) / (langkah * 2.2f)); drawCircle(warna.copy(alpha = 0.07f + 0.10f * denyut), radius = langkah * 0.055f * (0.8f + 0.5f * denyut), center = Offset(x, y)); x += langkah }; y += langkah * 0.87f; baris++ } }; @Composable fun BolaAcak(accent: Color, periodSec: Float = 28f, alfa: Float = 1f, jumlah: Int = 3) {
    val context = LocalContext.current
    // Target gravitasi dari sensor (satuan m/s2, sumbu layar) dan versi
    // terhaluskannya yang benar-benar dipakai fisika.
    val gravTarget = remember { floatArrayOf(0f, 9.81f) }
    val grav = remember { floatArrayOf(0f, 9.81f) }
    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event == null || event.values.size < 2) return
                // Layar potret: miring kanan -> gravitasi ke +x, dan
                // akselerometer membaca ax negatif, jadi gx = -ax; gy = ay.
                val gx = (-event.values[0]).coerceIn(-12f, 12f)
                val gy = event.values[1].coerceIn(-12f, 12f)
                // Low-pass supaya tilt terasa seperti paralaks, bukan guncangan.
                gravTarget[0] += (gx - gravTarget[0]) * 0.12f
                gravTarget[1] += (gy - gravTarget[1]) * 0.12f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sm != null && sensor != null) {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { sm?.unregisterListener(listener) }
    }

    val balls = remember(jumlah) {
        listOf(            BasoBall(0.046f, hueDeg = 0f),            BasoBall(0.034f, hueDeg = 180f),            BasoBall(0.024f, hueDeg = 90f), BasoBall(0.040f, hueDeg = 270f), BasoBall(0.028f, hueDeg = 45f)).take(jumlah.coerceIn(1, 5)        )
    }
    val pecahan = remember { mutableListOf<BasoPecahan>() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var tick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(balls) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.033f)
            last = now
            val w = canvasSize.width.toFloat()
            val h = canvasSize.height.toFloat()
            if (w > 0f && h > 0f && dt > 0f) {
                // Haluskan lagi di loop frame agar perubahan gravitasi mulus.
                val k = (dt * 6f).coerceIn(0f, 1f)
                grav[0] += (gravTarget[0] - grav[0]) * k
                grav[1] += (gravTarget[1] - grav[1]) * k
                val gx = grav[0] * h * 0.16f
                val gy = grav[1] * h * 0.16f
                val lantai = h * 0.92f

                for (b in balls) {
                    if (!b.hidup) basoRespawn(b, w, h, jeda = balls.indexOf(b) * 0.15f + Random.nextFloat() * 0.1f); if (b.jedaLahir > 0f) { b.jedaLahir -= dt; continue }; if (b.lahir < 1f) b.lahir = (b.lahir + dt / 0.6f).coerceAtMost(1f)
                    b.squash = max(0f, b.squash - dt * 4f)
                    b.vel = Offset(b.vel.x + gx * dt, b.vel.y + gy * dt)
                    val speed = b.vel.getDistance()
                    val speedMaks = h * 1.45f
                    if (speed > speedMaks) b.vel = b.vel * (speedMaks / speed)
                    b.pos = Offset(b.pos.x + b.vel.x * dt, b.pos.y + b.vel.y * dt)
                    val r = b.radius(w)
                    var pecah = b.pantulan >= BASO_PANTUL_MAKS
                    fun tumbuk(impact: Float, vertikal: Boolean, ambang: Float) {
                        if (impact <= ambang || pecah) return
                        b.pantulan++
                        b.squash = (impact / (h * 0.9f)).coerceIn(0.25f, 1f)
                        b.squashVertikal = vertikal
                        if (b.pantulan >= BASO_PANTUL_MAKS) pecah = true
                    }
                    if (b.pos.x < r) {
                        val impact = -b.vel.x
                        b.pos = Offset(r, b.pos.y)
                        if (b.vel.x < 0f) {
                            b.vel = Offset(max(impact * 0.84f, w * 0.12f), b.vel.y * 0.985f)
                            tumbuk(impact, vertikal = false, ambang = w * 0.05f)
                        }
                    } else if (b.pos.x > w - r) {
                        val impact = b.vel.x
                        b.pos = Offset(w - r, b.pos.y)
                        if (b.vel.x > 0f) {
                            b.vel = Offset(-max(impact * 0.84f, w * 0.12f), b.vel.y * 0.985f)
                            tumbuk(impact, vertikal = false, ambang = w * 0.05f)
                        }
                    }
                    if (!pecah && b.pos.y < r) {
                        val impact = -b.vel.y
                        b.pos = Offset(b.pos.x, r)
                        if (b.vel.y < 0f) {
                            b.vel = Offset(b.vel.x * 0.985f, max(impact * 0.84f, h * 0.10f))
                            tumbuk(impact, vertikal = true, ambang = h * 0.08f)
                        }
                    } else if (!pecah && b.pos.y > lantai - r) {
                        val impact = b.vel.y
                        b.pos = Offset(b.pos.x, lantai - r)
                        if (b.vel.y > 0f) {
                            b.vel = Offset(b.vel.x * 0.985f, -max(impact * 0.84f, h * 0.55f))
                            tumbuk(impact, vertikal = true, ambang = h * 0.08f)
                        }
                    }
                    if (pecah) {
                        repeat(4) { p ->
                            val sudut = Random.nextFloat() * TAU
                            val laju = h * (0.25f + 0.45f * Random.nextFloat())
                            val rp = r * (0.22f + 0.16f * Random.nextFloat())
                            pecahan.add(
                                BasoPecahan(
                                    pos = Offset(
                                        b.pos.x.coerceIn(rp, w - rp),
                                        b.pos.y.coerceIn(rp, lantai - rp)
                                    ),
                                    vel = Offset(
                                        b.vel.x * 0.35f + cos(sudut) * laju,
                                        b.vel.y * 0.35f + sin(sudut) * laju
                                    ),
                                    r = rp,
                                    hueDeg = if (p % 2 == 0) b.hueDeg else (b.hueDeg + 180f) % 360f
                                )
                            )
                        }
                        basoRespawn(b, w, h, jeda = balls.indexOf(b) * 0.15f + Random.nextFloat() * 0.1f); if (b.jedaLahir > 0f) { b.jedaLahir -= dt; continue }; if (b.lahir < 1f) b.lahir = (b.lahir + dt / 0.6f).coerceAtMost(1f)
                    } else {
                        b.ekor.addFirst(b.pos)
                        while (b.ekor.size > 14) b.ekor.removeLast()
                    }
                }

                for (i in balls.indices) for (j in i + 1 until balls.size) { val a = balls[i]; val c = balls[j]; if (a.hidup && c.hidup && a.jedaLahir <= 0f && c.jedaLahir <= 0f) { val ra = a.radius(w); val rc = c.radius(w); val minJarak = ra + rc; val dx = c.pos.x - a.pos.x; val dy = c.pos.y - a.pos.y; val jarak2 = dx * dx + dy * dy; if (jarak2 < minJarak * minJarak && jarak2 > 0.0001f) { val jarak = kotlin.math.sqrt(jarak2); val nx = dx / jarak; val ny = dy / jarak; val invMa = 1f / (ra * ra); val invMc = 1f / (rc * rc); val totalInv = invMa + invMc; val tumpang = minJarak - jarak; a.pos = Offset(a.pos.x - nx * tumpang * (invMa / totalInv), a.pos.y - ny * tumpang * (invMa / totalInv)); c.pos = Offset(c.pos.x + nx * tumpang * (invMc / totalInv), c.pos.y + ny * tumpang * (invMc / totalInv)); val rvn = (c.vel.x - a.vel.x) * nx + (c.vel.y - a.vel.y) * ny; if (rvn < 0f) { val impuls = -(1f + 1f) * rvn / totalInv; a.vel = Offset(a.vel.x - impuls * invMa * nx, a.vel.y - impuls * invMa * ny); c.vel = Offset(c.vel.x + impuls * invMc * nx, c.vel.y + impuls * invMc * ny); a.pantulan++; c.pantulan++; a.squash = (-rvn / (h * 0.9f)).coerceIn(0.25f, 1f); c.squash = a.squash; a.squashVertikal = kotlin.math.abs(ny) > kotlin.math.abs(nx); c.squashVertikal = a.squashVertikal; for (b in listOf(a, c)) { if (b.pantulan >= BASO_PANTUL_MAKS) { val r = b.radius(w); repeat(4) { p -> val sudut = Random.nextFloat() * TAU; val laju = h * (0.25f + 0.45f * Random.nextFloat()); val rp = r * (0.22f + 0.16f * Random.nextFloat()); pecahan.add(BasoPecahan(pos = Offset(b.pos.x.coerceIn(rp, w - rp), b.pos.y.coerceIn(rp, lantai - rp)), vel = Offset(b.vel.x * 0.35f + cos(sudut) * laju, b.vel.y * 0.35f + sin(sudut) * laju), r = rp, hueDeg = if (p % 2 == 0) b.hueDeg else (b.hueDeg + 180f) % 360f)) }; basoRespawn(b, w, h, jeda = balls.indexOf(b) * 0.15f + Random.nextFloat() * 0.1f) } } } } } }; val iter = pecahan.iterator()

                while (iter.hasNext()) {
                    val p = iter.next()
                    p.umur += dt
                    if (p.umur > 3.2f) {
                        iter.remove()
                        continue
                    }
                    p.squash = max(0f, p.squash - dt * 4f)
                    p.vel = Offset(p.vel.x + gx * dt, p.vel.y + gy * dt)
                    p.pos = Offset(p.pos.x + p.vel.x * dt, p.pos.y + p.vel.y * dt)
                    if (p.pos.x < p.r) {
                        p.pos = Offset(p.r, p.pos.y)
                        if (p.vel.x < 0f) {
                            p.squash = (-p.vel.x / (h * 0.9f)).coerceIn(0.2f, 0.8f)
                            p.squashVertikal = false
                            p.vel = Offset(-p.vel.x * 0.78f, p.vel.y * 0.985f)
                        }
                    } else if (p.pos.x > w - p.r) {
                        p.pos = Offset(w - p.r, p.pos.y)
                        if (p.vel.x > 0f) {
                            p.squash = (p.vel.x / (h * 0.9f)).coerceIn(0.2f, 0.8f)
                            p.squashVertikal = false
                            p.vel = Offset(-p.vel.x * 0.78f, p.vel.y * 0.985f)
                        }
                    }
                    if (p.pos.y < p.r) {
                        p.pos = Offset(p.pos.x, p.r)
                        if (p.vel.y < 0f) {
                            p.squash = (-p.vel.y / (h * 0.9f)).coerceIn(0.2f, 0.8f)
                            p.squashVertikal = true
                            p.vel = Offset(p.vel.x * 0.985f, -p.vel.y * 0.78f)
                        }
                    } else if (p.pos.y > lantai - p.r) {
                        p.pos = Offset(p.pos.x, lantai - p.r)
                        if (p.vel.y > 0f) {
                            p.squash = (p.vel.y / (h * 0.9f)).coerceIn(0.2f, 0.8f)
                            p.squashVertikal = true
                            p.vel = Offset(p.vel.x * 0.985f, -max(p.vel.y * 0.78f, h * 0.18f))
                        }
                    }
                    p.ekor.addFirst(p.pos)
                    while (p.ekor.size > 12) p.ekor.removeLast()
                }
            }
            tick++
        }
    }

    Canvas(Modifier.fillMaxSize().onSizeChanged { canvasSize = it }) {
        @Suppress("UNUSED_EXPRESSION") tick
        val w = size.width
        val h = size.height
        drawRect(ambientBase(accent)); titikHalusBaso(accent, tick); val lantai = h * 0.92f

        fun gambarBola(
            pos: Offset,
            r: Float,
            warna: Color,
            ekor: ArrayDeque<Offset>,
            squash: Float,
            squashVertikal: Boolean,
            alfaBola: Float,
            glowSkala: Float
        ) {
            val dekat = (1f - (lantai - pos.y) / (h * 0.55f)).coerceIn(0f, 1f)
            val lebarBayangan = r * (1.2f + 1.6f * dekat)
            drawOval(
                color = Color.Black.copy(alpha = 0.38f * alfaBola * dekat),
                topLeft = Offset(pos.x - lebarBayangan / 2f, lantai - r * 0.16f),
                size = Size(lebarBayangan, r * 0.32f)
            )
            val n = ekor.size.coerceAtLeast(1)
            for ((j, titik) in ekor.withIndex()) {
                val k = j.toFloat() / n
                drawCircle(
                    color = warna.copy(alpha = 0.14f * (1f - k) * alfaBola),
                    radius = r * (1f - 0.72f * k),
                    center = titik
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(warna.copy(alpha = 0.20f * alfaBola), Color.Transparent),
                    center = pos,
                    radius = r * glowSkala
                ),
                radius = r * glowSkala,
                center = pos
            )
            val sx = if (squashVertikal) 1f + 0.38f * squash else 1f - 0.38f * squash
            val sy = if (squashVertikal) 1f - 0.38f * squash else 1f + 0.38f * squash
            drawOval(
                color = warna.copy(alpha = alfaBola),
                topLeft = Offset(pos.x - r * sx, pos.y - r * sy),
                size = Size(r * 2f * sx, r * 2f * sy)
            )
            drawOval(
                color = lerp(warna, Color.White, 0.30f).copy(alpha = alfaBola),
                topLeft = Offset(pos.x - r * 0.72f * sx, pos.y - r * 0.72f * sy),
                size = Size(r * 1.44f * sx, r * 1.44f * sy)); drawOval(color = lerp(warna, Color.White, 0.25f).copy(alpha = 0.45f * alfaBola), topLeft = Offset(pos.x - r * sx, pos.y - r * sy), size = Size(r * 2f * sx, r * 2f * sy), style = Stroke(width = max(1f, r * 0.05f))); drawOval(color = Color.Transparent, topLeft = pos, size = Size(0f, 0f)
            )
        }

        for (p in pecahan) {
            val fade = 1f - ((p.umur - 2.2f) / 1.0f).coerceIn(0f, 1f)
            gambarBola(
                pos = p.pos,
                r = p.r,
                warna = if (p.hueDeg == 0f) accent else hueShift(accent, p.hueDeg),
                ekor = p.ekor,
                squash = p.squash,
                squashVertikal = p.squashVertikal,
                alfaBola = alfa * fade,
                glowSkala = 1.35f
            )
        }
        for (b in balls) {
            if (!b.hidup) continue
            gambarBola(
                pos = b.pos,
                r = b.radius(w) * (0.2f + 0.8f * b.lahir),
                warna = if (b.hueDeg == 0f) accent else hueShift(accent, b.hueDeg),
                ekor = b.ekor,
                squash = b.squash,
                squashVertikal = b.squashVertikal,
                alfaBola = alfa * b.lahir,
                glowSkala = 1.45f
            )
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

/** Sarang titik: titik di sudut-sudut hexagon, berdenyut dan bercahaya dinamis. */
@Composable
fun SarangTitikBg(accent: Color, playing: Boolean, dark: Int = 70) {
    val clock = ambientPhase(playing, 18f)
    val density = LocalDensity.current
    val step = with(density) { 22.dp.toPx() }
    val dotWidth = with(density) { 2.6.dp.toPx() }
    val dotColor = remember(accent) { lerp(Color.White, accent, 0.32f) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        // Titik dihitung sekali per ukuran kanvas, bukan tiap frame.
        val dots = remember(wPx, hPx, step) { val rHex = step * 0.62f; val dxHex = 1.732f * rHex; val dyHex = 1.5f * rHex; val unik = LinkedHashSet<Long>(); buildList { var baris = 0; var cy = -rHex; while (cy <= hPx + rHex) { var cx = if (baris % 2 == 0) -dxHex else -dxHex / 2f; while (cx <= wPx + dxHex) { for (sudut in 0..5) { val a = (sudut * 60f + 30f) * 0.0174533f; val vx = cx + cos(a) * rHex; val vy = cy + sin(a) * rHex; val kunci = ((vx * 2f).toInt().toLong() shl 32) or ((vy * 2f).toInt().toLong() and 0xffffffffL); if (unik.add(kunci)) add(Offset(vx, vy)) }; cx += dxHex }; cy += dyHex; baris++ } } }; Canvas(Modifier.fillMaxSize()) {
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
            val breathe = 0.32f + 0.08f * (0.5f + 0.5f * sin(ang * 0.5f))
            for (d in dots) {
                val dx = d.x - gx; val dy = d.y - gy
                val k = kotlin.math.exp(-(dx * dx + dy * dy) / (gr * gr * 0.35f))
                drawCircle(
                    color = lerp(dotColor, hueShift(accent, 45f * sin(ang - d.x / (step * 3f))), k).copy(alpha = (breathe + 0.55f * k + 0.20f * (0.5f + 0.5f * sin(ang * 3f - (d.x + d.y) / (step * 1.7f))) * k).coerceIn(0f, 1f)),
                    radius = dotWidth * (0.55f + 0.65f * k + 0.25f * (0.5f + 0.5f * sin(ang * 3f - (d.x + d.y) / (step * 1.7f)))),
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
