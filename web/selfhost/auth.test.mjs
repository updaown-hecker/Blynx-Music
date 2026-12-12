import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { spawn } from 'node:child_process';
import { createHash, randomBytes } from 'node:crypto';
import { createServer, request as httpRequest } from 'node:http';
import { fileURLToPath } from 'node:url';

const dir = fileURLToPath(new URL('.', import.meta.url));

async function startMockGoogle() {
  const seen = { tokenParams: null };
  const server = createServer((req, res) => {
    if (req.url === '/token' && req.method === 'POST') {
      const chunks = [];
      req.on('data', c => chunks.push(c));
      req.on('end', () => {
        const params = new URLSearchParams(Buffer.concat(chunks).toString('utf8'));
        seen.tokenParams = Object.fromEntries(params.entries());
        res.writeHead(200, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ access_token: 'mock-google-access-token' }));
      });
      return;
    }
    if (req.url === '/userinfo' && req.method === 'GET') {
      if (req.headers.authorization !== 'Bearer mock-google-access-token') {
        res.writeHead(401).end();
        return;
      }
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({
        sub: '109876543210987654321',
        email: 'BlynxUser@gmail.com',
        email_verified: true,
      }));
      return;
    }
    res.writeHead(404).end();
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  return { server, base: `http://127.0.0.1:${port}`, seen };
}

