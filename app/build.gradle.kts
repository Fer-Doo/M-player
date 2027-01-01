plugins{id("io.github.takahirom.roborazzi");id("com.android.application");id("org.jetbrains.kotlin.android");id("org.jetbrains.kotlin.plugin.compose");id("com.google.devtools.ksp");id("org.jetbrains.kotlin.plugin.serialization");id("androidx.baselineprofile")}
android{namespace="com.m.player";compileSdk=35
defaultConfig{applicationId="com.m.player";minSdk=26;targetSdk=34;versionCode=307;versionName="v47"}
buildTypes{release{isMinifyEnabled=true;isShrinkResources=true;proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"),"proguard-rules.pro")}
 // Varian untuk macrobenchmark: sama seperti release (R8 aktif) tapi
 // ditandatangani debug supaya bisa dipasang di perangkat uji.
 create("benchmark"){initWith(getByName("release"));signingConfig=signingConfigs.getByName("debug")
  matchingFallbacks+=listOf("release")}}
compileOptions{sourceCompatibility=JavaVersion.VERSION_17;targetCompatibility=JavaVersion.VERSION_17}
kotlinOptions{jvmTarget="17"
 // io.github.kyant0:taglib dibangun dengan Kotlin 2.2 sedangkan proyek ini
 // dipin di Kotlin 2.0.21. API-nya cuma object + data class + external fun,
 // jadi metadata yang lebih baru aman dibaca; pemeriksaan versi dilewati.
 freeCompilerArgs+="-Xskip-metadata-version-check"}
buildFeatures{compose=true;aidl=true}
sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("rustJni"))}
ksp{arg("room.schemaLocation","$projectDir/schemas")}
dependencies{
implementation("androidx.core:core-ktx:1.13.1");implementation("dev.rikka.shizuku:api:13.1.5");implementation("dev.rikka.shizuku:provider:13.1.5")
implementation("androidx.activity:activity-compose:1.9.3")
implementation(platform("androidx.compose:compose-bom:2024.12.01"))
implementation("androidx.compose.ui:ui");implementation("androidx.compose.ui:ui-graphics")
implementation("androidx.compose.material3:material3")
implementation("androidx.compose.material:material-icons-extended")
implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
implementation("androidx.media3:media3-exoplayer:1.5.1")
implementation("androidx.media3:media3-session:1.5.1")
implementation("net.jthink:jaudiotagger:3.0.1")
implementation("com.materialkolor:material-kolor:1.7.1")
implementation("dev.chrisbanes.haze:haze:1.1.1")
// Tahap 2: fondasi data. Room untuk data awet, DataStore untuk pengaturan,
// WorkManager untuk scan berkala, Coil 3 untuk semua sampul.
implementation("androidx.room:room-runtime:2.6.1");implementation("androidx.room:room-ktx:2.6.1")
ksp("androidx.room:room-compiler:2.6.1")
implementation("androidx.datastore:datastore-preferences:1.1.1")
implementation("androidx.work:work-runtime-ktx:2.9.1")

}// Mode auto-generate (rekomendasi NFD): tes Robolectric dibuat otomatis dari
// @Preview oleh ComposablePreviewScanner; jalankan recordRoborazziDebug.
roborazzi {
    generateComposePreviewRobolectricTests {
        enable = true
        packages = listOf("com.m.player")
        includePrivatePreviews = true
        robolectricConfig = com.github.takahirom.roborazzi.RobolectricConfig(
            sdk = 34,
            qualifiers = "id-w411dp-h891dp-xhdpi",
        )
    }
}
dependencies {
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose-preview-scanner-support:1.32.0")
    testImplementation("io.github.sergio-sastre.ComposablePreviewScanner:android:0.4.0")
}
dependencies{implementation("io.coil-kt.coil3:coil:3.0.4")
// Tahap 3: geser urutan antrean dan daftar putar. 2.5.1 dibangun di atas
// Compose 1.7.0, jadi cocok dengan BOM 2024.12.01 (1.7.6).
implementation("sh.calvin.reorderable:reorderable:2.5.1")
// Tahap 4: widget pemutar. Glance 1.1.1 dibangun di atas compose-runtime
// 1.7 (BOM 2024.12.01) dan compileSdk 35. MediaLibraryService untuk
// Android Auto sudah ada di media3-session 1.5.1, tanpa dependensi baru.
implementation("androidx.glance:glance-appwidget:1.1.1")
// Tahap 5: backup JSON. kotlinx-serialization-json 1.7.3 adalah rilis yang
// dibangun untuk Kotlin 2.0.x (plugin serialization 2.0.21 di root).
implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
// Tahap 5: pelengkap jaudiotagger. TagLib (Kyant0, Apache-2.0) untuk
// OGG/Opus/WAV/AIFF/APE/WavPack/DSF/MPC; 1.0.5 dipilih karena aar-metadata
// 1.0.6 menuntut compileSdk 37 sedangkan proyek ini di compileSdk 35.
implementation("io.github.kyant0:taglib:1.0.5")
// Tahap 6: profileinstaller memasang baseline profile di perangkat, dan
// modul :baselineprofile yang menghasilkan profilnya sekaligus berisi
// macrobenchmark cold start dan scroll daftar. add() dipakai karena nama
// konfigurasi "baselineProfile" bertabrakan dengan extension baselineProfile{}.
implementation("androidx.profileinstaller:profileinstaller:1.4.1")
add("baselineProfile",project(":baselineprofile"))
}

