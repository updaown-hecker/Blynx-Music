"""End-to-end smoke test against the local server, including all three APKs."""
import hashlib
import json
import re
from urllib.request import urlopen, Request
from urllib.error import HTTPError

BASE = 'http://127.0.0.1:8188'


def read(path):
    with urlopen(BASE + path, timeout=30) as response:
        return response.read()


manifest = json.loads(read('/updates/android.json'))
tag = manifest['tag_name']
assert re.fullmatch(r'v\d+\.\d+\.\d+', tag)
assert tag in read('/').decode()
assert manifest['versionCode'] >= 115
for page in ['/', '/player/', '/devices/', '/pair/', '/together/', '/remote/', '/backup/', '/signin']:
    html = read(page).decode()
    for path in re.findall(r'(?:src|href)="(/[^"#]*)"', html):
        if not path.startswith(('/downloads/', '/api/')):
            assert read(path), path
assert json.loads(read('/.well-known/assetlinks.json'))[0]['target']['package_name'] == 'vip.blynx.music'
sums = read('/downloads/android/SHA256SUMS.txt').decode().splitlines()
assert {a['name'] for a in manifest['assets']} == {'SHA256SUMS.txt'} | {f'Blynx-Music-{tag}-{abi}.apk' for abi in ['arm64-v8a','universal','android-tv']}
for asset in manifest['assets']:
    name = asset['name']
    path = f'/updates/files/{tag}/{name}'
    assert asset['browser_download_url'] == 'https://music.blynx.vip' + path
    alias = '/downloads/android/' + name.removeprefix('Blynx-Music-' + tag + '-')
    with urlopen(BASE + alias, timeout=30) as response:
        assert response.url == BASE + path
        data = response.read()
        assert len(data) == asset['size']
        if name.endswith('.apk'):
            assert hashlib.sha256(data).hexdigest() + '  ' + name in sums
            print('Verified', name)
for path, status in [('/accounts.sqlite',404),('/api/android-backup/meta',401)]:
    try:
        urlopen(Request(BASE+path,headers={'oai-authenticated-user-id':'untrusted','x-blynx-user':'untrusted'}))
    except HTTPError as e:
        assert e.code == status
    else:
        raise AssertionError(path)
