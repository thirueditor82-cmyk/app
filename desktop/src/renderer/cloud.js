// Study Buddy's Supabase connection: sign-in, the session token Buddy's AI calls use, and cloud
// backup. Uses Supabase's REST endpoints directly with fetch (no extra library).
//
// • Without an account the app signs in as a guest (Supabase anonymous sign-in) so Buddy works
//   right away. Guests can't store backups.
// • With an email account, chats, flashcards, exams and plans can be backed up and restored.
// The project URL and the "anon" key are public by design; the database's row-level security
// lets each account read and write only its own backup.
import config from './gen/supabase-config.js';
import { makeSnapshot, applySnapshot } from '../shared/backup.mjs';

const AUTH_KEY = 'studybuddy.auth';    // the signed-in session
const PREFS_KEY = 'studybuddy.cloud';  // {autoBackup, lastBackupAt}
const DAY_MS = 24 * 3600 * 1000;

export const isConfigured = () => !!(config && config.url && config.anonKey);
export const functionsUrl = (name) => `${config.url}/functions/v1/${name}`;
export const anonKey = () => config?.anonKey ?? '';

const readJson = (k, dflt) => { try { return JSON.parse(localStorage.getItem(k) || 'null') ?? dflt; } catch { return dflt; } };
let session = readJson(AUTH_KEY, null);
const listeners = new Set();
export const onAccountChange = (fn) => { listeners.add(fn); return () => listeners.delete(fn); };

function setSession(s) {
  session = s && s.access_token ? {
    access_token: s.access_token,
    refresh_token: s.refresh_token,
    expires_at: s.expires_at ? s.expires_at * 1000 : Date.now() + (s.expires_in || 3600) * 1000,
    user: { id: s.user?.id, email: s.user?.email || '', anonymous: !!s.user?.is_anonymous },
  } : null;
  if (session) localStorage.setItem(AUTH_KEY, JSON.stringify(session)); else localStorage.removeItem(AUTH_KEY);
  listeners.forEach((l) => l(account()));
}

/** {signedIn, email}: signedIn means a real (email) account, not a guest. */
export function account() {
  return { signedIn: !!session && !session.user.anonymous, email: session?.user.email || '' };
}

export const prefs = () => ({ autoBackup: true, lastBackupAt: 0, ...readJson(PREFS_KEY, {}) });
export const setPrefs = (p) => localStorage.setItem(PREFS_KEY, JSON.stringify({ ...prefs(), ...p }));

/** An error with a short code the UI turns into a friendly message. */
const fail = (code, status) => Object.assign(new Error(code), { code, status });

async function call(path, { method = 'GET', body, token, headers = {} } = {}) {
  if (!isConfigured()) throw fail('not_configured');
  let res;
  try {
    res = await fetch(config.url + path, {
      method,
      headers: { apikey: config.anonKey, ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}), ...headers },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw fail('offline');
  }
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { /* not JSON */ }
  if (!res.ok) {
    const code = json?.error_code || json?.code || json?.error || `http_${res.status}`;
    throw Object.assign(fail(String(code), res.status), { detail: json?.msg || json?.message || json?.error_description || '' });
  }
  return json;
}

// ---------------------------------------------------------------- session tokens
let pending = null;

/**
 * A valid access token, refreshing it when it is about to expire. With `guest` (the default)
 * a guest session is created when nobody is signed in, so Buddy can answer.
 */
export function accessToken({ guest = true } = {}) {
  if (session && session.expires_at - Date.now() > 60_000) return Promise.resolve(session.access_token);
  if (!pending) pending = renew(guest).finally(() => { pending = null; });
  return pending;
}

async function renew(guest) {
  if (session?.refresh_token) {
    try {
      setSession(await call('/auth/v1/token?grant_type=refresh_token', { method: 'POST', body: { refresh_token: session.refresh_token } }));
      return session.access_token;
    } catch (e) {
      if (e.code === 'offline') throw e;
      setSession(null);           // the session ended (signed out elsewhere, or expired for good)
    }
  }
  if (!guest) throw fail('signed_out');
  setSession(await call('/auth/v1/signup', { method: 'POST', body: { data: {} } }));   // anonymous guest
  return session.access_token;
}

