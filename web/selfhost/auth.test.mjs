import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { spawn } from 'node:child_process';
import { createHash, randomBytes } from 'node:crypto';
import { request as httpRequest } from 'node:http';
import { fileURLToPath } from 'node:url';

const dir = fileURLToPath(new URL('.', import.meta.url));

async function startServer() {
  const dataDir = mkdtempSync(join(tmpdir(), 'blynx-auth-test-'));
  const port = 18000 + Math.floor(Math.random() * 10000);
  const child = spawn(process.execPath, [join(dir, 'server.mjs')], {
    cwd: dir,
    env: {
      ...process.env,
      HOST: '127.0.0.1',
      PORT: String(port),
      BLYNX_DATA: dataDir,
      BLYNX_SKIP_SYNC: '1',
    },
    stdio: ['ignore', 'pipe', 'pipe'],
  });
  const base = `http://127.0.0.1:${port}`;
  for (let i = 0; i < 40; i++) {
    try {
      const res = await fetch(base + '/api/auth/me');
      if (res.ok) return { base, child, dataDir };
    } catch {}
    await new Promise(r => setTimeout(r, 100));
  }
  child.kill();
  throw new Error('Server did not start in time');
}

function extractCookiePair(setCookieHeader) {
  assert.ok(setCookieHeader, 'Expected Set-Cookie header');
  return setCookieHeader.split(';')[0];
}

