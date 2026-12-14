package com.opentune.data.library

import com.opentune.data.MusicRepository
import com.opentune.data.history.History
import com.opentune.data.model.SearchFilter
import com.opentune.data.model.SearchResult
import com.opentune.data.model.Song
import com.opentune.data.reco.Recommendations
import com.opentune.data.settings.AppSettings
import com.opentune.data.settings.Recommender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

enum class DiscoverMood(val label: String, val queryHint: String?) {
    ALL("All", null),
    UPBEAT("Upbeat", "upbeat energetic"),
    CHILL("Chill", "chill acoustic"),
    DEEP_CUTS("Deep cuts", null),
}

/**
 * A song suggested by Swipify's Discover mode, with a short reason showing
 * which seed track (from the playlist, likes, or recent plays) inspired it.
 */
data class SwipifySuggestion(
    val song: Song,
    val reason: String,
)

/**
 * Picks diverse seed songs from a playlist (falling back to likes and recent
 * listening when the playlist is empty) and fetches fresh, deduplicated
 * similar songs for Swipify's Discover deck.
 */
object SwipifyRecommendations {
    private const val SEEDS_PER_BATCH = 4
    private const val MAX_SUGGESTIONS_PER_BATCH = 24

    /**
     * Chooses up to [count] seeds spread across different artists so a single
     * artist does not dominate the Discover deck. [round] shifts which songs
     * are picked when the user asks for another batch.
     */
    fun pickSeeds(
        playlistSongs: List<Song>,
        fallbackSongs: List<Song> = emptyList(),
        count: Int = SEEDS_PER_BATCH,
        round: Int = 0,
    ): List<Song> {
        val pool = if (playlistSongs.isNotEmpty()) playlistSongs else fallbackSongs
        if (pool.isEmpty() || count <= 0) return emptyList()
        val rotated = rotate(pool, round * count)
        val picked = ArrayList<Song>(count)
        val seenArtists = HashSet<String>()
        val seenIds = HashSet<String>()
        // First pass: one seed per distinct artist for variety.
        for (song in rotated) {
            if (picked.size >= count) break
            val key = artistKey(song.artist)
            if (song.videoId !in seenIds && (key.isEmpty() || seenArtists.add(key))) {
                picked += song
                seenIds += song.videoId
            }
        }
        // Second pass: fill any remaining slots if the playlist has fewer artists than seeds.
        for (song in rotated) {
            if (picked.size >= count) break
            if (seenIds.add(song.videoId)) picked += song
        }
        return picked
    }

    /**
     * Interleaves results from multiple seeds, dropping songs already in the
     * playlist (by videoId or normalized song title), already shown in this
     * session, hidden by the user, or duplicated by title.
     */
    fun mergeSuggestions(
        batches: List<Pair<String, List<Song>>>,
        excludedVideoIds: Set<String>,
        excludedTitles: Set<String> = emptySet(),
        hidden: HiddenList = LibraryStore.hidden.value,
        limit: Int = MAX_SUGGESTIONS_PER_BATCH,
    ): List<SwipifySuggestion> {
        if (batches.isEmpty() || limit <= 0) return emptyList()
        val seenIds = HashSet<String>(excludedVideoIds)
        val seenTitles = HashSet<String>(excludedTitles.size)
        excludedTitles.forEach { t ->
            val key = titleKey(t)
            if (key.isNotEmpty()) seenTitles += key
        }
        val merged = ArrayList<SwipifySuggestion>(limit)
        val maxLen = batches.maxOfOrNull { it.second.size } ?: 0
        for (index in 0 until maxLen) {
            for ((reason, songs) in batches) {
                if (merged.size >= limit) return merged
                val song = songs.getOrNull(index) ?: continue
                if (song.videoId in seenIds) continue
                if (hidden.hides(song.videoId, song.artist)) continue
                val key = titleKey(song.title)
                if (key.isNotEmpty() && !seenTitles.add(key)) continue
                seenIds += song.videoId
                merged += SwipifySuggestion(song, reason)
            }
        }
        return merged
    }

