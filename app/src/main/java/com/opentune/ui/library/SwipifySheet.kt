package com.opentune.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.opentune.data.library.DiscoverMood
import com.opentune.data.library.LibraryStore
import com.opentune.data.library.SwipifyRecommendations
import com.opentune.data.library.SwipifySuggestion
import com.opentune.data.model.Song
import com.opentune.data.model.artworkAt
import com.opentune.data.settings.AppSettings
import com.opentune.playback.preloadTrackToCache
import com.opentune.ui.browse.SongActions
import com.opentune.ui.components.Artwork
import com.opentune.ui.components.SwipeDeck
import com.opentune.ui.components.SwipeDeckDecision
import com.opentune.ui.components.SwipeDirection
import com.opentune.ui.components.rememberHaptics
import com.opentune.ui.theme.Icon
import com.opentune.ui.theme.Text
import kotlinx.coroutines.launch

/** The two Swipify workflows inside a self-made playlist. */
enum class SwipifyMode {
    CLEANUP,
    DISCOVER,
}

private data class SwipifyCard(
    val id: String,
    val song: Song,
    val badge: String,
)

/**
 * Full-screen Swipify modal for a self-made playlist:
 * - **Clean up**: swipe right to keep a song, left to remove it (with full Undo).
 * - **Discover**: swipe right to add a similar/new song to the playlist, left to skip (with full Undo).
 */
@Composable
fun SwipifySheet(
    playlistId: String,
    actions: SongActions,
    onDismiss: () -> Unit,
    initialMode: SwipifyMode? = null,
    discoverFetcher: (suspend (List<Song>, Set<String>, Int) -> List<SwipifySuggestion>)? = null,
    onPreload: (suspend (Song) -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        SwipifyScreen(
            playlistId = playlistId,
            actions = actions,
            onDismiss = onDismiss,
            initialMode = initialMode,
            discoverFetcher = discoverFetcher,
            onPreload = onPreload,
        )
    }
}

