## Android 1.2.13

- View song credits from the player or song menu. Keep the screen awake during playback from Lyrics settings.
- Drag songs while shuffled, restore their order when shuffle is off, and resume long queues at the right song.
- Improve rapid skipping, sleep timer fades, repeat playback, Japanese and right-to-left lyrics, and Wi-Fi downloads over VPN.
- Keep likes in newest-first order and double-check incomplete sync results before removing songs.
- Install over a permanent-key build (1.2.11 or 1.2.12) using the matching phone or TV APK. No uninstall is needed for those builds.

## Android 1.2.12

- Account maintenance waits until after the first screen draws. Home restores its cache in the background.
- Library computes listening stats and playlist rows off the UI thread. Opening Library refreshes the playlist index without downloading every playlist's contents.
- Previously loaded tabs keep showing cached content during refresh. Page reloads cancel superseded fetches.
- About credits Benjamin as the Blynx Music developer. Project support is disabled.

## Android 1.2.11

- First release signed with the permanent Blynx Music key. Future releases signed with this key can install over this version.
- If you have a temporary-signed build, confirm your backup before replacing it, then restore your data after installing 1.2.11.

## Android 1.2.10

- Reopening the app no longer makes the interface calculate Home recommendations while it is drawing. Automatic backups defer unfinished exports when you return to the app.

## Android 1.2.9

- Automatic cloud backups run after you leave the app and periodically when Android allows background work.
- Active playback continues when you swipe Blynx Music out of Recents. The stop-on-close switch remains available in Settings.

## Android 1.2.8

- Cloud backup waits until the app has been open for 45 seconds. Unchanged data skips the automatic export, and manual backup and restore remain available.
- Listen Together opens directly into the room, puts host approvals near the top, and adds a one-tap invite link.
- Share songs and YouTube Music playlists using links on music.blynx.vip.
- Check for releases published in the Blynx update feed. When a compatible, checksummed APK is hosted there, Android offers installation from the app. Private GitHub builds open their release page.

Blynx Music Android test build based on OpenTune.

- **ARM64** is the smaller download for the Samsung Galaxy S25 FE.
- **Universal** also includes the other supported processor architectures.
- Android 1.2.10 and earlier test builds used temporary signing keys. Back up your data before moving from a temporary-signed build to the permanent release key.
- Check `SHA256SUMS.txt` to verify the download. The source archive attached by GitHub contains the corresponding source and GPLv3 license.

Open the downloaded APK and allow installation from the browser or file manager if Android asks. In Appearance, choose **Clear refraction**, **Original liquid**, or one of the other surface styles. Turn **Liquid Glass** off to disable optical refraction. **Reduce dynamic blur** also disables backdrop blur.

## 1.2.7

- **Settings → Cloud backup** saves settings, playlists, likes and listening history to your account on [music.blynx.vip](https://music.blynx.vip/backup/).
- Connect the app in your browser once. The app backs up changes while open. After a reinstall, connect to the same account and choose **Restore backup**.
- The web page can save or download a compatible Android export. Account credentials, password-protected playlists and downloaded audio stay on the device.

## 1.2.6

- Open a playlist you created, tap **⋯**, then **Lock playlist**.
- **Playlist only** pauses incoming YouTube Music playlist changes and keeps autoplay and Smart Shuffle from adding suggestions. Manual playlist edits still work.
- **Password-protect playlist** locks viewing, editing and playback until unlocked. Devices with enrolled strong biometrics can also use Android's fingerprint or biometric prompt. The playlist relocks and its playback stops when the app goes into the background.
- Protection applies inside the Android app. A separate copy in YouTube Music has its own privacy settings. Protected playlists are omitted from the app's export.

## 1.2.1

- Branded labels in the phone’s audio and listening history settings, the Wear OS source, and add-on verification messages.
- Fixes the QR scanner’s invalid-code message and verifies Blynx Music in the Discord listening card tests.

## 1.2.0

- Listen Together invites, sign-in QR codes and TV remote setup now use music.blynx.vip.
- Android TV companion uses Blynx Music branding and has its own APK.
- Earlier room codes and pairing links are still accepted.

## 1.1.0

- Custom Blynx lynx-and-play launcher icon, matching splash and Home mark, and plum-and-citron Daylist styling.
- Stronger untinted edge refraction with reduced strength in glass performance mode.
- Removed Discord community invite banners and reminders. Optional Discord listening activity remains available.
