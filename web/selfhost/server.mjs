import { createServer } from 'node:http';
import { randomBytes } from 'node:crypto';
import { createReadStream, mkdirSync, readFileSync, statSync } from 'node:fs';
import { Readable } from 'node:stream';
import { join, resolve, extname, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { execFile } from 'node:child_process';
import { DatabaseSync } from 'node:sqlite';
import { createWorker } from '../hosting/worker.mjs';
import { createAuth, requestOrigin } from './auth.mjs';

const base = fileURLToPath(new URL('.', import.meta.url));
const data = resolve(process.env.BLYNX_DATA || '/data');
const origin = 'https://music.blynx.vip';
const accounts = process.env.TRUST_AUTH_PROXY === '1';
const worker = createWorker({});
mkdirSync(data, { recursive: true });
const db = new DatabaseSync(join(data, 'accounts.sqlite'));
for (const name of ['0000_blynx_sync', '0001_android_backup']) {
  db.exec(readFileSync(join(base, '../hosting/drizzle', name + '.sql'), 'utf8')
    .replace('CREATE TABLE `blynx_sync`', 'CREATE TABLE IF NOT EXISTS `blynx_sync`'));
}
db.exec(`CREATE TABLE IF NOT EXISTS shared_playlists (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  cover TEXT,
  songs_json TEXT NOT NULL,
  created_at INTEGER NOT NULL
)`);
const DB = { prepare(sql) {
  const stmt = db.prepare(sql);
  return { bind: (...values) => ({ first: () => stmt.get(...values), run: () => ({ meta: stmt.run(...values) }) }) };
} };
const auth = createAuth(db, { dataDir: data });

function escHtml(s) {
  return String(s ?? '').replace(/[&<>"']/g, c => ({ '&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;' }[c]));
}

function readJsonBody(req, limit = 512 * 1024) {
  return new Promise((resolveBody, rejectBody) => {
    let total = 0;
    const chunks = [];
    req.on('data', chunk => {
      total += chunk.length;
      if (total > limit) { rejectBody(new Error('Body too large')); req.destroy(); return; }
      chunks.push(chunk);
    });
    req.on('end', () => {
      try { resolveBody(JSON.parse(Buffer.concat(chunks).toString('utf8'))); }
      catch { rejectBody(new Error('Invalid JSON')); }
    });
    req.on('error', rejectBody);
  });
}

async function handleSharedPlaylistsApi(req, res, url) {
  if (url.pathname === '/api/shared-playlists' && req.method === 'POST') {
    let body;
    try { body = await readJsonBody(req); }
    catch (e) { return res.writeHead(400, { 'Content-Type': 'application/json' }).end(JSON.stringify({ error: e.message })); }
    const name = String(body?.name || '').trim().slice(0, 120);
    const cover = body?.cover ? String(body.cover).trim().slice(0, 500) : null;
    const rawSongs = Array.isArray(body?.songs) ? body.songs : [];
    const songs = rawSongs.slice(0, 500).map(s => ({
      videoId: String(s?.videoId || '').trim().slice(0, 64),
      title: String(s?.title || '').trim().slice(0, 200),
      artist: String(s?.artist || '').trim().slice(0, 200),
      thumbnailUrl: s?.thumbnailUrl ? String(s.thumbnailUrl).trim().slice(0, 500) : null,
      durationText: s?.durationText ? String(s.durationText).trim().slice(0, 32) : null,
      albumName: s?.albumName ? String(s.albumName).trim().slice(0, 200) : null,
    })).filter(s => s.videoId && s.title);
    if (!name || !songs.length) {
      return res.writeHead(400, { 'Content-Type': 'application/json' }).end(JSON.stringify({ error: 'Playlist name and at least one song are required.' }));
    }
    const id = randomBytes(6).toString('base64url');
    const createdAt = Date.now();
    db.prepare('INSERT INTO shared_playlists (id, name, cover, songs_json, created_at) VALUES (?, ?, ?, ?, ?)')
      .run(id, name, cover, JSON.stringify(songs), createdAt);
    const shareUrl = `${requestOrigin(req, origin)}/p/${id}`;
    return res.writeHead(201, { 'Content-Type': 'application/json' }).end(JSON.stringify({ id, url: shareUrl, name, count: songs.length }));
  }
  const m = url.pathname.match(/^\/api\/shared-playlists\/([A-Za-z0-9_-]{4,24})$/);
  if (m && req.method === 'GET') {
    const row = db.prepare('SELECT id, name, cover, songs_json, created_at FROM shared_playlists WHERE id = ?').get(m[1]);
    if (!row) return res.writeHead(404, { 'Content-Type': 'application/json' }).end(JSON.stringify({ error: 'Playlist not found' }));
    return res.writeHead(200, { 'Content-Type': 'application/json' }).end(JSON.stringify({
      id: row.id,
      name: row.name,
      cover: row.cover || null,
      songs: JSON.parse(row.songs_json),
      createdAt: row.created_at,
    }));
  }
  return res.writeHead(405).end();
}

function renderSharedPlaylistPage(row, reqOrigin) {
  const songs = JSON.parse(row.songs_json);
  const itemsHtml = songs.map((s, idx) => `
    <li class="sp-row">
      <span class="sp-num">${idx + 1}</span>
      ${s.thumbnailUrl ? `<img class="sp-art" src="${escHtml(s.thumbnailUrl)}" alt="" loading="lazy">` : '<div class="sp-art"></div>'}
      <div class="sp-meta">
        <div class="sp-title">${escHtml(s.title)}</div>
        <div class="sp-sub">${escHtml([s.artist, s.albumName].filter(Boolean).join(' · '))}</div>
      </div>
      <span class="sp-dur">${escHtml(s.durationText || '')}</span>
    </li>`).join('');
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <meta name="referrer" content="no-referrer">
  <link rel="icon" href="/mark.svg">
  <link rel="stylesheet" href="/style.css">
  <title>${escHtml(row.name)} · Blynx Music Playlist</title>
  <style>
    .sp-wrap { margin: 2.2rem auto 4rem; max-width: 48rem; }
    .sp-hero { padding: clamp(1.4rem, 4vw, 2.2rem); margin-bottom: 1.2rem; }
    .sp-hero h1 { margin: 0 0 .35rem; font-size: clamp(1.6rem, 4vw, 2.2rem); letter-spacing: -.04em; }
    .sp-hero p { margin: 0; color: var(--soft); }
    .sp-actions { display: flex; gap: 10px; flex-wrap: wrap; margin-top: 1.15rem; }
    .sp-list { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; }
    .sp-row { display: flex; align-items: center; gap: 12px; padding: 10px 14px; border-radius: 16px; background: #0f0f13; border: 1px solid #ffffff10; }
    .sp-num { width: 22px; text-align: right; color: var(--soft); font-size: .82rem; flex-shrink: 0; }
    .sp-art { width: 44px; height: 44px; border-radius: 10px; object-fit: cover; background: #1c1c24; flex-shrink: 0; }
    .sp-meta { min-width: 0; flex: 1; }
    .sp-title { font-weight: 620; color: var(--text); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .sp-sub { font-size: .84rem; color: var(--soft); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .sp-dur { color: var(--soft); font-size: .82rem; flex-shrink: 0; }
  </style>
</head>
<body>
  <header class="header">
    <div class="wrap nav">
      <a class="brand" href="/"><img src="/mark.svg" width="34" height="34" alt="">Blynx Music</a>
      <a class="button primary" href="blynxmusic://p/${escHtml(row.id)}">Open in Blynx Music</a>
    </div>
  </header>
  <main class="wrap sp-wrap">
    <section class="card sp-hero">
      <h1>${escHtml(row.name)}</h1>
      <p>${songs.length} ${songs.length === 1 ? 'song' : 'songs'} · Shared from Blynx Music</p>
      <div class="sp-actions">
        <a class="button primary" href="blynxmusic://p/${escHtml(row.id)}">Import into Blynx Music</a>
        <button class="button" id="dl-m3u" type="button">Download M3U</button>
        <a class="button" href="/api/shared-playlists/${escHtml(row.id)}" download="${escHtml(row.name)}.json">Download JSON</a>
      </div>
    </section>
    <ol class="sp-list">${itemsHtml}</ol>
  </main>
  <script type="module">
    const res = await fetch('/api/shared-playlists/${escHtml(row.id)}');
    const data = await res.json();
    document.querySelector('#dl-m3u').addEventListener('click', () => {
      const lines = ['#EXTM3U', '#PLAYLIST:' + data.name];
      for (const s of data.songs) {
        lines.push('#EXTINF:-1,' + (s.artist ? s.artist + ' - ' : '') + s.title);
        lines.push('https://music.youtube.com/watch?v=' + encodeURIComponent(s.videoId));
      }
      const blob = new Blob([lines.join('\\n') + '\\n'], { type: 'audio/x-mpegurl' });
      const a = Object.assign(document.createElement('a'), { href: URL.createObjectURL(blob), download: (data.name || 'playlist') + '.m3u8' });
      a.click();
    });
  </script>
</body>
</html>`;
}

async function api(req, res, url) {
  if (url.pathname.startsWith('/api/shared-playlists')) return handleSharedPlaylistsApi(req, res, url);
  if (url.pathname.startsWith('/api/auth/')) return auth.handle(req, res, url);
  // Never pass client-supplied identity headers to the worker.
  const headers = new Headers();
  for (const key of ['origin', 'content-type', 'x-blynx-backup-key']) {
    if (req.headers[key]) headers.set(key, req.headers[key]);
  }
  const sessionUser = auth.authenticate(req);
  if (sessionUser) {
    headers.set('oai-authenticated-user-id', sessionUser.id);
    headers.set('oai-authenticated-user-email', sessionUser.email);
  } else if (accounts && req.headers['x-blynx-user']) {
    headers.set('oai-authenticated-user-id', req.headers['x-blynx-user']);
  }
  const body = ['POST','PUT'].includes(req.method) ? Readable.toWeb(req) : undefined;
  const result = await worker.fetch(new Request(url, { method: req.method, headers, body, duplex: 'half' }), { DB });
  res.writeHead(result.status, Object.fromEntries(result.headers));
  if (!result.body) return res.end();
  Readable.fromWeb(result.body).on('error', () => res.destroy()).pipe(res);
}

const types = { '.apk':'application/vnd.android.package-archive', '.css':'text/css', '.js':'text/javascript',
  '.html':'text/html', '.svg':'image/svg+xml', '.png':'image/png', '.webp':'image/webp', '.woff2':'font/woff2',
  '.zip':'application/zip', '.json':'application/json', '.txt':'text/plain', '.md':'text/markdown; charset=utf-8', '.wasm':'application/wasm' };
function manifest() {
  try { return JSON.parse(readFileSync(join(data, 'android.json'), 'utf8')); }
  catch (e) { if (e.code !== 'ENOENT') throw e; return null; }
}
function serve(req, res, file, download = false) {
  const stat = statSync(file, { throwIfNoEntry: false });
  if (!stat?.isFile()) return res.writeHead(404).end('Not found');
  if (download) {
    res.setHeader('Content-Disposition', `attachment; filename="${file.split('/').pop()}"`);
    res.setHeader('Cache-Control', 'public, max-age=31536000, immutable');
  }
  res.setHeader('Content-Type', types[extname(file)] || 'application/octet-stream');
  res.setHeader('Content-Length', stat.size);
  if (req.method === 'HEAD') return res.end();
  const stream = createReadStream(file);
  res.on('close', () => stream.destroy());
  stream.on('error', () => res.destroy()).pipe(res);
}
async function route(req, res) {
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Referrer-Policy', 'no-referrer');
  if (!req.url || !req.url.startsWith('/') || req.url.startsWith('//')) return res.writeHead(400).end();
  const url = new URL(requestOrigin(req, origin) + req.url);
  let path;
  try { path = decodeURIComponent(url.pathname); } catch { return res.writeHead(400).end(); }
  if (!path.startsWith('/') || /[\\\x00-\x1f]/.test(path) || path.split('/').includes('..')) return res.writeHead(400).end();
  if (path.startsWith('/api/')) return api(req, res, url);
  if (!['GET','HEAD'].includes(req.method)) return res.writeHead(405).end();
  if (path === '/updates/android.json') {
    const current = manifest();
    if (!current) return res.writeHead(503, {'Retry-After': '60'}).end('Waiting for a verified release');
    return res.writeHead(200, {'Content-Type':'application/json'}).end(JSON.stringify(current));
  }
  if (path === '/updates/changelog.md') {
    const custom = join(data, 'changelog.md');
    if (statSync(custom, { throwIfNoEntry: false })?.isFile()) return serve(req, res, custom);
    return serve(req, res, join(base, 'public', 'updates', 'changelog.md'));
  }
  const asset = path.match(/^\/updates\/files\/(v\d+\.\d+\.\d+)\/(SHA256SUMS\.txt|Blynx-Music-\1-(?:arm64-v8a|universal|android-tv)\.apk)$/);
  if (asset) return serve(req, res, join(data, 'files', asset[1], asset[2]), true);
  const alias = path.match(/^\/downloads\/android\/(arm64-v8a\.apk|universal\.apk|android-tv\.apk|SHA256SUMS\.txt)$/);
  if (alias) {
    const current = manifest();
    if (!current) return res.writeHead(302, { Location: 'https://github.com/updaown-hecker/Blynx-Music/releases' }).end();
    const tag = current.tag_name;
    const name = alias[1].endsWith('.apk') ? `Blynx-Music-${tag}-${alias[1]}` : alias[1];
    return res.writeHead(302, { Location: `/updates/files/${tag}/${name}` }).end();
  }
  if (path === '/' || path === '/index.html') {
    const html = readFileSync(join(base, 'public/index.html'), 'utf8').replaceAll('{{tag}}', manifest()?.tag_name || 'GitHub releases');
    return res.writeHead(200, {'Content-Type':'text/html; charset=utf-8'}).end(html);
  }
  if (path === '/changelog' || path === '/changelog/') {
    return serve(req, res, join(base, 'public/changelog.html'));
  }
  const sharedMatch = path.match(/^\/p\/([A-Za-z0-9_-]{4,24})$/);
  if (sharedMatch) {
    const row = db.prepare('SELECT id, name, cover, songs_json, created_at FROM shared_playlists WHERE id = ?').get(sharedMatch[1]);
    if (!row) return res.writeHead(404, { 'Content-Type': 'text/plain' }).end('Shared playlist not found');
    const html = renderSharedPlaylistPage(row, requestOrigin(req, origin));
    return res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' }).end(html);
  }
  if (path === '/LICENSE') return serve(req, res, join(base, '../../LICENSE'));
  if (/^\/(player|devices|together|pair|remote|backup)$/.test(path)) return res.writeHead(308, { Location: path + '/' + url.search }).end();
  if (path === '/signin-with-chatgpt') {
    return res.writeHead(302, { Location: '/signin' + url.search }).end();
  }
  if (path === '/signin' || path === '/signin/') {
    return serve(req, res, join(base, 'public/signin.html'));
  }
  if (path.endsWith('/')) path += 'index.html';
  let root = resolve(base, 'public');
  if (path.startsWith('/player/')) { root = resolve(base, '../app/dist'); path = path.slice(7); }
  else if (/^\/(devices|together|pair|remote|backup)\//.test(path)) root = resolve(base, '../hosting/pages');
  const file = resolve(root, '.' + path);
  if (!file.startsWith(root + sep)) return res.writeHead(404).end();
  return serve(req, res, file);
}
createServer((req, res) => route(req, res).catch(() => {
  if (!res.headersSent) res.writeHead(500);
  res.end();
})).listen(Number(process.env.PORT || 8080), process.env.HOST || '127.0.0.1');

function refresh() {
  execFile('python3', [join(base, 'sync.py')], { timeout: 540000 }, (error, stdout, stderr) => {
    if (error) console.error('Release check failed; keeping cached version.', stderr);
    else console.log(stdout.trim());
    setTimeout(refresh, 600000);
  });
}
if (process.env.BLYNX_SKIP_SYNC !== '1') refresh();
