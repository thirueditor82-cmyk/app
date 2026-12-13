// Focus Guard's full-screen break / daily-limit screen (one per display, shown by the main process).
import { t, tArray, setLang } from './i18n.js';
import { h, icon, button, dialog, pinPad, minutesLabel } from './ui.js';

const api = window.lockApi;
const root = document.getElementById('lock');
let state = null;
let tipIndex = Math.floor(Math.random() * 100);

function clock(ms) {
  const s = Math.max(0, Math.ceil(ms / 1000));
  const hh = Math.floor(s / 3600); const mm = Math.floor((s % 3600) / 60); const ss = s % 60;
  return (hh ? `${hh}:${String(mm).padStart(2, '0')}` : String(mm).padStart(2, '0')) + `:${String(ss).padStart(2, '0')}`;
}

/** Parent PIN, then `action` (end the break or unlock for 15 minutes). */
function withPin(action) {
  const body = h('div');
  const d = dialog({ body, actions: [{ text: t('cancel'), onClick: (close) => close() }] });
  const pad = pinPad(t('enter_parent_pin'), async (p) => {
    if (await api.verifyPin(p)) { d.close(); action(); } else pad.setError(t('wrong_pin'));
  });
  body.append(pad.el);
}

const countdown = h('div', { class: 'countdown', 'aria-live': 'off' });
const countdownLabel = h('div', { class: 'muted' });

function draw() {
  if (!state) return;
  setLang(state.lang);
  const tips = tArray('break_tips');
  const isBreak = state.kind === 'break';
  root.replaceChildren(
    h('div', { class: 'illus' }, icon(isBreak ? 'leaf' : 'lock')),
    h('h1', {}, t(isBreak ? 'lock_title_break' : 'dg_lock_title_limit')),
    h('p', { class: 'lock-msg' }, isBreak ? t('dg_lock_msg_break', minutesLabel(state.usedMin)) : t('dg_lock_msg_limit', minutesLabel(state.limitMin))),
    countdown, countdownLabel,
    tips.length ? h('div', { class: 'tip' }, h('div', { class: 'row-title' }, t('break_idea')), h('div', {}, tips[tipIndex % tips.length])) : null,
    h('div', { class: 'row-actions center' },
      state.hasPin ? button(t(isBreak ? 'dg_end_break' : 'dg_unlock_15'), () => withPin(() => (isBreak ? api.endBreak() : api.unlock15())), { kind: 'secondary', icon: 'lock' }) : null));
  tick();
}

function tick() {
  if (!state) return;
  countdown.textContent = clock(state.endsAt - Date.now());
  countdownLabel.textContent = t(state.kind === 'break' ? 'break_left' : 'until_tomorrow');
}

api.onState((s) => { state = s; draw(); });
setInterval(tick, 1000);
setInterval(() => { tipIndex++; draw(); }, 45_000);
api.getState().then((s) => { state = s; draw(); });
