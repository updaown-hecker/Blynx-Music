# Android release signing

GitHub Actions publishes the Android phone and TV APKs with a single permanent signature. The workflow requires the signing secrets and the expected certificate SHA-256 before it can publish.

## Set up once

Run this from a trusted Linux machine with a signed-in GitHub CLI, a JDK, and OpenSSL. The GitHub account needs admin access to `updaown-hecker/Blynx-Music`. Use the same backed-up keystore every time. Before running this for the first time, check repository Actions secrets and variables for any existing `BLYNX_ANDROID_*` entries.

```bash
(
  set -euo pipefail
  umask 077
  repo=updaown-hecker/Blynx-Music
  key_dir="$HOME/.local/share/blynx-music-signing"
  mkdir -p -m 700 "$key_dir"
  key="$key_dir/blynx-music.p12"
  password_file="$key_dir/keystore-password"

  pinned=$(gh variable list --repo "$repo" --json name,value --jq '.[] | select(.name == "BLYNX_ANDROID_CERT_SHA256") | .value')
  if [[ ! -e "$key" && ! -e "$password_file" ]]; then
    existing=$(gh secret list --repo "$repo" --json name --jq '.[] | select(.name | startswith("BLYNX_ANDROID_")) | .name')
    if [[ -n "$existing" || -n "$pinned" ]]; then
      echo "Signing is already configured. Restore the original keystore and password before proceeding." >&2
      exit 1
    fi
    openssl rand -hex 32 > "$password_file"
    export BLYNX_KEY_PASSWORD
    BLYNX_KEY_PASSWORD=$(cat "$password_file")
    keytool -genkeypair -storetype PKCS12 -keystore "$key" -alias blynx-music \
      -storepass:env BLYNX_KEY_PASSWORD -keyalg RSA -keysize 3072 -validity 10000 \
      -dname "CN=Blynx Music"
  fi

  test -s "$key" && test -s "$password_file"
  export BLYNX_KEY_PASSWORD
  BLYNX_KEY_PASSWORD=$(cat "$password_file")
  fingerprint=$(keytool -exportcert -alias blynx-music -keystore "$key" -storepass:env BLYNX_KEY_PASSWORD | sha256sum | cut -d ' ' -f 1)
  if [[ -n "$pinned" && "$pinned" != "$fingerprint" ]]; then
    echo "The local keystore does not match GitHub's pinned certificate." >&2
    exit 1
  fi
  base64 -w0 "$key" | gh secret set BLYNX_ANDROID_KEYSTORE_BASE64 --repo "$repo"
  printf '%s' "$BLYNX_KEY_PASSWORD" | gh secret set BLYNX_ANDROID_KEYSTORE_PASSWORD --repo "$repo"
  gh variable set BLYNX_ANDROID_CERT_SHA256 --repo "$repo" --body "$fingerprint"
  unset BLYNX_KEY_PASSWORD
)
```

Keep an encrypted backup of the keystore and its password. Copy the original files back to the indicated directory if switching build machines. Never commit them or attach them to a release.

Bump `versionCode` and `versionName` in `app/build.gradle.kts` to publish the next version. The workflow runs on that change on `main`. It can also be run manually for an unpublished version. GitHub Releases gets the APKs, checksums, and public signing certificate report. Publishing to the site's in-app update feed is a separate step after the APKs and checksums are hosted.

Users of the older temporary-signed 1.2.9 or 1.2.10 builds need a one-time reinstall after backing up. Later releases signed by the permanent key can be installed over the previous permanent-key build.
