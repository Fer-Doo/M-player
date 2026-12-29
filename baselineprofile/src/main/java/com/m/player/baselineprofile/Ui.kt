package com.m.player.baselineprofile

import androidx.test.uiautomator.UiDevice

/** Id aplikasi yang diukur. Bisa diganti lewat argumen targetAppId. */
internal const val PKG = "com.m.player"

/**
 * Geser daftar lagu satu layar penuh, bolak-balik. Dipakai baik oleh
 * pembuat baseline profile maupun macrobenchmark scroll supaya keduanya
 * menyentuh jalur gambar yang sama.
 */
internal fun scrollList(device: UiDevice, up: Boolean = true) {
    val w = device.displayWidth
    val h = device.displayHeight
    val x = w / 2
    val from = (h * if (up) 0.74f else 0.30f).toInt()
    val to = (h * if (up) 0.30f else 0.74f).toInt()
    device.swipe(x, from, x, to, 12)
    device.waitForIdle()
}
