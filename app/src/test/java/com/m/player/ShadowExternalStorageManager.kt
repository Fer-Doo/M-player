package com.m.player

import android.os.Environment
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * Robolectric tidak menyediakan storage volume, sehingga
 * Environment.isExternalStorageManager() melempar
 * ArrayIndexOutOfBoundsException (index 0, length 0) saat ScanScreen
 * dirender untuk screenshot. Shadow ini hanya hidup di src/test:
 * UI/logika aplikasi tidak berubah, status izin eksternal di preview
 * tampil "Belum aktif".
 */
@Implements(Environment::class)
class ShadowExternalStorageManager {
    companion object {
        @JvmStatic
        @Implementation
        fun isExternalStorageManager(): Boolean = false
    }
}
