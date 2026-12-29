package com.m.player.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold start aplikasi, diukur dengan dan tanpa baseline profile supaya
 * selisihnya kelihatan.
 *
 *   ./gradlew :baselineprofile:connectedBenchmarkAndroidTest
 *
 * Varian BaselineProfile butuh profil sudah dihasilkan lebih dulu
 * (lihat BaselineProfileGenerator); varian None bisa jalan kapan saja.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class StartupBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun coldStartupBaselineProfile() =
        startup(CompilationMode.Partial(BaselineProfileMode.Require))

    @Test
    fun coldStartupNoCompilation() = startup(CompilationMode.None())

    private fun startup(mode: CompilationMode) = rule.measureRepeated(
        packageName = PKG,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = mode,
        iterations = 10,
        startupMode = StartupMode.COLD,
        setupBlock = { pressHome() }
    ) {
        startActivityAndWait()
    }
}
