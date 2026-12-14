import { createServer } from 'node:http';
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
const DB = { prepare(sql) {
  const stmt = db.prepare(sql);
  return { bind: (...values) => ({ first: () => stmt.get(...values), run: () => ({ meta: stmt.run(...values) }) }) };
} };
const auth = createAuth(db, { dataDir: data });

async function api(req, res, url) {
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
