import { createHash, randomBytes, timingSafeEqual } from 'node:crypto';
import { readFileSync, statSync } from 'node:fs';
import { join } from 'node:path';

const SESSION_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const SESSION_MAX_AGE_S = Math.floor(SESSION_TTL_MS / 1000);
const OAUTH_STATE_TTL_MS = 10 * 60 * 1000;
const OAUTH_STATE_MAX_AGE_S = Math.floor(OAUTH_STATE_TTL_MS / 1000);
const GOOGLE_AUTH_URL = 'https://accounts.google.com/o/oauth2/v2/auth';
const GOOGLE_TOKEN_URL = process.env.GOOGLE_TOKEN_URL || 'https://oauth2.googleapis.com/token';
const GOOGLE_USERINFO_URL = process.env.GOOGLE_USERINFO_URL || 'https://openidconnect.googleapis.com/v1/userinfo';

function sha256Hex(value) {
  return createHash('sha256').update(value).digest('hex');
}

function sha256Base64Url(value) {
  return createHash('sha256').update(value).digest('base64url');
}

function safeEqual(a, b) {
  const bufA = Buffer.from(String(a || ''));
  const bufB = Buffer.from(String(b || ''));
  return bufA.length > 0 && bufA.length === bufB.length && timingSafeEqual(bufA, bufB);
}

export function isHttpsRequest(req) {
  if (req.socket?.encrypted) return true;
  const proto = String(req.headers['x-forwarded-proto'] || '').split(',')[0].trim().toLowerCase();
  if (proto === 'https') return true;
  const cfVisitor = String(req.headers['cf-visitor'] || '');
  if (cfVisitor.includes('"https"')) return true;
  return false;
}

export function requestOrigin(req, fallbackOrigin = 'https://music.blynx.vip') {
  const host = String(req.headers.host || '').trim();
  if (/^[a-z0-9.-]+(?::\d{1,5})?$/i.test(host)) {
    return `${isHttpsRequest(req) ? 'https' : 'http'}://${host}`;
  }
  return fallbackOrigin;
}

export function sanitizeReturnTo(value, fallback = '/backup/') {
  if (typeof value !== 'string') return fallback;
  const trimmed = value.trim();
  if (!trimmed.startsWith('/') || trimmed.startsWith('//') || /[\r\n\x00-\x1f\\]/.test(trimmed)) {
    return fallback;
  }
  return trimmed;
}

function parseCookies(header) {
  const out = Object.create(null);
  if (!header) return out;
  for (const part of String(header).split(';')) {
    const idx = part.indexOf('=');
    if (idx <= 0) continue;
    const key = part.slice(0, idx).trim();
    const val = part.slice(idx + 1).trim();
    if (key && !(key in out)) out[key] = val;
  }
  return out;
}

function parseEnvFile(text) {
  const env = Object.create(null);
  for (const rawLine of text.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line || line.startsWith('#')) continue;
    const idx = line.indexOf('=');
    if (idx <= 0) continue;
    const key = line.slice(0, idx).trim();
    let val = line.slice(idx + 1).trim();
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1);
    }
    env[key] = val;
  }
  return env;
}

function sendJson(res, status, data, extraHeaders = {}) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'private, no-store',
    ...extraHeaders,
  });
  res.end(body);
}

function redirect(res, location, extraHeaders = {}) {
  res.writeHead(302, {
    Location: location,
    'Cache-Control': 'private, no-store',
    ...extraHeaders,
  });
  res.end();
}

