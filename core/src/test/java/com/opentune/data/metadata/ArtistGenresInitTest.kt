package com.opentune.data.metadata

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ArtistGenresInitTest {
    @Test fun keptGenresLoadOffMainAndAreReadyBeforeLookups() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences("artist_genres", Context.MODE_PRIVATE)
        prefs.edit()
            .putString(ArtistGenres.key("Beyoncé"), "$now|Pop")
            .putString("stale-miss", "${now - 15L * 24 * 60 * 60 * 1000}|")
            .commit()

        ArtistGenres.init(context)
        withTimeout(5_000) { ArtistGenres.awaitReady() }

        assertEquals("Pop", ArtistGenres.genreOf("beyonce"))
    }
}
