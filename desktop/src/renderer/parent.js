// Parent pairing on the computer (student side only; parents use the Study Buddy Parent phone app).
// • School students (Class 1–12) pair during setup: this computer shows a 6-digit code until a
//   parent types it into the Parent app. College, adults and "Other" skip it.
// • When the daily computer-time limit runs out, every paired parent gets one alert
//   ("Computer limit reached"), at most once a day. Nothing else is sent.
// Uses the same Supabase functions as the Android app (supabase/migrations/*_parent_pairing.sql).
import * as cloud from './cloud.js';
import { t } from './i18n.js';
import { h, button, toast } from './ui.js';
import { LEVELS } from './app.js';
import { desktop } from './bridge.js';

const KEY = 'studybuddy.parent';   // {paired, queue: [{app, minutes, day}], sent: ['day|app']}
export const PARENT_APP_URL = 'https://github.com/thirueditor82-cmyk/app/releases/latest/download/parent-debug.apk';
const CHECK_MS = 3000;
const CODE_RENEW_MS = 9 * 60_000;   // codes last 10 minutes on the server

const read = () => { try { return { paired: false, queue: [], sent: [], ...JSON.parse(localStorage.getItem(KEY) || '{}') }; } catch { return { paired: false, queue: [], sent: [] }; } };
const write = (s) => localStorage.setItem(KEY, JSON.stringify(s));

/** School classes pair with a parent; the last two levels (College, Adult learner) and "Other" don't. */
export const needsParent = (level) => LEVELS.slice(0, 12).includes(level);
export const isPaired = () => read().paired;
export const available = () => cloud.isConfigured();

/** Forget the pairing on this computer only (sign out, "Delete all my data"). */
export const forgetLocal = () => localStorage.removeItem(KEY);

async function rpc(name, body) {
  try {
    return await cloud.rest(`/rest/v1/rpc/${name}`, { method: 'POST', body });
  } catch (e) {
    if (e.status === 401) cloud.tokenRejected();
    throw e;
  }
}

/** A new 6-digit code for the parent to type (replaces the last one). */
export async function newCode(name) {
  return String(await rpc('create_pair_code', { name: (name || '').trim() }));
}

/** How many parents are paired with this account (remembers whether there is any). */
export async function parentCount() {
  const rows = await cloud.rest(`/rest/v1/parent_pairs?select=parent_id&student_id=eq.${await cloud.userId()}`);
  const n = Array.isArray(rows) ? rows.length : 0;
  write({ ...read(), paired: n > 0 });
  return n;
}

const localDay = (d = new Date()) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

/** Focus Guard's daily limit ran out: queue one alert for today and try to send it. */
export function limitReached(limitMin) {
  const s = read();
  if (!s.paired || !available()) return;
  const day = localDay();
  const app = t('dg_pair_alert_app');
  const key = `${day}|${app}`;
  if (s.sent.includes(key) || s.queue.some((q) => `${q.day}|${q.app}` === key)) return;
  s.queue.push({ app, minutes: limitMin, day });
  write(s);
  flush();
}

let flushing = false;
/** Sends queued alerts; keeps them for the next try when offline. Drops ones older than a day. */
export async function flush() {
  if (flushing) return;
  flushing = true;
  try {
    const yesterday = localDay(new Date(Date.now() - 86_400_000));
    for (const q of [...read().queue]) {
      const s = read();
      if (q.day >= yesterday) {
        try { await rpc('send_limit_alert', { app: q.app, minutes: q.minutes, local_day: q.day }); } catch { break; }
      }
      const today = localDay();
      write({ ...s, queue: s.queue.filter((x) => x !== q && !(x.day === q.day && x.app === q.app)),
        sent: [...s.sent.filter((k) => k.startsWith(today) || k.startsWith(yesterday)), `${q.day}|${q.app}`] });
    }
  } finally {
    flushing = false;
  }
}

/** Listens for Focus Guard's limit and retries unsent alerts every minute. */
export function startParentAlerts() {
  desktop.onLimitReached?.((limitMin) => limitReached(limitMin));
  setInterval(flush, 60_000);
  setTimeout(flush, 15_000);
}

/**
 * The code panel. Keeps a fresh code on screen and checks every few seconds until the number of
 * paired parents goes above `alreadyPaired`, then calls onPaired. Returns {el, stop}.
 */
export function pairingPanel({ name, alreadyPaired = 0, onPaired }) {
  const codeEl = h('div', { class: 'pair-code', 'aria-live': 'polite' }, h('div', { class: 'spinner' }));
  const status = h('p', { class: 'muted small center-text' }, t('pair_waiting'));
  let code = null; let codeAt = 0; let stopped = false; let timer = null; let wantNew = false;
  const renew = button(t('pair_new_code'), () => { wantNew = true; code = null; codeEl.replaceChildren(h('div', { class: 'spinner' })); loop(); }, { kind: 'text' });
  renew.hidden = true;
  const copy = button(t('dg_pair_copy'), async () => {
    const text = t('pair_share_text', code ? code.replace(/(\d{3})(\d{3})/, '$1 $2') : '', PARENT_APP_URL);
    try { await navigator.clipboard.writeText(text); toast(t('dg_pair_copied')); } catch { toast(PARENT_APP_URL); }
  }, { kind: 'secondary', icon: 'copy' });

  async function loop() {
    clearTimeout(timer);
    if (stopped) return;
    try {
      if (!code || wantNew || Date.now() - codeAt > CODE_RENEW_MS) {
        wantNew = false;
        code = await newCode(name);
        codeAt = Date.now();
        codeEl.replaceChildren(code.replace(/(\d{3})(\d{3})/, '$1 $2'));
        codeEl.setAttribute('aria-label', code.split('').join(' '));
        renew.hidden = false;
      }
      const n = await parentCount();
      status.className = 'muted small center-text';
      status.textContent = t('pair_waiting');
      if (n > alreadyPaired) {
        stopped = true;
        codeEl.replaceChildren(h('span', { class: 'pair-done' }, '✓ ' + t('pair_done')));
        renew.hidden = true;
        status.textContent = '';
        onPaired?.();
        return;
      }
    } catch {
      status.className = 'small center-text error-text';
      status.textContent = t('pair_offline');
    }
    if (!stopped) timer = setTimeout(loop, CHECK_MS);
  }

  if (!available()) {
    return { el: h('p', { class: 'muted center-text' }, t('pair_unavailable')), stop() {} };
  }
  loop();
  const el = h('div', { class: 'stack pair-panel' },
    h('div', { class: 'card center' }, h('div', { class: 'field-label' }, t('pair_code_label')), codeEl, status, renew),
    copy);
  return { el, stop() { stopped = true; clearTimeout(timer); } };
}
