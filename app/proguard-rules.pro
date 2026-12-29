# Media3/Compose keep rules datang dari AAR masing-masing.

-keep class org.jaudiotagger.** { *; }
-dontwarn org.jaudiotagger.**

# Nama class/method JNI Rust harus persis (simbol Java_com_m_player_RustDsp_*).
-keep class com.m.player.RustDsp { *; }

# Bridge JNI Engine Garam: nama package/kelas/metode terikat simbol
# Java_id_sky70_garamplayer_RustEngine_* di libgaram_engine.so.
-keep class id.sky70.garamplayer.RustEngine { *; }
-keep class id.sky70.garamplayer.RustEngine$* { *; }

# Tahap 5: simbol JNI Rust untuk tag (native/tags, libmplayer_tags.so).
-keep class com.m.player.data.TagsNative { *; }

# Tahap 5: kotlinx.serialization dipakai backup JSON. Serializer dibangkitkan
# plugin, jadi kelas model dan companion-nya harus utuh.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.m.player.Settings { *** Companion; }
-keepclassmembers class com.m.player.data.** { *** Companion; }
-keepclasseswithmembers class com.m.player.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
