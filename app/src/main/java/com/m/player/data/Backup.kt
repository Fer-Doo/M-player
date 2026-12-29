package com.m.player.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

// ---------- Backup JSON (Tahap 5) ----------
// Berkas cadangan versi 3 memakai kotlinx.serialization: satu dokumen
// bertipe untuk pengaturan, daftar putar, favorit, antrean, dan preset EQ.
// Identitas lagu selalu disimpan portabel (path + judul + artis + album +
// durasi) seperti backup lama, supaya cadangan tetap bisa dipulihkan
// setelah pustaka dipindai ulang atau ponsel berganti.
//
// Cadangan lama (versi 1 dan 2, ditulis dengan org.json) tetap bisa
// dipulihkan: kalau versi bukan 3, BackupCodec mengembalikan null dan
// pemulihan memakai pembaca lama yang sudah teruji.

const val BACKUP_VERSION = 3

@Serializable
data class SongRef(
    val path: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val duration: Long = 0L
)

@Serializable
data class PlaylistDoc(
    val name: String = "",
    val songs: List<SongRef> = emptyList()
)

@Serializable
data class QueueDoc(
    val songs: List<SongRef> = emptyList(),
    val index: Int = 0,
    val positionMs: Long = 0L,
    val shuffle: Boolean = false
)

/** Preset EQ: kurva + preamp. `source` menyimpan asal preset (mis. AutoEq). */
@Serializable
data class EqPresetDoc(
    val name: String = "",
    val bands: Int = 10,
    val gains: List<Float> = emptyList(),
    val preamp: Float = 0f,
    val autoEq: Boolean = false,
    val source: String = ""
)

@Serializable
data class PlayCountDoc(
    val song: SongRef = SongRef(),
    val count: Int = 0
)

@Serializable
data class TagOverrideDoc(
    val song: SongRef = SongRef(),
    val fields: JsonObject = JsonObject(emptyMap())
)

@Serializable
data class BackupDoc(
    val app: String = "mplayer",
    val version: Int = BACKUP_VERSION,
    val createdAt: String = "",
    val settings: com.m.player.Settings? = null,
    val playlists: List<PlaylistDoc> = emptyList(),
    val favorites: List<SongRef> = emptyList(),
    val queue: QueueDoc? = null,
    val eqPresets: List<EqPresetDoc> = emptyList(),
    @SerialName("hidden") val hiddenSongs: List<SongRef> = emptyList(),
    val customFolders: List<String> = emptyList(),
    val blockedFolders: List<String> = emptyList(),
    val playCounts: List<PlayCountDoc> = emptyList(),
    val tagOverrides: List<TagOverrideDoc> = emptyList()
)

object BackupCodec {
    // ignoreUnknownKeys: cadangan dari versi aplikasi yang lebih baru tetap
    // terbaca. coerceInputValues: nilai aneh (mis. null pada Int) jatuh ke
    // default, bukan menggagalkan seluruh pemulihan.
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        prettyPrint = true
        explicitNulls = false
    }

    fun encode(doc: BackupDoc): String = json.encodeToString(BackupDoc.serializer(), doc)

    /** null = bukan cadangan versi 3 (biar pembaca cadangan lama yang urus). */
    fun decode(text: String): BackupDoc? {
        val doc = runCatching { json.decodeFromString(BackupDoc.serializer(), text) }.getOrNull()
            ?: return null
        if (doc.app != "mplayer") return null
        if (doc.version != BACKUP_VERSION) return null
        return doc
    }
}
