package com.opentune.ui.components

import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import com.opentune.ui.theme.Icon
import androidx.compose.material3.MaterialTheme
import com.opentune.ui.theme.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.opentune.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * What changed, shown once after an update: the notes for each version
 * since the one last opened, newest first. Not shown on a fresh install.
 */
object WhatsNew {
    data class Note(val icon: ImageVector, val title: String, val line: String)

    /** Newest first. Built-in fallback when offline before changelog.md is cached. */
    val NOTES: List<Pair<String, List<Note>>> = listOf(
        "1.2.30" to listOf(
            Note(Icons.Rounded.FastForward, "UI update release", "Frosted glass & elastic nav bar, responsive Library playlist grid with eye toggles and drag edit mode, Home infinite scroll, friendlier Listen Together, and full-width tablet glass."),
        ),
        "1.2.29" to listOf(
            Note(Icons.Rounded.FastForward, "Frosted glass & elastic nav bar", "The active tab pill now uses frosted glass with a stretching caterpillar animation when you tap between tabs."),
            Note(Icons.Rounded.FastForward, "Library playlists grid & edit mode", "Playlists wrap into responsive multi-row grids, use an eye icon to show or hide, and add a pencil edit mode with drag-to-reorder that syncs between Library, Show all, and backups."),
            Note(Icons.Rounded.FastForward, "Home infinite scroll & tablet glass", "Home loads more shelves as you scroll, Listen Together has clearer Host/Join cards with Paste, and tablets now use full width with a live liquid glass nav rail backdrop."),
        ),
        "1.2.28" to listOf(
            Note(Icons.Rounded.FastForward, "Polished Google sign-in", "The sign-in screen now matches your app theme, frames the browser cleanly, and shows a native status banner while confirming on another device or returning to YouTube Music."),
        ),
        "1.2.27" to listOf(
            Note(Icons.Rounded.FastForward, "Fixed Google sign-in getting stuck", "After confirming on another device, the sign-in screen now automatically hands off from Google Account settings back to YouTube Music and closes instead of staying open."),
        ),
        "1.2.26" to listOf(
            Note(Icons.Rounded.FastForward, "Hardened against the >24h lag", "Startup loads kept mixes, artist genres, and followed artists in the background, Home's feed filtering and arranging run off the main thread, and all local mix/daylist/smart-download scans share one background lane so a day-old refresh can't flood the CPU or freeze the UI."),
        ),
        "1.2.25" to listOf(
            Note(Icons.Rounded.FastForward, "Live animated installing progress", "In-app updates now show real-time download, verification, staging, and live PackageInstaller session progress with an animated progress card, plus smoother Android 12+ self-update permission handling."),
        ),
        "1.2.24" to listOf(
            Note(Icons.Rounded.FastForward, "Fixed lag after 24+ hours of use", "Moved 12-hour Home mix refreshes and artist genre lookups off the main thread, replaced per-cover disk checks with an in-memory artwork index, deferred animated cover cache init to a background thread, and stopped cloud sync from re-triggering after remote merges."),
        ),
        "1.2.23" to listOf(
            Note(Icons.Rounded.TabletAndroid, "Polished tablet & foldable layout", "Docked side player scales cleanly on mid-size tablets, Library playlists expand to 3–5 columns, Speed Dial uses a compact 4–5 column grid, and playlist/album hero covers stay sized so tracks remain in view."),
        ),
        "1.2.22" to listOf(
            Note(Icons.Rounded.NewReleases, "Shareable playlist links", "Share any playlist via music.blynx.vip/p/<id> from the app or /backup/. Friends can preview the songs, export M3U/JSON, or import it straight into Blynx Music with one tap."),
            Note(Icons.Rounded.FastForward, "Discover Play from Hook & Moods", "Jump straight to the chorus (~30% in) with Play from hook, and filter Discover suggestions by All, Upbeat, Chill, or Deep cuts."),
            Note(Icons.Rounded.Image, "Custom playlist covers", "Customize self-made playlist covers with gradient presets or any track's artwork, synced automatically with cloud backup."),
            Note(Icons.Rounded.AutoAwesome, "Compact rows, mini-player glow & web upgrades", "Added Compact song rows in Settings › Appearance, enabled mini-player cover tint by default, plus a live /changelog page and M3U/JSON export & reordering on music.blynx.vip/backup/."),
        ),
        "1.2.21" to listOf(
            Note(Icons.Rounded.NewReleases, "Live What's New", "What's New now loads all past updates from a Markdown changelog hosted on music.blynx.vip and styles them natively in the app, so release notes can be updated anytime without releasing a new APK."),
            Note(Icons.Rounded.Download, "Faster automatic updates via music.blynx.vip", "Automatic update checks now check music.blynx.vip more frequently with fresh cache-bypassed requests, live checking status, and music.blynx.vip wording instead of GitHub messages."),
        ),
        "1.2.20" to listOf(
            Note(Icons.Rounded.FastForward, "Instant Discover playback", "In Clean up / Discover, the next song in Discover pre-buffers into the audio cache and each new card starts playing automatically as soon as you swipe to it."),
            Note(Icons.Rounded.NewReleases, "Accurate update notes", "Update downloads and What's New now show each Blynx Music release's own changelog."),
        ),
        "1.2.19" to listOf(
            Note(Icons.Rounded.Swipe, "Clean up / Discover", "Renamed playlist Swipify to Clean up / Discover, fixed Undo so the last swiped song always flies back into the deck, and skipped Discover suggestions that share a title with a song already in your playlist."),
        ),
        "1.2.18" to listOf(
            Note(Icons.Rounded.Swipe, "Swipe deck for playlists", "Added a jelly-spring card deck inside self-made playlists to Clean up existing songs (Keep or Remove) and Discover similar new songs to add, with instant preview and Undo."),
        ),
        "1.2.17" to listOf(
            Note(Icons.Rounded.Download, "Automatic two-way cloud sync", "Likes, playlists, saved lists, listening history and settings merge cleanly across your Android devices and music.blynx.vip/backup/ without overwriting offline edits."),
            Note(Icons.Rounded.FastForward, "Faster app startup", "Library and listening history now load off the main thread when opening the app."),
        ),
        "1.2.15" to listOf(
            Note(Icons.Rounded.NewReleases, "Startup diagnostics", "Export diagnostics now records main-thread pauses and first-frame timing so slow launches can be pinpointed."),
        ),
        "1.2.14" to listOf(
            Note(Icons.Rounded.Mic, "Recognize into playlists", "Name a song playing nearby right from a playlist's Add songs sheet and add it straight in."),
            Note(Icons.Rounded.FastForward, "Smoother launch", "Background checks on opening the app now run one at a time."),
        ),
        "1.2.13" to listOf(
            Note(Icons.Rounded.Lyrics, "Credits, queue & lyrics polish", "View song credits, keep lyrics awake during playback, drag shuffled songs, and improved liked-song sync and rapid skipping."),
        ),
        "0.4.17" to listOf(
            Note(Icons.Rounded.Notifications, "In the status bar", "On Android 16 and newer, the playing song shows as a Live Update: a chip in the status bar counts down the time left, and the lock screen shows a bar in the cover's colour. Turn it off in Settings › Playback."),
            Note(Icons.Rounded.VisibilityOff, "Not interested", "A song's menu can now keep that song, or everything by its artist, out of radio, mixes and Home. Your own playlists, likes and downloads stay as they are. Undo it in Settings › Playback › Hidden songs and artists."),
            Note(Icons.Rounded.AutoAwesome, "Smart shuffle", "Tap shuffle twice in the player, or long-press Shuffle on a playlist, and a similar song joins after every four. The added ones have a sparkle, and you can keep any of them in your playlist."),
            Note(Icons.Rounded.Swipe, "Swipe to queue", "Swipe a song right to play it next, or left to add it to the queue."),
            Note(Icons.Rounded.Image, "Covers that move", "Song and album covers on Home drift gently like the player's, while they're on screen and you're not scrolling. They stay still in battery saver."),
            Note(Icons.Rounded.TabletAndroid, "Room on big screens", "On tablets and unfolded phones the tabs move to a rail on the left, pages keep a readable width, and on large screens the player stays open beside the page."),
            Note(Icons.Rounded.WavingHand, "A proper welcome", "A new install starts by picking a few artists you like, then a theme and glass, so the first Home already has your music on it. To see it, go to Settings › About › Show the welcome again."),
        ),
        "0.4.16" to listOf(
            Note(Icons.Rounded.Lyrics, "Lyrics in step", "Lyrics are now looked up with the length of the song actually playing, so they no longer come from another version of it, timed differently. While they're found, a Setting up the lyrics badge shows."),
            Note(Icons.Rounded.FormatQuote, "Better Lyrics", "A new word-by-word lyrics source, for songs Better Lyrics' listeners have already looked up. In Settings › Lyrics sources."),
            Note(Icons.Rounded.Download, "Downloaded playlists", "Download a whole album or playlist and it stays in your library under Playlists, with its downloaded songs ready offline. Downloads still lists every song. In a song's menu, the download button fills round its edge as it goes; tap it to cancel."),
            Note(Icons.Rounded.Favorite, "A burst of hearts", "Liking a song with the player's heart sends out a little burst of hearts. Albums and playlists have a heart too, to save them to your library, and every list can be shared."),
            Note(Icons.Rounded.GraphicEq, "A new equalizer", "A big response curve you drag the bands on, faders that glide, and presets in three groups, from Hi-Fi to Late night, each showing its own curve."),
            Note(Icons.Rounded.Lyrics, "Lyrics take the screen", "On the lyrics view, a few seconds untouched and the controls slide away; touch to bring them back."),
            Note(Icons.Rounded.Mic, "Name that song, anywhere", "A home-screen widget and a Quick Settings tile open Blynx Music listening, and what it finds goes into a Recognized playlist."),
            Note(Icons.Rounded.BlurOn, "Glass and motion", "Liquid Glass is deeper and brighter at the edges, page transitions each move their own way, and leaving the app glides into a pill. The mini player can keep plain glass, in Settings › Look."),
        ),
        "0.4.10" to listOf(
            Note(Icons.Rounded.Mic, "Call the room", "Join a room's call and just talk: what you say is heard as you say it, and a ring lights up round whoever is speaking. Hold Talk for a quick word instead. Nothing is kept in the chat."),
            Note(Icons.Rounded.Groups, "Nobody wrongly gone", "A guest whose check-ins got lost no longer shows as having left on the host's phone, and comes back on their own without knocking again."),
            Note(Icons.Rounded.Waves, "A beam for lossless", "When a song plays lossless, a glowing beam runs round the quality pill. Words in synced lyrics no longer jump twice."),
            Note(Icons.Rounded.TouchApp, "Opening and closing the player", "Tap the mini player and its cover grows into the player. Going back from Home while music plays shrinks the app up towards the notification."),
            Note(Icons.Rounded.Download, "Updates that don't fall behind", "The update offered is always the newest, even when several came out since yours. One you put off leaves a red dot on the account button until it's installed, and Settings › Storage can delete a downloaded update."),
            Note(Icons.Rounded.AutoAwesome, "Clarity, as loud as off", "Clarity no longer makes music quieter. Settings still being worked on carry a Beta tag."),
            Note(Icons.Rounded.Favorite, "Open source", "From Settings › About you can find the Blynx Music source code and credits."),
        ),
        "0.4.9" to listOf(
            Note(Icons.Rounded.Lock, "Rooms you let people into", "People with the code knock; you let them in or turn them away. Only those you let in can hear what's playing or read the chat, and removing someone locks them out."),
            Note(Icons.Rounded.Mic, "Voice notes and talk", "Hold the mic in a room's chat to send a voice note, or hold Talk and everyone hears you a moment later, the music dipping under you."),
            Note(Icons.Rounded.Groups, "Listen together, fixed and handier", "Joining a room lists you straight away, marked You. As a guest you can choose for a song you pick to play now for everyone, when the host allows it."),
            Note(Icons.Rounded.Download, "Faster downloads", "Songs download in pieces, several at once, instead of trickling in at playback speed. A playlist downloads three songs at a time."),
            Note(Icons.Rounded.Waves, "A cleaner seek bar", "Where the song's parts begin now shows as small dots ahead of the playhead, not as breaks in the played line."),
        ),
        "0.4.8" to listOf(
            Note(Icons.Rounded.TouchApp, "Neater player buttons", "Play, pause and skip are a little smaller in every button style, and the cover gets the room."),
            Note(Icons.Rounded.NewReleases, "What's new, named right", "This sheet now names the version you installed, and older notes carry their own number."),
        ),
        "0.4.7" to listOf(
            Note(Icons.Rounded.Lyrics, "The best lyrics, from the start", "New defaults: every lyrics source on, word-by-word lyrics first, and romanized lines under other scripts. Settings you changed yourself stay as they were."),
            Note(Icons.Rounded.NewReleases, "Swipe away to stop", "By default, removing Blynx Music from your recent apps stops the music."),
        ),
        "0.4.6" to listOf(
            Note(Icons.Rounded.Lyrics, "Lyrics settings that fit", "Settings › Lyrics sources scrolls, so every switch keeps its label."),
        ),
        "0.4.5" to listOf(
            Note(Icons.Rounded.Lyrics, "Lyrics, faster and word by word", "Every lyrics source is asked at once, and LyricsPlus joins them with word-by-word timing for many songs."),
            Note(Icons.Rounded.Groups, "Duets and backing vocals", "A second singer's lines sit on the other side, and backing vocals show smaller under their line."),
            Note(Icons.Rounded.FastForward, "Skip to the chorus", "A button beside the source pill jumps to the next chorus, and the seek bar marks where each part starts."),
            Note(Icons.Rounded.Translate, "Romanized lyrics", "Hindi, Korean, Japanese and other scripts get a line in Latin letters underneath. In the player's menu."),
            Note(Icons.Rounded.Lyrics, "Pick the lyrics source", "Player menu › Lyrics source shows what each source has for the song; the one you pick stays for that song."),
        ),
        "0.4.0" to listOf(
            Note(Icons.Rounded.SurroundSound, "3D sound", "In Remix: the music goes all the way round you, overhead and underneath too. Put headphones on."),
            Note(Icons.Rounded.Explicit, "Explicit, marked", "Songs and albums marked explicit show a small E, in lists, on Home, in search and in the player."),
            Note(Icons.Rounded.Lyrics, "Lyrics found more often", "Remaster and deluxe tags are cleaned off titles, and artists spelled another way are still matched."),
        ),
        "0.3.9" to listOf(
            Note(Icons.Rounded.Lyrics, "Lyrics while seeking, fixed", "Dragging the seek bar now shows the line sung at that spot."),
            Note(Icons.Rounded.FormatQuote, "Easier lyric cards", "The share sheet opens on the line being sung. Tap lines to tick them onto the card."),
        ),
        "0.3.8" to listOf(
            Note(Icons.Rounded.FormatQuote, "Lyric cards", "Tap the quote button in the lyrics, pick up to five lines and share them as a picture."),
            Note(com.opentune.ui.player.PlayerIcons.Headphones, "8D audio", "In Remix: the music circles your head, slow, medium or fast. Best with headphones."),
            Note(Icons.Rounded.Bedtime, "A gentler sleep timer", "Over its last minutes the music fades out and the player dims."),
            Note(Icons.Rounded.TouchApp, "Double-tap the cover", "Either side seeks 10 seconds. A glow under the cover follows the bass."),
            Note(Icons.Rounded.Lyrics, "Lyrics while seeking", "Drag the seek bar to see the line at that spot. Settings › Player."),
            Note(Icons.Rounded.Image, "Playlist covers", "Your playlists get a collage of their songs, or colours from their name."),
            Note(Icons.Rounded.BlurOn, "Real glass", "Page bars, floating buttons and popups blur what's behind them."),
        ),
        "0.3.7" to listOf(
            Note(Icons.AutoMirrored.Rounded.QueueMusic, "Daily mixes", "New on Home every day, made from what you play: your top artists, this time of day, what's on repeat and old favourites."),
            Note(Icons.Rounded.Waves, "Waveform seek bar", "See the song's loud and quiet parts as you scrub. Settings › Player."),
            Note(Icons.Rounded.Favorite, "A burst of hearts", "Liking a song in the player sends hearts out in the cover's colours."),
            Note(Icons.Rounded.Lyrics, "Lyrics in colour", "The cover's colours drift slowly behind the lyrics."),
            Note(Icons.Rounded.Image, "Blurred headers", "Album, artist and playlist pages have their cover blurred behind the top."),
        ),
        "0.3.6" to listOf(
            Note(Icons.Rounded.Cast, "Cast to a TV or speaker", "Play on Chromecasts, smart TVs and network speakers on your Wi-Fi."),
            Note(Icons.Rounded.GraphicEq, "What's this song?", "From Home or the search bar, Blynx Music names the song playing near you."),
            Note(Icons.Rounded.NewReleases, "More after one song", "A song started on its own now always carries on into similar songs."),
        ),
    )

