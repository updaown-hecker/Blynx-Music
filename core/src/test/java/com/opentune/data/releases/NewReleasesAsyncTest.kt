package com.opentune.data.releases

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NewReleasesAsyncTest {
    @Test fun followedArtistsLoadOffMainAndFollowUnfollowStillApply() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.filesDir, "followed-artists.json")
        val artist = NewReleases.Followed("UC1", "Artist One", null, setOf("MPRE1"), 1L)
        file.writeText(Json.encodeToString(ListSerializer(NewReleases.Followed.serializer()), listOf(artist)))

        NewReleases.init(context)
        withTimeout(5_000) { NewReleases.awaitReady() }

        assertEquals(listOf("UC1"), NewReleases.followed.value.map { it.browseId })
        assertTrue(NewReleases.isFollowed("UC1"))

        // A follow right after the load must build on the loaded list, never replace it.
        NewReleases.follow(context, "UC2", "Artist Two", null)
        assertEquals(listOf("UC2", "UC1"), NewReleases.followed.value.map { it.browseId })
        NewReleases.unfollow(context, "UC1")
        assertEquals(listOf("UC2"), NewReleases.followed.value.map { it.browseId })
    }
}