/** A REST call with this computer's token (a guest account is made if nobody is signed in). */
export async function rest(path, opts = {}) {
  return call(path, { ...opts, token: await accessToken() });
}

/** This computer's cloud user id (makes a guest account if needed). */
export async function userId() {
  await accessToken();
  return session?.user.id;
}

/** Forget the current session's token after the server refused it (the next call renews it). */
export function tokenRejected() {
  if (session) { session.expires_at = 0; }
}

// ---------------------------------------------------------------- accounts
const validEmail = (e) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(e);

/** Creates an account. Resolves to {confirmEmail: true} when Supabase sends a confirmation link. */
export async function signUp(email, password) {
  email = email.trim();
  if (!validEmail(email) || password.length < 8) throw fail('bad_input');
  try {
    const r = await call('/auth/v1/signup', { method: 'POST', body: { email, password } });
    if (r?.access_token) { setSession(r); return { confirmEmail: false }; }
    return { confirmEmail: true };
  } catch (e) {
    if (/already|exists/i.test(e.code + e.detail)) throw fail('exists');
    if (/weak|password|email/i.test(e.code)) throw fail('bad_input');
    throw e;
  }
}

export async function signIn(email, password) {
  email = email.trim();
  if (!validEmail(email) || !password) throw fail('bad_input');
  try {
    setSession(await call('/auth/v1/token?grant_type=password', { method: 'POST', body: { email, password } }));
  } catch (e) {
    if (/not_confirmed/i.test(e.code)) throw fail('confirm_email');
    if (e.status === 400 || /invalid/i.test(e.code)) throw fail('wrong');
    throw e;
  }
}

export async function signOut() {
  const token = session?.access_token;
  setSession(null);
  if (token) call('/auth/v1/logout', { method: 'POST', token }).catch(() => {});
}

/** Forgets the session on this device only (used by "Delete all data"). */
export function forgetLocal() {
  localStorage.removeItem(AUTH_KEY);
  localStorage.removeItem(PREFS_KEY);
  session = null;
}

// ---------------------------------------------------------------- backup
async function signedInToken() {
  if (!account().signedIn) throw fail('signed_out');
  return accessToken({ guest: false });
}

/** Saves a snapshot of `data` in the account (replacing the previous one). */
export async function backupNow(data) {
  const token = await signedInToken();
  await call('/rest/v1/backups', {
    method: 'POST', token,
    headers: { Prefer: 'resolution=merge-duplicates,return=minimal' },
    body: { user_id: session.user.id, data: makeSnapshot(data, 'windows'), device: 'windows', updated_at: new Date().toISOString() },
  });
  setPrefs({ lastBackupAt: Date.now() });
}

/** The account's backup: {data, updatedAt} or null when there is none. */
export async function fetchBackup() {
  const token = await signedInToken();
  const rows = await call('/rest/v1/backups?select=data,updated_at', { token });
  return rows?.[0] ? { data: rows[0].data, updatedAt: rows[0].updated_at } : null;
}

export async function deleteBackup() {
  const token = await signedInToken();
  await call(`/rest/v1/backups?user_id=eq.${encodeURIComponent(session.user.id)}`, { method: 'DELETE', token });
  setPrefs({ lastBackupAt: 0 });
}

/** Writes a fetched backup into local data (see shared/backup.mjs for what is replaced). */
export const restoreInto = applySnapshot;

/** Daily automatic backup while signed in. Quietly does nothing when offline. */
export async function autoBackupIfDue(getData) {
  const p = prefs();
  if (!isConfigured() || !account().signedIn || !p.autoBackup || !navigator.onLine) return;
  if (Date.now() - p.lastBackupAt < DAY_MS) return;
  try { await backupNow(getData()); } catch { /* try again next time */ }
}