test('self-hosted auth, cloud backup, and web sync end-to-end', async t => {
  const { base, child, dataDir } = await startServer();
  t.after(() => {
    child.kill();
    rmSync(dataDir, { recursive: true, force: true });
  });

  // 1. /signin serves HTML, /signin-with-chatgpt redirects, /backup/ serves backup page
  const signinRes = await fetch(base + '/signin');
  assert.equal(signinRes.status, 200);
  assert.match(await signinRes.text(), /Sign in to Blynx Music/);

  const legacyRes = await fetch(base + '/signin-with-chatgpt?return_to=%2Fbackup%2F', { redirect: 'manual' });
  assert.equal(legacyRes.status, 302);
  assert.equal(legacyRes.headers.get('location'), '/signin?return_to=%2Fbackup%2F');

  const backupPage = await fetch(base + '/backup/');
  assert.equal(backupPage.status, 200);
  assert.match(await backupPage.text(), /Android backup/);

  // 2. Spoofed headers must not authenticate
  const spoofRes = await fetch(base + '/api/android-backup/meta', {
    headers: { 'oai-authenticated-user-id': 'attacker', 'x-blynx-user': 'attacker' },
  });
  assert.equal(spoofRes.status, 401);

  // 3. Cross-origin signup blocked (CSRF)
  const csrfRes = await fetch(base + '/api/auth/signup', {
    method: 'POST',
    headers: { origin: 'https://evil.example', 'content-type': 'application/json' },
    body: JSON.stringify({ email: 'user@example.com', password: 'password123' }),
  });
  assert.equal(csrfRes.status, 403);

  // 4. Short password rejected
  const shortPw = await fetch(base + '/api/auth/signup', {
    method: 'POST',
    headers: { origin: base, 'content-type': 'application/json' },
    body: JSON.stringify({ email: 'user@example.com', password: 'short' }),
  });
  assert.equal(shortPw.status, 400);

  // 5. Signup over HTTP sets blynx_session with HttpOnly + SameSite=Lax (no Secure)
  const signupRes = await fetch(base + '/api/auth/signup', {
    method: 'POST',
    headers: { origin: base, 'content-type': 'application/json' },
    body: JSON.stringify({ email: 'User@Example.com', password: 'correct-horse-battery' }),
  });
  assert.equal(signupRes.status, 201);
  const signupBody = await signupRes.json();
  assert.deepEqual(signupBody, { signedIn: true, email: 'user@example.com' });
  const httpSetCookie = signupRes.headers.get('set-cookie');
  assert.match(httpSetCookie, /^blynx_session=/);
  assert.match(httpSetCookie, /HttpOnly/);
  assert.match(httpSetCookie, /SameSite=Lax/);
  assert.doesNotMatch(httpSetCookie, /;\s*Secure/);
  const cookie = extractCookiePair(httpSetCookie);

  // 6. Duplicate signup returns 409
  const dupRes = await fetch(base + '/api/auth/signup', {
    method: 'POST',
    headers: { origin: base, 'content-type': 'application/json' },
    body: JSON.stringify({ email: 'user@example.com', password: 'another-password-123' }),
  });
  assert.equal(dupRes.status, 409);

  // 7. /api/auth/me and /api/android-backup/meta work with cookie
  const meRes = await fetch(base + '/api/auth/me', { headers: { cookie } });
  assert.deepEqual(await meRes.json(), { signedIn: true, email: 'user@example.com' });

  const metaRes = await fetch(base + '/api/android-backup/meta', { headers: { cookie } });
  assert.equal(metaRes.status, 200);
  assert.deepEqual(await metaRes.json(), { revision: 0, savedAt: null, accountLabel: 'user@example.com' });

  // 8. Connect Android device & upload/download backup using device key (no browser cookie)
  const deviceToken = randomBytes(32).toString('hex');
  const tokenHash = createHash('sha256').update(deviceToken).digest('hex');
  const connectRes = await fetch(base + '/api/android-backup/connect', {
    method: 'POST',
    headers: { cookie, origin: base, 'content-type': 'application/json' },
    body: JSON.stringify({ tokenHash }),
  });
  assert.equal(connectRes.status, 200);
  assert.deepEqual(await connectRes.json(), { connected: true });

  const backupDoc = { version: 1, settings: { theme: 'dark' }, library: { playlists: [] }, history: [] };
  const putBackup = await fetch(base + '/api/android-backup', {
    method: 'PUT',
    headers: { 'x-blynx-backup-key': deviceToken, 'content-type': 'application/json' },
    body: JSON.stringify({ revision: 0, document: backupDoc }),
  });
  assert.equal(putBackup.status, 200);
  const putResult = await putBackup.json();
  assert.equal(putResult.revision, 1);

  const getBackup = await fetch(base + '/api/android-backup', { headers: { cookie } });
  assert.equal(getBackup.status, 200);
  const downloaded = await getBackup.json();
  assert.equal(downloaded.settings.theme, 'dark');

  // 9. Web sync works with session cookie
  const profile = 'a'.repeat(64);
  const syncPut = await fetch(base + `/api/blynx-sync/${profile}`, {
    method: 'PUT',
    headers: { cookie, origin: base, 'content-type': 'application/json' },
    body: JSON.stringify({ revision: 0, state: { 'opentune:sidebar-collapsed': '1' } }),
  });
  assert.equal(syncPut.status, 200);
  const syncGet = await fetch(base + `/api/blynx-sync/${profile}`, { headers: { cookie } });
  assert.equal(syncGet.status, 200);
  assert.deepEqual(await syncGet.json(), { revision: 1, state: { 'opentune:sidebar-collapsed': '1' } });

  // 10. Logout invalidates session in SQLite
  const logoutRes = await fetch(base + '/api/auth/logout', {
    method: 'POST',
    headers: { cookie, origin: base },
  });
  assert.equal(logoutRes.status, 200);
  const afterLogout = await fetch(base + '/api/android-backup/meta', { headers: { cookie } });
  assert.equal(afterLogout.status, 401);

  // 11. Login over HTTPS (proxied) sets __Host-blynx_session with Secure
  const badLogin = await fetch(base + '/api/auth/login', {
    method: 'POST',
    headers: { origin: base, 'content-type': 'application/json' },
    body: JSON.stringify({ email: 'user@example.com', password: 'wrong-password' }),
  });
  assert.equal(badLogin.status, 401);

  const httpsOrigin = 'https://music.blynx.vip';
  const httpsRes = await new Promise((resolve, reject) => {
    const payload = JSON.stringify({ email: 'user@example.com', password: 'correct-horse-battery' });
    const req = httpRequest(base + '/api/auth/login', {
      method: 'POST',
      headers: {
        host: 'music.blynx.vip',
        'x-forwarded-proto': 'https',
        origin: httpsOrigin,
        'content-type': 'application/json',
        'content-length': Buffer.byteLength(payload),
      },
    }, res => {
      res.resume();
      res.on('end', () => resolve({ status: res.statusCode, setCookie: res.headers['set-cookie'] }));
    });
    req.on('error', reject);
    req.end(payload);
  });
  assert.equal(httpsRes.status, 200);
  const httpsCookie = Array.isArray(httpsRes.setCookie) ? httpsRes.setCookie[0] : httpsRes.setCookie;
  assert.match(httpsCookie, /^__Host-blynx_session=/);
  assert.match(httpsCookie, /HttpOnly/);
  assert.match(httpsCookie, /SameSite=Lax/);
  assert.match(httpsCookie, /Secure/);
});
