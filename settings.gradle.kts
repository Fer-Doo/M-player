pluginManagement{repositories{google();mavenCentral();gradlePluginPortal()}}
dependencyResolutionManagement{repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS);repositories{google();mavenCentral()}}
rootProject.name="Mplayer";include(":app")
// Tahap 6: modul uji performa (baseline profile + macrobenchmark).
include(":baselineprofile")