    /**
     * Fetches a batch of similar/new songs for [playlistSongs]. Uses the user's
     * configured recommendation engine (with automatic YouTube Music fallback).
     */
    suspend fun fetchBatch(
        playlistSongs: List<Song>,
        excludedVideoIds: Set<String>,
        excludedTitles: Set<String> = emptySet(),
        round: Int = 0,
        mood: DiscoverMood = DiscoverMood.ALL,
        engine: Recommender = AppSettings.playback.value.recommender,
        fetcher: suspend (Song, Recommender) -> List<Song> = { seed, eng ->
            Recommendations.after(seed, eng).songs
        },
        moodSearcher: suspend (String) -> List<Song> = { query ->
            MusicRepository.search(query, SearchFilter.SONGS)
                .mapNotNull { (it as? SearchResult.Track)?.song ?: (it as? SearchResult.TopTrack)?.song }
        },
    ): List<SwipifySuggestion> = coroutineScope {
        val fallback = if (playlistSongs.isEmpty()) {
            (LibraryStore.liked.value.map { it.toSong() } +
                History.records.value.map { it.toSong() })
                .distinctBy { it.videoId }
                .take(16)
        } else {
            emptyList()
        }
        val fromPlaylist = playlistSongs.isNotEmpty()
        val seeds = pickSeeds(playlistSongs, fallback, count = SEEDS_PER_BATCH, round = round)
        if (seeds.isEmpty()) return@coroutineScope emptyList()

        val excluded = HashSet<String>(excludedVideoIds).apply {
            playlistSongs.forEach { add(it.videoId) }
        }
        val blockedTitles = HashSet<String>(excludedTitles).apply {
            playlistSongs.forEach { add(it.title) }
        }
        val batches = seeds.map { seed ->
            async {
                val baseSongs = try {
                    fetcher(seed, engine)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                val moodHint = mood.queryHint
                when {
                    moodHint != null -> {
                        val artist = seed.artist.substringBefore(",").substringBefore("&").trim()
                        val query = if (artist.isNotBlank()) "$artist $moodHint" else "${seed.title} $moodHint"
                        val searched = try {
                            moodSearcher(query)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                        val label = if (artist.isNotBlank()) "${mood.label} · $artist" else "${mood.label} pick"
                        label to (searched + baseSongs)
                    }
                    mood == DiscoverMood.DEEP_CUTS -> {
                        val deeper = if (baseSongs.size > 4) baseSongs.drop(3) else baseSongs
                        val label = if (fromPlaylist) "Deep cut · ${seed.title}" else "Deep cut · ${seed.artist}"
                        label to deeper
                    }
                    else -> {
                        val reason = if (fromPlaylist) "Similar to ${seed.title}" else "Because you like ${seed.artist}"
                        reason to baseSongs
                    }
                }
            }
        }.awaitAll()

        mergeSuggestions(batches, excludedVideoIds = excluded, excludedTitles = blockedTitles)
    }

    private fun <T> rotate(list: List<T>, offset: Int): List<T> {
        if (list.isEmpty()) return list
        val shift = ((offset % list.size) + list.size) % list.size
        if (shift == 0) return list
        return list.drop(shift) + list.take(shift)
    }

    private fun artistKey(artist: String): String =
        artist.substringBefore(",").substringBefore("&").lowercase().filter { it.isLetterOrDigit() }

    /**
     * Normalizes a song title so alternate uploads (e.g. "Blinding Lights (Official Video)",
     * "Blinding Lights [Lyrics]", "Blinding Lights - Remastered") match "Blinding Lights".
     */
    internal fun titleKey(title: String): String {
        val stripped = title
            .replace(Regex("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]"), "")
            .replace(Regex("\\s+-\\s+(official|lyric|audio|video|remaster|live|acoustic|radio edit|explicit|clean).*$", RegexOption.IGNORE_CASE), "")
            .lowercase()
            .filter { it.isLetterOrDigit() }
        return stripped.ifEmpty { title.lowercase().filter { it.isLetterOrDigit() } }
    }
}
