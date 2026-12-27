package com.opentune.ui.library

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.animation.core.animateTo
import com.opentune.ui.components.pinnedToTop
import com.opentune.ui.components.menuClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import com.opentune.ui.components.glass
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.PlayArrow
import com.opentune.ui.components.icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import com.opentune.data.settings.AppSettings
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import com.opentune.ui.browse.playlistSearchResults
import com.opentune.ui.browse.coverWash
import com.opentune.ui.browse.dismissPlaylistSearch
import androidx.compose.material.icons.rounded.Settings
import com.opentune.ui.theme.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.opentune.ui.theme.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opentune.data.MusicRepository
import com.opentune.data.account.AccountStore
import com.opentune.data.download.DownloadState
import com.opentune.data.download.Downloads
import com.opentune.data.history.History
import com.opentune.data.library.LibraryStore
import com.opentune.data.library.PlaylistLinks
import com.opentune.data.library.PlaylistSync
import com.opentune.data.library.LikedSync
import com.opentune.data.model.CARD_ART_PX
import com.opentune.data.model.PlaylistPrivacy
import com.opentune.data.model.ShelfItem
import com.opentune.data.model.Song
import com.opentune.data.model.artworkAt
import com.opentune.data.model.HEADER_ART_PX
import com.opentune.data.subsonic.Subsonic
import com.opentune.ui.ScreenCache
import com.opentune.ui.browse.SongActions
import com.opentune.ui.components.AccountCopyOptions
import com.opentune.ui.components.Artwork
import com.opentune.ui.components.FloatingDialog
import com.opentune.ui.components.GlassIconButton
import com.opentune.ui.components.MessageState
import com.opentune.ui.components.PageHeader
import com.opentune.ui.components.PrivacySheet
import com.opentune.ui.components.PrivateShareDialog
import com.opentune.ui.components.SectionHeader
import com.opentune.ui.components.SheetButton
import com.opentune.ui.components.SheetTone
import com.opentune.ui.components.SongListItem
import com.opentune.ui.components.meaning
import com.opentune.ui.components.pressable
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where Library's tiles lead. */
class LibraryNav(
    val downloads: () -> Unit,
    val local: () -> Unit,
    val replay: () -> Unit,
    val settings: () -> Unit,
    val liked: () -> Unit,
    val playlist: (String) -> Unit,
    val browse: (String) -> Unit,
    val server: () -> Unit,
    val radio: () -> Unit,
    val together: () -> Unit = {},
    val importPlaylist: () -> Unit = {},
    val wrapped: () -> Unit = {},
    val history: () -> Unit = {},
    /** Every playlist, from Show all. */
    val allPlaylists: () -> Unit = {},
    /** The playlists brought over from Spotify, on their own page. */
    val spotify: () -> Unit = {},
    /** An album or playlist downloaded as a whole, by its id. */
    val downloaded: (String) -> Unit = {},
    /** A smart playlist, by its id. */
    val smart: (String) -> Unit = {},
    /** Making a new smart playlist. */
    val newSmart: () -> Unit = {},
)

private data class LibraryPlaylistRow(
    val key: String, val title: String, val subtitle: String, val url: String?,
    val local: com.opentune.data.library.LocalPlaylist? = null,
    /** What it's pinned by: a local playlist's id, or its YouTube Music browse id. */
    val pin: String,
    /** Where it lives: "Spotify", "YouTube Music" or "On this phone". */
    val source: String,
    /** How often its songs were played; only known for the ones kept here. */
    val plays: Int = 0,
    val onClick: () -> Unit,
)

/** Liked Music's own colour (the purple of its cover), for the page behind it. */
internal val LIKED_SEED = Color(0xFF8C6AF0)

/** YouTube Music's Liked Music playlist, by its browse id ("VLLM") or playlist id ("LM"). */
internal fun isYouTubeLikes(browseId: String?): Boolean = browseId == "VLLM" || browseId == "LM"

/** Shared visibility and order preferences for Library and Show all (synced with AppSettings backups). */
internal object LibraryPlaylistPrefs {
    fun isHidden(key: String) = key in AppSettings.ui.value.hiddenPlaylists

    fun toggleHidden(key: String) {
        AppSettings.updateUi { ui ->
            ui.copy(hiddenPlaylists = if (key in ui.hiddenPlaylists) ui.hiddenPlaylists - key else ui.hiddenPlaylists + key)
        }
    }

    fun <T> applyOrder(rows: List<T>, customOrder: List<String>, key: (T) -> String): List<T> {
        if (customOrder.isEmpty()) return rows
        val rank = customOrder.withIndex().associate { (idx, k) -> k to idx }
        return rows.sortedWith(compareBy { rank[key(it)] ?: Int.MAX_VALUE })
    }

    fun move(allKeys: List<String>, fromIndex: Int, toIndex: Int) {
        if (fromIndex !in allKeys.indices || toIndex !in allKeys.indices || fromIndex == toIndex) return
        val next = allKeys.toMutableList()
        val moved = next.removeAt(fromIndex)
        next.add(toIndex, moved)
        AppSettings.updateUi { ui -> ui.copy(playlistOrder = next) }
    }
}

/** Kept for compatibility; now toggles visibility in Library instead of pinning to a preview cap. */
internal object LibraryPins {
    fun pinned(key: String) = !LibraryPlaylistPrefs.isHidden(key)
    const val MAX = 5

    fun toggle(key: String) = LibraryPlaylistPrefs.toggleHidden(key)
}

/** Wide enough that two and a bit show across a phone, as in the other music apps. */
private val TILE_WIDTH = 164.dp

/**
 * Every playlist in Library, the pinned ones first in the order they were pinned,
 * then those made on Spotify, those on YouTube Music and those only on this phone.
 */
@Composable
private fun rememberPlaylistRows(nav: LibraryNav): List<LibraryPlaylistRow> {
    val records by History.records.collectAsState()
    val playlists by LibraryStore.playlists.collectAsState()
    val downloadEntries by Downloads.entries.collectAsState()
    val hearted by LibraryStore.savedLists.collectAsState()
    val signedIn by AccountStore.signedIn.collectAsState()
    val pinned = AppSettings.ui.collectAsState().value.pinnedPlaylists
    val cachedPlaylists by com.opentune.data.library.LibraryCache.playlists.collectAsState()
    val spotifyConnected by com.opentune.ui.spotify.SpotifyConnection.connected.collectAsState()
    val account by AccountStore.account.collectAsState()
    val navigation = rememberUpdatedState(nav)
    var rows by remember(signedIn, account?.email) { mutableStateOf(emptyList<LibraryPlaylistRow>()) }
    LaunchedEffect(records, playlists, downloadEntries, hearted, signedIn, account?.email, pinned, cachedPlaylists, spotifyConnected) {
        rows = withContext(Dispatchers.Default) {
            val remote = if (signedIn) PlaylistLinks.unlinked(cachedPlaylists, playlists) else emptyList()
            buildPlaylistRows(records, playlists, downloadEntries, hearted, remote, pinned, spotifyConnected,
                openLocal = { navigation.value.playlist(it) }, openRemote = { navigation.value.browse(it) })
        }
    }
    return rows
}

private fun buildPlaylistRows(
    records: List<com.opentune.data.history.PlayRecord>,
    playlists: List<com.opentune.data.library.LocalPlaylist>,
    downloadEntries: Map<String, com.opentune.data.download.DownloadEntry>,
    hearted: List<com.opentune.data.library.SavedList>,
    ytPlaylists: List<ShelfItem>,
    pinned: List<String>,
    spotifyConnected: Boolean,
    openLocal: (String) -> Unit,
    openRemote: (String) -> Unit,
): List<LibraryPlaylistRow> {
    val playCounts = records.groupingBy { it.videoId }.eachCount()
    val rows = mutableListOf<LibraryPlaylistRow>()
    for (p in playlists.filterNot { isYouTubeLikes(it.remoteId) || isYouTubeLikes(it.id) }) {
        val source = when {
            p.spotifyId != null && spotifyConnected -> "Spotify"
            p.spotifyId == null && p.synced -> "YouTube Music"
            else -> "On this phone"
        }
        val saved = p.songs.count { downloadEntries[it.videoId]?.state == DownloadState.DONE }
        rows += LibraryPlaylistRow(p.id, p.name,
            if (p.locked) "Locked playlist" else
                (if (p.songs.size == 1) "1 song" else com.opentune.i18n.Tr.f("{0} songs", p.songs.size)) + if (saved > 0) com.opentune.i18n.Tr.f(" · {0} downloaded", saved) else "",
            p.coverUrl, p, pin = p.id, source = source,
            plays = p.songs.sumOf { playCounts[it.videoId] ?: 0 }, onClick = { openLocal(p.id) })
    }
    // YouTube Music's own Liked Music is the app's Liked tile (which opens it too), so it isn't listed twice.
    for (h in hearted.filterNot { isYouTubeLikes(it.browseId) }) {
        rows += LibraryPlaylistRow("saved:${h.browseId}", h.title, h.subtitle, h.thumbnailUrl, pin = h.browseId, source = "YouTube Music", onClick = { openRemote(h.browseId) })
    }
    for (p in ytPlaylists.filter { p -> hearted.none { it.browseId == p.browseId } && !isYouTubeLikes(p.browseId) }) {
        val browseId = p.browseId ?: continue
        rows += LibraryPlaylistRow("yt:$browseId", p.title, p.subtitle, p.thumbnailUrl, pin = browseId, source = "YouTube Music", onClick = { openRemote(browseId) })
    }
    val order = listOf("Spotify", "YouTube Music", "On this phone")
    val pinnedRows = pinned.mapNotNull { key -> rows.firstOrNull { it.pin == key } }
    return pinnedRows + rows.filter { it !in pinnedRows }.sortedBy { order.indexOf(it.source) }
}

