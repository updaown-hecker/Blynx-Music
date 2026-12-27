# Blynx Music Changelog

## 1.2.30
- **UI update release**: Republished the full UI polish update (frosted glass & elastic nav bar, responsive Library playlist grid with eye visibility & edit mode, Home infinite scroll, friendlier Listen Together with Paste, full-width tablet layout with live liquid glass rail backdrop, and merged What's New notes) with all CI checks green.

## 1.2.29
- **Frosted glass & elastic nav bar indicator**: The active tab pill on both the bottom dock and tablet rail now uses frosted glass, with a caterpillar-style elastic stretch on tap where the leading edge reaches first and the trailing edge catches up.
- **Library playlists grid, eye visibility & edit mode**: Replaced the single horizontal row with a responsive multi-row grid sized to your screen. Replaced the pin icon with an eye show/hide toggle, and added a pencil edit mode in both Library and Show all with drag-to-reorder and arrow controls that stay in sync across views and settings backups.
- **Home infinite scroll**: Scrolling to the bottom of Home now keeps loading more shelves seamlessly.
- **Friendlier Listen Together**: Grouped Host and Join into clearer cards with a one-tap Paste button for invite codes and links.
- **Tablet polish (Tab S10 FE)**: Pages now use the full tablet width without awkward side margins, and the vertical nav rail sits over an ambient tinted backdrop so the liquid glass effect actually shows through.
- **UI consistency fixes**: Merged built-in What's New notes with the server changelog so new updates never hide behind a stale server file, enlarged player volume and TV remote dismiss touch targets to 44dp, switched remaining dialogs to `FloatingDialog`, updated `PlaylistLockUi` and `AndroidCloudBackupDialog` to use themed `Text`/`Icon`, replaced deprecated `HelpOutline`, and updated export metadata to `Blynx Music`.

## 1.2.28
- **Polished Google sign-in experience**: Synced the sign-in WebView background and Android 13+ dark mode with Blynx Music's theme to avoid white flashes, rounded the browser frame inside the sign-in screen, and added a native status banner while confirming on another device or returning to YouTube Music.

## 1.2.27
- **Fixed Google sign-in getting stuck on Google Account settings**: After confirming sign-in on another device (Google Prompt / 2-step verification), the sign-in browser now detects when Google lands on `myaccount.google.com` or `gds.google.com`, keeps polling past 5 seconds for delayed approvals, and automatically hands the session back to YouTube Music and closes once signed in.

## 1.2.26
- **Hardened against the >24h lag**: App startup no longer decodes Home's kept mixes, learned artist genres, or followed artists on the main thread; Home's feed filtering, arranging, and duplicate removal now run off the main thread; every local Home/mix/daylist/smart-download scan shares one background lane so work that comes due after a day away runs in order instead of fanning out and starving the UI; hidden-word matching no longer recompiles a regex per song; update APK cleanup and cloud-backup scheduling moved off the startup thread.

## 1.2.25
- **Live animated installer progress**: In-app updates now show real-time `PackageInstaller` stages — downloading, SHA-256 verification, staging into Android's installer, live install progress via session callbacks, and automatic restart — with a smooth animated progress card in both the update dialog and required-update screen.
- **Fewer update confirmations on Android 12+**: Declared `UPDATE_PACKAGES_WITHOUT_USER_ACTION` and set `USER_ACTION_NOT_REQUIRED` for self-updates so Android can install updates in place without an extra confirmation prompt when permitted.

## 1.2.24
- **Fixed severe lag after 24+ hours of use**: Moved 12-hour Home genre & Discover mix refreshes, snapshot saving, and artist genre lookups off the main thread (batching updates instead of triggering cascading recompositions), replaced per-image main-thread disk `stat()` calls and full-directory scans in the artwork cache with an in-memory index, deferred animated-cover video cache initialization to a background thread, and prevented cloud live-sync from re-triggering itself after applying remote merges.

## 1.2.23
- **Much better tablet & foldable layout**: The docked side player now scales smoothly to fit mid-size tablets and foldables without cramping the page, Library playlists scale to 3–5 columns instead of 2 giant cards, Home Speed Dial switches to a compact 4–5 column grid, playlist/album hero covers are capped so Play and songs stay in view, and wide pages use up to `1040dp` with a cleanly centered bottom mini-player.

## 1.2.22
- **Shareable playlist links (`music.blynx.vip/p/<id>`)**: Share any playlist as a clean web link from the app or `/backup/` — anyone can preview the tracklist, export M3U/JSON, or tap **Import into Blynx Music** to open and save it straight into their library.
- **Discover Play from Hook & Mood filters**: Toggle **Play from hook** in Clean up / Discover to jump straight to ~30% into each track, and filter recommendations by **All**, **Upbeat**, **Chill**, or **Deep cuts** with tactile haptic feedback.
- **Playlist cover customizer**: Pick a gradient cover or any song's artwork for your self-made playlists (synced automatically with cloud backup).
- **Compact song rows & ambient mini-player glow**: New **Compact song rows** toggle in Settings › Appearance for denser playlists, and album-art tint on the mini player is now enabled by default.
- **Website upgrades on `music.blynx.vip`**: Added a live `/changelog` webpage and upgraded `/backup/` with song reordering (`↑`/`↓`), M3U/JSON playlist export, and one-click share links.

## 1.2.21
- **Live What's New**: What's New now loads all past updates from a Markdown changelog hosted on `music.blynx.vip` and styles them natively in the app, so release notes can be edited or added anytime without shipping a new APK.
- **Faster automatic updates via music.blynx.vip**: Automatic update checks now check `music.blynx.vip` much more frequently (every 30 minutes in-app and every 4 hours in the background) with fresh cache-bypassed requests, live checking status, and clean `music.blynx.vip` wording instead of GitHub messages.

## 1.2.20
- **Instant Discover playback**: In Clean up / Discover, the next Discover song pre-downloads into the audio cache and each new card starts playing automatically as soon as you swipe to it.
- **Accurate update logs**: Update downloads and What's New now show each Blynx Music release's own changelog instead of the old 1.2.13 notes.

## 1.2.19
- **Undo fixed in Clean up / Discover**: The Undo button now reliably flies the last swiped song back into the deck from the side it left.
- **No duplicate titles in Discover**: Discover skips suggestions whose song title already matches a track in your playlist (including alternate video, lyric, and remastered uploads).
- **Renamed to Clean up / Discover**: Updated the playlist button, menu row, and sheet title.

## 1.2.18
- **Playlist swipe deck**: Added a jelly-spring swipeable card deck inside self-made playlists to Clean up existing songs (Keep or Remove) and Discover similar new songs to add, with instant preview and Undo.

## 1.2.17
- **Automatic two-way cloud sync**: Likes, playlists, saved lists, listening history and settings merge cleanly across your Android devices and `music.blynx.vip/backup/` without overwriting offline edits.
- **Faster app startup**: Library and listening history now load off the main thread when opening the app, with lock-free initial reads.

## 1.2.15
- **Startup diagnostics**: Export diagnostics now records main-thread pauses and first-frame timing so slow launches can be pinpointed.

## 1.2.14
- **Recognize into playlists**: Name a song playing nearby right from a playlist's Add songs sheet and add it straight in.
- **Smoother launch**: Background checks on opening the app now run one at a time.

## 1.2.13
- **Credits, queue & lyrics polish**: View song credits, keep lyrics awake during playback, drag shuffled songs, and improved liked-song sync, rapid skipping, sleep timer fades, and Wi-Fi downloads over VPN.

## 0.4.17
- **In the status bar**: On Android 16 and newer, the playing song shows as a Live Update chip in the status bar and lock screen.
- **Not interested**: Hide a song or everything by its artist from radio, mixes and Home without touching your own playlists or likes.
- **Smart shuffle**: Tap shuffle twice in the player, or long-press Shuffle on a playlist, to mix a similar song in after every four.
- **Swipe to queue**: Swipe a song right to play it next, or left to add it to the queue.
- **Covers that move**: Song and album covers on Home drift gently while on screen.
- **Room on big screens**: Tablets and unfolded phones move tabs to a rail on the left with the player beside the page.
- **A proper welcome**: New installs pick a few artists, a theme, and glass right away.

## 0.4.16
- **Lyrics in step**: Lyrics are looked up with the playing song's exact length for better timing.
- **Better Lyrics**: Added word-by-word lyrics source in Settings › Lyrics sources.
- **Downloaded playlists**: Download a whole album or playlist and keep it ready offline under Playlists.
- **A burst of hearts**: Liking a song sends out a burst of hearts; albums and playlists can be saved and shared.
- **A new equalizer**: Drag bands directly on a live response curve with gliding faders and grouped presets.
- **Name that song, anywhere**: Home-screen widget and Quick Settings tile open song recognition and save matches to a Recognized playlist.
- **Glass and motion**: Deeper Liquid Glass, smoother page transitions, and optional plain glass on the mini player.

## 0.4.10
- **Call the room**: Live voice calls inside Listen Together rooms with speaker rings and Hold to Talk.
- **A beam for lossless**: Lossless playback shows a glowing beam around the quality pill.
- **Updates that don't fall behind**: Always offers the newest update with a badge until installed.

## 0.4.9
- **Rooms you let people into**: Knock-to-join Listen Together rooms with host approval and voice notes.
- **Faster downloads**: Multi-part parallel song downloads and 3-at-a-time playlist downloads.
- **A cleaner seek bar**: Song sections show as subtle dots ahead of the playhead.
