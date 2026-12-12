import { createHash, randomBytes, scryptSync, timingSafeEqual } from 'node:crypto';

const SESSION_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const SESSION_MAX_AGE_S = Math.floor(SESSION_TTL_MS / 1000);
const RATE_WINDOW_MS = 15 * 60 * 1000;
const RATE_LIMIT = 20;
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const DUMMY_SALT = '00000000000000000000000000000000';
const DUMMY_HASH = scryptSync('not-a-real-password', DUMMY_SALT, 64);

function sha256Hex(value) {
  return createHash('sha256').update(value).digest('hex');
}

function hashPassword(password, salt) {
  return scryptSync(password, salt, 64);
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

function readJsonBody(req, maxBytes = 8192) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on('data', chunk => {
      size += chunk.length;
      if (size > maxBytes) {
        reject(new Error('Body too large'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      try {
        const text = Buffer.concat(chunks).toString('utf8');
        resolve(text ? JSON.parse(text) : {});
      } catch {
        reject(new Error('Invalid JSON'));
      }
    });
    req.on('error', reject);
  });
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

export function createAuth(db) {
  db.exec(`
    PRAGMA foreign_keys = ON;
    CREATE TABLE IF NOT EXISTS users (
      id TEXT PRIMARY KEY,
      email TEXT NOT NULL UNIQUE,
      password_hash TEXT NOT NULL,
      password_salt TEXT NOT NULL,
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
  `);

  const stmtInsertUser = db.prepare(
    'INSERT INTO users (id, email, password_hash, password_salt, created_at) VALUES (?, ?, ?, ?, ?)'
  );
  const stmtFindUserByEmail = db.prepare(
    'SELECT id, email, password_hash, password_salt FROM users WHERE email = ?'
  );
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

  const attempts = new Map();
  function checkRateLimit(req) {
    const now = Date.now();
    const ip = String(req.headers['cf-connecting-ip'] || req.socket?.remoteAddress || 'unknown').trim();
    const list = (attempts.get(ip) || []).filter(ts => now - ts < RATE_WINDOW_MS);
    if (list.length >= RATE_LIMIT) {
      attempts.set(ip, list);
      return false;
    }
    list.push(now);
    attempts.set(ip, list);
    if (attempts.size > 2000) {
      for (const [k, v] of attempts) {
        if (!v.some(ts => now - ts < RATE_WINDOW_MS)) attempts.delete(k);
      }
    }
    return true;
  }

  function sessionCookieName(req) {
    return isHttpsRequest(req) ? '__Host-blynx_session' : 'blynx_session';
  }

  function buildSetCookie(req, token, maxAge = SESSION_MAX_AGE_S) {
    const https = isHttpsRequest(req);
    const name = sessionCookieName(req);
    const parts = [`${name}=${token}`, 'Path=/', 'HttpOnly', 'SameSite=Lax', `Max-Age=${maxAge}`];
    if (https) parts.push('Secure');
    return parts.join('; ');
  }

  function readSessionToken(req) {
    const cookies = parseCookies(req.headers.cookie);
    const name = sessionCookieName(req);
    const token = cookies[name];
    return typeof token === 'string' && token.length >= 32 && token.length <= 128 ? token : null;
  }

  function createSession(userId) {
    const now = Date.now();
    stmtPruneSessions.run(now);
    const token = randomBytes(32).toString('base64url');
    const tokenHash = sha256Hex(token);
    stmtInsertSession.run(tokenHash, userId, now + SESSION_TTL_MS, now);
    return token;
  }

  function authenticate(req) {
    const token = readSessionToken(req);
    if (!token) return null;
    const row = stmtFindSession.get(sha256Hex(token), Date.now());
    if (!row) return null;
    return { id: row.id, email: row.email };
  }

  async function handle(req, res, url) {
    const route = url.pathname.slice('/api/auth'.length);
    if (route === '/me') {
      if (req.method !== 'GET') return sendJson(res, 405, { error: 'Method unavailable' });
      const user = authenticate(req);
      return sendJson(res, 200, user ? { signedIn: true, email: user.email } : { signedIn: false });
    }

    if (req.method !== 'POST') return sendJson(res, 405, { error: 'Method unavailable' });
    if (req.headers.origin !== url.origin) {
      return sendJson(res, 403, { error: 'Same-origin request required' });
    }

    if (route === '/logout') {
      const token = readSessionToken(req);
      if (token) stmtDeleteSession.run(sha256Hex(token));
      const clearCookies = [buildSetCookie(req, '', 0)];
      if (isHttpsRequest(req)) {
        clearCookies.push('blynx_session=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0');
      }
      return sendJson(res, 200, { signedIn: false }, { 'Set-Cookie': clearCookies });
    }

    if (route !== '/signup' && route !== '/login') {
      return sendJson(res, 404, { error: 'Unknown auth route' });
    }

    if (!String(req.headers['content-type'] || '').startsWith('application/json')) {
      return sendJson(res, 400, { error: 'JSON body required' });
    }
    if (!checkRateLimit(req)) {
      return sendJson(res, 429, { error: 'Too many attempts. Please wait a few minutes and try again.' });
    }

    let body;
    try {
      body = await readJsonBody(req);
    } catch {
      return sendJson(res, 400, { error: 'Invalid request body' });
    }

    const email = typeof body?.email === 'string' ? body.email.trim().toLowerCase() : '';
    const password = typeof body?.password === 'string' ? body.password : '';

    if (route === '/signup') {
      if (!email || email.length > 254 || !EMAIL_RE.test(email)) {
        return sendJson(res, 400, { error: 'Enter a valid email address.' });
      }
      if (password.length < 8 || password.length > 128) {
        return sendJson(res, 400, { error: 'Password must be between 8 and 128 characters.' });
      }
      const existing = stmtFindUserByEmail.get(email);
      if (existing) {
        return sendJson(res, 409, { error: 'An account with this email already exists. Try signing in instead.' });
      }
      const userId = 'user_' + randomBytes(16).toString('hex');
      const salt = randomBytes(16).toString('hex');
      const hash = hashPassword(password, salt).toString('hex');
      try {
        stmtInsertUser.run(userId, email, hash, salt, Date.now());
      } catch {
        return sendJson(res, 409, { error: 'An account with this email already exists. Try signing in instead.' });
      }
      const token = createSession(userId);
      return sendJson(res, 201, { signedIn: true, email }, { 'Set-Cookie': buildSetCookie(req, token) });
    }

    // /login
    if (!email || !password || password.length > 128) {
      return sendJson(res, 400, { error: 'Enter your email and password.' });
    }
    const user = stmtFindUserByEmail.get(email);
    const candidate = hashPassword(password, user ? user.password_salt : DUMMY_SALT);
    const expected = user ? Buffer.from(user.password_hash, 'hex') : DUMMY_HASH;
    const valid = Boolean(user) && candidate.length === expected.length && timingSafeEqual(candidate, expected);
    if (!valid) {
      return sendJson(res, 401, { error: 'Incorrect email or password.' });
    }
    const token = createSession(user.id);
    return sendJson(res, 200, { signedIn: true, email: user.email }, { 'Set-Cookie': buildSetCookie(req, token) });
  }

  return { authenticate, handle };
}