    private const val PREFS = "whats_new"
    private const val CACHED_MD = "cached_changelog_md"
    const val CHANGELOG_URL = "https://music.blynx.vip/updates/changelog.md"
    const val FALLBACK_CHANGELOG_URL = "https://raw.githubusercontent.com/updaown-hecker/Blynx-Music/main/web/selfhost/public/updates/changelog.md"

    /**
     * The notes to show now, if any, and remembers the version as seen. A
     * fresh install has nothing new to tell, so it only remembers.
     */
    fun due(context: Context, version: String): List<Pair<String, List<Note>>> {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = p.getString("seen", null)
        if (seen == version) return emptyList()
        p.edit().putString("seen", version).apply()
        val fresh = seen == null && runCatching {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION") context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(true)
        if (fresh) return emptyList()
        return since(seen, version, com.opentune.BuildConfig.CHANGELOG)
    }

    /**
     * The notes for versions after [seen] up to [version], at most three
     * versions. When [version] has none of its own (it was released before
     * they were written), its store [changelog] stands in, so an update
     * from 0.4.5 to 0.4.7 never opens on 0.4.6's notes.
     */
    internal fun since(seen: String?, version: String, changelog: String = ""): List<Pair<String, List<Note>>> {
        val notes = NOTES.filter { (v, _) -> compare(v, version) <= 0 && (seen == null || compare(v, seen) > 0) }
        val own = notes.firstOrNull()?.first?.let { compare(it, version) == 0 } == true
        val stand = if (own) null else fromChangelog(changelog).takeIf { it.isNotEmpty() }?.let { version to it }
        return (listOfNotNull(stand) + notes).take(3)
    }

    /**
     * All past updates (no 3-version cap), merging remote/cached Markdown with built-in [NOTES]
     * so a stale server changelog can never hide newer notes shipped inside the app.
     */
    fun allHistory(
        context: Context?,
        version: String,
        changelog: String = "",
        source: List<Pair<String, List<Note>>>? = null,
    ): List<Pair<String, List<Note>>> {
        val remote = source?.takeIf { it.isNotEmpty() }
            ?: context?.let(::cachedNotes)?.takeIf { it.isNotEmpty() }
        val base = if (remote == null) {
            NOTES
        } else {
            val byVersion = LinkedHashMap<String, List<Note>>()
            for ((v, notes) in remote) byVersion[v] = notes
            for ((v, notes) in NOTES) {
                if (byVersion.keys.none { compare(it, v) == 0 }) byVersion[v] = notes
            }
            byVersion.entries
                .sortedWith { a, b -> compare(b.key, a.key) }
                .map { it.key to it.value }
        }
        val hasOwn = base.any { (v, _) -> compare(v, version) == 0 }
        val stand = if (hasOwn) null else fromChangelog(changelog).takeIf { it.isNotEmpty() }?.let { version to it }
        return listOfNotNull(stand) + base
    }

    fun cachedNotes(context: Context): List<Pair<String, List<Note>>>? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CACHED_MD, null) ?: return null
        return parseMarkdown(raw).takeIf { it.isNotEmpty() }
    }

    /**
     * Fetches the live Markdown changelog from music.blynx.vip (with GitHub raw
     * fallback), caches it locally for offline launches, and parses it into
     * native [Note] sections.
     */
    suspend fun fetchRemote(context: Context): List<Pair<String, List<Note>>>? = withContext(Dispatchers.IO) {
        for (url in listOf(CHANGELOG_URL, FALLBACK_CHANGELOG_URL)) {
            val raw = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .build()
                Http.client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()
                }
            }.getOrNull() ?: continue
            val parsed = parseMarkdown(raw)
            if (parsed.isNotEmpty()) {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(CACHED_MD, raw)
                    .apply()
                return@withContext parsed
            }
        }
        null
    }

    /**
     * Parses a Markdown changelog with `## <version>` headings and `- **Title**: description`
     * (or plain bullet) lines into native [Note] cards styled by the app.
     */
    internal fun parseMarkdown(markdown: String): List<Pair<String, List<Note>>> {
        val sections = mutableListOf<Pair<String, MutableList<Note>>>()
        var current: MutableList<Note>? = null
        val boldLead = Regex("""^\*\*(.+?)\*\*\s*(?:[:—–-]\s*)?(.*)$""")
        for (rawLine in markdown.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("## ") || line.startsWith("### ")) {
                val heading = line.dropWhile { it == '#' }.trim()
                    .removePrefix("v").removePrefix("V").trim()
                if (heading.isNotEmpty()) {
                    val list = mutableListOf<Note>()
                    sections += heading to list
                    current = list
                }
                continue
            }
            if (line.startsWith("# ")) continue
            val list = current ?: continue
            val isBullet = line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") || line.startsWith("•")
            val body = if (isBullet) line.drop(1).trim() else line
            if (body.isEmpty()) continue
            val match = boldLead.matchEntire(body)
            val title: String
            val desc: String
            if (match != null) {
                title = cleanInlineMarkdown(match.groupValues[1])
                desc = cleanInlineMarkdown(match.groupValues[2])
            } else {
                title = cleanInlineMarkdown(body)
                desc = ""
            }
            if (title.isNotEmpty()) {
                list += Note(pickIcon(title, desc), title, desc)
            }
        }
        return sections.filter { it.second.isNotEmpty() }.map { it.first to it.second.toList() }
    }

    private fun cleanInlineMarkdown(text: String): String =
        text.replace("`", "")
            .replace("**", "")
            .replace("__", "")
            .trim()

    private fun pickIcon(title: String, line: String): ImageVector {
        val hay = "$title $line".lowercase()
        return when {
            "swipe" in hay || "discover" in hay || "clean up" in hay -> Icons.Rounded.Swipe
            "sync" in hay || "cloud" in hay || "backup" in hay || "download" in hay -> Icons.Rounded.Download
            "lyric" in hay -> Icons.Rounded.Lyrics
            "recognize" in hay || "mic" in hay || "nearby" in hay -> Icons.Rounded.Mic
            "shuffle" in hay || "smart" in hay -> Icons.Rounded.AutoAwesome
            "status bar" in hay || "notification" in hay || "live update" in hay -> Icons.Rounded.Notifications
            "not interested" in hay || "hidden" in hay || "hide" in hay -> Icons.Rounded.VisibilityOff
            "equalizer" in hay || "eq " in hay || "band" in hay -> Icons.Rounded.GraphicEq
            "room" in hay || "listen together" in hay || "call" in hay -> Icons.Rounded.Groups
            "heart" in hay || "like" in hay -> Icons.Rounded.Favorite
            "glass" in hay || "blur" in hay -> Icons.Rounded.BlurOn
            "tablet" in hay || "big screen" in hay || "fold" in hay -> Icons.Rounded.TabletAndroid
            "welcome" in hay -> Icons.Rounded.WavingHand
            "fast" in hay || "instant" in hay || "startup" in hay || "launch" in hay || "smoother" in hay -> Icons.Rounded.FastForward
            else -> Icons.Rounded.NewReleases
        }
    }

    /** A store changelog's "• line" items as notes. */
    internal fun fromChangelog(text: String): List<Note> =
        text.lineSequence().map { it.trim().removePrefix("•").removePrefix("-").trim() }.filter { it.isNotEmpty() }
            .map { Note(Icons.Rounded.NewReleases, it, "") }.toList()

    internal fun compare(a: String, b: String): Int {
        val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}