// ---------- Tahap 5: pustaka tag Rust (lofty) ----------
// native/tags dibangun jadi libmplayer_tags.so untuk arm64-v8a memakai
// NDK + cargo yang sudah dipakai jalur DSP. Dijalankan Gradle sendiri
// supaya tidak perlu mengubah alur CI; kalau NDK atau cargo tidak ada
// (mis. mesin pengembang tanpa NDK), tugas ini dilewati dan APK tetap
// dibangun — backend lofty jadi tidak tersedia, TagLib/jaudiotagger tetap.
val rustTagsOutput = layout.buildDirectory.dir("rustJni")
val buildTagsLibrary by tasks.registering {
    group = "build"
    description = "Bangun libmplayer_tags.so (lofty) untuk arm64-v8a"
    outputs.dir(rustTagsOutput)
    doLast {
        val outDir = rustTagsOutput.get().dir("arm64-v8a").asFile
        fun tool(vararg cmd: String): Boolean = try {
            project.exec {
                commandLine(*cmd)
                isIgnoreExitValue = true
            }
            true
        } catch (e: Exception) {
            false
        }
        val sdk = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
        val ndk = System.getenv("ANDROID_NDK_HOME")?.let { file(it) }
            ?: sdk?.let { file(it).resolve("ndk") }?.takeIf { it.isDirectory }
                ?.listFiles()?.sortedBy { it.name }?.lastOrNull()
        if (!tool("cargo", "--version") || ndk == null) {
            logger.lifecycle("native/tags: cargo atau NDK tidak ada, pustaka lofty dilewati")
            return@doLast
        }
        val clang = ndk.resolve(
            "toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang"
        )
        val manifest = rootProject.file("native/tags/Cargo.toml")
        try {
            project.exec {
                commandLine(
                    "cargo", "build", "--release", "--target", "aarch64-linux-android",
                    "--manifest-path", manifest.absolutePath
                )
                environment("CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER", clang.absolutePath)
                environment("CC_aarch64_linux_android", clang.absolutePath)
            }
        } catch (e: Exception) {
            logger.lifecycle("native/tags: build Rust gagal, pustaka lofty dilewati: ${e.message}")
            return@doLast
        }
        val so = rootProject.file(
            "native/tags/target/aarch64-linux-android/release/libmplayer_tags.so"
        )
        if (so.isFile) {
            outDir.mkdirs()
            so.copyTo(outDir.resolve("libmplayer_tags.so"), overwrite = true)
            logger.lifecycle("native/tags: libmplayer_tags.so disalin ke ${outDir.path}")
        }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(buildTagsLibrary) }

// Screenshot preview headless (v47): Roborazzi + Robolectric hanya untuk unit test,
// tidak masuk APK (testImplementation). Paparazzi butuh library module, proyek ini
// hanya punya modul aplikasi :app, jadi Roborazzi yang cocok.
android {
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.32.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.32.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-tooling-preview")
    testImplementation("androidx.test.ext:junit:1.2.1")
}
