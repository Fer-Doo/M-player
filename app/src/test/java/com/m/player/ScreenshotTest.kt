package com.m.player

import android.Manifest
import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText

import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.tooling.preview.Preview
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot preview headless (Roborazzi di atas Robolectric, tanpa emulator).
 * Hanya ada di src/test: tidak mengubah UI/logika dan tidak masuk APK.
 * Hasil PNG ditulis ke app/build/screenshots/, diunggah CI sebagai artifact
 * dan ke branch `screenshots`.
 */
private val outDir = File("build/screenshots").apply { mkdirs() }

// Bukan @Preview: popup MaterialYouPicker tertutup di awal (showPicker=false).
// createComposeRule butuh ComponentActivity terdaftar: ada di src/debug/AndroidManifest.xml.
// preview statis cuma menangkap baris "Pilih warna". Ditangkap test di bawah
// yang benar-benar mengklik baris itu.
@Composable
fun PopupWarnaPreview() {
    MaterialTheme {
        Surface { MaterialYouPicker(seed = 0xFF6750A4.toInt()) {} }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "id-w411dp-h700dp-xhdpi")
class PopupWarnaScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Test(timeout=180000) fun popupWarna() {
        rule.setContent { PopupWarnaPreview() }
        rule.mainClock.advanceTimeBy(500)
        rule.onAllNodesWithText("Pilih warna")[0].performClick()
        rule.mainClock.advanceTimeBy(800)
        // Popup FloatSheet hidup di window dialog terpisah: tangkap root terakhir.
        val roots = rule.onAllNodes(isRoot())
        val last = roots.fetchSemanticsNodes().lastIndex.coerceAtLeast(0)
        val dir = File("build/outputs/roborazzi").apply { mkdirs() }
        roots[last].captureRoboImage(File(dir, "com.m.player.PopupWarna.04-popup-warna.png"))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "id-w411dp-h891dp-xhdpi")
@org.junit.Ignore("MainActivity menggantung di Robolectric; layar via @Preview auto-generate")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun grant() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        rule.mainClock.autoAdvance=false; runCatching { rule.activityRule.scenario.recreate() }
    }

    private fun settle() {
        runCatching { rule.mainClock.advanceTimeBy(800) }
        runCatching { rule.mainClock.advanceTimeBy(500) }
    }

    private fun capture(name: String) {
        settle()
        val roots = rule.onAllNodes(isRoot())
        val last = roots.fetchSemanticsNodes().lastIndex.coerceAtLeast(0)
        roots[last].captureRoboImage(File(outDir, name))
    }

    private fun present(vararg texts: String) = texts.any {
        rule.onAllNodesWithText(it, substring = true, ignoreCase = true)
            .fetchSemanticsNodes().isNotEmpty()
    }

    private fun expect(what: String, vararg texts: String) {
        settle()
        if (!present(*texts)) throw AssertionError(
            "Layar $what tidak ditemukan, dicari: ${texts.toList()}\n" +
                rule.onRoot().printToString())
    }

    /** Klik teks/deskripsi pertama yang cocok (scroll dulu bila perlu). */
    private fun click(vararg labels: String): Boolean {
        for (label in labels) {
            for (matcher in listOf(
                hasText(label, substring = true, ignoreCase = true) and hasClickAction(),
                hasContentDescription(label, substring = true, ignoreCase = true) and hasClickAction(),
                hasText(label, substring = true, ignoreCase = true),
                hasContentDescription(label, substring = true, ignoreCase = true),
            )) {
                runCatching {
                    rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
                        .indices.forEach { i ->
                            runCatching {
                                rule.onAllNodes(hasScrollAction())[i]
                                    .performScrollToNode(matcher)
                            }
                        }
                }
                val nodes = rule.onAllNodes(matcher).fetchSemanticsNodes()
                if (nodes.isNotEmpty()) {
                    val ok = runCatching {
                        rule.onAllNodes(matcher)[0].performClick(); true
                    }.getOrDefault(false)
                    if (ok) { settle(); return true }
                }
            }
        }
        return false
    }

    private fun back() {
        runCatching { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun openSettings() {
        if (present("Sumber Media", "Media Source") &&
            present("Tampilan", "Display")) return
        if (!click("Pengaturan", "Settings")) {
            click("Menu", "Buka menu", "Open menu", "Lainnya", "More")
            click("Pengaturan", "Settings")
        }
    }

    @Test(timeout=180000) fun layarUtama() {
        settle()
        capture("00-beranda.png")

        openSettings()
        expect("Pengaturan", "Pengaturan", "Settings")
        capture("01-pengaturan.png")

        click("Sumber Media", "Media Source", "Sumber", "Source")
        expect("Sumber Media", "Sumber Media", "Media Source", "Folder")
        capture("02-sumber-media.png")
        back()

        openSettings()
        click("Tampilan & Pemutar", "Tampilan dan Pemutar", "Display & Player",
            "Tampilan", "Display")
        expect("Tampilan & Pemutar", "Tampilan", "Display", "Pemutar", "Player")
        capture("03-tampilan-pemutar.png")

        // 04-popup-warna dibuka dari baris warna/aksen di layar ini bila ada;
        // tangkapan mandiri MaterialYouPicker ada di PopupWarnaScreenshotTest.
        if (click("Warna aksen", "Accent color", "Warna", "Color",
                "Material You", "Aksen", "Accent", "Manual")) {
            capture("04b-popup-warna-dari-pengaturan.png")
            back()
        }
        back()

        openSettings()
        if (!click("Engine", "Aurora")) {
            back()
            click("Menu", "Buka menu", "Open menu")
            click("Engine", "Aurora")
        }
        expect("Engine", "Engine", "Aurora")
        capture("05-engine.png")
    }
}