@Composable
fun LibraryScreen(contentPadding: PaddingValues, actions: SongActions, nav: LibraryNav) {
    val records by History.records.collectAsState()
    val liked by LibraryStore.liked.collectAsState()
    val finished by Downloads.done.collectAsState(Downloads.doneNow())
    val signedIn by AccountStore.signedIn.collectAsState()
    val account by AccountStore.account.collectAsState()
    val libraryUi by AppSettings.ui.collectAsState()
    val yearStart = remember {
        Calendar.getInstance().apply { set(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0) }.timeInMillis
    }
    var summary by remember { mutableStateOf<com.opentune.data.history.ReplaySummary?>(null) }
    LaunchedEffect(records, yearStart) {
        summary = withContext(Dispatchers.Default) { History.replay(records, yearStart) }
    }
    LaunchedEffect(signedIn, account?.email) {
        if (signedIn) {
            try {
                MusicRepository.libraryPlaylists(automatic = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep the cached playlists visible. Manual refresh reports errors.
            }
        }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    // The mark at the top shows only for a pull: started from the button further down the
    // page, it sat over the tiles while the button showed its own spinner.
    var pulled by remember { mutableStateOf(false) }
    // Playlists made on YouTube Music since, and changes to linked ones both ways.
    val refresh: () -> Unit = {
        if (!refreshing) {
            refreshing = true
            scope.launch {
                try {
                    val sync = PlaylistSync.refresh()
                    runCatching { MusicRepository.libraryPlaylists() }.onFailure {
                        if (it is kotlinx.coroutines.CancellationException) throw it
                        com.opentune.data.Pills.error(
                            if (it is com.opentune.data.LibrarySignedOut) "YouTube Music says this phone isn't signed in. Sign in again from Settings"
                            else "Couldn't refresh your YouTube Music playlists",
                            context,
                        )
                    }
                    sync.join()
                } finally {
                    refreshing = false
                    pulled = false
                }
            }
        }
    }
    var naming by remember { mutableStateOf(false) }
    if (naming) NewPlaylistDialog(signedIn, onDismiss = { naming = false }) { name, privacy -> naming = false; nav.playlist(LibraryStore.createPlaylist(name, privacy = privacy)) }
    val doneCount = finished.size
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val rows = rememberPlaylistRows(nav)
    // In the list, which sources show all their playlists rather than the first few.
    val openGroups = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    var editingPlaylists by remember { mutableStateOf(false) }
    val hiddenKeys = libraryUi.hiddenPlaylists
    val customOrder = libraryUi.playlistOrder
    // Spotify playlists stay on the Spotify page unless explicitly made visible via playlistOrder/pinned.
    val orderedRows = remember(rows, hiddenKeys, customOrder) {
        val base = rows.filter { it.source != "Spotify" || it.pin in libraryUi.pinnedPlaylists }
        LibraryPlaylistPrefs.applyOrder(base, customOrder) { it.pin }
    }
    val visibleRows = remember(orderedRows, hiddenKeys, editingPlaylists) {
        if (editingPlaylists) orderedRows else orderedRows.filterNot { it.pin in hiddenKeys }
    }

    val page: @Composable () -> Unit = { LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item {
            PageHeader(com.opentune.ui.theme.tr("Library"), actions = {
                // History and the account side by side in one glass pill.
                Row(
                    Modifier.height(54.dp).glass(androidx.compose.foundation.shape.CircleShape).padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = nav.history) { Icon(Icons.Rounded.History, "Listening history") }
                    com.opentune.ui.components.AccountButton(nav.settings, plain = true)
                }
            })
        }
        item {
            // This year's listening, a card each for the minutes and the top song, artist and album; opens Replay.
            val since = remember(records) { memberSince(records.lastOrNull()?.playedAt) }
            summary?.let {
                ReplayCards(it, ReplayRange.YEAR, account?.name ?: com.opentune.data.together.Together.savedName.takeIf { name -> name.isNotBlank() } ?: "You",
                    since, onClick = nav.replay, modifier = Modifier.padding(vertical = 8.dp))
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Shortcut(Icons.Rounded.Favorite, "Liked", com.opentune.i18n.Tr.f("{0} songs", liked.size), nav.liked, Modifier.weight(1f))
                    Shortcut(Icons.Rounded.Download, "Downloads", if (doneCount == 0) "Offline songs" else com.opentune.i18n.Tr.f("{0} songs", doneCount), nav.downloads, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Shortcut(Icons.Rounded.LibraryMusic, "On this phone", "Local files", nav.local, Modifier.weight(1f))
                    Shortcut(Icons.Rounded.History, "Replay", "Your top songs", nav.replay, Modifier.weight(1f))
                }
                val server by Subsonic.server.collectAsState()
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Shortcut(Icons.Rounded.Radio, "Radio", "Live stations", nav.radio, Modifier.weight(1f))
                    Shortcut(
                        Icons.Rounded.Dns,
                        "Music server",
                        server?.let { it.url.substringAfter("://") } ?: "Subsonic, lossless",
                        nav.server,
                        Modifier.weight(1f),
                    )
                }
                val room by com.opentune.data.together.Together.room.collectAsState()
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Shortcut(
                        Icons.Rounded.Groups,
                        "Listen together",
                        room?.let { if (it.hosting) com.opentune.i18n.Tr.f("Your room · {0} in", it.members.size) else com.opentune.i18n.Tr.f("In {0}'s room", it.hostName ?: com.opentune.i18n.Tr.t("a friend")) } ?: com.opentune.i18n.Tr.t("Rooms with friends, in sync"),
                        nav.together,
                        Modifier.weight(1f),
                    )
                }

            }
        }
        item {
            SectionHeader("Playlists", action = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (signedIn) {
                        IconButton(onClick = { pulled = false; refresh() }, enabled = !refreshing) {
                            if (refreshing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Rounded.Refresh, "Refresh YouTube Music playlists", Modifier.size(20.dp))
                        }
                    }
                    IconButton(onClick = { editingPlaylists = !editingPlaylists }) {
                        Icon(
                            if (editingPlaylists) Icons.Rounded.Check else Icons.Rounded.Edit,
                            if (editingPlaylists) "Done editing playlists" else "Edit playlists",
                            tint = if (editingPlaylists) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    TextButton(onClick = nav.allPlaylists) { Text(if (libraryUi.playlistList) "View all" else "Show all", fontWeight = FontWeight.SemiBold) }
                }
            })
        }
        if (editingPlaylists) {
            item(key = "playlist-edit-hint") {
                Text(
                    "Hold and drag or use arrows to reorder. Tap the eye to show or hide.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }
        }
        if (libraryUi.playlistList) {
            item(key = "playlist-new") { ActionLine(Icons.Rounded.Add, "New playlist", if (signedIn) "Here and on YouTube Music" else "On this phone") { naming = true } }
            val allKeys = orderedRows.map { it.pin }
            itemsIndexed(visibleRows, key = { _, it -> "list:${it.key}" }) { idx, row ->
                PlaylistLine(
                    row,
                    Modifier.animateItem(),
                    showEye = editingPlaylists,
                    editing = editingPlaylists,
                    canMovePrev = idx > 0,
                    canMoveNext = idx < visibleRows.lastIndex,
                    onMovePrev = {
                        val from = allKeys.indexOf(row.pin)
                        if (from > 0) LibraryPlaylistPrefs.move(allKeys, from, from - 1)
                    },
                    onMoveNext = {
                        val from = allKeys.indexOf(row.pin)
                        if (from in 0 until allKeys.lastIndex) LibraryPlaylistPrefs.move(allKeys, from, from + 1)
                    },
                )
            }
        } else item(key = "playlist-grid") {
            val allKeys = remember(orderedRows) { orderedRows.map { it.pin } }
            ResponsivePlaylistGrid(
                rows = visibleRows,
                allKeys = allKeys,
                editing = editingPlaylists,
                signedIn = signedIn,
                likedCount = liked.size,
                onNewPlaylist = { naming = true },
                onLiked = nav.liked,
            )
        }
        item(key = "smart-playlists") { SmartPlaylistsRow(nav.smart, nav.newSmart, TILE_WIDTH) }
    } }

    // Pull to refresh only when there's an account to refresh from.
    if (signedIn) {
        com.opentune.ui.components.MarkRefreshBox(isRefreshing = refreshing && pulled, onRefresh = { pulled = true; refresh() }, modifier = Modifier.fillMaxSize()) { page() }
    } else {
        page()
    }
}

/** The orders "Show all" can put playlists in. Pinned ones stay first in each. */
private enum class PlaylistOrder(val label: String) {
    LIBRARY("Where they're from"), PLAYED("Most played"), NEWEST("Newest first"), NAME("A to Z"), SONGS("Most songs");

    fun sort(rows: List<LibraryPlaylistRow>): List<LibraryPlaylistRow> = when (this) {
        LIBRARY -> rows
        PLAYED -> rows.sortedByDescending { it.plays }
        NEWEST -> rows.sortedByDescending { it.local?.createdAt ?: 0L }
        NAME -> rows.sortedBy { it.title.lowercase() }
        SONGS -> rows.sortedByDescending { it.local?.songs?.size ?: -1 }
    }
}