export function createAuth(db, { dataDir } = {}) {
  db.exec(`
    PRAGMA foreign_keys = ON;
    CREATE TABLE IF NOT EXISTS users (
      id TEXT PRIMARY KEY,
      email TEXT NOT NULL UNIQUE,
      password_hash TEXT NOT NULL DEFAULT '',
      password_salt TEXT NOT NULL DEFAULT '',
      created_at INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS sessions (
      token_hash TEXT PRIMARY KEY,
      user_id TEXT NOT NULL,
      expires_at INTEGER NOT NULL,
      created_at INTEGER NOT NULL,
      FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
    );
    CREATE INDEX IF NOT EXISTS sessions_user_idx ON sessions(user_id);
    CREATE INDEX IF NOT EXISTS sessions_expires_idx ON sessions(expires_at);
    CREATE TABLE IF NOT EXISTS oauth_states (
      state_hash TEXT PRIMARY KEY,
      code_verifier TEXT NOT NULL,
      return_to TEXT NOT NULL,
      expires_at INTEGER NOT NULL
    );
    CREATE INDEX IF NOT EXISTS oauth_states_expires_idx ON oauth_states(expires_at);
  `);

  const stmtUpsertUser = db.prepare(`
    INSERT INTO users (id, email, password_hash, password_salt, created_at)
    VALUES (?, ?, '', '', ?)
    ON CONFLICT(id) DO UPDATE SET email = excluded.email
  `);
  const stmtFindUserByEmail = db.prepare('SELECT id, email FROM users WHERE email = ?');
  const stmtInsertSession = db.prepare(
    'INSERT INTO sessions (token_hash, user_id, expires_at, created_at) VALUES (?, ?, ?, ?)'
  );
  const stmtFindSession = db.prepare(`
    SELECT u.id AS id, u.email AS email, s.expires_at AS expires_at
    FROM sessions s
    JOIN users u ON u.id = s.user_id
    WHERE s.token_hash = ? AND s.expires_at > ?
  `);
  const stmtDeleteSession = db.prepare('DELETE FROM sessions WHERE token_hash = ?');
  const stmtPruneSessions = db.prepare('DELETE FROM sessions WHERE expires_at <= ?');
  const stmtInsertState = db.prepare(
    'INSERT INTO oauth_states (state_hash, code_verifier, return_to, expires_at) VALUES (?, ?, ?, ?)'
  );
  const stmtFindState = db.prepare(
    'SELECT code_verifier, return_to, expires_at FROM oauth_states WHERE state_hash = ? AND expires_at > ?'
  );
  const stmtDeleteState = db.prepare('DELETE FROM oauth_states WHERE state_hash = ?');
  const stmtPruneStates = db.prepare('DELETE FROM oauth_states WHERE expires_at <= ?');

  let cachedEnvMtime = -1;
  let cachedFileEnv = {};
  function getGoogleConfig() {
    let clientId = (process.env.GOOGLE_CLIENT_ID || '').trim();
    let clientSecret = (process.env.GOOGLE_CLIENT_SECRET || '').trim();
    if ((!clientId || !clientSecret) && dataDir) {
      const envPath = join(dataDir, 'google-oauth.env');
      const stat = statSync(envPath, { throwIfNoEntry: false });
      if (stat?.isFile()) {
        if (stat.mtimeMs !== cachedEnvMtime) {
          cachedFileEnv = parseEnvFile(readFileSync(envPath, 'utf8'));
          cachedEnvMtime = stat.mtimeMs;
        }
        clientId = clientId || (cachedFileEnv.GOOGLE_CLIENT_ID || '').trim();
        clientSecret = clientSecret || (cachedFileEnv.GOOGLE_CLIENT_SECRET || '').trim();
      } else {
        cachedEnvMtime = -1;
        cachedFileEnv = {};
      }
    }
    if (!clientId || !clientSecret) return null;
    return { clientId, clientSecret };
  }

  function cookieName(req, baseName) {
    return isHttpsRequest(req) ? `__Host-${baseName}` : baseName;
  }

  function buildCookie(req, baseName, value, maxAge) {
    const https = isHttpsRequest(req);
    const name = cookieName(req, baseName);
    const parts = [`${name}=${value}`, 'Path=/', 'HttpOnly', 'SameSite=Lax', `Max-Age=${maxAge}`];
    if (https) parts.push('Secure');
    return parts.join('; ');
  }

  function clearCookieHeaders(req, baseName) {
    const list = [buildCookie(req, baseName, '', 0)];
    if (isHttpsRequest(req)) {
      list.push(`${baseName}=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0`);
    }
    return list;
  }

  function readCookie(req, baseName) {
    const cookies = parseCookies(req.headers.cookie);
    const val = cookies[cookieName(req, baseName)];
    return typeof val === 'string' && val.length >= 32 && val.length <= 128 ? val : null;
  }

  function createSession(userId) {
    const now = Date.now();
    stmtPruneSessions.run(now);
    const token = randomBytes(32).toString('base64url');
    stmtInsertSession.run(sha256Hex(token), userId, now + SESSION_TTL_MS, now);
    return token;
  }

  function authenticate(req) {
    const token = readCookie(req, 'blynx_session');
    if (!token) return null;
    const row = stmtFindSession.get(sha256Hex(token), Date.now());
    if (!row) return null;
    return { id: row.id, email: row.email };
  }

  async function handle(req, res, url) {
    const route = url.pathname.slice('/api/auth'.length);
    const googleConfigured = Boolean(getGoogleConfig());

    if (route === '/me') {
      if (req.method !== 'GET') return sendJson(res, 405, { error: 'Method unavailable' });
      const user = authenticate(req);
      return sendJson(
        res,
        200,
        user
          ? { signedIn: true, email: user.email, googleConfigured }
          : { signedIn: false, googleConfigured }
      );
    }

    if (route === '/logout') {
      if (req.method !== 'POST') return sendJson(res, 405, { error: 'Method unavailable' });
      if (req.headers.origin !== url.origin) {
        return sendJson(res, 403, { error: 'Same-origin request required' });
      }
      const token = readCookie(req, 'blynx_session');
      if (token) stmtDeleteSession.run(sha256Hex(token));
      return sendJson(res, 200, { signedIn: false }, { 'Set-Cookie': clearCookieHeaders(req, 'blynx_session') });
    }

    if (route === '/google/start') {
      if (req.method !== 'GET') return sendJson(res, 405, { error: 'Method unavailable' });
      const returnTo = sanitizeReturnTo(url.searchParams.get('return_to'), '/backup/');
      const config = getGoogleConfig();
      if (!config) {
        return redirect(res, `/signin?error=not_configured&return_to=${encodeURIComponent(returnTo)}`);
      }
      const now = Date.now();
      stmtPruneStates.run(now);
      const state = randomBytes(32).toString('base64url');
      const codeVerifier = randomBytes(32).toString('base64url');
      const codeChallenge = sha256Base64Url(codeVerifier);
      stmtInsertState.run(sha256Hex(state), codeVerifier, returnTo, now + OAUTH_STATE_TTL_MS);

      const authUrl = new URL(GOOGLE_AUTH_URL);
      authUrl.searchParams.set('client_id', config.clientId);
      authUrl.searchParams.set('redirect_uri', `${url.origin}/api/auth/google/callback`);
      authUrl.searchParams.set('response_type', 'code');
      authUrl.searchParams.set('scope', 'openid email profile');
      authUrl.searchParams.set('state', state);
      authUrl.searchParams.set('code_challenge', codeChallenge);
      authUrl.searchParams.set('code_challenge_method', 'S256');
      authUrl.searchParams.set('prompt', 'select_account');

      return redirect(res, authUrl.toString(), {
        'Set-Cookie': buildCookie(req, 'blynx_oauth_state', state, OAUTH_STATE_MAX_AGE_S),
      });
    }

    if (route === '/google/callback') {
      if (req.method !== 'GET') return sendJson(res, 405, { error: 'Method unavailable' });
      const clearState = clearCookieHeaders(req, 'blynx_oauth_state');
      const config = getGoogleConfig();
      if (!config) {
        return redirect(res, '/signin?error=not_configured', { 'Set-Cookie': clearState });
      }
      if (url.searchParams.get('error')) {
        return redirect(res, '/signin?error=cancelled', { 'Set-Cookie': clearState });
      }
      const code = url.searchParams.get('code') || '';
      const state = url.searchParams.get('state') || '';
      const stateCookie = readCookie(req, 'blynx_oauth_state');
      if (!code || !state || !stateCookie || !safeEqual(state, stateCookie)) {
        return redirect(res, '/signin?error=invalid_state', { 'Set-Cookie': clearState });
      }
      const stateHash = sha256Hex(state);
      const saved = stmtFindState.get(stateHash, Date.now());
      stmtDeleteState.run(stateHash);
      if (!saved) {
        return redirect(res, '/signin?error=expired', { 'Set-Cookie': clearState });
      }
      const returnTo = sanitizeReturnTo(saved.return_to, '/backup/');

      try {
        const tokenRes = await fetch(GOOGLE_TOKEN_URL, {
          method: 'POST',
          headers: { 'content-type': 'application/x-www-form-urlencoded' },
          body: new URLSearchParams({
            code,
            client_id: config.clientId,
            client_secret: config.clientSecret,
            redirect_uri: `${url.origin}/api/auth/google/callback`,
            grant_type: 'authorization_code',
            code_verifier: saved.code_verifier,
          }),
        });
        if (!tokenRes.ok) throw new Error('Token exchange failed');
        const tokens = await tokenRes.json();
        if (!tokens?.access_token) throw new Error('Missing access token');

        const userRes = await fetch(GOOGLE_USERINFO_URL, {
          headers: { authorization: `Bearer ${tokens.access_token}` },
        });
        if (!userRes.ok) throw new Error('Userinfo failed');
        const profile = await userRes.json();
        const sub = typeof profile?.sub === 'string' ? profile.sub.trim() : '';
        const email = typeof profile?.email === 'string' ? profile.email.trim().toLowerCase() : '';
        if (!sub || !email || profile.email_verified !== true) {
          throw new Error('Unverified Google account');
        }

        const googleId = `google_${sub}`;
        const existingByEmail = stmtFindUserByEmail.get(email);
        const userId = existingByEmail ? existingByEmail.id : googleId;
        if (!existingByEmail) {
          stmtUpsertUser.run(userId, email, Date.now());
        }

        const sessionToken = createSession(userId);
        return redirect(res, returnTo, {
          'Set-Cookie': [...clearState, buildCookie(req, 'blynx_session', sessionToken, SESSION_MAX_AGE_S)],
        });
      } catch {
        return redirect(res, `/signin?error=google_failed&return_to=${encodeURIComponent(returnTo)}`, {
          'Set-Cookie': clearState,
        });
      }
    }

    return sendJson(res, 404, { error: 'Unknown auth route' });
  }

  return { authenticate, handle };
}