async function startServer(googleBase) {
  const dataDir = mkdtempSync(join(tmpdir(), 'blynx-google-auth-test-'));
  const port = 18000 + Math.floor(Math.random() * 10000);
  const child = spawn(process.execPath, [join(dir, 'server.mjs')], {
    cwd: dir,
    env: {
      ...process.env,
      HOST: '127.0.0.1',
      PORT: String(port),
      BLYNX_DATA: dataDir,
      BLYNX_SKIP_SYNC: '1',
      GOOGLE_TOKEN_URL: `${googleBase}/token`,
      GOOGLE_USERINFO_URL: `${googleBase}/userinfo`,
      GOOGLE_CLIENT_ID: '',
      GOOGLE_CLIENT_SECRET: '',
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

function getSetCookies(res) {
  return typeof res.headers.getSetCookie === 'function'
    ? res.headers.getSetCookie()
    : (res.headers.get('set-cookie') ? [res.headers.get('set-cookie')] : []);
}

function findCookiePair(setCookies, prefix) {
  const hit = setCookies.find(c => c.startsWith(prefix + '='));
  assert.ok(hit, `Expected Set-Cookie starting with ${prefix}=`);
  return { raw: hit, pair: hit.split(';')[0] };
}

test('Google OAuth 2.0 (PKCE), Cloud Backup, and Web Sync end-to-end', async t => {
  const google = await startMockGoogle();
  const { base, child, dataDir } = await startServer(google.base);
  t.after(() => {
    child.kill();
    google.server.close();
    rmSync(dataDir, { recursive: true, force: true });
  });

  // 1. /signin serves Google Sign-In page, /signin-with-chatgpt redirects, /backup/ serves backup page
  const signinRes = await fetch(base + '/signin');
  assert.equal(signinRes.status, 200);
  assert.match(await signinRes.text(), /Continue with Google/);

  const legacyRes = await fetch(base + '/signin-with-chatgpt?return_to=%2Fbackup%2F', { redirect: 'manual' });
  assert.equal(legacyRes.status, 302);
  assert.equal(legacyRes.headers.get('location'), '/signin?return_to=%2Fbackup%2F');

  const backupPage = await fetch(base + '/backup/');
  assert.equal(backupPage.status, 200);
  assert.match(await backupPage.text(), /Sign in with Google/);

  // 2. Spoofed headers must not authenticate
  const spoofRes = await fetch(base + '/api/android-backup/meta', {
    headers: { 'oai-authenticated-user-id': 'attacker', 'x-blynx-user': 'attacker' },
  });
  assert.equal(spoofRes.status, 401);

  // 3. Before credentials exist, googleConfigured is false and start redirects with not_configured
  const meBefore = await (await fetch(base + '/api/auth/me')).json();
  assert.deepEqual(meBefore, { signedIn: false, googleConfigured: false });
  const unconf = await fetch(base + '/api/auth/google/start?return_to=%2Fbackup%2F', { redirect: 'manual' });
  assert.equal(unconf.status, 302);
  assert.match(unconf.headers.get('location'), /^\/signin\?error=not_configured/);

  // 4. Write google-oauth.env (hot-loaded without restarting server)
  writeFileSync(
    join(dataDir, 'google-oauth.env'),
    'GOOGLE_CLIENT_ID=test-client-id.apps.googleusercontent.com\nGOOGLE_CLIENT_SECRET=test-client-secret\n',
    { mode: 0o600 }
  );
  const meAfter = await (await fetch(base + '/api/auth/me')).json();
  assert.deepEqual(meAfter, { signedIn: false, googleConfigured: true });

  // 5. Start Google OAuth with return_to preserving Android linking hash
  const deviceToken = randomBytes(32).toString('hex');
  const tokenHash = createHash('sha256').update(deviceToken).digest('hex');
  const returnTo = `/backup/#${tokenHash}`;
  const startRes = await fetch(
    base + '/api/auth/google/start?return_to=' + encodeURIComponent(returnTo),
    { redirect: 'manual' }
  );
  assert.equal(startRes.status, 302);
  const authUrl = new URL(startRes.headers.get('location'));
  assert.equal(authUrl.origin + authUrl.pathname, 'https://accounts.google.com/o/oauth2/v2/auth');
  assert.equal(authUrl.searchParams.get('client_id'), 'test-client-id.apps.googleusercontent.com');
  assert.equal(authUrl.searchParams.get('redirect_uri'), base + '/api/auth/google/callback');
  assert.equal(authUrl.searchParams.get('code_challenge_method'), 'S256');
  const state = authUrl.searchParams.get('state');
  const codeChallenge = authUrl.searchParams.get('code_challenge');
  assert.ok(state && codeChallenge);

  const stateCookie = findCookiePair(getSetCookies(startRes), 'blynx_oauth_state');
  assert.match(stateCookie.raw, /HttpOnly/);
  assert.match(stateCookie.raw, /SameSite=Lax/);

  // 6. Callback with wrong state cookie is rejected (CSRF protection)
  const badCb = await fetch(base + `/api/auth/google/callback?code=abc&state=${encodeURIComponent(state)}`, {
    redirect: 'manual',
    headers: { cookie: 'blynx_oauth_state=wrong-state-value-1234567890123456789012345' },
  });
  assert.equal(badCb.status, 302);
  assert.equal(badCb.headers.get('location'), '/signin?error=invalid_state');

  // 7. Callback with valid state + code exchanges PKCE verifier and signs in
  const cbRes = await fetch(base + `/api/auth/google/callback?code=valid-code&state=${encodeURIComponent(state)}`, {
    redirect: 'manual',
    headers: { cookie: stateCookie.pair },
  });
  assert.equal(cbRes.status, 302);
  assert.equal(cbRes.headers.get('location'), returnTo);
  assert.equal(google.seen.tokenParams.code, 'valid-code');
  assert.equal(google.seen.tokenParams.client_secret, 'test-client-secret');
  const derivedChallenge = createHash('sha256').update(google.seen.tokenParams.code_verifier).digest('base64url');
  assert.equal(derivedChallenge, codeChallenge);

  const sessionCookie = findCookiePair(getSetCookies(cbRes), 'blynx_session');
  assert.match(sessionCookie.raw, /HttpOnly/);
  assert.match(sessionCookie.raw, /SameSite=Lax/);
  assert.doesNotMatch(sessionCookie.raw, /;\s*Secure/);

  // 8. Replaying the same state fails
  const replayCb = await fetch(base + `/api/auth/google/callback?code=valid-code&state=${encodeURIComponent(state)}`, {
    redirect: 'manual',
    headers: { cookie: stateCookie.pair },
  });
  assert.equal(replayCb.status, 302);
  assert.equal(replayCb.headers.get('location'), '/signin?error=expired');

  // 9. Session works for /api/auth/me, Cloud Backup connect/upload/download, and Web Sync
  const meSigned = await (await fetch(base + '/api/auth/me', { headers: { cookie: sessionCookie.pair } })).json();
  assert.deepEqual(meSigned, { signedIn: true, email: 'blynxuser@gmail.com', googleConfigured: true });

  const metaRes = await fetch(base + '/api/android-backup/meta', { headers: { cookie: sessionCookie.pair } });
  assert.equal(metaRes.status, 200);
  assert.deepEqual(await metaRes.json(), { revision: 0, savedAt: null, accountLabel: 'blynxuser@gmail.com' });

  const connectRes = await fetch(base + '/api/android-backup/connect', {
    method: 'POST',
    headers: { cookie: sessionCookie.pair, origin: base, 'content-type': 'application/json' },
    body: JSON.stringify({ tokenHash }),
  });
  assert.equal(connectRes.status, 200);

  const backupDoc = { version: 1, settings: { theme: 'dark' }, library: { playlists: [] }, history: [] };
  const putBackup = await fetch(base + '/api/android-backup', {
    method: 'PUT',
    headers: { 'x-blynx-backup-key': deviceToken, 'content-type': 'application/json' },
    body: JSON.stringify({ revision: 0, document: backupDoc }),
  });
  assert.equal(putBackup.status, 200);

  const getBackup = await fetch(base + '/api/android-backup', { headers: { cookie: sessionCookie.pair } });
  assert.equal(getBackup.status, 200);
  assert.equal((await getBackup.json()).settings.theme, 'dark');

  const profile = 'a'.repeat(64);
  const syncPut = await fetch(base + `/api/blynx-sync/${profile}`, {
    method: 'PUT',
    headers: { cookie: sessionCookie.pair, origin: base, 'content-type': 'application/json' },
    body: JSON.stringify({ revision: 0, state: { 'opentune:sidebar-collapsed': '1' } }),
  });
  assert.equal(syncPut.status, 200);

  // 10. Logout invalidates session
  const logoutRes = await fetch(base + '/api/auth/logout', {
    method: 'POST',
    headers: { cookie: sessionCookie.pair, origin: base },
  });
  assert.equal(logoutRes.status, 200);
  const afterLogout = await fetch(base + '/api/android-backup/meta', { headers: { cookie: sessionCookie.pair } });
  assert.equal(afterLogout.status, 401);

  // 11. Proxied HTTPS sets __Host-blynx_oauth_state with Secure and https://music.blynx.vip redirect_uri
  const httpsStart = await new Promise((resolve, reject) => {
    const req = httpRequest(base + '/api/auth/google/start', {
      method: 'GET',
      headers: { host: 'music.blynx.vip', 'x-forwarded-proto': 'https' },
    }, res => {
      res.resume();
      res.on('end', () => resolve({
        status: res.statusCode,
        location: res.headers.location,
        setCookie: res.headers['set-cookie'],
      }));
    });
    req.on('error', reject);
    req.end();
  });
  assert.equal(httpsStart.status, 302);
  const httpsAuthUrl = new URL(httpsStart.location);
  assert.equal(httpsAuthUrl.searchParams.get('redirect_uri'), 'https://music.blynx.vip/api/auth/google/callback');
  const httpsCookie = Array.isArray(httpsStart.setCookie) ? httpsStart.setCookie[0] : httpsStart.setCookie;
  assert.match(httpsCookie, /^__Host-blynx_oauth_state=/);
  assert.match(httpsCookie, /HttpOnly/);
  assert.match(httpsCookie, /SameSite=Lax/);
  assert.match(httpsCookie, /Secure/);
});