/** Every playlist, two to a row, from "Show all" on Library. */
@Composable
fun AllPlaylistsScreen(
    contentPadding: PaddingValues,
    nav: LibraryNav,
    onBack: () -> Unit,
    /** Only Spotify's playlists, on the Spotify page; otherwise every playlist but Spotify's, which have that page. */
    spotify: Boolean = false,
) {
    val liked by LibraryStore.liked.collectAsState()
    val signedIn by AccountStore.signedIn.collectAsState()
    val uiSettings by AppSettings.ui.collectAsState()
    val pinned = uiSettings.pinnedPlaylists
    val hiddenKeys = uiSettings.hiddenPlaylists
    val customOrder = uiSettings.playlistOrder
    var order by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PlaylistOrder.LIBRARY) }
    var sorting by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    if (naming) NewPlaylistDialog(signedIn, onDismiss = { naming = false }) { name, privacy -> naming = false; nav.playlist(LibraryStore.createPlaylist(name, privacy = privacy)) }
    // The Spotify page: Spotify's playlists. Show all: the rest, synced with Library's order & visibility.
    val rows = rememberPlaylistRows(nav).filter { if (spotify) it.source == "Spotify" else it.source != "Spotify" || it.pin in pinned }
    val spotifyOn by com.opentune.ui.spotify.SpotifyConnection.connected.collectAsState()
    // Show all brings the account's YouTube Music playlists up to date as it opens, behind what's
    // already here, and says so plainly when it can't, rather than leaving the page looking empty.
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var library by remember { mutableStateOf<YouTubeLoad>(YouTubeLoad.Idle) }
    val loadLibrary: (automatic: Boolean) -> Unit = { automatic ->
        if (signedIn && !spotify && library != YouTubeLoad.Loading) scope.launch {
            library = YouTubeLoad.Loading
            library = try {
                MusicRepository.libraryPlaylists(automatic = automatic)
                YouTubeLoad.Done
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: com.opentune.data.LibrarySignedOut) {
                YouTubeLoad.Failed("YouTube Music says this phone isn't signed in any more. Sign in again from Settings.")
            } catch (_: Exception) {
                YouTubeLoad.Failed("Couldn't reach YouTube Music just now. Check the connection and try again.")
            }
        }
    }
    LaunchedEffect(signedIn, spotify) { loadLibrary(true) }
    // The Spotify page asks Spotify what changed as it opens, behind the list already here, so it
    // shows at once; only playlists added or changed there are read, and removed ones go.
    val spotifySync by com.opentune.data.spotify.SpotifySync.status.collectAsState()
    if (spotify) LaunchedEffect(spotifyOn) {
        if (spotifyOn) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.opentune.ui.spotify.SpotifyConnection.checkPlaylists()
        }
    }
    val orderedRows = remember(rows, order, customOrder) {
        if (order == PlaylistOrder.LIBRARY) LibraryPlaylistPrefs.applyOrder(rows, customOrder) { it.pin }
        else order.sort(rows)
    }
    val shown = remember(orderedRows, hiddenKeys, editing, spotify) {
        if (spotify || editing) orderedRows else orderedRows
    }
    val allKeys = remember(orderedRows) { orderedRows.map { it.pin } }
    val asList = AppSettings.ui.collectAsState().value.playlistList
    val full = androidx.compose.foundation.lazy.grid.GridItemSpan(if (asList) 1 else 2)
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    // Behind it all, the cover of the first playlist in view, blurred across the top and running
    // down into its colour; as the page scrolls, both follow the playlists on screen.
    val byKey = remember(shown) { shown.associateBy { it.key } }
    val coverUrl by remember(byKey) {
        androidx.compose.runtime.derivedStateOf {
            grid.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { item ->
                byKey[item.key]?.let { it.url ?: it.local?.songs?.firstOrNull()?.thumbnailUrl }
            }?.artworkAt(CARD_ART_PX)
        }
    }
    val seed = com.opentune.ui.theme.rememberArtworkSeed(coverUrl)
    val background = MaterialTheme.colorScheme.background
    val accent by androidx.compose.animation.animateColorAsState(
        seed?.let { androidx.compose.ui.graphics.lerp(background, it, 0.24f) } ?: background,
        androidx.compose.animation.core.tween(800), label = "playlistsAccent",
    )
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to accent, 0.6f to accent,
        1f to androidx.compose.ui.graphics.lerp(background, accent, 0.45f)))) {
        coverUrl?.let { CoverWash(it, accent, Modifier.fillMaxWidth().height(440.dp)) }
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            state = grid,
            // Two tiles to a row on phones, scaling cleanly to 3–5 columns on tablets, or one to a line as a list.
            columns = if (asList) androidx.compose.foundation.lazy.grid.GridCells.Fixed(1) else androidx.compose.foundation.lazy.grid.GridCells.Adaptive(168.dp),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (asList) 0.dp else 10.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = if (asList) 0.dp else 10.dp),
        ) {
            item(key = "header", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                PageHeader(if (spotify) "Spotify" else com.opentune.ui.theme.tr("Playlists"), onBack = onBack, actions = {
                    // Edit, sorting, and the account in one glass pill, as on Library.
                    Row(
                        Modifier.height(54.dp).glass(androidx.compose.foundation.shape.CircleShape).padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!spotify) {
                            IconButton(onClick = { editing = !editing; if (editing) order = PlaylistOrder.LIBRARY }) {
                                Icon(
                                    if (editing) Icons.Rounded.Check else Icons.Rounded.Edit,
                                    if (editing) "Done editing playlists" else "Edit playlists",
                                    tint = if (editing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Box {
                            IconButton(onClick = { sorting = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort playlists") }
                            androidx.compose.material3.DropdownMenu(sorting, { sorting = false }, shape = RoundedCornerShape(20.dp)) {
                                PlaylistOrder.entries.forEach { o ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text(o.label, fontWeight = if (o == order) FontWeight.SemiBold else null) },
                                        trailingIcon = if (o == order) ({ Icon(Icons.Rounded.Check, null) }) else null,
                                        onClick = { order = o; sorting = false },
                                    )
                                }
                            }
                        }
                        com.opentune.ui.components.AccountButton(nav.settings, plain = true)
                    }
                })
            }
            // What the check is doing, in a small pill under the title; then what it found, briefly.
            if (spotify) item(key = "syncing", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { com.opentune.ui.spotify.SpotifySyncPill(spotifySync) }
            // The same for YouTube Music's: a bar while it loads, and a line with a way to try again when it didn't.
            if (!spotify && library == YouTubeLoad.Loading) item(key = "yt-loading", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(2.dp))
            }
            if (!spotify && signedIn && library != YouTubeLoad.Loading) {
                val ytRows = shown.count { it.source == "YouTube Music" }
                val problem = (library as? YouTubeLoad.Failed)?.reason
                    ?: if (ytRows == 0 && library == YouTubeLoad.Done) "No YouTube Music playlists were found on this account." else null
                if (problem != null) item(key = "yt-problem", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(problem, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        androidx.compose.material3.TextButton(onClick = {
                            loadLibrary(false)
                            if (library is YouTubeLoad.Failed && (library as YouTubeLoad.Failed).reason.contains("signed in")) nav.settings()
                        }) { Text(if ((library as? YouTubeLoad.Failed)?.reason?.contains("signed in") == true) "Settings" else "Try again") }
                    }
                }
            }
            if (!spotify) item(key = "playlist-import", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = if (asList) 16.dp else 0.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ActionLine(
                        null, "Import a playlist", "From Spotify or YouTube Music",
                        modifier = Modifier.weight(1f),
                        picture = {
                            androidx.compose.foundation.Image(
                                androidx.compose.ui.res.painterResource(com.opentune.R.drawable.ic_spotify),
                                null, Modifier.size(30.dp),
                            )
                        },
                        onClick = nav.importPlaylist,
                    )
                    IconButton(onClick = nav.spotify, modifier = Modifier.padding(end = 4.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Browse Spotify playlists")
                    }
                }
            }
            if (!spotify && editing) item(key = "edit-hint", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Text(
                    "Use arrows to reorder and tap the eye to show or hide in Library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = if (asList) 16.dp else 6.dp, vertical = 2.dp),
                )
            }
            if (spotify) {
                if (shown.isEmpty()) item(key = "spotify-empty", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.opentune.R.drawable.ic_spotify), null, Modifier.size(72.dp))
                        Text(
                            if (spotifyOn) "Your Spotify playlists appear here after the next sync." else "Connect Spotify to bring your playlists here, or import one from a link.",
                            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        androidx.compose.material3.Button(onClick = nav.importPlaylist) { Text(if (spotifyOn) "Import a playlist" else "Connect or import") }
                    }
                }
                if (asList) items(shown.size, key = { shown[it].key }) { i -> PlaylistLine(shown[i], Modifier.animateItem()) }
                else items(shown.size, key = { shown[it].key }) { i -> PlaylistTile(shown[i], Modifier.animateItem()) }
            } else if (asList) {
                item(key = "new") { ActionLine(Icons.Rounded.Add, "New playlist", if (signedIn) "Here and on YouTube Music" else "On this phone") { naming = true } }
                item(key = "liked") { ActionLine(Icons.Rounded.Favorite, "Liked songs", com.opentune.i18n.Tr.f("{0} songs", liked.size), onClick = nav.liked) }
                items(shown.size, key = { shown[it].key }) { i ->
                    val row = shown[i]
                    PlaylistLine(
                        row,
                        Modifier.animateItem(),
                        showEye = true,
                        editing = editing,
                        canMovePrev = i > 0,
                        canMoveNext = i < shown.lastIndex,
                        onMovePrev = {
                            val from = allKeys.indexOf(row.pin)
                            if (from > 0) LibraryPlaylistPrefs.move(allKeys, from, from - 1)
                        },
                        onMoveNext = {
                            val from = allKeys.indexOf(row.pin)
                            if (from in 0 until allKeys.lastIndex) LibraryPlaylistPrefs.move(allKeys, from, from + 1)
                        },
                    )
                }
            } else {
                item(key = "new") { NewPlaylistTile(signedIn, { naming = true }) }
                item(key = "liked") { LikedTile(liked.size, nav.liked) }
                items(shown.size, key = { shown[it].key }) { i ->
                    val row = shown[i]
                    PlaylistTile(
                        row,
                        Modifier.animateItem(),
                        showEye = true,
                        editing = editing,
                        canMovePrev = i > 0,
                        canMoveNext = i < shown.lastIndex,
                        onMovePrev = {
                            val from = allKeys.indexOf(row.pin)
                            if (from > 0) LibraryPlaylistPrefs.move(allKeys, from, from - 1)
                        },
                        onMoveNext = {
                            val from = allKeys.indexOf(row.pin)
                            if (from in 0 until allKeys.lastIndex) LibraryPlaylistPrefs.move(allKeys, from, from + 1)
                        },
                    )
                }
            }
        }
    }
}

/** Where bringing the account's YouTube Music playlists up to date has got to, for the Show all page. */
private sealed interface YouTubeLoad {
    data object Idle : YouTubeLoad
    data object Loading : YouTubeLoad
    data object Done : YouTubeLoad
    data class Failed(val reason: String) : YouTubeLoad
}

/**
 * A cover blurred and spread wide, fading down into [into]. Before Android 12, which
 * can't blur, a tiny copy of it stretched to fill gives the same soft wash.
 */
@Composable
internal fun CoverWash(url: String, into: Color, modifier: Modifier) {
    Box(modifier.clipToBounds()) {
        val blurs = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
        androidx.compose.animation.Crossfade(url, animationSpec = androidx.compose.animation.core.tween(800), label = "coverWash") { u ->
            Artwork(
                if (blurs) u else u.artworkAt(24),
                Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f; alpha = 0.8f }
                    .then(if (blurs) Modifier.blur(70.dp) else Modifier),
                shape = androidx.compose.ui.graphics.RectangleShape,
            )
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to into.copy(alpha = 0.1f), 0.6f to into.copy(alpha = 0.55f), 1f to into)))
    }
}

/** A tile that does something rather than open a playlist: a picture in a dark square, a name and a line under it. */
@Composable
private fun ActionTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Brush? = null,
    art: @Composable () -> Unit,
) {
    Column(modifier.clip(MaterialTheme.shapes.large).then(Modifier.menuClickable(onClick = onClick, onLongClick = null)).padding(6.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.large)
                .then(if (background != null) Modifier.background(background) else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)),
            Alignment.Center,
        ) { art() }
        TileText(title, subtitle)
    }
}

@Composable
private fun NewPlaylistTile(signedIn: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ActionTile("New playlist", if (signedIn) "Saved to YouTube Music" else "On this phone", onClick, modifier) {
        Icon(Icons.Rounded.Add, null, Modifier.size(44.dp))
    }
}

/** Liked songs as a playlist, in purple running into pink. */
@Composable
private fun LikedTile(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ActionTile("Liked Music", if (count == 0) "Auto playlist" else com.opentune.i18n.Tr.f("Auto playlist · {0} songs", count), onClick, modifier,
        background = Brush.verticalGradient(listOf(Color(0xFF8C6AF0), Color(0xFFF95AAE)))) {
        Icon(Icons.Rounded.ThumbUp, null, Modifier.size(72.dp), tint = Color.White)
    }
}

