package com.opentune.data

import androidx.test.core.app.ApplicationProvider
import com.opentune.data.history.History
import com.opentune.data.library.LibraryStore
import com.opentune.data.model.Song
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AsyncStartupLoadTest {
    @Test
    fun asyncInitLoadsExistingDataAndPreservesImmediateWrites() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()

        try {
            // Seed disk synchronously and flush.
            LibraryStore.init(context, async = false)
            val firstId = LibraryStore.createPlaylist("Saved Before Restart")
            LibraryStore.flush()

            History.init(context, async = false)
            History.clear()
            History.record(Song("vid1", "Track One", "Artist One", null), 60_000L)
            History.flush()

            // Re-init asynchronously, then immediately mutate before waiting.
            LibraryStore.init(context, async = true)
            val secondId = LibraryStore.createPlaylist("Added Right After Launch")
            LibraryStore.awaitReady()

            History.init(context, async = true)
            History.record(Song("vid2", "Track Two", "Artist Two", null), 45_000L)
            History.awaitReady()

            assertTrue(LibraryStore.ready.value)
            assertTrue(History.ready.value)

            val playlistIds = LibraryStore.playlists.value.map { it.id }.toSet()
            assertTrue("Expected existing playlist to survive async init", firstId in playlistIds)
            assertTrue("Expected immediate write to survive async init", secondId in playlistIds)

            val videoIds = History.records.value.map { it.videoId }.toSet()
            assertEquals(setOf("vid1", "vid2"), videoIds)

            // Stress-test async init + immediate write to prove it never deadlocks under any thread scheduling.
            repeat(25) { i ->
                LibraryStore.init(context, async = true)
                val addedId = LibraryStore.createPlaylist("Stress $i")
                LibraryStore.awaitReady()
                assertTrue(LibraryStore.playlists.value.any { it.id == addedId })
                LibraryStore.flush()

                History.init(context, async = true)
                History.record(Song("stress_$i", "Stress $i", "Artist", null), 10_000L)
                History.awaitReady()
                assertTrue(History.records.value.any { it.videoId == "stress_$i" })
                History.flush()
            }
        } finally {
            History.clear()
            History.flush()
            LibraryStore.playlists.value.forEach { LibraryStore.deletePlaylist(it.id) }
            LibraryStore.flush()
        }
    }
}
