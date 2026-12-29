package com.m.player.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Membuat baseline profile untuk aplikasi: jalankan sekali di perangkat
 * atau emulator, lalu berkas hasilnya ikut di-commit.
 *
 *   ./gradlew :app:generateReleaseBaselineProfile
 *
 * Hasilnya ditulis ke app/src/release/generated/baselineProfiles/ dan
 * dibaca otomatis oleh varian release (R8 aktif).
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        val pkg = InstrumentationRegistry.getArguments().getString("targetAppId") ?: PKG
        rule.collect(
            packageName = pkg,
            includeInStartupProfile = true,
            maxIterations = 12
        ) {
            pressHome()
            startActivityAndWait()
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            device.wait(Until.hasObject(By.pkg(pkg).depth(0)), 8_000)
            // Daftar lagu digeser naik-turun: baris lagu, sampul, dan
            // miniplayer ikut masuk profil, bukan cuma layar pertama.
            repeat(3) { scrollList(device, up = true) }
            repeat(2) { scrollList(device, up = false) }
        }
    }
}
