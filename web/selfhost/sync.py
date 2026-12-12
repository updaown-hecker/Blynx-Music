"""Mirror successful signed Blynx releases. Run one writer per data directory."""
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import urllib.request

REPO = 'updaown-hecker/Blynx-Music'
API = 'https://api.github.com/repos/' + REPO
SITE = 'https://music.blynx.vip/updates/files/'
# Public SHA-256 fingerprint, independently checked against the 1.2.12 APKs.
CERT = 'a756d7ee0f6fdf879b15abdc94a400206e7699927d95fa2360e9d60a0ed66b63'
DATA = Path(os.getenv('BLYNX_DATA', '/data'))


def get(url):
    req = urllib.request.Request(url, headers={'User-Agent': 'Blynx-Music-release-mirror'})
    return urllib.request.urlopen(req, timeout=60)


def api(path):
    with get(API + path) as response:
        return json.load(response)


def version(tag):
    if not re.fullmatch(r'v[0-9]{1,6}\.[0-9]{1,6}\.[0-9]{1,6}', tag):
        return (0, 0, 0)
    return tuple(map(int, tag[1:].split('.')))


def passed(release):
    sha = release['target_commitish']
    if not re.fullmatch('[0-9a-f]{40}', sha):
        return False
    runs = api('/actions/runs?head_sha=' + sha)['workflow_runs']
    successful = {r['path'] for r in runs if r['head_branch'] == 'main' and r['head_sha'] == sha
                  and r['event'] in ('push', 'workflow_dispatch') and r['conclusion'] == 'success'}
    return {'.github/workflows/ci.yml', '.github/workflows/release.yml'} <= successful


def verify(path, tag, package):
    report = subprocess.check_output(['apksigner', 'verify', '--print-certs', path], text=True)
    if re.findall(r'^Signer #\d+ certificate SHA-256 digest: (\w+)$', report, re.M) != [CERT]:
        raise ValueError('Unexpected signing certificate')
    info = subprocess.check_output(['aapt', 'dump', 'badging', path], text=True)
    match = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", info)
    if not match or match[1] != package or 'v' + match[3] != tag:
        raise ValueError('Wrong package or version')
    return int(match[2])


def stage(release, work, previous_code):
    tag = release['tag_name']
    base = f'https://github.com/{REPO}/releases/download/{tag}/'
    assets = {a['name']: a for a in release['assets']}
    manifest = {'tag_name': tag, 'body': (release.get('body') or '').split('\n## ')[0][:5000], 'assets': []}

    def download(name, limit):
        size = assets[name]['size']
        if not 0 < size <= limit:
            raise ValueError('Invalid asset size')
        digest = hashlib.sha256()
        with get(base + name) as response, (work / name).open('xb') as out:
            while chunk := response.read(1024 * 256):
                if out.tell() + len(chunk) > size:
                    raise ValueError('Oversized asset')
                digest.update(chunk)
                out.write(chunk)
            if out.tell() != size:
                raise ValueError('Truncated asset')
        manifest['assets'].append({'name': name, 'size': size, 'browser_download_url': SITE + tag + '/' + name})
        return digest.hexdigest()

    download('SHA256SUMS.txt', 16384)
    sums = (work / 'SHA256SUMS.txt').read_text().splitlines()
    codes = set()
    for abi in ('arm64-v8a', 'universal', 'android-tv'):
        name = f'Blynx-Music-{tag}-{abi}.apk'
        digest = download(name, 250_000_000)
        if f'{digest}  {name}' not in sums:
            raise ValueError('Checksum mismatch: ' + name)
        package = 'vip.blynx.music.tv' if abi == 'android-tv' else 'vip.blynx.music'
        codes.add(verify(work / name, tag, package))
    if len(codes) != 1 or min(codes) <= previous_code:
        raise ValueError('Version code must increase on phone and TV')
    manifest['versionCode'] = codes.pop()
    return manifest


def sync():
    files = DATA / 'files'
    files.mkdir(parents=True, exist_ok=True)
    current = DATA / 'android.json'
    with (DATA / 'sync.lock').open('a') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        old = json.loads(current.read_text()) if current.exists() else {}
        floor = version(old.get('tag_name', 'v1.2.12'))
        releases = sorted(api('/releases?per_page=100'), key=lambda r: version(r['tag_name']), reverse=True)
        for item in releases:
            tag = item['tag_name']
            if item['draft'] or version(tag) <= floor:
                continue
            if not passed(item):
                continue
            with tempfile.TemporaryDirectory(dir=DATA) as temp:
                work = Path(temp) / 'artifacts'
                work.mkdir()
                manifest = stage(item, work, old.get('versionCode', 114))
                dest = files / tag
                if dest.exists():  # A crash between the two renames may leave a complete folder.
                    if any(not (dest / f.name).is_file() or not same_file(f, dest / f.name) for f in work.iterdir()):
                        raise ValueError('Refusing to replace differing published files')
                else:
                    work.rename(dest)
                pending = Path(temp) / 'manifest'
                pending.write_text(json.dumps(manifest, ensure_ascii=False))
                pending.replace(current)
            print('Published', tag)
            return
        print('No newer verified release')


def same_file(a, b):
    with a.open('rb') as first, b.open('rb') as second:
        return hashlib.file_digest(first, 'sha256').digest() == hashlib.file_digest(second, 'sha256').digest()


if __name__ == '__main__':
    sync()