@Composable
internal fun SwipifyScreen(
    playlistId: String,
    actions: SongActions,
    onDismiss: () -> Unit,
    initialMode: SwipifyMode? = null,
    discoverFetcher: (suspend (List<Song>, Set<String>, Int) -> List<SwipifySuggestion>)? = null,
    onPreload: (suspend (Song) -> Unit)? = null,
) {
    val context = LocalContext.current
    val playlists by LibraryStore.playlists.collectAsState()
    val ui by AppSettings.ui.collectAsState()
    val scope = rememberCoroutineScope()
    val playlist = playlists.firstOrNull { it.id == playlistId }
    val liveSongs = remember(playlist) {
        playlist?.songs?.map { it.toSong().copy(playbackSourceId = playlistId) }.orEmpty()
    }

    var mode by remember(playlistId) {
        mutableStateOf(
            initialMode ?: if (liveSongs.isEmpty()) SwipifyMode.DISCOVER else SwipifyMode.CLEANUP,
        )
    }

    // Snapshot of the playlist's songs for Clean up so removals don't shift card keys mid-session.
    val cleanupCards = remember(playlistId) {
        val seen = HashMap<String, Int>()
        liveSongs.mapIndexed { index, song ->
            val copy = seen.merge(song.videoId, 1, Int::plus)!!
            SwipifyCard(
                id = "cleanup_${song.videoId}#$copy",
                song = song,
                badge = "Track #${index + 1}",
            )
        }
    }
    var cleanupDecisions by remember(playlistId) { mutableStateOf<List<SwipeDeckDecision>>(emptyList()) }
    val removedTokens = remember(playlistId) { mutableStateMapOf<String, LibraryStore.Removed>() }

    // Discover state: accumulated similar songs across batches.
    val discoverCards = remember(playlistId) { mutableStateListOf<SwipifyCard>() }
    var discoverDecisions by remember(playlistId) { mutableStateOf<List<SwipeDeckDecision>>(emptyList()) }
    var discoverLoading by remember(playlistId) { mutableStateOf(false) }
    var discoverError by remember(playlistId) { mutableStateOf<String?>(null) }
    var discoverRound by remember(playlistId) { mutableIntStateOf(0) }
    var discoverLoadedOnce by remember(playlistId) { mutableStateOf(false) }
    var discoverMood by remember(playlistId) { mutableStateOf(DiscoverMood.ALL) }
    var playFromHook by remember(playlistId) { mutableStateOf(false) }
    val haptics = rememberHaptics()

    fun loadMoreDiscover(resetError: Boolean = true, moodOverride: DiscoverMood = discoverMood) {
        if (discoverLoading) return
        scope.launch {
            discoverLoading = true
            if (resetError) discoverError = null
            try {
                val seenIds = HashSet<String>().apply {
                    discoverCards.forEach { add(it.song.videoId) }
                    liveSongs.forEach { add(it.videoId) }
                }
                val seenTitles = HashSet<String>().apply {
                    discoverCards.forEach { add(it.song.title) }
                    liveSongs.forEach { add(it.title) }
                }
                val batch = if (discoverFetcher != null) {
                    discoverFetcher(liveSongs, seenIds, discoverRound)
                } else {
                    SwipifyRecommendations.fetchBatch(
                        playlistSongs = liveSongs,
                        excludedVideoIds = seenIds,
                        excludedTitles = seenTitles,
                        round = discoverRound,
                        mood = moodOverride,
                    )
                }
                discoverRound += 1
                discoverLoadedOnce = true
                val existingCardIds = discoverCards.mapTo(HashSet()) { it.song.videoId }
                batch.forEach { suggestion ->
                    if (existingCardIds.add(suggestion.song.videoId)) {
                        discoverCards.add(
                            SwipifyCard(
                                id = "discover_${suggestion.song.videoId}",
                                song = suggestion.song,
                                badge = suggestion.reason,
                            ),
                        )
                    }
                }
            } catch (_: Exception) {
                discoverError = "Couldn't load suggestions right now."
            } finally {
                discoverLoading = false
            }
        }
    }

    // Automatically fetch the first Discover batch when switching to Discover,
    // and top up when the user gets close to the end of the stack.
    val discoverDecidedIds = remember(discoverDecisions) { discoverDecisions.mapTo(HashSet()) { it.id } }
    val discoverRemaining = discoverCards.filter { it.id !in discoverDecidedIds }
    val discoverRemainingCount = discoverRemaining.size
    val topDiscoverCard = discoverRemaining.firstOrNull()
    val nextDiscoverCard = discoverRemaining.getOrNull(1)

    LaunchedEffect(mode, discoverLoadedOnce, discoverRemainingCount) {
        if (mode == SwipifyMode.DISCOVER && !discoverLoading) {
            if (!discoverLoadedOnce) {
                loadMoreDiscover()
            } else if (discoverRemainingCount in 1..3 && discoverRound < 6) {
                loadMoreDiscover(resetError = false)
            }
        }
    }

    // Auto-play the top Discover card as soon as it appears or becomes active after a swipe/undo.
    var lastAutoPlayedDiscoverId by remember(playlistId) { mutableStateOf<String?>(null) }
    var lastHookSeekedId by remember(playlistId) { mutableStateOf<String?>(null) }
    LaunchedEffect(mode, topDiscoverCard?.id) {
        if (mode != SwipifyMode.DISCOVER) {
            lastAutoPlayedDiscoverId = null
            lastHookSeekedId = null
            return@LaunchedEffect
        }
        val top = topDiscoverCard ?: return@LaunchedEffect
        if (lastAutoPlayedDiscoverId == top.id) return@LaunchedEffect
        lastAutoPlayedDiscoverId = top.id
        lastHookSeekedId = null
        val upcoming = discoverRemaining.take(3).map { it.song }
        actions.playAll(upcoming, 0, false, "Discover")
    }

    // When "Play from Hook" is enabled, jump straight to ~30% into the song once it starts playing.
    LaunchedEffect(mode, playFromHook, topDiscoverCard?.id, actions.currentVideoId, actions.isPlaying) {
        if (mode != SwipifyMode.DISCOVER || !playFromHook) return@LaunchedEffect
        val top = topDiscoverCard ?: return@LaunchedEffect
        if (actions.currentVideoId == top.song.videoId && actions.isPlaying && lastHookSeekedId != top.id) {
            lastHookSeekedId = top.id
            actions.seekTo(hookPositionMs(top.song.durationText))
        }
    }

    // Pre-download the next Discover card into AudioCache so swiping to it starts playing immediately.
    LaunchedEffect(mode, nextDiscoverCard?.song?.videoId) {
        if (mode != SwipifyMode.DISCOVER) return@LaunchedEffect
        val nextSong = nextDiscoverCard?.song ?: return@LaunchedEffect
        if (onPreload != null) {
            onPreload(nextSong)
        } else {
            preloadTrackToCache(context, nextSong.videoId)
        }
    }

    val scheme = MaterialTheme.colorScheme
    val keepColor = scheme.primary
    val removeColor = scheme.error

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = scheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            scheme.primaryContainer.copy(alpha = 0.22f),
                            scheme.background,
                            scheme.background,
                        ),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Swipe,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Clean up / Discover",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = playlist?.name ?: "Playlist",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Clean up / Discover")
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Mode Switcher (Clean up / Discover)
                SwipifyModeToggle(
                    mode = mode,
                    cleanupCount = (cleanupCards.size - cleanupDecisions.size).coerceAtLeast(0),
                    onSelect = { haptics.tick(); mode = it },
                )

                if (mode == SwipifyMode.DISCOVER) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DiscoverFilterPill(
                            label = if (playFromHook) "Hook on" else "Play from hook",
                            selected = playFromHook,
                            leadingIcon = Icons.Rounded.Bolt,
                            onClick = {
                                haptics.tick()
                                val next = !playFromHook
                                playFromHook = next
                                if (next) {
                                    topDiscoverCard?.let { top ->
                                        if (actions.currentVideoId == top.song.videoId) {
                                            lastHookSeekedId = top.id
                                            actions.seekTo(hookPositionMs(top.song.durationText))
                                        }
                                    }
                                }
                            },
                        )
                        DiscoverMood.entries.forEach { mood ->
                            DiscoverFilterPill(
                                label = mood.label,
                                selected = discoverMood == mood,
                                onClick = {
                                    if (discoverMood == mood) return@DiscoverFilterPill
                                    haptics.tick()
                                    discoverMood = mood
                                    discoverCards.clear()
                                    discoverDecisions = emptyList()
                                    discoverRound = 0
                                    discoverLoadedOnce = false
                                    lastAutoPlayedDiscoverId = null
                                    loadMoreDiscover(resetError = true, moodOverride = mood)
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Progress / session summary pill
                val statusText = when (mode) {
                    SwipifyMode.CLEANUP -> {
                        val removed = cleanupDecisions.count { it.direction == SwipeDirection.LEFT }
                        val remaining = (cleanupCards.size - cleanupDecisions.size).coerceAtLeast(0)
                        when {
                            cleanupCards.isEmpty() -> "No songs in this playlist yet"
                            remaining == 0 -> "${cleanupCards.size - removed} kept · $removed removed"
                            else -> "${cleanupDecisions.size + 1} of ${cleanupCards.size} · $removed removed"
                        }
                    }
                    SwipifyMode.DISCOVER -> {
                        val added = discoverDecisions.count { it.direction == SwipeDirection.RIGHT }
                        when {
                            discoverLoading && discoverCards.isEmpty() -> "Finding similar songs…"
                            discoverRemainingCount == 0 && added > 0 -> "$added added to playlist"
                            discoverRemainingCount == 0 -> "Ready for more picks"
                            else -> "$added added · $discoverRemainingCount in deck"
                        }
                    }
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(16.dp))

                // Center deck area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (mode == SwipifyMode.CLEANUP) {
                        SwipeDeck(
                            items = cleanupCards,
                            itemId = { it.id },
                            decisions = cleanupDecisions,
                            onSwipe = { card, direction ->
                                cleanupDecisions = cleanupDecisions + SwipeDeckDecision(card.id, direction)
                                if (direction == SwipeDirection.LEFT) {
                                    val currentSongs = LibraryStore.playlist(playlistId)?.songs.orEmpty()
                                    val idx = currentSongs.indexOfFirst { it.videoId == card.song.videoId }
                                    if (idx >= 0) {
                                        LibraryStore.removeUndoably(playlistId, idx)?.let { removed ->
                                            removedTokens[card.id] = removed
                                        }
                                    }
                                }
                            },
                            onUndo = { card, direction ->
                                cleanupDecisions = cleanupDecisions.dropLast(1)
                                if (direction == SwipeDirection.LEFT) {
                                    removedTokens.remove(card.id)?.let { LibraryStore.undoRemove(it) }
                                }
                            },
                            modifier = Modifier.widthIn(max = 330.dp),
                            leftLabel = "Remove",
                            rightLabel = "Keep",
                            undoLabel = "Undo",
                            leftIcon = Icons.Rounded.Close,
                            rightIcon = Icons.Rounded.Check,
                            leftColor = removeColor,
                            rightColor = keepColor,
                            reduceMotion = ui.reduceAnimation,
                            emptyContent = {
                                val removed = cleanupDecisions.count { it.direction == SwipeDirection.LEFT }
                                val kept = cleanupDecisions.count { it.direction == SwipeDirection.RIGHT }
                                SwipifyEmptyState(
                                    title = if (cleanupCards.isEmpty()) "Nothing to clean up" else "Playlist cleaned up!",
                                    subtitle = if (cleanupCards.isEmpty()) {
                                        "Switch to Discover to find songs for this playlist."
                                    } else {
                                        "$kept kept · $removed removed"
                                    },
                                    primaryLabel = "Discover similar songs",
                                    onPrimary = { mode = SwipifyMode.DISCOVER },
                                    secondaryLabel = "Done",
                                    onSecondary = onDismiss,
                                )
                            },
                        ) { card, _ ->
                            SwipifySongCard(
                                card = card,
                                isCurrent = actions.currentVideoId == card.song.videoId,
                                isPlaying = actions.isPlaying,
                                accentBadge = false,
                                onPlay = {
                                    actions.playAll(listOf(card.song), 0, false, playlist?.name ?: "Clean up / Discover")
                                },
                            )
                        }
                    } else {
                        SwipeDeck(
                            items = discoverCards.toList(),
                            itemId = { it.id },
                            decisions = discoverDecisions,
                            onSwipe = { card, direction ->
                                discoverDecisions = discoverDecisions + SwipeDeckDecision(card.id, direction)
                                if (direction == SwipeDirection.RIGHT) {
                                    LibraryStore.addToPlaylist(playlistId, card.song)
                                }
                            },
                            onUndo = { card, direction ->
                                discoverDecisions = discoverDecisions.dropLast(1)
                                if (direction == SwipeDirection.RIGHT) {
                                    LibraryStore.removeSongsFromPlaylist(playlistId, listOf(card.song.videoId))
                                }
                            },
                            modifier = Modifier.widthIn(max = 330.dp),
                            leftLabel = "Skip",
                            rightLabel = "Add",
                            undoLabel = "Undo",
                            leftIcon = Icons.Rounded.Close,
                            rightIcon = Icons.Rounded.Favorite,
                            leftColor = removeColor,
                            rightColor = keepColor,
                            reduceMotion = ui.reduceAnimation,
                            emptyContent = {
                                if (discoverLoading) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                        Text(
                                            text = "Finding similar songs…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                } else {
                                    val added = discoverDecisions.count { it.direction == SwipeDirection.RIGHT }
                                    SwipifyEmptyState(
                                        title = discoverError ?: if (added > 0) "Nice picks!" else "No suggestions yet",
                                        subtitle = if (added > 0) {
                                            "$added ${if (added == 1) "song" else "songs"} added to ${playlist?.name ?: "your playlist"}."
                                        } else {
                                            "Play or like a few songs, or try loading another batch."
                                        },
                                        primaryLabel = "Find more songs",
                                        onPrimary = { loadMoreDiscover() },
                                        secondaryLabel = "Done",
                                        onSecondary = onDismiss,
                                    )
                                }
                            },
                        ) { card, _ ->
                            SwipifySongCard(
                                card = card,
                                isCurrent = actions.currentVideoId == card.song.videoId,
                                isPlaying = actions.isPlaying,
                                accentBadge = true,
                                onPlay = {
                                    actions.playAll(listOf(card.song), 0, false, "Discover")
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (mode == SwipifyMode.CLEANUP) {
                        "Swipe right to keep · Swipe left to remove"
                    } else {
                        "Swipe right to add · Swipe left to skip"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SwipifyModeToggle(
    mode: SwipifyMode,
    cleanupCount: Int,
    onSelect: (SwipifyMode) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModeChip(
                label = if (cleanupCount > 0) "Clean up ($cleanupCount)" else "Clean up",
                selected = mode == SwipifyMode.CLEANUP,
                onClick = { onSelect(SwipifyMode.CLEANUP) },
            )
            ModeChip(
                label = "Discover",
                selected = mode == SwipifyMode.DISCOVER,
                leadingSparkle = true,
                onClick = { onSelect(SwipifyMode.DISCOVER) },
            )
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    leadingSparkle: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (selected) scheme.primary else Color.Transparent,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingSparkle) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SwipifySongCard(
    card: SwipifyCard,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accentBadge: Boolean,
    onPlay: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val song = card.song
    val playingThis = isCurrent && isPlaying

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed high-resolution artwork
        if (song.thumbnailUrl != null) {
            Artwork(
                url = song.thumbnailUrl.artworkAt(600),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                scheme.primaryContainer,
                                scheme.surfaceContainerHighest,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = scheme.onPrimaryContainer.copy(alpha = 0.5f),
                )
            }
        }

        // Top subtle scrim + bottom rich legibility scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.28f),
                            0.35f to Color.Transparent,
                            0.60f to Color.Black.copy(alpha = 0.55f),
                            1.0f to Color.Black.copy(alpha = 0.90f),
                        ),
                    ),
                ),
        )

        // Reason / track badge at bottom-above-title or top-center
        Surface(
            shape = CircleShape,
            color = if (accentBadge) {
                scheme.primaryContainer.copy(alpha = 0.92f)
            } else {
                Color.Black.copy(alpha = 0.52f)
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp, start = 16.dp, end = 16.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (accentBadge) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = scheme.onPrimaryContainer,
                    )
                }
                Text(
                    text = card.badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (accentBadge) scheme.onPrimaryContainer else Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Bottom song details & tap-to-preview button
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.84f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(song.albumName?.takeIf { it.isNotBlank() }, song.durationText?.takeIf { it.isNotBlank() })
                .joinToString(" · ")
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(14.dp))

            // Preview / Play pill
            Surface(
                shape = CircleShape,
                color = if (playingThis) scheme.primary else Color.White.copy(alpha = 0.18f),
                border = BorderStroke(
                    1.dp,
                    if (playingThis) scheme.primary else Color.White.copy(alpha = 0.35f),
                ),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onPlay),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (playingThis) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                        contentDescription = if (playingThis) "Playing" else "Listen",
                        modifier = Modifier.size(16.dp),
                        tint = if (playingThis) scheme.onPrimary else Color.White,
                    )
                    Text(
                        text = if (playingThis) "Playing" else "Listen",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (playingThis) scheme.onPrimary else Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipifyEmptyState(
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = scheme.primaryContainer,
            modifier = Modifier.size(52.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onPrimary,
            shape = RoundedCornerShape(50),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(primaryLabel)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onSecondary,
            shape = RoundedCornerShape(50),
        ) {
            Text(secondaryLabel)
        }
    }
}

@Composable
private fun DiscoverFilterPill(
    label: String,
    selected: Boolean,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (selected) scheme.primary.copy(alpha = 0.6f) else scheme.outlineVariant.copy(alpha = 0.4f),
        ),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Estimates where a song's hook/chorus begins (~30% of duration, clamped to sensible bounds).
 * Falls back to 45s when [durationText] is missing or unparseable.
 */
internal fun hookPositionMs(durationText: String?): Long {
    val raw = durationText?.trim().orEmpty()
    if (raw.isEmpty()) return 45_000L
    val parts = raw.split(":").mapNotNull { it.trim().toLongOrNull() }
    val totalSeconds = when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> return 45_000L
    }
    if (totalSeconds <= 0L) return 45_000L
    val totalMs = totalSeconds * 1000L
    if (totalMs <= 30_000L) return (totalMs * 3L) / 10L
    return ((totalMs * 3L) / 10L).coerceIn(15_000L, totalMs - 15_000L)
}
