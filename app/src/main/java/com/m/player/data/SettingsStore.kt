package com.m.player.data

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.m.player.Settings
import com.m.player.loadSettingsLegacy
import com.m.player.saveSettingsLegacyMirror
import com.m.player.settingsFromJson
import com.m.player.settingsToJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import org.json.JSONObject

// ---------- Pengaturan di DataStore ----------
// DataStore jadi sumber kebenaran pengaturan. Isinya satu string JSON
// (settingsToJson/settingsFromJson yang sudah dipakai backup), jadi
// pemetaan field tidak ditulis dua kali dan restore backup tetap sama.
// Instal lama: sekali dibaca dari SharedPreferences lalu ditulis ke
// DataStore; kunci prefs lama dibiarkan utuh untuk rollback.
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object SettingsStore {
    private val KEY = stringPreferencesKey("settings_json")

    fun load(prefs: SharedPreferences): Settings {
        val ctx = AppData.app
        val raw = runBlocking(Dispatchers.IO) {
            runCatching { ctx.settingsDataStore.data.first()[KEY] }.getOrNull()
        }
        if (raw != null) {
            runCatching { return settingsFromJson(JSONObject(raw), loadSettingsLegacy(prefs)) }
        }
        val legacy = loadSettingsLegacy(prefs)
        write(legacy)
        return legacy
    }

    // Tulis lewat DataStore; mirror ke prefs lama masih dilakukan satu
    // versi ini karena beberapa pembaca langsung (mis. layanan notifikasi
    // membaca lyricDesktop) belum dipindah.
    fun save(prefs: SharedPreferences, s: Settings) {
        write(s)
        runCatching { saveSettingsLegacyMirror(prefs, s) }
    }

    // Slider mengubah pengaturan puluhan kali per detik; tulis ditahan
    // sebentar dan hanya nilai terakhir yang ditulis, jadi DataStore tidak
    // menulis berkas berulang-ulang saat jari masih menggeser.
    private var pending: Job? = null

    fun write(s: Settings) {
        val ctx = AppData.app
        val json = runCatching { settingsToJson(s).toString() }.getOrNull() ?: return
        pending?.cancel()
        pending = AppData.scope.launch {
            delay(150)
            runCatching { ctx.settingsDataStore.edit { it[KEY] = json } }
        }
    }

    // Penulisan sinkron untuk kasus yang harus selesai sebelum proses
    // berikutnya (migrasi awal dan restore backup).
    fun writeBlocking(s: Settings) {
        val ctx = AppData.app
        val json = runCatching { settingsToJson(s).toString() }.getOrNull() ?: return
        runBlocking(Dispatchers.IO) {
            runCatching { ctx.settingsDataStore.edit { it[KEY] = json } }
        }
    }
}