@Composable
private fun TileText(title: String, subtitle: String) {
    Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** One of the four library shortcuts: an accent badge, a name and a count. */
@Composable
private fun Shortcut(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier, logo: Int? = null) {
    Row(
        modifier
            .height(78.dp)
            .pressable(onClick, 0.97f)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (logo != null) {
            // A service's own mark, in its own colours.
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(logo), null, Modifier.size(40.dp))
        } else Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PlaylistRow(
    art: String?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cover: (@Composable () -> Unit)? = null,
    /** Where the playlist comes from, as a small tag before [subtitle]. */
    from: String? = null,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().then(Modifier.menuClickable(onClick = onClick, onLongClick = onLongClick)).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cover != null) {
            cover()
        } else if (art != null) {
            Artwork(art.artworkAt(CARD_ART_PX), Modifier.size(56.dp), RoundedCornerShape(14.dp))
        } else {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, null)
            }
        }
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (from != null) SourceTag(from, Modifier.padding(end = 6.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Responsive multi-row playlist grid for Library that adapts columns to screen width and supports drag reorder in edit mode. */
@Composable
private fun ResponsivePlaylistGrid(
    rows: List<LibraryPlaylistRow>,
    allKeys: List<String>,
    editing: Boolean,
    signedIn: Boolean,
    likedCount: Int,
    onNewPlaylist: () -> Unit,
    onLiked: () -> Unit,
) {
    val gap = 12.dp
    var dragIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetX by remember { mutableStateOf(0f) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        val cols = ((maxWidth + gap) / 160.dp).toInt().coerceIn(2, 6)
        val tileWidth = (maxWidth - gap * (cols - 1)) / cols
        val cellW = with(density) { (tileWidth + gap).toPx() }
        val cellH = with(density) { (tileWidth + 58.dp).toPx() }
        val totalSlots = 2 + rows.size
        val numRows = (totalSlots + cols - 1) / cols
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (r in 0 until numRows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until cols) {
                        val slot = r * cols + c
                        when {
                            slot == 0 -> NewPlaylistTile(signedIn, onNewPlaylist, Modifier.width(tileWidth))
                            slot == 1 -> LikedTile(likedCount, onLiked, Modifier.width(tileWidth))
                            slot < totalSlots -> {
                                val idx = slot - 2
                                val row = rows[idx]
                                val isDragging = dragIndex == idx
                                val dragModifier = if (editing) {
                                    Modifier
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .graphicsLayer {
                                            if (isDragging) {
                                                translationX = dragOffsetX
                                                translationY = dragOffsetY
                                                scaleX = 1.04f
                                                scaleY = 1.04f
                                            }
                                        }
                                        .pointerInput(row.pin, editing, rows.size, cols, cellW, cellH) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    dragIndex = idx
                                                    dragOffsetX = 0f
                                                    dragOffsetY = 0f
                                                },
                                                onDragEnd = {
                                                    dragIndex = null
                                                    dragOffsetX = 0f
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    dragIndex = null
                                                    dragOffsetX = 0f
                                                    dragOffsetY = 0f
                                                },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    dragOffsetX += amount.x
                                                    dragOffsetY += amount.y
                                                    val cur = dragIndex ?: return@detectDragGesturesAfterLongPress
                                                    val curSlot = cur + 2
                                                    val dCol = (dragOffsetX / cellW).toInt()
                                                    val dRow = (dragOffsetY / cellH).toInt()
                                                    val targetSlot = (curSlot + dCol + dRow * cols).coerceIn(2, 1 + rows.size)
                                                    val targetIdx = targetSlot - 2
                                                    if (targetIdx != cur) {
                                                        val from = allKeys.indexOf(rows[cur].pin)
                                                        val to = allKeys.indexOf(rows[targetIdx].pin)
                                                        if (from >= 0 && to >= 0) {
                                                            LibraryPlaylistPrefs.move(allKeys, from, to)
                                                        }
                                                        dragIndex = targetIdx
                                                        dragOffsetX -= (targetSlot % cols - curSlot % cols) * cellW
                                                        dragOffsetY -= (targetSlot / cols - curSlot / cols) * cellH
                                                    }
                                                },
                                            )
                                        }
                                } else Modifier
                                PlaylistTile(
                                    row,
                                    Modifier.width(tileWidth).then(dragModifier),
                                    showEye = editing,
                                    editing = editing,
                                    canMovePrev = idx > 0,
                                    canMoveNext = idx < rows.lastIndex,
                                    onMovePrev = {
                                        val from = allKeys.indexOf(row.pin)
                                        if (from > 0) LibraryPlaylistPrefs.move(allKeys, from, from - 1)
                                    },
                                    onMoveNext = {
                                        val from = allKeys.indexOf(row.pin)
                                        if (from in 0 until allKeys.lastIndex) LibraryPlaylistPrefs.move(allKeys, from, from + 1)
                                    },
                                )
                            }
                            else -> Spacer(Modifier.width(tileWidth))
                        }
                    }
                }
            }
        }
    }
}

/** A playlist as a line of the list: cover, name, where it's from; held down, it can be hidden or shown. */
@Composable
private fun PlaylistLine(
    row: LibraryPlaylistRow,
    modifier: Modifier = Modifier,
    showEye: Boolean = false,
    editing: Boolean = false,
    canMovePrev: Boolean = false,
    canMoveNext: Boolean = false,
    onMovePrev: (() -> Unit)? = null,
    onMoveNext: (() -> Unit)? = null,
) {
    val hidden = AppSettings.ui.collectAsState().value.hiddenPlaylists.contains(row.pin)
    val endPad = when {
        editing -> 112.dp
        showEye -> 44.dp
        else -> 0.dp
    }
    PinnableRow(
        pin = row.pin,
        title = row.title,
        modifier = modifier.graphicsLayer { alpha = if (hidden) 0.5f else 1f },
        eyeButtonAlignment = if (showEye) Alignment.CenterEnd else null,
        editing = editing,
        canMovePrev = canMovePrev,
        canMoveNext = canMoveNext,
        onMovePrev = onMovePrev,
        onMoveNext = onMoveNext,
    ) { onLongClick ->
        PlaylistRow(
            row.url, row.title, row.subtitle, row.onClick,
            modifier = Modifier.padding(end = endPad),
            from = row.source.takeIf { it == "Spotify" },
            onLongClick = onLongClick,
            cover = if (row.local != null && row.url == null) ({
                com.opentune.ui.components.PlaylistCover(row.local.name, row.local.songs.map { it.thumbnailUrl }, Modifier.size(56.dp))
            }) else null,
        )
    }
}

/** A line of the list that does something rather than open a playlist: an icon in a square, a name and a line under it. */
@Composable
private fun ActionLine(
    icon: ImageVector?, title: String, subtitle: String,
    modifier: Modifier = Modifier, picture: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    PlaylistRow(null, title, subtitle, onClick, modifier, cover = {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), Alignment.Center) {
            if (picture != null) picture() else if (icon != null) Icon(icon, null, Modifier.size(26.dp))
        }
    })
}

/** A source's name over its playlists in the list. */
@Composable
private fun GroupLabel(name: String) {
    Text(
        name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** Playlists in the list's groups: the pinned ones first, in the order pinned, then each source's, in [rows]' order. */
private fun playlistGroups(rows: List<LibraryPlaylistRow>, pinned: List<String>): List<Pair<String, List<LibraryPlaylistRow>>> {
    val pins = pinned.mapNotNull { key -> rows.firstOrNull { it.pin == key } }
    val rest = rows.filter { it !in pins }
    return buildList {
        if (pins.isNotEmpty()) add(PINNED to pins)
        listOf("Spotify", "YouTube Music", "On this phone").forEach { source ->
            rest.filter { it.source == source }.takeIf { it.isNotEmpty() }?.let { add(source to it) }
        }
    }
}

private const val PINNED = "Pinned"
/** How many of a source's playlists the list shows before "Show more". */
private const val LIST_FOLD = 5

/** A playlist as a tile, for the grid; held down or in edit mode, it can be shown/hidden and reordered. */
@Composable
private fun PlaylistTile(
    row: LibraryPlaylistRow,
    modifier: Modifier = Modifier,
    showEye: Boolean = false,
    editing: Boolean = false,
    canMovePrev: Boolean = false,
    canMoveNext: Boolean = false,
    onMovePrev: (() -> Unit)? = null,
    onMoveNext: (() -> Unit)? = null,
) {
    val hidden = AppSettings.ui.collectAsState().value.hiddenPlaylists.contains(row.pin)
    PinnableRow(
        pin = row.pin,
        title = row.title,
        modifier = modifier.graphicsLayer { alpha = if (hidden) 0.52f else 1f },
        eyeButtonAlignment = if (showEye) Alignment.TopEnd else null,
        editing = editing,
        canMovePrev = canMovePrev,
        canMoveNext = canMoveNext,
        onMovePrev = onMovePrev,
        onMoveNext = onMoveNext,
        tileMode = true,
    ) { onLongClick ->
        Column(Modifier.clip(MaterialTheme.shapes.large).then(Modifier.menuClickable(onClick = row.onClick, onLongClick = onLongClick)).padding(6.dp)) {
            if (row.local != null && row.url == null) com.opentune.ui.components.PlaylistCover(row.title,
                row.local.songs.map { it.thumbnailUrl }, Modifier.fillMaxWidth().aspectRatio(1f))
            else Artwork(row.url.artworkAt(CARD_ART_PX), Modifier.fillMaxWidth().aspectRatio(1f), MaterialTheme.shapes.large)
            TileText(row.title, if (row.local != null) "${row.source} · ${row.subtitle}" else row.subtitle)
        }
    }
}

/** [content] with a long press / eye button that toggles visibility in Library, and optional reorder controls in edit mode. */
@Composable
private fun PinnableRow(
    pin: String,
    title: String,
    modifier: Modifier = Modifier,
    eyeButtonAlignment: Alignment? = null,
    editing: Boolean = false,
    canMovePrev: Boolean = false,
    canMoveNext: Boolean = false,
    onMovePrev: (() -> Unit)? = null,
    onMoveNext: (() -> Unit)? = null,
    tileMode: Boolean = false,
    content: @Composable (onLongClick: () -> Unit) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val hidden = AppSettings.ui.collectAsState().value.hiddenPlaylists.contains(pin)
    Box(modifier) {
        content { if (!editing) menu = true }
        val label = if (hidden) "Show in Library" else "Hide from Library"
        if (eyeButtonAlignment != null) {
            if (editing && !tileMode) {
                Row(
                    Modifier.align(eyeButtonAlignment).padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onMovePrev != null) {
                        IconButton(onClick = onMovePrev, enabled = canMovePrev, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Move earlier", Modifier.size(20.dp))
                        }
                    }
                    if (onMoveNext != null) {
                        IconButton(onClick = onMoveNext, enabled = canMoveNext, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Move later", Modifier.size(20.dp))
                        }
                    }
                    IconButton(onClick = { LibraryPlaylistPrefs.toggleHidden(pin) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            com.opentune.i18n.Tr.f(if (hidden) "Show {0} in Library" else "Hide {0} from Library", title),
                            tint = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            } else {
                IconButton(
                    onClick = { LibraryPlaylistPrefs.toggleHidden(pin) },
                    modifier = Modifier.align(eyeButtonAlignment).padding(8.dp)
                        .size(34.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)),
                ) {
                    Icon(
                        if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        com.opentune.i18n.Tr.f(if (hidden) "Show {0} in Library" else "Hide {0} from Library", title),
                        tint = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (editing && tileMode && (onMovePrev != null || onMoveNext != null)) {
            Row(
                Modifier.align(Alignment.TopStart).padding(8.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onMovePrev != null) {
                    IconButton(onClick = onMovePrev, enabled = canMovePrev, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Move earlier", Modifier.size(18.dp))
                    }
                }
                if (onMoveNext != null) {
                    IconButton(onClick = onMoveNext, enabled = canMoveNext, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Move later", Modifier.size(18.dp))
                    }
                }
            }
        }
        androidx.compose.material3.DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(20.dp)) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(label) },
                leadingIcon = { Icon(if (hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null) },
                onClick = { menu = false; LibraryPlaylistPrefs.toggleHidden(pin) },
            )
        }
    }
}

/** Spotify's green, for the tag on playlists brought over from it. */
private val SpotifyGreen = androidx.compose.ui.graphics.Color(0xFF1DB954)

/** A small tag naming where a playlist comes from: "Spotify" in Spotify's green. */
@Composable
internal fun SourceTag(name: String, modifier: Modifier = Modifier) {
    Text(
        name,
        style = MaterialTheme.typography.labelMedium,
        color = SpotifyGreen,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SpotifyGreen.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
internal fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    FloatingDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("Name") }) },
        confirmButton = { SheetButton("Save", onClick = { onConfirm(name) }) },
        dismissButton = { SheetButton("Cancel", onClick = onDismiss, closes = true) },
    )
}

/**
 * Names a new playlist. Signed in, it can go on YouTube Music too (on unless
 * turned off), with a choice of who can see it there; [onCreate] gets that
 * privacy, or null for a playlist on this phone only.
 */
@Composable
internal fun NewPlaylistDialog(signedIn: Boolean, onDismiss: () -> Unit, onCreate: (String, PlaylistPrivacy?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var online by remember { mutableStateOf(true) }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    FloatingDialog(
        onDismissRequest = onDismiss,
        title = { Text("New playlist") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("Name") })
                if (signedIn) AccountCopyOptions(online, { online = it }, privacy, { privacy = it }, Modifier.padding(top = 12.dp))
            }
        },
        confirmButton = { SheetButton("Save", onClick = { onCreate(name, privacy.takeIf { signedIn && online }) }) },
        dismissButton = { SheetButton("Cancel", onClick = onDismiss, closes = true) },
    )
}

