# Blynx Music on your server

Use a Linux host with Docker Engine and Docker Compose v2. This is a server application, **not a static upload**. The old `site/` directory is not the Blynx deployment. The container builds the Blynx web player and browser downloads, and serves the Blynx landing page, device links, and Android update service. The public repository and public Actions runs require no API key. No signing key belongs on this host.

## Install before changing DNS

```sh
git clone --depth 1 https://github.com/updaown-hecker/Blynx-Music.git
cd Blynx-Music/web/selfhost
docker compose up -d --build
docker compose logs -f site
```

Wait for `Published v...` (Ctrl+C exits logs; the server stays running). Run `python3 check.py` on the host or `curl -fsS http://127.0.0.1:8188/updates/android.json`. The first sync downloads roughly 130 MB. If the feed is unavailable, check logs and outbound access to GitHub and its release CDN. The server retries automatically. Do not switch DNS before this succeeds.

Keep **https://music.blynx.vip**. Forward the entire hostname with HTTPS to `127.0.0.1:8188` on this host. Example Caddy configuration:

```caddyfile
music.blynx.vip {
    reverse_proxy 127.0.0.1:8188
}
```

Point the domain's A/AAAA records at this server and ensure the proxy can serve a trusted certificate. Do not cache `/updates/android.json`, `/downloads/android/*` or `/` at a CDN. Do not put login or a browser challenge in front of public update URLs. Purge any previous cached manifest. Confirm `curl -fsS https://music.blynx.vip/updates/android.json` shows the same release. On an older permanent-key install open Settings → About → Check for updates and approve Android's installer. Existing 1.2.11+ builds with the same key can update in place. Earlier temporary-key builds require backup and a one-time reinstall.

## How releases reach the server

On boot and ten minutes after each check the server reads the last 100 GitHub releases, including Android prereleases. A higher `vX.Y.Z` than 1.2.12 and the current cache must have a commit SHA with successful main-branch Android CI and Android release runs. It downloads phone ARM64, universal, TV and checksums into staging, checks hashes, signatures, pinned public certificate, packages, matching version names and increasing codes, then publishes the manifest last. Interrupted or invalid downloads leave the previous version in service. The app and download buttons read the same manifest. No APK is in the site source or image. The Android workflow still signs on GitHub; the server never signs. iOS and Linux remain GitHub links, not auto-mirrored.

Allow roughly 130 MB per release plus temporary space. The `blynx-data` Docker volume persists across restarts and rebuilds. Monitor disk use: historical versions are kept for pending app updates. Back it up; never run `docker compose down -v` unless you intend to erase it. For website code changes only, run `git pull --ff-only && docker compose up -d --build`. No redeploy is needed for new Android releases.

## Account migration

ChatGPT Sites identity and stored backups **do not migrate** with the static files. Before switching, export account data and ask users to save local Android exports. Web playback, device links and updates work without account integration. Cloud sync and backup login are unavailable by default. The existing worker APIs use a new local SQLite database. If using a trusted authentication proxy, implement `/signin-with-chatgpt` at the proxy, set `TRUST_AUTH_PROXY=1` in the service environment only after the proxy strips all incoming `X-Blynx-User` headers and injects a stable verified user ID for authenticated sessions. Never expose that backend directly. Keep public Android updater and device-key requests accessible without browser login. Importing old records and mapping account IDs is a separate migration.

## Alternative: existing root PM2 service (Ubuntu, no Docker)

Use this **instead of** Compose. The supplied JSON assumes an existing `blynx` user/group, `/usr/bin/node` (22.23+ or 24), Python 3.11+, and an enabled `pm2-root` service. The root manager starts a single unprivileged site process. PM2 listens on `0.0.0.0:8188`. For Cloudflare Tunnel use `http://192.168.4.72:8188` from another LAN machine or `http://127.0.0.1:8188` on the same host. Restrict inbound 8188 to trusted hosts; do not forward it on the router. Keep `TRUST_AUTH_PROXY` disabled on a LAN-accessible origin.

For a fresh installation, clone the repository to `/opt/Blynx-Music` as `blynx`, create `/opt/blynx-music-data` owned by `blynx` with mode 700, and build `web/app/dist` as that user using the commands in `web/README.md`. If the site and its web build are already staged, skip that step. On the server:

```sh
cd /opt/Blynx-Music/web/selfhost
sudo apt-get install -y aapt apksigner default-jre-headless
sudo pm2 start ecosystem.config.json --only blynx-music
sudo pm2 logs blynx-music --lines 20 --nostream
python3 check.py && sudo pm2 save
```

If this is the first sync, wait for `Published` before running the check. `pm2 save` persists the current root PM2 process list for reboot. For future site changes rebuild the web player if necessary, then `sudo pm2 restart blynx-music`. APK updates need no restart. Use the same DNS and proxy instructions above; data lives in `/opt/blynx-music-data` rather than a Docker volume.
