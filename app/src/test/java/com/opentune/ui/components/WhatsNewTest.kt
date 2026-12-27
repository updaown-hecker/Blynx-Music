package com.opentune.ui.components

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class WhatsNewTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun picksTheVersionsSinceLastSeen() {
        assertEquals(listOf("0.3.7", "0.3.6"), WhatsNew.since("0.3.5", "0.3.7").map { it.first })
        assertEquals(listOf("0.3.7"), WhatsNew.since("0.3.6", "0.3.7").map { it.first })
        // A version with no notes of its own still shows the ones before it it hasn't seen.
        assertEquals(listOf("0.3.9", "0.3.8", "0.3.7"), WhatsNew.since("0.3.6", "0.3.10").map { it.first })
        assertEquals(emptyList<String>(), WhatsNew.since("0.3.7", "0.3.7").map { it.first })
        assertEquals(1, WhatsNew.compare("0.3.10", "0.3.9"))
        assertEquals(0, WhatsNew.compare("0.3", "0.3.0"))
    }

    /** 0.4.5 to 0.4.7 when 0.4.7 shipped before its notes: its store changelog comes first, not 0.4.6's notes. */
    @Test fun aVersionWithoutNotesFallsBackToItsChangelog() {
        val shown = WhatsNew.since("0.3.6", "0.3.10", "• Faster search\n• A new theme\n")
        assertEquals(listOf("0.3.10", "0.3.9", "0.3.8"), shown.map { it.first })
        assertEquals(listOf("Faster search", "A new theme"), shown.first().second.map { it.title })
        // A version that has its own notes keeps them.
        assertEquals("0.3.7", WhatsNew.since("0.3.6", "0.3.7", "• Ignored").first().first)
        assertEquals(1, WhatsNew.since("0.3.6", "0.3.7", "• Ignored").size)
    }

    @Test fun parsesMarkdownChangelogAndShowsAllPastUpdates() {
        val md = """
            # Blynx Music Changelog

            ## v1.2.21
            - **Live What's New**: Loads from `music.blynx.vip/updates/changelog.md` and styles natively.

            ## 1.2.20
            - **Instant Discover playback** — Next song pre-downloads and auto-plays.
            - Plain bullet item

            ## 1.2.19
            * **Undo fixed**: Last swiped song flies back into the deck.

            ## 1.2.18
            - **Playlist swipe deck**: Clean up and Discover inside playlists.
        """.trimIndent()

        val parsed = WhatsNew.parseMarkdown(md)
        assertEquals(listOf("1.2.21", "1.2.20", "1.2.19", "1.2.18"), parsed.map { it.first })
        assertEquals("Live What's New", parsed[0].second[0].title)
        assertEquals("Loads from music.blynx.vip/updates/changelog.md and styles natively.", parsed[0].second[0].line)
        assertEquals("Instant Discover playback", parsed[1].second[0].title)
        assertEquals("Next song pre-downloads and auto-plays.", parsed[1].second[0].line)
        assertEquals("Plain bullet item", parsed[1].second[1].title)
        assertEquals("", parsed[1].second[1].line)

        // allHistory keeps every parsed version and merges in built-in notes so newer ones are never hidden.
        val all = WhatsNew.allHistory(null, "1.2.21", source = parsed)
        assertEquals(true, all.map { it.first }.containsAll(listOf("1.2.21", "1.2.20", "1.2.19", "1.2.18")))
        assertEquals(true, all.size >= 4)
        assertEquals(true, WhatsNew.allHistory(null, "1.2.21").size > 3)
    }

    /** A version released without notes is still the one named; the notes shown carry their own number. */
    @Test fun aVersionWithoutNotesIsNamedInTheTitle() {
        compose.setContent {
            MaterialTheme(darkColorScheme(primary = Color(0xFFFF8A65))) {
                WhatsNewSheet(WhatsNew.since("0.3.5", "0.3.10"), "0.3.10", onDismiss = {})
            }
        }
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        compose.onNodeWithText("What's new in 0.3.10").assertExists()
        compose.onNodeWithText("In 0.3.9").assertExists()
        compose.onNodeWithText("Earlier · 0.3.8").assertExists()
    }

    @Test fun sheet() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(darkColorScheme(primary = Color(0xFFFF8A65))) {
                WhatsNewSheet(WhatsNew.since("0.3.5", "0.3.7"), "0.3.7", onDismiss = {})
            }
        }
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        val sheet = ShadowDialog.getLatestDialog().window!!.decorView
        val bitmap = Bitmap.createBitmap(sheet.width, sheet.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.rgb(16, 14, 20))
        sheet.draw(canvas)
        File("build/screenshots/whatsnew/sheet.png").apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
