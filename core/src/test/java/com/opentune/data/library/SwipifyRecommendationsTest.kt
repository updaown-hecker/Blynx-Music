package com.opentune.data.library

import com.opentune.data.model.Song
import com.opentune.data.settings.Recommender
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipifyRecommendationsTest {
    private fun song(id: String, title: String, artist: String) =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, durationText = "3:30")

    @Test
    fun pickSeedsSpreadsAcrossArtistsAndRotatesByRound() {
        val playlist = listOf(
            song("a1", "One", "Alpha"),
            song("a2", "Two", "Alpha"),
            song("b1", "Three", "Beta"),
            song("c1", "Four", "Gamma"),
            song("d1", "Five", "Delta"),
        )
        val first = SwipifyRecommendations.pickSeeds(playlist, count = 3, round = 0)
        assertEquals(listOf("a1", "b1", "c1"), first.map { it.videoId })

        val second = SwipifyRecommendations.pickSeeds(playlist, count = 3, round = 1)
        assertEquals(listOf("c1", "d1", "a1"), second.map { it.videoId })
    }

    @Test
    fun pickSeedsFallsBackWhenPlaylistIsEmpty() {
        val fallback = listOf(song("f1", "Fallback", "Artist A"))
        val seeds = SwipifyRecommendations.pickSeeds(emptyList(), fallbackSongs = fallback, count = 4)
        assertEquals(listOf("f1"), seeds.map { it.videoId })
    }

    @Test
    fun mergeSuggestionsInterleavesDeduplicatesAndFiltersExcludedAndHidden() {
        val batches = listOf(
            "Similar to One" to listOf(
                song("in_list", "Already Here", "Alpha"),
                song("s1", "Fresh A", "Artist 1"),
                song("s2", "Fresh B", "Artist 2"),
            ),
            "Similar to Two" to listOf(
                song("s3", "Fresh C", "Hidden Artist"),
                song("s4", "Fresh A!", "Artist 1"), // duplicate title+artist
                song("s5", "Fresh D", "Artist 3"),
            ),
        )
        val hidden = HiddenList(artists = listOf(HiddenArtist("Hidden Artist")))
        val result = SwipifyRecommendations.mergeSuggestions(
            batches = batches,
            excludedVideoIds = setOf("in_list"),
            hidden = hidden,
        )
        assertEquals(listOf("s1", "s2", "s5"), result.map { it.song.videoId })
        assertEquals("Similar to One", result[0].reason)
        assertEquals("Similar to Two", result[2].reason)
    }

    @Test
    fun fetchBatchCallsFetcherPerSeedAndExcludesPlaylistSongs() = runBlocking {
        val playlist = listOf(
            song("p1", "Husn", "Anuv Jain"),
            song("p2", "Blinding Lights", "The Weeknd"),
        )
        val suggestions = SwipifyRecommendations.fetchBatch(
            playlistSongs = playlist,
            excludedVideoIds = setOf("already_seen"),
            engine = Recommender.YOUTUBE,
            fetcher = { seed, _ ->
                when (seed.videoId) {
                    "p1" -> listOf(
                        song("p1", "Husn", "Anuv Jain"),
                        song("p1_vid", "Husn (Official Video)", "Anuv Jain"),
                        song("already_seen", "Seen", "Someone"),
                        song("r1", "Baarishein", "Anuv Jain"),
                    )
                    else -> listOf(
                        song("p2_alt", "Blinding Lights [Lyrics]", "The Weeknd"),
                        song("p2_remaster", "Blinding Lights - Remastered", "The Weeknd"),
                        song("r2", "Starboy", "The Weeknd"),
                    )
                }
            },
        )
        assertEquals(listOf("r2", "r1"), suggestions.map { it.song.videoId })
        assertTrue(suggestions[0].reason.contains("Blinding Lights"))
        assertTrue(suggestions[1].reason.contains("Husn"))
    }

    @Test
    fun fetchBatchAppliesMoodSearchAndDeepCuts() = runBlocking {
        val playlist = listOf(song("p1", "Blinding Lights", "The Weeknd"))
        val queries = mutableListOf<String>()
        val upbeat = SwipifyRecommendations.fetchBatch(
            playlistSongs = playlist,
            excludedVideoIds = emptySet(),
            mood = DiscoverMood.UPBEAT,
            engine = Recommender.YOUTUBE,
            fetcher = { _, _ -> listOf(song("b1", "Base Song", "Artist")) },
            moodSearcher = { q ->
                queries += q
                listOf(song("m1", "Mood Song", "The Weeknd"))
            },
        )
        assertEquals(listOf("The Weeknd upbeat energetic"), queries)
        assertEquals(listOf("m1", "b1"), upbeat.map { it.song.videoId })
        assertTrue(upbeat.first().reason.startsWith("Upbeat"))

        val deep = SwipifyRecommendations.fetchBatch(
            playlistSongs = playlist,
            excludedVideoIds = emptySet(),
            mood = DiscoverMood.DEEP_CUTS,
            engine = Recommender.YOUTUBE,
            fetcher = { _, _ ->
                listOf(
                    song("d1", "Top 1", "A"),
                    song("d2", "Top 2", "B"),
                    song("d3", "Top 3", "C"),
                    song("d4", "Deep 1", "D"),
                    song("d5", "Deep 2", "E"),
                )
            },
        )
        assertEquals(listOf("d4", "d5"), deep.map { it.song.videoId })
        assertTrue(deep.first().reason.startsWith("Deep cut"))
    }
}
