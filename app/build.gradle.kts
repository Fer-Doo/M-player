plugins{id("com.android.application");id("org.jetbrains.kotlin.android");id("org.jetbrains.kotlin.plugin.compose");id("com.google.devtools.ksp")}
android{namespace="com.m.player";compileSdk=35
defaultConfig{applicationId="com.m.player";minSdk=26;targetSdk=34;versionCode=231;versionName="11.53"}
buildTypes{release{isMinifyEnabled=true;isShrinkResources=true;proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"),"proguard-rules.pro")}}
compileOptions{sourceCompatibility=JavaVersion.VERSION_17;targetCompatibility=JavaVersion.VERSION_17}
kotlinOptions{jvmTarget="17"};buildFeatures{compose=true}}
ksp{arg("room.schemaLocation","$projectDir/schemas")}
dependencies{
implementation("androidx.core:core-ktx:1.13.1")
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
implementation("io.coil-kt.coil3:coil:3.0.4")
// Tahap 3: geser urutan antrean dan daftar putar. 2.5.1 dibangun di atas
// Compose 1.7.0, jadi cocok dengan BOM 2024.12.01 (1.7.6).
implementation("sh.calvin.reorderable:reorderable:2.5.1")
// Tahap 4: widget pemutar. Glance 1.1.1 dibangun di atas compose-runtime
// 1.7 (BOM 2024.12.01) dan compileSdk 35. MediaLibraryService untuk
// Android Auto sudah ada di media3-session 1.5.1, tanpa dependensi baru.
implementation("androidx.glance:glance-appwidget:1.1.1")
}
