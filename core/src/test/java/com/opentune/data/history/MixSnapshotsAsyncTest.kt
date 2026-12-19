package com.opentune.data.history

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.opentune.data.model.Song
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MixSnapshotsAsyncTest {
    private val hour = 60 * 60 * 1000L

    @Test fun keptMixesLoadFromDiskOffMainAndStayInForce() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = 5_000_000_000L
        val song = Song("video-1", "Song", "Artist", null)
        val saved = MixSnapshots.Saved(now, listOf(MixSnapshots.SavedMix("genre:punjabi", "Punjabi Mix", "Artist", listOf(song))))
        context.getSharedPreferences("home_mixes", Context.MODE_PRIVATE).edit()
            .putString(MixSnapshots.GENRES, Json.encodeToString(MixSnapshots.Saved.serializer(), saved))
            .commit()

        MixSnapshots.init(context)
        withTimeout(5_000) { MixSnapshots.awaitReady() }

        val mixes = MixSnapshots.mixes(MixSnapshots.GENRES).value
        assertEquals(listOf("genre:punjabi"), mixes.map { it.id })
        assertEquals(listOf("Song"), mixes.single().songs.map { it.title })
        assertFalse("A freshly loaded snapshot must not be rebuilt immediately", MixSnapshots.due(MixSnapshots.GENRES, listOf("genre:punjabi"), now + 11 * hour))
        assertTrue("Once twelve hours old it is due again", MixSnapshots.due(MixSnapshots.GENRES, listOf("genre:punjabi"), now + 12 * hour))
    }
}
