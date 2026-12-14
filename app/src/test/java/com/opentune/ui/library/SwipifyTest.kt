package com.opentune.ui.library

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.opentune.data.library.LibraryStore
import com.opentune.data.library.SwipifySuggestion
import com.opentune.data.model.Song
import com.opentune.data.settings.AppSettings
import com.opentune.data.settings.ThemeSettings
import com.opentune.ui.browse.SongActions
import com.opentune.ui.components.SwipeDirection
import com.opentune.ui.components.resolveSwipeDirection
import com.opentune.ui.components.rubberBand
import com.opentune.ui.theme.OpenTuneTheme
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class SwipifyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var playlistId: String
    private val initialSongs = listOf(
        Song("aaaaaaaaaaa", "Husn", "Anuv Jain", null, "3:38"),
        Song("bbbbbbbbbbb", "Kesariya", "Arijit Singh", null, "4:28"),
    )
    private val discoveredSongs = listOf(
        SwipifySuggestion(Song("ccccccccccc", "Baarishein", "Anuv Jain", null, "3:27"), "Similar to Husn"),
        SwipifySuggestion(Song("ddddddddddd", "Starboy", "The Weeknd", null, "3:50"), "Similar to Kesariya"),
        SwipifySuggestion(Song("eeeeeeeeeee", "After Hours", "The Weeknd", null, "6:01"), "Similar to Kesariya"),
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        AppSettings.init(context)
        AppSettings.updateUi { it.copy(reduceBlur = true, reduceAnimation = true) }
        LibraryStore.init(context)
        playlistId = LibraryStore.createPlaylist("Late Night Mix")
        LibraryStore.addAllToPlaylist(playlistId, initialSongs)
    }

    @After
    fun tearDown() {
        LibraryStore.deletePlaylist(playlistId)
        LibraryStore.flush()
    }

    @Test
    fun physicsHelpersMatchThresholdFlickAndRubberBand() {
        // Rubber-band never exceeds maxLift and is antisymmetric.
        val maxLift = 90f
        assertTrue(rubberBand(500f, maxLift) < maxLift)
        assertTrue(rubberBand(500f, maxLift) > 0f)
        assertEquals(rubberBand(120f, maxLift), -rubberBand(-120f, maxLift), 0.001f)
        assertTrue(abs(rubberBand(50f, maxLift)) < 50f)

        // Distance threshold triggers swipe.
        assertEquals(SwipeDirection.RIGHT, resolveSwipeDirection(120f, 0f, 110f, 600f, 30f))
        assertEquals(SwipeDirection.LEFT, resolveSwipeDirection(-120f, 0f, 110f, 600f, 30f))
        assertNull(resolveSwipeDirection(60f, 100f, 110f, 600f, 30f))

        // Fast flick past minimum distance triggers swipe even below threshold.
        assertEquals(SwipeDirection.RIGHT, resolveSwipeDirection(40f, 700f, 110f, 600f, 30f))
        assertEquals(SwipeDirection.LEFT, resolveSwipeDirection(-40f, -700f, 110f, 600f, 30f))
        assertNull(resolveSwipeDirection(10f, 900f, 110f, 600f, 30f))
    }

    @Test
    fun cleanupRemovesSongAndUndoRestoresOriginalOrder() {
        var playedVideoId: String? = null
        compose.setContent {
            OpenTuneTheme(ThemeSettings()) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    SwipifyScreen(
                        playlistId = playlistId,
                        actions = SongActions(
                            currentVideoId = null,
                            isPlaying = false,
                            playAll = { songs, idx, _, _ -> playedVideoId = songs[idx].videoId },
                            playNext = {},
                            addToQueue = {},
                        ),
                        onDismiss = {},
                        initialMode = SwipifyMode.CLEANUP,
                        discoverFetcher = { _, _, _ -> discoveredSongs },
                    )
                }
            }
        }

        compose.onNodeWithText("Husn").assertExists()
        // Preview the top card.
        compose.onNodeWithText("Listen").performClick()
        assertEquals("aaaaaaaaaaa", playedVideoId)

        // Remove first song.
        compose.onNodeWithContentDescription("Remove").performClick()
        compose.waitForIdle()
        assertEquals(listOf("bbbbbbbbbbb"), LibraryStore.playlist(playlistId)!!.songs.map { it.videoId })

        // Undo puts "Husn" right back at index 0.
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.waitForIdle()
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), LibraryStore.playlist(playlistId)!!.songs.map { it.videoId })

        // Keep first song leaves playlist intact.
        compose.onNodeWithContentDescription("Keep").performClick()
        compose.waitForIdle()
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), LibraryStore.playlist(playlistId)!!.songs.map { it.videoId })
    }

    @Test
    fun discoverAddsSongAndUndoRemovesIt() {
        val autoPlayed = mutableListOf<String>()
        val preloaded = mutableListOf<String>()
        compose.setContent {
            OpenTuneTheme(ThemeSettings()) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    SwipifyScreen(
                        playlistId = playlistId,
                        actions = SongActions(
                            currentVideoId = null,
                            isPlaying = false,
                            playAll = { songs, idx, _, _ -> autoPlayed += songs[idx].videoId },
                            playNext = {},
                            addToQueue = {},
                        ),
                        onDismiss = {},
                        initialMode = SwipifyMode.DISCOVER,
                        discoverFetcher = { _, _, _ -> discoveredSongs },
                        onPreload = { song -> preloaded += song.videoId },
                    )
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("Baarishein").assertExists()
        // First card auto-plays immediately and the second card is preloaded.
        assertEquals(listOf("ccccccccccc"), autoPlayed)
        assertEquals(listOf("ddddddddddd"), preloaded)

        // Add first suggestion -> second card auto-plays and third card preloads.
        compose.onNodeWithContentDescription("Add").performClick()
        compose.waitForIdle()
        assertTrue(LibraryStore.playlist(playlistId)!!.songs.any { it.videoId == "ccccccccccc" })
        assertEquals(listOf("ccccccccccc", "ddddddddddd"), autoPlayed)
        assertEquals(listOf("ddddddddddd", "eeeeeeeeeee"), preloaded)

        // Undo removes the just-added suggestion and auto-plays it again.
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.waitForIdle()
        assertTrue(LibraryStore.playlist(playlistId)!!.songs.none { it.videoId == "ccccccccccc" })
        assertEquals(listOf("ccccccccccc", "ddddddddddd", "ccccccccccc"), autoPlayed)

        // Skip leaves the playlist unchanged and advances playback to the next card.
        compose.onNodeWithContentDescription("Skip").performClick()
        compose.waitForIdle()
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), LibraryStore.playlist(playlistId)!!.songs.map { it.videoId })
        assertEquals("ddddddddddd", autoPlayed.last())
    }

    @Test
    fun animatedUndoBringsCardBackOnScreen() {
        AppSettings.updateUi { it.copy(reduceBlur = true, reduceAnimation = false) }
        compose.setContent {
            OpenTuneTheme(ThemeSettings()) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    SwipifyScreen(
                        playlistId = playlistId,
                        actions = SongActions(null, false, { _, _, _, _ -> }, {}, {}),
                        onDismiss = {},
                        initialMode = SwipifyMode.CLEANUP,
                        discoverFetcher = { _, _, _ -> discoveredSongs },
                    )
                }
            }
        }

        compose.onNodeWithText("Clean up / Discover").assertIsDisplayed()
        compose.onNodeWithText("Husn").assertIsDisplayed()

        // Swipe away via Remove button, advance animation, then Undo.
        compose.onNodeWithContentDescription("Remove").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithText("Kesariya").assertIsDisplayed()

        compose.onNodeWithContentDescription("Undo").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()

        // Restored card must be visible back at the top of the deck, not stuck off-screen.
        compose.onNodeWithText("Husn").assertIsDisplayed()
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), LibraryStore.playlist(playlistId)!!.songs.map { it.videoId })
    }
}
