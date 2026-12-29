plugins {
    id("com.android.test")
    id("org.jetbrains.kotlin.android")
}

// Modul uji performa. Dipakai dua cara:
//  1. menghasilkan baseline profile  : ./gradlew :app:generateReleaseBaselineProfile
//  2. macrobenchmark cold start/jank : ./gradlew :baselineprofile:connectedBenchmarkAndroidTest
// Keduanya butuh perangkat atau emulator; modul ini tidak dijalankan CI.
android {
    namespace = "com.m.player.baselineprofile"
    compileSdk = 35

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    defaultConfig {
        minSdk = 26
        targetSdk = 34
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"
    // Aturan baseline profile harus bisa mengukur aplikasi targetnya sendiri.
    experimentalProperties["android.experimental.self-instrumenting"] = true

    buildTypes {
        create("benchmark") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
        create("nonMinifiedRelease") {
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
}

dependencies {
    implementation("androidx.test:core:1.6.1")
    implementation("androidx.test:runner:1.6.2")
    implementation("androidx.test.ext:junit:1.2.1")
    implementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("androidx.benchmark:benchmark-macro-junit4:1.3.4")
}