/** Puts a playlist that so far lives only on this phone on YouTube Music too, with who can see it there. */
@Composable
private fun SaveToAccountDialog(name: String, onDismiss: () -> Unit, onSave: (PlaylistPrivacy) -> Unit) {
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    FloatingDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save to YouTube Music") },
        text = {
            Column {
                Text(com.opentune.i18n.Tr.f("Makes a copy of {0} on YouTube Music, songs and all. Changes you make here go there too.", name))
                com.opentune.ui.components.PillSegmented(PlaylistPrivacy.entries, privacy, { it.label }, { privacy = it }, Modifier.padding(top = 16.dp))
                Text(privacy.meaning, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { SheetButton("Save", onClick = { onSave(privacy) }) },
        dismissButton = { SheetButton("Cancel", onClick = onDismiss, closes = true) },
    )
}

/**
 * An album or playlist downloaded as a whole: its downloaded songs in the
 * list's order, playable offline, with any still on their way.
 */
@Composable
fun DownloadedListScreen(id: String, contentPadding: PaddingValues, actions: SongActions, onBack: () -> Unit) {
    val context = LocalContext.current
    val lists by com.opentune.data.download.DownloadedLists.lists.collectAsState()
    val entries by Downloads.entries.collectAsState()
    val saved = lists.firstOrNull { it.id == id }
    val inList = remember(saved, entries) { saved?.songIds.orEmpty().mapNotNull { entries[it] } }
    val ready = remember(inList) { inList.filter { it.state == DownloadState.DONE }.map { it.song.toSong() } }
    var query by androidx.compose.runtime.saveable.rememberSaveable(id) { mutableStateOf("") }
    var confirmRemove by remember { mutableStateOf(false) }
    if (confirmRemove && saved != null) com.opentune.ui.components.FloatingDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text("Remove this download?") },
        text = { Text(com.opentune.i18n.Tr.f("Deletes the downloaded songs of {0} from this phone and takes it out of your library's downloads.", saved.title)) },
        confirmButton = { com.opentune.ui.components.SheetButton("Remove", tone = com.opentune.ui.components.SheetTone.Danger, onClick = {
            Downloads.removeAll(context, inList.map { it.song.toSong() })
            com.opentune.data.download.DownloadedLists.remove(saved.id)
            confirmRemove = false
            onBack()
        }) },
        dismissButton = { com.opentune.ui.components.SheetButton("Keep", onClick = { confirmRemove = false }, closes = true) },
    )
    // The page's background as Settings ask for it, from the downloaded list's cover.
    com.opentune.ui.browse.ListPageTint(coverUrl = saved?.thumbnailUrl) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    com.opentune.ui.browse.ListPageWash()
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item { PageHeader(saved?.title ?: "Downloaded", onBack = onBack) }
        if (saved == null || inList.isEmpty()) {
            item { MessageState(Icons.Rounded.Download, "Nothing downloaded here", Modifier.padding(top = 32.dp), message = "Its songs were removed from Downloads.") }
            return@LazyColumn
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(saved.thumbnailUrl, Modifier.size(96.dp), RoundedCornerShape(16.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    if (saved.subtitle.isNotBlank()) Text(saved.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    Text(com.opentune.i18n.Tr.f("{0} of {1} songs downloaded", ready.size, saved.songIds.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { confirmRemove = true }, contentPadding = PaddingValues(0.dp)) { Text("Remove download") }
                }
            }
        }
        item {
            PlayButtons(
                onPlay = { actions.playAll(ready, 0, false, saved.title) },
                onShuffle = { actions.playAll(ready, 0, true, saved.title) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        item { com.opentune.ui.browse.ListSearchField(query, { query = it }, { query = "" }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
        items(inList.filter { it.song.title.contains(query.trim(), true) || it.song.artist.contains(query.trim(), true) }, key = { it.song.videoId }) { e ->
            val song = e.song.toSong()
            SongListItem(
                song = when (e.state) {
                    DownloadState.FAILED -> song.copy(durationText = "Failed · tap to retry")
                    DownloadState.QUEUED -> song.copy(durationText = if (com.opentune.data.download.Downloads.waitingForWifi(context)) "Waiting for Wi-Fi" else "Waiting")
                    DownloadState.DOWNLOADING -> song.copy(durationText = com.opentune.i18n.Tr.f("Downloading {0}%", (e.progress * 100).toInt()))
                    else -> song
                },
                onClick = {
                    when (e.state) {
                        DownloadState.DONE -> actions.playAll(ready, ready.indexOfFirst { it.videoId == song.videoId }.coerceAtLeast(0), false, saved.title)
                        DownloadState.FAILED -> Downloads.retry(context, song.videoId)
                        else -> Unit
                    }
                },
                modifier = Modifier.animateItem(),
                isCurrent = song.videoId == actions.currentVideoId,
                isPlaying = actions.isPlaying,
                onPlayNext = { actions.playNext(song) },
                onAddToQueue = { actions.addToQueue(song) },
            )
        }
    }
    }
    }
}

/** Songs saved for offline listening, newest first, including ones still on their way; and the playlists downloaded whole. */
@Composable
fun DownloadsScreen(contentPadding: PaddingValues, actions: SongActions, onBack: () -> Unit, onOpenList: (String) -> Unit = {}) {
    val context = LocalContext.current
    val entries by Downloads.entries.collectAsState()
    val downloadedLists by com.opentune.data.download.DownloadedLists.lists.collectAsState()
    val list = remember(entries) { entries.values.sortedByDescending { it.addedAt } }
    val ready = remember(list) { list.filter { it.state == DownloadState.DONE }.map { it.song.toSong() } }
    // Downloaded lists with something of theirs still downloaded, and how much.
    val lists = remember(downloadedLists, entries) {
        downloadedLists.mapNotNull { l ->
            val have = l.songIds.count { entries[it]?.state == DownloadState.DONE }
            if (l.songIds.any { it in entries }) l to have else null
        }
    }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(DownloadsTab.SONGS) }
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item { PageHeader(com.opentune.ui.theme.tr("Downloads"), onBack = onBack) }
        if (list.isEmpty()) {
            item {
                MessageState(Icons.Rounded.Download, "No downloads yet", Modifier.padding(top = 32.dp), message = "Pick Download from any song's menu to keep it for offline listening.")
            }
            return@LazyColumn
        }
        item {
            com.opentune.ui.components.PillSegmented(DownloadsTab.entries, tab, { it.label(list.size, lists.size) }, { tab = it },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        }
        if (tab == DownloadsTab.PLAYLISTS) {
            if (lists.isEmpty()) item {
                MessageState(Icons.AutoMirrored.Rounded.QueueMusic, "No playlists downloaded", Modifier.padding(top = 32.dp),
                    message = "Use Download on a playlist or album page to keep the whole list offline.")
            }
            items(lists, key = { "list:${it.first.id}" }) { (l, have) ->
                PlaylistRow(l.thumbnailUrl, l.title, com.opentune.i18n.Tr.f("{0} of {1} downloaded · plays offline", have, l.songIds.size), { onOpenList(l.id) }, Modifier.animateItem())
            }
            return@LazyColumn
        }
        item {
            PlayButtons(
                onPlay = { actions.playAll(ready, 0, false, "Downloads") },
                onShuffle = { actions.playAll(ready, 0, true, "Downloads") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        items(list, key = { it.song.videoId }) { e ->
            val song = e.song.toSong()
            SongListItem(
                song = if (e.state == DownloadState.FAILED) song.copy(durationText = "Failed · tap to retry") else song,
                onClick = {
                    when (e.state) {
                        DownloadState.DONE -> actions.playAll(ready, ready.indexOfFirst { it.videoId == song.videoId }.coerceAtLeast(0), false, "Downloads")
                        DownloadState.FAILED -> Downloads.retry(context, song.videoId)
                        else -> Unit
                    }
                },
                modifier = Modifier.animateItem(),
                isCurrent = song.videoId == actions.currentVideoId,
                isPlaying = actions.isPlaying,
                onPlayNext = { actions.playNext(song) },
                onAddToQueue = { actions.addToQueue(song) },
            )
        }
    }
}

private enum class DownloadsTab {
    SONGS, PLAYLISTS;
    fun label(songs: Int, lists: Int) = when (this) {
        SONGS -> com.opentune.i18n.Tr.f("Songs · {0}", songs)
        PLAYLISTS -> com.opentune.i18n.Tr.f("Playlists · {0}", lists)
    }
}

/**
 * The playlist pages' top bar: transparent over a page's hero, then solid —
 * status bar included — once [solid] says the hero has scrolled away. One
 * small box fading between two colours, so it costs nothing per frame.
 */
@Composable
fun TopNavBar(
    title: String,
    solid: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    // Once the hero has scrolled away the bar frosts in: the songs under it blur and take the
    // page's colour, and the frost thins out over a short tail below the bar rather than
    // ending at a hard line. Where blur is off, a near-solid wash of the page colour instead.
    val frost by androidx.compose.animation.core.animateFloatAsState(if (solid) 1f else 0f, androidx.compose.animation.core.tween(240), label = "topNavFrost")
    val haze = com.opentune.ui.components.LocalHazeState.current
    val page = MaterialTheme.colorScheme.background
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    var tall by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val below = LocalNavFrostBelow.current
    Box(modifier.fillMaxWidth()) {
    if (frost > 0f) {
        Box(
            Modifier
                .matchParentSize()
                .layout { measurable, constraints ->
                    // Drawn taller than the bar by the tail, and by whatever sits under it as part
                    // of it (a list's search field); the bar's own size is unchanged.
                    val h = constraints.maxHeight + below.roundToPx() + NAV_FROST_TAIL.roundToPx()
                    val p = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                    layout(constraints.maxWidth, constraints.maxHeight) { p.place(0, 0) }
                }
                .onSizeChanged { tall = it.height }
                .then(
                    if (haze == null) {
                        Modifier.graphicsLayer { alpha = frost }.drawBehind {
                            drawRect(Brush.verticalGradient(0f to page.copy(alpha = 0.95f), 0.72f to page.copy(alpha = 0.88f), 1f to page.copy(alpha = 0f)))
                        }
                    } else {
                        Modifier.hazeEffect(haze) {
                            alpha = frost
                            backgroundColor = page
                            tints = listOf(dev.chrisbanes.haze.HazeTint(page.copy(alpha = 0.5f)))
                            blurRadius = 28.dp
                            noiseFactor = 0.03f
                            progressive = dev.chrisbanes.haze.HazeProgressive.verticalGradient(
                                easing = androidx.compose.animation.core.EaseIn,
                                startY = tall - NAV_FROST_TAIL.value * density * 1.6f,
                                startIntensity = 1f,
                                endY = tall.toFloat(),
                                endIntensity = 0f,
                            )
                        }
                    },
                ),
        )
    }
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(48.dp)
                    .then(if (solid) Modifier else Modifier.glass(androidx.compose.foundation.shape.CircleShape))
                    .clickable(onClickLabel = "Back", onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = MaterialTheme.colorScheme.onSurface)
            }
            if (solid) {
                Spacer(Modifier.width(6.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            actions()
        }
    }
    }
}

/** How far a top bar's frost reaches below it, thinning out. */
private val NAV_FROST_TAIL = 22.dp

/**
 * How far below the top bar its frost reaches before its soft tail: the height of what sits
 * under the bar as part of it, a list's search field. One frost for both, so the field doesn't
 * sit on a band of its own colour with a hard line where the bar's frost ends.
 */
internal val LocalNavFrostBelow = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** Songs liked in the app (and on YouTube Music, when signed in). */
@Composable
fun LikedScreen(contentPadding: PaddingValues, actions: SongActions, onBack: () -> Unit) {
    val liked by LibraryStore.liked.collectAsState()
    val storeReady by LibraryStore.ready.collectAsState()
    val likedSync by LikedSync.status.collectAsState()
    val signedIn by AccountStore.signedIn.collectAsState()
    LaunchedEffect(signedIn) { if (signedIn) LikedSync.sync() }
    val songs = remember(liked) { liked.map { it.toSong() } }
    // The library's whole length, from the same durations the rows show.
    val totalSeconds = remember(songs) {
        songs.sumOf { song ->
            val parts = song.durationText?.split(':')?.mapNotNull { it.trim().toLongOrNull() } ?: return@sumOf 0L
            when (parts.size) {
                1 -> parts[0]
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3_600 + parts[1] * 60 + parts[2]
                else -> 0L
            }
        }
    }
    // The library is revealed a page at a time: with a thousand songs, laying
    // out every row up front is what makes the page stutter. A loader at the
    // end of what's shown brings in the next page, then moves down with it.
    // Not keyed on the library: a sync landing mid-scroll re-emits it, and
    // resetting the count there would collapse the list back to one page.
    var shownCount by remember { androidx.compose.runtime.mutableIntStateOf(PAGE_SIZE) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // The top bar turns solid once the hero's title zone has scrolled under it:
    // a derived flag, so it costs a recomposition only when it flips.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val heroHeightPx = with(density) { (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * HERO_FRACTION).dp.toPx() }
    val barHeightPx = with(density) { 56.dp.toPx() }
    // Keyed on the sizes, so turning the phone works the threshold out again.
    val barSolid by remember(heroHeightPx, barHeightPx) {
        androidx.compose.runtime.derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > heroHeightPx - barHeightPx
        }
    }
    val selection = com.opentune.ui.components.rememberSongSelection()
    val context = LocalContext.current
    // Looking through the library, its order, and the page's own menu, as the
    // playlist pages have them.
    val search = remember { com.opentune.ui.browse.PlaylistSearch() }
    val searching = search.open
    val query = search.query
    var order by remember { mutableStateOf(com.opentune.ui.browse.ListOrder.DEFAULT) }
    var sortOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    LaunchedEffect(searching, query) {
        if (searching) listState.scrollToItem(0)
    }
    val shown = remember(songs, query, order) {
        val q = query.trim()
        val found = if (q.isEmpty()) songs else songs.filter { it.title.contains(q, true) || it.artist.contains(q, true) }
        when (order) {
            com.opentune.ui.browse.ListOrder.DEFAULT -> found
            com.opentune.ui.browse.ListOrder.A_TO_Z -> found.sortedBy { it.title.lowercase() }
            com.opentune.ui.browse.ListOrder.Z_TO_A -> found.sortedByDescending { it.title.lowercase() }
        }
    }
    val selectionRows = remember(shown) { shown.map { it.videoId to it } }
    if (moreOpen) LikedMoreSheet(songs, actions) { moreOpen = false }
    // The page's background as Settings ask for it: from the newest liked song's cover, or Liked Music's own purple.
    // Coloured from the heart cover's own purple, as the cover is.
    com.opentune.ui.browse.ListPageTint(coverUrl = null, seed = LIKED_SEED) {
    androidx.compose.runtime.CompositionLocalProvider(com.opentune.ui.components.LocalSongSelection provides selection) {
        com.opentune.ui.components.GlassPage(Modifier.fillMaxSize().dismissPlaylistSearch(search), overlay = {
            com.opentune.ui.browse.PlaylistSearchHeader(search) {
                val returning = com.opentune.ui.browse.rememberSearchReturn(search, listState) { i, o -> i > 0 || o > heroHeightPx - barHeightPx }
                val topSolid = searching || barSolid || returning
                TopNavBar("Liked Music", topSolid, onBack) {
                    Row(Modifier.height(48.dp).then(if (topSolid) Modifier else Modifier.glass(androidx.compose.foundation.shape.CircleShape)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (searching) search.close() else search.open = true }) {
                            Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Search this list")
                        }
                        Box {
                            IconButton(onClick = { sortOpen = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
                            androidx.compose.material3.DropdownMenu(sortOpen, { sortOpen = false }) {
                                com.opentune.ui.browse.ListOrder.entries.forEach { value ->
                                    androidx.compose.material3.DropdownMenuItem(text = { Text(value.label) }, onClick = { order = value; sortOpen = false })
                                }
                            }
                        }
                        IconButton(onClick = { moreOpen = true }) { Icon(Icons.Rounded.MoreHoriz, "More") }
                    }
                }
            }
            com.opentune.ui.components.SongSelectionBar(
                selection,
                rows = selectionRows,
                onAddToQueue = { picked -> picked.forEach(actions.addToQueue) },
                modifier = Modifier.align(Alignment.TopCenter),
                onRemove = { keys ->
                    val gone = songs.filter { it.videoId in keys }
                    gone.forEach { LibraryStore.setLiked(it, false) }
                    com.opentune.data.Pills.done(com.opentune.i18n.Tr.f("Removed {0} from Liked", gone.size), context)
                },
                removeLabel = "Unlike",
            )
        }) {
            // The cover's blur and fade behind the songs, when Settings ask for the cover-coloured page.
            com.opentune.ui.browse.ListPageWash()
            // The hero runs to the very top of the screen, so the list keeps only the
            // bottom inset (room for the dock); the hero carries its own top shade.
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                modifier = Modifier.fillMaxSize().playlistSearchResults(search),
            ) {
                if (!storeReady) {
                    item { LikedSkeleton() }
                    items(8) { com.opentune.ui.components.SongRowPlaceholder() }
                    return@LazyColumn
                }
                if (!searching) item(key = "liked-hero") {
                    LikedHero(
                        songs.firstOrNull(), songs.size, totalSeconds,
                        onPlay = { actions.playAll(shown, 0, false, "Liked Music") },
                        onShuffle = { actions.playAll(shown, 0, true, "Liked Music") },
                        onSmartShuffle = { actions.smartShuffle(shown, "Liked Music") },
                    )
                }
                if (!searching) item(key = "liked-sync") { LikedSyncPill(likedSync) }
                if (songs.isEmpty()) {
                    item {
                        MessageState(Icons.Rounded.Favorite, "No liked songs", Modifier.padding(top = 32.dp), message = "Tap the heart in the player, or Like in a song's menu.")
                    }
                    return@LazyColumn
                }
                if (shown.isEmpty()) item { Text(com.opentune.ui.theme.tr("No matching songs"), Modifier.padding(24.dp)) }
                itemsIndexed(shown.take(shownCount), key = { _, s -> s.videoId }) { i, song ->
                    SongListItem(
                        song = song,
                        onClick = { actions.playAll(shown, i, false, "Liked Music") },
                        modifier = Modifier.animateItem(),
                        isCurrent = song.videoId == actions.currentVideoId,
                        isPlaying = actions.isPlaying,
                        onPlayNext = { actions.playNext(song) },
                        onAddToQueue = { actions.addToQueue(song) },
                    )
                }
                if (shownCount < shown.size) {
                    item(key = "liked-more") {
                        // Reached the end of what's shown: the app's loader turns
                        // for a beat, the next page lands, and the loader moves
                        // down with the end (or is gone, on the last page).
                        LaunchedEffect(shownCount) {
                            kotlinx.coroutines.delay(700)
                            shownCount = minOf(shownCount + PAGE_SIZE, shown.size)
                        }
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.CircularProgressIndicator()
                        }
                    }
                }
            }
        }
    }
    }
}

/**
 * The Liked page's own menu, as a playlist page's menu: the cover and the
 * name, then what can be done with the whole library.
 */
@Composable
private fun LikedMoreSheet(
    songs: List<Song>,
    actions: SongActions,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    com.opentune.ui.components.FloatingCard(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(0.dp),
        startExpanded = true,
        header = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                com.opentune.ui.components.LikedPlaylistCover(Modifier.size(56.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Liked Music", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(com.opentune.ui.share.ListShare.countLine(songs.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        },
    ) {
        val card = com.opentune.ui.components.LocalFloatingCard.current
        val close: () -> Unit = { card?.close() ?: onDismiss() }
        Column {
            com.opentune.ui.components.MenuRow(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next") {
                close()
                songs.asReversed().forEach(actions.playNext)
            }
            com.opentune.ui.components.MenuRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue") {
                close()
                songs.forEach(actions.addToQueue)
            }
            com.opentune.ui.components.MenuRow(Icons.Rounded.Download, "Download all") {
                close()
                songs.forEach { com.opentune.data.download.Downloads.enqueue(context, it) }
                com.opentune.data.Pills.done(com.opentune.i18n.Tr.f("Downloading {0} songs", songs.size), context)
            }
            com.opentune.ui.components.MenuRow(Icons.Rounded.Share, "Share") {
                close()
                com.opentune.ui.share.ListShare.shareLocal(context, "Liked Music", songs)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * The Liked page while the stored library is still being read: the hero's
 * shape as a skeleton - the cover across the whole top, fading at its foot,
 * with the title, the counts and the two buttons as bars over the fade.
 */
@Composable
private fun LikedSkeleton() {
    com.opentune.ui.browse.ListHero(cover = { m -> com.opentune.ui.components.Placeholder(m, androidx.compose.ui.graphics.RectangleShape) }) {
        run {
            com.opentune.ui.components.Placeholder(Modifier.width(200.dp).height(26.dp))
            com.opentune.ui.components.Placeholder(Modifier.padding(top = 10.dp).width(140.dp).height(16.dp))
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                com.opentune.ui.components.Placeholder(Modifier.weight(1f).height(52.dp), androidx.compose.foundation.shape.RoundedCornerShape(26.dp))
                com.opentune.ui.components.Placeholder(Modifier.weight(1f).height(52.dp), androidx.compose.foundation.shape.RoundedCornerShape(26.dp))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** How many liked songs the page lays out at a time; see LikedScreen. */
private const val PAGE_SIZE = 50

/** How much of the screen's height the Liked hero takes. */
private const val HERO_FRACTION = 0.68f

/**
 * The Liked page's hero: Liked Music's own cover (the thumb on its purple-pink
 * gradient), full-bleed or framed as Settings ask, with the title and the
 * library's size and the play buttons.
 */
@Composable
private fun LikedHero(
    latest: Song?, count: Int, totalSeconds: Long,
    onPlay: () -> Unit, onShuffle: () -> Unit, onSmartShuffle: () -> Unit,
) {
    // Liked Music's own heart cover, as on YouTube Music, not the newest song's art.
    com.opentune.ui.browse.ListHero(
        cover = { m -> com.opentune.ui.components.LikedPlaylistCover(m, androidx.compose.ui.graphics.RectangleShape) },
        footPadding = 18.dp,
    ) {
        run {
            Text(
                "Liked Music",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (count > 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    com.opentune.i18n.Tr.f("{0} songs", count) + "  \u2022  " + formatTotalDuration(totalSeconds),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))
                PlayButtons(
                    onPlay = onPlay,
                    onShuffle = onShuffle,
                    onSmartShuffle = onSmartShuffle,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** A library's whole length the way playlist pages show it: "3d 4h 12m", "4h 12m", "12m". */
private fun formatTotalDuration(totalSeconds: Long): String {
    val days = totalSeconds / 86_400
    val hours = totalSeconds % 86_400 / 3_600
    val minutes = totalSeconds % 3_600 / 60
    return when {
        days > 0 -> "${days}d ${hours}h ${minutes}m"
        hours > 0 -> "${hours}h ${minutes}m"
        else -> "${minutes}m"
    }
}

/**
 * A playlist's hero, in the Liked page's shape: the cover across the whole
 * top, the name and counts over its fade, then every action the page has —
 * the play row, the tools and the status line — inside it.
 */
@Composable
private fun PlaylistHero(
    name: String,
    source: String,
    meta: String,
    coverUrl: String?,
    songs: List<Song>,
    buttons: @Composable () -> Unit,
    tools: @Composable (Modifier) -> Unit,
    status: (@Composable () -> Unit)?,
) {
    com.opentune.ui.browse.ListHero(
        cover = { m ->
            PlaylistCoverSurface(
                coverUrl = coverUrl,
                name = name,
                songCovers = songs.map { it.thumbnailUrl },
                modifier = m,
                shape = androidx.compose.ui.graphics.RectangleShape,
                artPx = com.opentune.data.model.PLAYER_ART_PX,
                named = false,
            )
        },
    ) {
        run {
            Text(name, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (source.isNotBlank()) Text(source, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            Text(meta, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(20.dp))
            buttons()
            tools(Modifier.fillMaxWidth().padding(top = 12.dp))
            if (status != null) {
                Spacer(Modifier.height(10.dp))
                status()
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * A playlist made in the app: play, rename, delete, remove songs. Signed in,
 * it can also be saved to YouTube Music, after which it's kept in step there
 * and has a privacy and a link to share.
 */
@Composable
fun LocalPlaylistScreen(id: String, contentPadding: PaddingValues, actions: SongActions, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playlists by LibraryStore.playlists.collectAsState()
    val signedIn by AccountStore.signedIn.collectAsState()
    val pending by PlaylistSync.pending.collectAsState()
    val playlist = playlists.firstOrNull { it.id == id }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var swipifying by remember { mutableStateOf(false) }
    var customizingCover by remember { mutableStateOf(false) }
    var savingOnline by remember { mutableStateOf(false) }
    var choosingPrivacy by remember { mutableStateOf(false) }
    var privateShare by remember { mutableStateOf(false) }
    var lockOptions by remember(id) { mutableStateOf(false) }
    if (playlist?.locked == true) {
        LockedPlaylistScreen(playlist, onBack)
        return
    }
    if (adding && playlist != null && playlist.spotifyId == null) AddSongsSheet(id, onDismiss = { adding = false })
    if (swipifying && playlist != null && playlist.spotifyId == null) SwipifySheet(id, actions, onDismiss = { swipifying = false })
    if (customizingCover && playlist != null && playlist.spotifyId == null) PlaylistCoverPickerSheet(playlist, onDismiss = { customizingCover = false })
    // Changes made on YouTube Music since, once this page's own have gone.
    val remoteId = playlist?.remoteId
    val restricted = playlist?.restrictsPlayback == true
    LaunchedEffect(id, signedIn, remoteId, restricted) {
        if (signedIn && remoteId != null && !restricted) PlaylistSync.refresh(id)
    }
    if (playlist == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    // Tagged with the playlist, so smart shuffle can offer to keep a song it mixed in.
    val songs = remember(playlist) { playlist.songs.map { it.toSong().copy(playbackSourceId = playlist.id) } }
    var protect by remember(id) { mutableStateOf(false) }
    if (lockOptions) PlaylistLockOptions(playlist, onProtect = { protect = true }, onDismiss = { lockOptions = false })
    if (protect) PlaylistPasswordDialog(playlist, setup = true, onDismiss = { protect = false })
    val search = remember(id) { com.opentune.ui.browse.PlaylistSearch() }
    val query = search.query
    val searching = search.open
    var order by remember(id) { mutableStateOf(com.opentune.ui.browse.ListOrder.DEFAULT) }
    var sortOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(searching, query) {
        if (searching) listState.scrollToItem(0)
    }
    val matching = remember(songs, query, order) {
        val found = songs.indices.filter { songs[it].title.contains(query.trim(), true) || songs[it].artist.contains(query.trim(), true) }
        when (order) {
            com.opentune.ui.browse.ListOrder.DEFAULT -> found
            com.opentune.ui.browse.ListOrder.A_TO_Z -> found.sortedBy { songs[it].title.lowercase() }
            com.opentune.ui.browse.ListOrder.Z_TO_A -> found.sortedByDescending { songs[it].title.lowercase() }
        }
    }
    val shown = matching.map(songs::get)
    val online = signedIn && playlist.synced
    if (renaming) NameDialog("Rename playlist", playlist.name, onDismiss = { renaming = false }) { LibraryStore.renamePlaylist(id, it); renaming = false }
    if (deleting) {
        // Signed out, the copy on YouTube Music can't be reached, so it's left as it is.
        val linked = signedIn && remoteId != null
        var everywhere by remember { mutableStateOf(false) }
        FloatingDialog(
            onDismissRequest = { deleting = false },
            title = { Text(com.opentune.i18n.Tr.f("Delete \"{0}\"?", playlist.name)) },
            text = {
                Column {
                    Text("The songs stay where they are; only this list goes.")
                    if (linked) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 12.dp).clip(MaterialTheme.shapes.medium).clickable { everywhere = !everywhere }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Also delete it on YouTube Music", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            com.opentune.ui.components.AppSwitch(everywhere, { everywhere = it })
                        }
                    }
                }
            },
            confirmButton = { SheetButton("Delete", tone = SheetTone.Danger, onClick = { deleting = false; LibraryStore.deletePlaylist(id, alsoOnAccount = linked && everywhere) }) },
            dismissButton = { SheetButton("Cancel", onClick = { deleting = false }, closes = true) },
        )
    }
    if (savingOnline) SaveToAccountDialog(playlist.name, onDismiss = { savingOnline = false }) { privacy ->
        savingOnline = false
        LibraryStore.saveToAccount(id, privacy)
    }
    if (choosingPrivacy) PrivacySheet(playlist.privacy, { LibraryStore.setPlaylistPrivacy(id, it) }, onDismiss = { choosingPrivacy = false })
    if (privateShare && remoteId != null) PrivateShareDialog(
        onMakePublic = {
            privateShare = false
            LibraryStore.setPlaylistPrivacy(id, PlaylistPrivacy.PUBLIC)
            com.opentune.ui.share.ListShare.sharePlaylist(context, playlist.name, remoteId, com.opentune.ui.share.ListShare.coversFor(null, songs), com.opentune.ui.share.ListShare.countLine(songs.size))
        },
        onShareAnyway = {
            privateShare = false
            com.opentune.ui.share.ListShare.sharePlaylist(context, playlist.name, remoteId, com.opentune.ui.share.ListShare.coversFor(null, songs), com.opentune.ui.share.ListShare.countLine(songs.size))
        },
        onDismiss = { privateShare = false },
    )
    // From Spotify, its Spotify link; on YouTube Music, that link; otherwise (or signed out, or not made there yet) the songs themselves.
    val share: () -> Unit = {
        val spotifyId = playlist.spotifyId
        when {
            spotifyId != null -> com.opentune.ui.share.ListShare.shareSpotify(context, playlist.name, spotifyId,
                com.opentune.ui.share.ListShare.coversFor(playlist.coverUrl, songs), com.opentune.ui.share.ListShare.countLine(songs.size))
            !signedIn || remoteId == null -> com.opentune.ui.share.ListShare.shareLocal(context, playlist.name, songs)
            playlist.privacy?.linkWorks == true -> com.opentune.ui.share.ListShare.sharePlaylist(context, playlist.name, remoteId, com.opentune.ui.share.ListShare.coversFor(null, songs), com.opentune.ui.share.ListShare.countLine(songs.size))
            else -> privateShare = true
        }
    }
    val tools: @Composable (Modifier) -> Unit = { modifier ->
        ListTools(
            songs,
            onAddSongs = if (playlist.spotifyId == null) ({ adding = true }) else null,
            onShare = null,
            modifier = modifier,
            showDownload = false,
            privacy = playlist.privacy,
            onPrivacy = null,
            onSwipify = if (playlist.spotifyId == null) ({ swipifying = true }) else null,
        )
    }
    if (moreOpen) LocalListMoreSheet(playlist, songs, actions,
        onRefresh = {
            // Reading the cookie starts the WebView engine: off the main thread.
            if (playlist.spotifyId != null) scope.launch(kotlinx.coroutines.Dispatchers.IO) { com.opentune.ui.spotify.SpotifyConnection.checkPlaylists() }
            else if (signedIn && remoteId != null) PlaylistSync.refresh(id)
        },
        onAddSongs = { adding = true }, onSwipify = { swipifying = true }, onCustomizeCover = { customizingCover = true },
        onShareWebLink = {
            scope.launch {
                com.opentune.data.Pills.info("Creating shareable link…")
                runCatching { com.opentune.data.library.SharedPlaylists.publish(playlist) }
                    .onSuccess { pub ->
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_SUBJECT, playlist.name)
                            putExtra(android.content.Intent.EXTRA_TEXT, "${playlist.name} — listen in Blynx Music:\n${pub.url}")
                        }
                        context.startActivity(android.content.Intent.createChooser(send, "Share playlist link"))
                    }
                    .onFailure {
                        com.opentune.data.Pills.error(it.message ?: "Couldn't create share link")
                    }
            }
        },
        onRename = { renaming = true }, onDelete = { deleting = true },
        onShare = share, onPrivacy = if (online) ({ choosingPrivacy = true }) else null,
        onLock = { moreOpen = false; lockOptions = true }, onDismiss = { moreOpen = false })
    // Where the playlist stands with YouTube Music, under its cover.
    val status: (@Composable () -> Unit)? = when {
        // A copy of a Spotify playlist: it follows Spotify, not YouTube Music.
        playlist.spotifyId != null -> ({
            Row(verticalAlignment = Alignment.CenterVertically) {
                SourceTag("Spotify", Modifier.padding(end = 8.dp))
                Text(
                    "Kept in step with your Spotify library",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        })
        !signedIn -> null
        !playlist.synced -> ({
            TextButton(onClick = { savingOnline = true }) {
                Icon(Icons.Rounded.CloudUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save to YouTube Music")
            }
        })
        else -> ({
            val waiting = pending.count { it.playlist == id }
            Text(
                when {
                    pending.any { it.playlist == id && it.kind == com.opentune.data.library.PlaylistEdit.Kind.CREATE } -> "Saving to YouTube Music…"
                    waiting > 0 -> com.opentune.i18n.Tr.f("On YouTube Music · {0} to send", if (waiting == 1) "1 change" else "$waiting changes")
                    else -> "On YouTube Music"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        })
    }
    // Songs picked together (long press, then Select): the bar over the top acts on them.
    val selection = com.opentune.ui.components.rememberSongSelection()
    // The page's background as Settings ask for it, from the playlist's cover or its first song's.
    com.opentune.ui.browse.ListPageTint(coverUrl = playlist.coverUrl?.takeUnless { it.startsWith("gradient:") } ?: playlist.songs.firstOrNull()?.thumbnailUrl) {
    androidx.compose.runtime.CompositionLocalProvider(com.opentune.ui.components.LocalSongSelection provides selection) {
        com.opentune.ui.components.GlassPage(Modifier.fillMaxSize().dismissPlaylistSearch(search), overlay = {
            com.opentune.ui.browse.PlaylistSearchHeader(search) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val heroPx = with(density) { (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * HERO_FRACTION).dp.roundToPx() }
                val pastHero by remember(listState, heroPx) {
                    androidx.compose.runtime.derivedStateOf {
                        listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > heroPx - with(density) { 56.dp.roundToPx() }
                    }
                }
                val returning = com.opentune.ui.browse.rememberSearchReturn(search, listState) { i, o -> i > 0 || o > heroPx - with(density) { 56.dp.roundToPx() } }
                val barSolid = searching || pastHero || returning
                TopNavBar(playlist.name, barSolid, onBack) {
                    Row(Modifier.height(48.dp).then(if (barSolid) Modifier else Modifier.glass(androidx.compose.foundation.shape.CircleShape)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (searching) search.close() else search.open = true }) {
                            Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Search this list")
                        }
                        Box {
                            IconButton(onClick = { sortOpen = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
                            androidx.compose.material3.DropdownMenu(sortOpen, { sortOpen = false }) {
                                com.opentune.ui.browse.ListOrder.entries.forEach { value ->
                                    androidx.compose.material3.DropdownMenuItem(text = { Text(value.label) }, onClick = { order = value; sortOpen = false })
                                }
                            }
                        }
                        IconButton(onClick = { moreOpen = true }) { Icon(Icons.Rounded.MoreHoriz, "More") }
                    }
                }
            }
            val selectKeys = remember(songs) { songKeys(songs) }
            com.opentune.ui.components.SongSelectionBar(
                selection,
                rows = shown.indices.map { i -> selectKeys[matching[i]] to shown[i] },
                onAddToQueue = { picked -> picked.forEach(actions.addToQueue) },
                modifier = Modifier.align(Alignment.TopCenter),
                // Out of this playlist, from the bottom up so each place still points at its song.
                onRemove = if (playlist.spotifyId == null) ({ keys ->
                    val at = songs.indices.filter { selectKeys[it] in keys }.sortedDescending()
                    at.forEach { LibraryStore.removeFromPlaylist(id, it) }
                    com.opentune.data.Pills.done(com.opentune.i18n.Tr.f("Removed {0} from {1}", at.size, playlist.name), context)
                }) else null,
                removeLabel = "Remove",
            )
        }) {
            // The cover's blur and fade behind the songs, when Settings ask for the cover-coloured page.
            com.opentune.ui.browse.ListPageWash()
            var shownCount by remember { androidx.compose.runtime.mutableIntStateOf(PAGE_SIZE) }
            val paged = shown.take(shownCount)
            LazyColumn(state = listState, contentPadding = if (searching) PaddingValues(bottom = 16.dp) else PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                modifier = Modifier.fillMaxSize().playlistSearchResults(search)) {
                if (!searching) item(key = "header") {
                    PlaylistHero(
                        name = playlist.name,
                        source = if (playlist.spotifyId != null) "Spotify" else if (playlist.synced) "YouTube Music" else "On this phone",
                        meta = com.opentune.ui.browse.playlistMeta(songs),
                        coverUrl = playlist.coverUrl,
                        songs = songs,
                        buttons = {
                            com.opentune.ui.browse.ListPlayRow(
                                enabled = shown.isNotEmpty(),
                                saved = false,
                                onPlay = { actions.playAll(shown, 0, false, playlist.name) },
                                onShuffle = { actions.playAll(shown, 0, true, playlist.name) },
                                onSmartShuffle = { actions.smartShuffle(shown, playlist.name) },
                                onSave = if (playlist.spotifyId == null) ({ adding = true }) else null,
                                modifier = Modifier.fillMaxWidth(),
                                actionLabel = "Add songs",
                            )
                        },
                        tools = tools,
                        status = if (playlist.spotifyId == null) status else null,
                    )
                }
                if (songs.isEmpty()) {
                    item {
                        MessageState(Icons.AutoMirrored.Rounded.QueueMusic, "Nothing here yet", Modifier.padding(top = 32.dp), message = if (playlist.spotifyId != null) "Songs added in Spotify appear after the next sync." else "Add songs here, or use Add to playlist in any song's menu.")
                    }
                    return@LazyColumn
                }
                // Keyed by the song (and which copy of it), not its place, so a row taken out pops
                // alone and the rows below slide up rather than every row after it being redrawn.
                if (shown.isEmpty()) item { Text(com.opentune.ui.theme.tr("No matching songs"), Modifier.padding(24.dp)) }
                val keys = songKeys(songs)
                itemsIndexed(paged, key = { i, _ -> keys[matching[i]] }) { i, song ->
                    SongListItem(
                        song = song,
                        onClick = { actions.playAll(shown, i, false, playlist.name) },
                        modifier = Modifier.animateItem(),
                        isCurrent = song.videoId == actions.currentVideoId,
                        isPlaying = actions.isPlaying,
                        onPlayNext = { actions.playNext(song) },
                        onAddToQueue = { actions.addToQueue(song) },
                        onRemoveFromPlaylist = if (playlist.spotifyId == null) ({ removeWithUndo(id, matching[i]) }) else null,
                        // Swipe right to add to the queue, left to take it out of the playlist.
                        onSwipeRemove = if (playlist.spotifyId == null) ({ removeWithUndo(id, matching[i]) }) else null,
                        selectKey = keys[matching[i]],
                    )
                }
                if (shownCount < shown.size) item(key = "playlist-more") {
                    LaunchedEffect(shownCount) {
                        kotlinx.coroutines.delay(700)
                        shownCount += PAGE_SIZE
                    }
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
            }
        }
    }
    }
}

/**
 * A playlist page's own menu, as a YouTube Music playlist's has it: the list's cover and
 * name, then what can be done with it. A Spotify copy follows Spotify, so it can't be
 * added to, renamed or deleted here.
 */
@Composable
private fun LocalListMoreSheet(
    playlist: com.opentune.data.library.LocalPlaylist,
    songs: List<com.opentune.data.model.Song>,
    actions: SongActions,
    onRefresh: () -> Unit,
    onAddSongs: () -> Unit,
    onSwipify: () -> Unit,
    onCustomizeCover: () -> Unit,
    onShareWebLink: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onPrivacy: (() -> Unit)? = null,
    onLock: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val spotify = playlist.spotifyId != null
    val hidden = AppSettings.ui.collectAsState().value.hiddenPlaylists.contains(playlist.id)
    com.opentune.ui.components.FloatingCard(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(0.dp),
        startExpanded = true,
        header = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                PlaylistCoverSurface(playlist.coverUrl, playlist.name, songs.map { it.thumbnailUrl }, Modifier.size(56.dp), shape = MaterialTheme.shapes.small)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(playlist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((if (spotify) "Spotify · " else "") + com.opentune.ui.share.ListShare.countLine(songs.size),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        },
    ) {
        val card = com.opentune.ui.components.LocalFloatingCard.current
        val close: () -> Unit = { card?.close() ?: onDismiss() }
        Column {
            if (!spotify) com.opentune.ui.components.MenuRow(Icons.Rounded.Lock,
                if (playlist.passwordProtected || playlist.playlistOnly) "Playlist lock settings" else "Lock playlist",
            ) { onLock() }
            if (!playlist.restrictsPlayback) {
                com.opentune.ui.components.MenuRow(Icons.Rounded.Refresh, "Refresh") { close(); onRefresh() }
                com.opentune.ui.components.MenuRow(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next") { close(); songs.asReversed().forEach(actions.playNext) }
                com.opentune.ui.components.MenuRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue") { close(); songs.forEach(actions.addToQueue) }
            }
            com.opentune.ui.components.MenuRow(Icons.Rounded.Download, "Download all") {
                close()
                songs.forEach { Downloads.enqueue(context, it) }
                com.opentune.data.Pills.done(com.opentune.i18n.Tr.f("Downloading {0} songs", songs.size), context)
            }
            if (!spotify) {
                com.opentune.ui.components.MenuRow(Icons.Rounded.Swipe, "Clean up / Discover") { close(); onSwipify() }
                com.opentune.ui.components.MenuRow(Icons.Rounded.Add, "Add songs") { close(); onAddSongs() }
                com.opentune.ui.components.MenuRow(Icons.Rounded.Palette, "Customize cover") { close(); onCustomizeCover() }
                com.opentune.ui.components.MenuRow(Icons.Rounded.Edit, "Rename") { close(); onRename() }
            }
            com.opentune.ui.components.MenuRow(Icons.Rounded.Link, "Share link (music.blynx.vip)") { close(); onShareWebLink() }
            com.opentune.ui.components.MenuRow(Icons.Rounded.Share, "Share") { close(); onShare() }
            val privacyTap = onPrivacy
            if (privacyTap != null) {
                com.opentune.ui.components.MenuRow((playlist.privacy ?: com.opentune.data.model.PlaylistPrivacy.PRIVATE).icon, (playlist.privacy ?: com.opentune.data.model.PlaylistPrivacy.PRIVATE).meaning) { close(); privacyTap() }
            }
            com.opentune.ui.components.MenuRow(if (hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (hidden) "Show in Library" else "Hide from Library") { close(); LibraryPlaylistPrefs.toggleHidden(playlist.id) }
            if (!spotify) com.opentune.ui.components.MenuRow(Icons.Rounded.DeleteOutline, "Delete") { close(); onDelete() }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** A key for each of [songs] that stays with the song when others are taken out or put back. */
internal fun songKeys(songs: List<com.opentune.data.model.Song>): List<String> {
    val seen = HashMap<String, Int>()
    return songs.map { s ->
        val copy = seen.merge(s.videoId, 1, Int::plus)!!
        "${s.videoId}#$copy"
    }
}

/** Takes the song at [index] out of playlist [id], with a few seconds to Undo it. */
private fun removeWithUndo(id: String, index: Int) {
    val removed = LibraryStore.removeUndoably(id, index) ?: return
    com.opentune.data.Pills.withAction(com.opentune.i18n.Tr.f("Removed \"{0}\"", removed.song.title), "Undo") { LibraryStore.undoRemove(removed) }
}