/** A release cover, readable feature cards, and older changes tucked into version groups. */
@Composable
fun WhatsNewSheet(notes: List<Pair<String, List<WhatsNew.Note>>>, version: String, onDismiss: () -> Unit) =
    WhatsNewSheet(notes = notes, version = version, loadRemote = false, onDismiss = onDismiss)

@Composable
fun WhatsNewSheet(
    notes: List<Pair<String, List<WhatsNew.Note>>>,
    version: String,
    loadRemote: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var liveNotes by remember(notes) { mutableStateOf(notes) }
    LaunchedEffect(loadRemote) {
        if (!loadRemote) return@LaunchedEffect
        val fetched = WhatsNew.fetchRemote(context)
        if (!fetched.isNullOrEmpty()) {
            liveNotes = fetched
        }
    }
    val displayed = liveNotes
    val ownNotes = displayed.firstOrNull()?.first == version
    FloatingCard(
        onDismiss = onDismiss,
        title = com.opentune.i18n.Tr.f("What's new in {0}", version),
        actions = {
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)) { Text("Start listening") }
        },
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ReleaseHero(version, "Installed · ready to listen")
            if (displayed.isEmpty()) Text("You're up to date. Enjoy your music.", Modifier.padding(16.dp))
            displayed.forEachIndexed { group, (releaseVersion, list) ->
                if (group == 0) {
                    Text(if (ownNotes) "The highlights" else com.opentune.i18n.Tr.f("In {0}", releaseVersion),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp).semantics { heading() })
                    list.forEachIndexed { index, note -> NoteRow(note, index) }
                } else {
                    var expanded by rememberSaveable(releaseVersion) { mutableStateOf(false) }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)) {
                        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(com.opentune.i18n.Tr.f("Earlier · {0}", releaseVersion), style = MaterialTheme.typography.titleMedium)
                                Text(com.opentune.i18n.Tr.f("{0} changes", list.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                if (expanded) "Collapse changes" else "Expand changes")
                        }
                        if (expanded) list.forEachIndexed { index, note -> NoteRow(note, index) }
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}

@Composable
private fun NoteRow(note: WhatsNew.Note, index: Int) {
    val ui by com.opentune.data.settings.AppSettings.ui.collectAsState()
    val shown = remember { Animatable(if (ui.reduceAnimation) 1f else 0f) }
    LaunchedEffect(ui.reduceAnimation) {
        if (ui.reduceAnimation) shown.snapTo(1f) else {
            delay(60L + index.coerceAtMost(5) * 45L)
            shown.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 300f))
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = shown.value.coerceIn(0f, 1f)
                translationY = (1f - shown.value) * 24.dp.toPx()
            }
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(18.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(note.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(note.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (note.line.isNotEmpty()) Text(note.line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
