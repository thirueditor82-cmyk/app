// Focus Guard, Reports and Settings pages, plus app-wide jobs (theme, study-time tracking,
// Pomodoro timer, daily reminder, PIN-protected quit).
import * as store from './store.js';
import { t, setLang, getLang, LANGUAGES } from './i18n.js';
import { h, icon, button, chip, chipRow, switchRow, card, sectionLabel, toast, dialog, confirmDialog, askPin, askNewPin, minutesLabel, prettyDate } from './ui.js';
import { desktop } from './bridge.js';
import { todayIso, isoFromDay, dayNumber, streak } from '../shared/logic.mjs';
import { levelPicker, render, renderSidebarStatus, updateInfo } from './app.js';
import * as cloud from './cloud.js';
import * as parent from './parent.js';
import * as aitest from './testmode.js';
import { MODELS, modelLabel, validModel } from '../shared/gemini.mjs';
import { errorMessage } from './ai.js';

const verifyPin = (p) => desktop.verifyPin(p);
const CLAUDE_EXTENSION_URL = 'https://github.com/thirueditor82-cmyk/app/releases/download/desktop-latest/StudyBuddy-Claude.mcpb';

function page(view, titleKey) {
  const body = h('div', { class: 'page-body' });
  view.append(h('div', { class: 'page narrow' }, h('div', { class: 'page-header' }, h('h2', { class: 'page-title' }, t(titleKey))), body));
  return body;
}

// ---------------------------------------------------------------- Focus Guard
export async function renderFocus(view) {
  const body = page(view, 'focus_guard');
  const f = await desktop.getFocus();
  if (!body.isConnected) return;
  const s = f.settings;

  /** Making Focus Guard less strict while it's on needs the parent PIN. */
  const allowLoosen = async () => !s.enabled || !f.hasPin || askPin(verifyPin);
  const save = async (partial) => { await desktop.setFocus(partial); renderSidebarStatus(); render(); };

  // Main switch
  body.append(card(switchRow(t('focus_guard'), t(s.enabled ? 'dg_focus_on_sub' : 'dg_focus_off_sub'), s.enabled, async (on) => {
    if (on) {
      if (!f.hasPin) { const pin = await askNewPin(); if (!pin) return; await desktop.setPin(pin); }
      save({ enabled: true });
    } else if (await allowLoosen()) save({ enabled: false });
  }),
  s.enabled ? h('div', { class: 'row-sub pad-top' }, t('dg_today_used', minutesLabel(f.todaySec / 60)) + (f.minutesLeft != null ? ' · ' + t('dg_time_left', minutesLabel(f.minutesLeft)) : '')) : null));

  // Breaks
  const everyOpts = [30, 45, 60, 90]; const lengthOpts = [5, 10, 15];
  body.append(sectionLabel(t('breaks')), card(
    switchRow(t('break_reminder'), t('dg_break_sub', s.breakEveryMin, s.breakLengthMin), s.breakEnabled, async (on) => {
      if (on || await allowLoosen()) save({ breakEnabled: on });
    }),
    s.breakEnabled ? h('div', {},
      h('div', { class: 'field-label' }, t('every')),
      chipRow(everyOpts, s.breakEveryMin, async (v) => { if (v <= s.breakEveryMin || await allowLoosen()) save({ breakEveryMin: v }); }, (v) => t('every_n_min', v)),
      h('div', { class: 'field-label' }, t('break_length')),
      chipRow(lengthOpts, s.breakLengthMin, async (v) => { if (v >= s.breakLengthMin || await allowLoosen()) save({ breakLengthMin: v }); }, minutesLabel)) : null));

  // Daily limit (0 = off)
  const limits = [0, 60, 120, 180, 240, 300];
  const looser = (v) => v === 0 || (s.dailyLimitMin !== 0 && v > s.dailyLimitMin);
  body.append(sectionLabel(t('dg_daily_limit')), card(
    chipRow(limits, s.dailyLimitMin, async (v) => { if (v === s.dailyLimitMin) return; if (!looser(v) || await allowLoosen()) save({ dailyLimitMin: v }); }, (v) => (v ? minutesLabel(v) : t('off'))),
    s.dailyLimitMin ? h('div', { class: 'row-sub pad-top' }, t('daily_limit_x', minutesLabel(s.dailyLimitMin))) : null));

  body.append(card(switchRow(t('dg_start_windows'), t('dg_start_windows_sub'), s.startWithWindows, async (on) => {
    if (on || await allowLoosen()) save({ startWithWindows: on });
  })));

  // Pomodoro
  body.append(sectionLabel(t('pomodoro')), pomodoroCard());

  body.append(card(h('h3', {}, t('dg_how_title')), h('p', { class: 'muted' }, t('dg_how_body'))));
}

// ---------------------------------------------------------------- Pomodoro (keeps running across pages)
const pomo = { mode: 'study', running: false, endsAt: 0, leftMs: null };
let pomoEl = null;
const pomoLength = () => (pomo.mode === 'study' ? store.get().pomodoro.studyMin : store.get().pomodoro.breakMin) * 60_000;
const pomoLeft = () => (pomo.running ? Math.max(0, pomo.endsAt - Date.now()) : pomo.leftMs ?? pomoLength());

function pomodoroCard() {
  const timeEl = h('div', { class: 'pomo-time' });
  const modeEl = h('div', { class: 'pomo-mode' });
  const sessionsEl = h('div', { class: 'muted small' });
  const ring = h('div', { class: 'pomo-ring' }, timeEl, modeEl);
  const controls = h('div', { class: 'row-actions center' });
  const draw = () => {
    const left = pomoLeft();
    const m = Math.floor(left / 60000); const sec = Math.floor((left % 60000) / 1000);
    timeEl.textContent = `${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
    modeEl.textContent = t(pomo.mode === 'study' ? 'study_session' : 'short_break');
    ring.style.setProperty('--p', String(1 - left / pomoLength()));
    ring.classList.toggle('break', pomo.mode === 'break');
    sessionsEl.textContent = t('sessions_done', store.get().pomodoro.sessionsByDay[todayIso()] || 0);
    controls.replaceChildren(
      pomo.running ? button(t('pause'), pomoPause, { kind: 'primary', icon: 'pause' }) : button(t('start'), pomoStart, { kind: 'primary', icon: 'play' }),
      button(t('reset'), pomoReset, { kind: 'secondary', icon: 'refresh' }),
      button(t('skip'), () => pomoFinish(false), { kind: 'text', icon: 'skip' }));
  };
  pomoEl = { draw };
  draw();
  return card(h('div', { class: 'pomo' }, ring, sessionsEl, controls));
}
function pomoStart() { pomo.endsAt = Date.now() + pomoLeft(); pomo.running = true; pomo.leftMs = null; pomoEl?.draw(); }
function pomoPause() { pomo.leftMs = pomoLeft(); pomo.running = false; pomoEl?.draw(); }
function pomoReset() { pomo.running = false; pomo.leftMs = null; pomoEl?.draw(); }
function pomoFinish(notify = true) {
  if (pomo.mode === 'study') {
    store.update((d) => { const k = todayIso(); d.pomodoro.sessionsByDay[k] = (d.pomodoro.sessionsByDay[k] || 0) + 1; });
    if (notify) desktop.notify(t('pomodoro_study_done_title'), t('pomodoro_study_done_text'));
    pomo.mode = 'break';
  } else {
    if (notify) desktop.notify(t('pomodoro_break_done_title'), t('pomodoro_break_done_text'));
    pomo.mode = 'study';
  }
  pomo.running = false; pomo.leftMs = null;
  pomoEl?.draw();
}

// ---------------------------------------------------------------- Reports
export async function renderReports(view) {
  const body = page(view, 'weekly_report');
  const f = await desktop.getFocus();
  if (!body.isConnected) return;
  const d = store.get();
  const today = dayNumber(todayIso());
  const days = Array.from({ length: 7 }, (_, i) => isoFromDay(today - 6 + i));
  const study = days.map((k) => (d.studySeconds[k] || 0) / 60);
  const screen = days.map((k) => (f.history?.[k] || 0) / 60);
  const max = Math.max(30, ...study, ...screen);

  const total = study.reduce((a, b) => a + b, 0);
  const bestIdx = study.indexOf(Math.max(...study));
  const studied = new Set(Object.entries(d.studySeconds).filter(([, s]) => s >= 60).map(([k]) => k));
  const known = d.decks.reduce((n, x) => n + x.cards.filter((c) => c.known).length, 0);
  const stat = (label, value) => h('div', { class: 'stat' }, h('div', { class: 'stat-value' }, value), h('div', { class: 'muted small' }, label));

  body.append(h('div', { class: 'stats' },
    stat(t('total_study'), minutesLabel(total)),
    stat(t('best_day'), total > 0 ? prettyDate(days[bestIdx], getLang()) : '–'),
    stat(t('streak'), t('streak_label', streak(studied))),
    stat(t('dg_quizzes_done'), String(d.quizzesDone)),
    stat(t('dg_cards_known'), String(known))));

  const legend = h('div', { class: 'legend' }, h('span', { class: 'key study' }), t('study_time_label'), h('span', { class: 'key screen' }), t('dg_computer_time'));
  const chart = h('div', { class: 'bars', role: 'img', 'aria-label': t('weekly_report') }, days.map((k, i) => h('div', { class: 'bar-col', title: `${prettyDate(k, getLang())}\n${t('study_time_label')}: ${minutesLabel(study[i])}\n${t('dg_computer_time')}: ${minutesLabel(screen[i])}` },
    h('div', { class: 'bar-pair' },
      h('div', { class: 'bar study', style: { height: `${(study[i] / max) * 100}%` } }),
      h('div', { class: 'bar screen', style: { height: `${(screen[i] / max) * 100}%` } })),
    h('div', { class: 'bar-label' + (i === 6 ? ' today' : '') }, i === 6 ? t('today') : new Date(k + 'T12:00:00').toLocaleDateString(getLang(), { weekday: 'short' })))));
  body.append(card(legend, chart));

  const goal = d.dailyGoalMin;
  const todayMin = study[6];
  body.append(card(h('div', { class: 'row-title' }, t('daily_goal') + ': ' + minutesLabel(goal)),
    h('div', { class: 'progress big' }, h('div', { style: { width: `${Math.min(100, (todayMin / goal) * 100)}%` } })),
    h('div', { class: 'row-sub' }, `${minutesLabel(todayMin)} / ${minutesLabel(goal)}`)));
  body.append(h('p', { class: 'muted small center-text' }, t('dg_privacy_body').split('. ').slice(0, 2).join('. ') + '.'));
}

// ---------------------------------------------------------------- Settings
export async function renderSettings(view) {
  const body = page(view, 'settings');
  const d = store.get();
  const f = await desktop.getFocus();
  if (!body.isConnected) return;
  const row = (title, sub, ...right) => h('div', { class: 'row' }, h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, title), sub ? h('div', { class: 'row-sub' }, sub) : null), ...right);

  // Profile
  body.append(card(h('div', { class: 'profile' }, h('div', { class: 'avatar big' }, (d.profile.name || '?').slice(0, 1).toUpperCase()),
    h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, d.profile.name || t('learner')), h('div', { class: 'row-sub' }, d.profile.level)),
    button(t('edit_profile'), editProfile, { kind: 'secondary', icon: 'pen' }))));

  // Study
  const reminder = d.reminder ?? { enabled: false, time: '18:00' };
  const time = h('input', { class: 'input time', type: 'time', value: reminder.time, disabled: !reminder.enabled,
    onchange: (e) => store.update((x) => { x.reminder = { ...reminder, time: e.target.value || '18:00' }; }) });
  body.append(sectionLabel(t('section_study')), card(
    h('div', { class: 'field-label' }, t('language')),
    chipRow(LANGUAGES.map((l) => l.tag), getLang(), (tag) => { store.update((x) => { x.language = tag; }); setLang(tag); desktop.setLanguage?.(tag); render(); },
      (tag) => LANGUAGES.find((l) => l.tag === tag).native),
    h('div', { class: 'field-label' }, t('daily_goal')),
    chipRow([30, 60, 90, 120, 180], d.dailyGoalMin, (m) => { store.update((x) => { x.dailyGoalMin = m; }); render(); }, minutesLabel),
    switchRow(t('daily_reminder'), reminder.enabled ? t('reminder_at', reminder.time) : t('off'), reminder.enabled, (on) => {
      store.update((x) => { x.reminder = { ...reminder, enabled: on }; }); render();
    }),
    reminder.enabled ? h('div', { class: 'inline-form' }, time) : null));

  // Appearance
  body.append(sectionLabel(t('section_appearance')), card(chipRow(['light', 'dark', 'system'], d.theme, (th) => {
    store.update((x) => { x.theme = th; }); applyTheme(th); render();
  }, t)));

  // Parent PIN
  const pinActions = f.hasPin
    ? [button(t('change_pin'), async () => {
      if (!(await askPin(verifyPin))) return;
      const pin = await askNewPin(); if (pin) { await desktop.setPin(pin); toast(t('change_pin') + ' ✓'); }
    }, { kind: 'secondary' }),
    button(t('remove_pin'), async () => {
      if (f.settings.enabled) { toast(t('dg_focus_on_sub')); return; }
      if (await askPin(verifyPin)) { await desktop.clearPin(); render(); }
    }, { kind: 'text', disabled: f.settings.enabled })]
    : [button(t('choose_pin'), async () => { const pin = await askNewPin(); if (pin) { await desktop.setPin(pin); render(); } }, { kind: 'secondary' })];
  body.append(sectionLabel(t('section_focus')), card(row(t('parent_pin'), t('pin_explainer')), h('div', { class: 'row-actions' }, ...pinActions)));

  // Claude: "Log in to Claude" connects Claude Desktop in one click.
  const claude = (await desktop.getClaudeLink?.()) ?? { enabled: false, lastCall: 0 };
  if (!body.isConnected) return;
  body.append(sectionLabel('Claude'), claudeCard(claude, f.hasPin));

  // AI test mode: try any model with your own Gemini key (works without Study Buddy's server).
  body.append(sectionLabel(t('test_section')), aiTestCard(f.hasPin));

  // Parent: pair a parent's phone (the Study Buddy Parent app gets "limit reached" alerts).
  if (cloud.isConfigured()) body.append(sectionLabel(t('parent_section')), parentCard(f.hasPin));

  // Account & cloud backup
  if (cloud.isConfigured()) body.append(sectionLabel(t('section_account')), accountCard(f.hasPin));

  // Privacy
  body.append(sectionLabel(t('privacy_data')), card(h('p', { class: 'muted' }, t('dg_privacy_body')),
    button(t('delete_all_data'), async () => {
      if (!(await confirmDialog(t('delete_all_data'), t('delete_all_confirm'), t('delete'), { danger: true }))) return;
      if (f.hasPin && !(await askPin(verifyPin))) return;
      await desktop.resetAll();
      store.resetAll();
      cloud.forgetLocal();   // signs this device out; a cloud backup stays until you delete it
      parent.forgetLocal();
      location.hash = '';
      location.reload();
    }, { kind: 'danger', icon: 'trash' })));

  // About
  body.append(sectionLabel(t('about')), card(h('p', { class: 'muted pre' }, t('about_body', desktop.version || '1.0.0')), updateRow()));
}

// ---------------------------------------------------------------- Claude
const CLAUDE_DESKTOP_URL = 'https://claude.ai/download';
let claudeUsedHooked = false;

function claudeCard(claude, hasPin) {
  // Re-draw the status when Claude talks to Study Buddy while Settings is open.
  if (!claudeUsedHooked) {
    claudeUsedHooked = true;
    desktop.onClaudeUsed?.(() => { if (location.hash.startsWith('#/settings')) render(); });
  }
  const getApp = h('a', { class: 'link small', href: CLAUDE_DESKTOP_URL, target: '_blank', rel: 'noopener' }, t('dg_claude_get_app'));
  const manual = h('a', { class: 'link small', href: CLAUDE_EXTENSION_URL, target: '_blank', rel: 'noopener' }, t('dg_claude_download'));

  const login = button(claude.enabled ? t('dg_claude_reinstall') : t('dg_claude_login'), async () => {
    // A parent decides whether study data can be shared with Claude.
    if (!claude.enabled && hasPin && !(await askPin(verifyPin))) return;
    login.disabled = true;
    const r = await desktop.loginClaude();
    login.disabled = false;
    const info = (text, withGetApp = false) => dialog({
      title: t('dg_claude_login'),
      body: h('p', { class: 'muted pre' }, text),
      actions: withGetApp
        ? [{ text: t('cancel'), onClick: (close) => close() },
          { text: t('dg_claude_get_app'), kind: 'primary', onClick: (close) => { window.open(CLAUDE_DESKTOP_URL, '_blank'); close(); } }]
        : [{ text: t('ok'), kind: 'primary', onClick: (close) => close() }],
    });
    if (r.added) info(t('dg_claude_added'));
    else if (r.error === 'no_app') info(t('dg_claude_no_app'), true);
    else if (r.error === 'config_broken') info(t('dg_claude_config_broken'));
    else toast(t('error_generic'));
    render();
  }, { kind: claude.enabled ? 'secondary' : 'primary', icon: claude.enabled ? 'refresh' : null });

  if (!claude.enabled) {
    return card(
      h('div', { class: 'row' }, h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, t('dg_claude_login')), h('div', { class: 'row-sub' }, t('dg_claude_sub')))),
      h('div', { class: 'row-actions' }, login, getApp),
      h('p', { class: 'muted small' }, t('dg_claude_body')));
  }
  const status = claude.lastCall ? t('dg_claude_connected', new Date(claude.lastCall).toLocaleString(getLang(), { dateStyle: 'medium', timeStyle: 'short' })) : t('dg_claude_waiting');
  return card(
    switchRow(t('dg_claude_title'), status, true, async (on) => { if (!on) { await desktop.setClaudeLink(false); render(); } }),
    h('p', { class: 'pre' }, t('dg_claude_try')),
    h('div', { class: 'row-actions' }, login, getApp, manual),
    h('p', { class: 'muted small' }, t('dg_claude_body')));
}

// ---------------------------------------------------------------- AI test mode
function aiTestCard(hasPin) {
  const mode = aitest.testMode();
  const keyInput = h('input', { class: 'input', type: 'password', autocomplete: 'off', spellcheck: false, placeholder: t('test_key_hint'), maxlength: 200 });
  const saveKey = button(t('save'), async () => {
    const k = keyInput.value.trim();
    if (!k) { keyInput.focus(); return; }
    if (hasPin && !(await askPin(verifyPin))) return;
    aitest.setTestKey(k); render();
  }, { kind: 'primary' });
  const removeKey = button(t('test_remove'), async () => {
    if (hasPin && !(await askPin(verifyPin))) return;
    aitest.clearTestKey(); render();
  }, { kind: 'danger' });

  const other = h('input', { class: 'input', placeholder: 'gemini-2.0-flash', maxlength: 64, spellcheck: false,
    value: MODELS.some(([id]) => id === mode.model) ? '' : mode.model });
  const useOther = button(t('save'), () => {
    const m = other.value.trim().toLowerCase().replace(/^models\//, '');
    if (!validModel(m)) { other.focus(); return; }
    aitest.setTestModel(m); render();
  }, { kind: 'secondary' });

  const result = h('p', { class: 'pre small', hidden: true });
  const tryBtn = button(t('test_try'), async () => {
    tryBtn.disabled = true;
    result.hidden = false; result.className = 'pre small muted'; result.textContent = '…';
    try {
      const r = await aitest.tryModel(store.get().profile, LANGUAGES.find((l) => l.tag === getLang())?.english || 'English');
      result.className = 'pre small';
      result.textContent = t('test_ok', modelLabel(aitest.testMode().model), (r.ms / 1000).toFixed(1), r.text);
    } catch (e) {
      result.className = 'pre small error-text';
      result.textContent = errorMessage(e);
    } finally {
      tryBtn.disabled = false;
    }
  }, { kind: 'secondary', icon: 'play' });

  return card(
    h('div', { class: 'row' }, h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, t('test_key')),
      h('div', { class: 'row-sub' }, mode.key ? t('test_key_set', mode.key.slice(-4)) : t('test_key_none')))),
    mode.key ? h('div', { class: 'row-actions' }, removeKey)
      : h('div', { class: 'stack' }, h('p', { class: 'muted small' }, t('test_key_get')), h('div', { class: 'inline-form' }, keyInput, saveKey)),
    h('div', { class: 'field-label' }, t('test_model')),
    chipRow(MODELS.map(([id]) => id), mode.model, (id) => { aitest.setTestModel(id); render(); }, modelLabel),
    h('div', { class: 'field-label' }, t('test_model_other')),
    h('div', { class: 'inline-form' }, other, useOther),
    mode.key ? h('div', { class: 'row-actions' }, tryBtn) : null,
    result,
    h('p', { class: 'muted small' }, t('test_body')));
}

// ---------------------------------------------------------------- parent pairing
function parentCard(hasPin) {
  const status = h('div', { class: 'row-sub' }, t(parent.isPaired() ? 'parent_paired' : 'parent_not_paired'));
  // Refresh quietly: the server knows best whether a parent is still paired.
  parent.parentCount().then((n) => { status.textContent = t(n > 0 ? 'parent_paired' : 'parent_not_paired'); }).catch(() => {});
  const pairBtn = button(t('parent_pair_another'), async () => {
    if (hasPin && !(await askPin(verifyPin))) return;
    let already = 0;
    try { already = await parent.parentCount(); } catch { /* offline: the panel says so */ }
    const panel = parent.pairingPanel({
      name: store.get().profile.name, alreadyPaired: already,
      onPaired: () => { toast(t('pair_done')); dlg.close(); render(); },
    });
    const dlg = dialog({
      title: t('pair_title'),
      body: h('div', { class: 'stack' }, h('p', { class: 'muted' }, t('dg_pair_body')), panel.el),
      actions: [{ text: t('close'), onClick: (c) => c() }],
      onClose: () => panel.stop(),
    });
  }, { kind: 'secondary' });
  return card(h('div', { class: 'row' }, h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, t('parent_pair_another')), status)),
    h('div', { class: 'row-actions' }, pairBtn), h('p', { class: 'muted small' }, t('dg_pair_settings_body')));
}

// ---------------------------------------------------------------- account & backup
const when = (ms) => new Date(ms).toLocaleString(getLang(), { dateStyle: 'medium', timeStyle: 'short' });

/** Turns a cloud.js error code into a friendly sentence. */
function cloudError(e) {
  return { wrong: t('acct_wrong'), exists: t('acct_exists'), bad_input: t('acct_bad_input'),
    not_configured: t('error_not_configured') }[e?.code] ?? (navigator.onLine ? t('backup_failed') : t('error_offline'));
}

/** Runs `fn` with the button disabled, shows a toast on failure. */
async function busy(btn, fn) {
  btn.disabled = true;
  try { await fn(); } catch (e) { toast(cloudError(e)); } finally { btn.disabled = false; }
}

function accountCard(hasPin) {
  const acct = cloud.account();
  if (!acct.signedIn) {
    return card(h('div', { class: 'row' }, h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, t('acct_signed_out')),
      h('div', { class: 'row-sub' }, t('acct_body')))),
    h('div', { class: 'row-actions' }, button(t('acct_sign_in'), signInDialog, { kind: 'primary' })));
  }
  const p = cloud.prefs();
  const backupBtn = button(t('backup_now'), () => busy(backupBtn, async () => { await cloud.backupNow(store.get()); toast(t('backup_done')); render(); }), { kind: 'primary', icon: 'refresh' });
  const restoreBtn = button(t('backup_restore'), () => busy(restoreBtn, () => restore(hasPin)), { kind: 'secondary' });
  const deleteBtn = button(t('backup_delete'), () => busy(deleteBtn, async () => {
    if (!(await confirmDialog(t('backup_delete'), t('backup_delete_confirm'), t('delete'), { danger: true }))) return;
    await cloud.deleteBackup(); toast(t('backup_delete') + ' ✓'); render();
  }), { kind: 'text' });
  return card(
    h('div', { class: 'row' }, h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, t('acct_signed_in_as', acct.email)),
      h('div', { class: 'row-sub' }, p.lastBackupAt ? t('backup_last', when(p.lastBackupAt)) : t('backup_never'))),
    button(t('acct_sign_out'), async () => { await cloud.signOut(); parent.forgetLocal(); render(); }, { kind: 'text' })),
    switchRow(t('backup_auto'), null, p.autoBackup, (on) => { cloud.setPrefs({ autoBackup: on }); render(); }),
    h('div', { class: 'row-actions' }, backupBtn, restoreBtn, deleteBtn),
    h('p', { class: 'muted small' }, t('acct_body')));
}

async function restore(hasPin) {
  const b = await cloud.fetchBackup();
  if (!b) { toast(t('backup_none')); return; }
  if (!(await confirmDialog(t('backup_restore'), t('backup_restore_confirm', when(Date.parse(b.updatedAt))), t('backup_restore'), { danger: true }))) return;
  if (hasPin && !(await askPin(verifyPin))) return;
  store.update((d) => { cloud.restoreInto(d, b.data, store.newId); });
  const d = store.get();
  setLang(d.language); desktop.setLanguage?.(d.language); applyTheme(d.theme);
  toast(t('backup_restored'));
  render();
}

function signInDialog() {
  const email = h('input', { class: 'input', type: 'email', autocomplete: 'email', placeholder: t('acct_email'), 'aria-label': t('acct_email') });
  const pass = h('input', { class: 'input', type: 'password', autocomplete: 'current-password', placeholder: t('acct_password'), 'aria-label': t('acct_password') });
  const msg = h('p', { class: 'muted small', role: 'status' });
  const go = (fn) => async (close) => {
    msg.textContent = '';
    try {
      const r = await fn(email.value, pass.value);
      if (r?.confirmEmail) { msg.textContent = t('acct_check_email', email.value.trim()); return; }
      close();
      // Back up right away when this device has data and the account has none yet.
      try { if (!(await cloud.fetchBackup())) await cloud.backupNow(store.get()); } catch { /* later */ }
      render();
    } catch (e) {
      msg.textContent = e.code === 'confirm_email' ? t('acct_check_email', email.value.trim()) : cloudError(e);
    }
  };
  dialog({
    title: t('section_account'),
    body: h('div', { class: 'stack' }, h('p', { class: 'muted small' }, t('acct_body')), email, pass, msg),
    actions: [
      { text: t('cancel'), onClick: (close) => close() },
      { text: t('acct_create'), onClick: go(cloud.signUp) },
      { text: t('acct_sign_in'), kind: 'primary', onClick: go(cloud.signIn) },
    ],
  });
  setTimeout(() => email.focus(), 30);
}

/** Update status and a "Check for updates" button (installed app only). */
function updateRow() {
  const u = updateInfo;
  if (u.status === 'unavailable') return desktop.isDesktop ? h('p', { class: 'muted small' }, t('dg_update_portable')) : null;
  const text = {
    checking: t('dg_update_checking'), downloading: t('dg_update_downloading', u.version || ''),
    current: t('dg_update_current'), error: t('dg_update_error'), ready: t('dg_update_ready', u.version || ''),
  }[u.status];
  return h('div', { class: 'row-actions' },
    u.status === 'ready'
      ? button(t('dg_update_restart'), () => desktop.installUpdate(), { kind: 'primary', icon: 'refresh' })
      : button(t('dg_check_updates'), () => desktop.checkUpdate(), { kind: 'secondary', icon: 'refresh', disabled: u.status === 'checking' || u.status === 'downloading' }),
    text ? h('span', { class: 'muted small' }, text) : null);
}

function editProfile() {
  const d = store.get();
  const name = h('input', { class: 'input', value: d.profile.name, maxlength: 40, placeholder: t('your_name') });
  const levels = levelPicker(d.profile.level);
  dialog({
    title: t('edit_profile'),
    body: h('div', { class: 'stack' }, h('label', { class: 'field-label' }, t('your_name')), name, h('label', { class: 'field-label' }, t('your_level')), levels.el),
    actions: [
      { text: t('cancel'), onClick: (close) => close() },
      { text: t('save'), kind: 'primary', onClick: (close) => {
        if (!name.value.trim()) { name.focus(); return; }
        store.update((x) => { x.profile = { name: name.value.trim(), level: levels.get() }; });
        close(); render();
      } },
    ],
  });
  setTimeout(() => name.focus(), 30);
}

// ---------------------------------------------------------------- theme
let themeMedia = null;
export function applyTheme(theme) {
  themeMedia ??= window.matchMedia('(prefers-color-scheme: dark)');
  const apply = () => {
    const th = store.get().theme;
    document.documentElement.dataset.theme = th === 'system' ? (themeMedia.matches ? 'dark' : 'light') : th;
  };
  if (!themeMedia.hooked) { themeMedia.addEventListener('change', apply); themeMedia.hooked = true; }
  if (theme) document.documentElement.dataset.theme = theme === 'system' ? (themeMedia.matches ? 'dark' : 'light') : theme;
  else apply();
}

// ---------------------------------------------------------------- background jobs
const TICK_SEC = 15;
export function startBackgroundJobs() {
  // Study time = Study Buddy open, in front, and in use.
  let lastInput = Date.now();
  for (const ev of ['mousemove', 'keydown', 'mousedown', 'wheel']) window.addEventListener(ev, () => { lastInput = Date.now(); }, { passive: true });
  setInterval(() => {
    if (store.get().onboarded && document.visibilityState === 'visible' && document.hasFocus() && Date.now() - lastInput < 5 * 60_000) store.addStudySeconds(TICK_SEC);
    checkReminder();
  }, TICK_SEC * 1000);

  // Daily cloud backup while signed in (checked now and every hour).
  const autoBackup = () => cloud.autoBackupIfDue(store.get);
  setTimeout(autoBackup, 20_000);
  setInterval(autoBackup, 3600_000);

  setInterval(() => {
    if (pomo.running && pomoLeft() === 0) pomoFinish(true);
    if (pomoEl && document.querySelector('.pomo')) pomoEl.draw();
  }, 500);
}

function checkReminder() {
  const d = store.get();
  const r = d.reminder;
  if (!d.onboarded || !r?.enabled) return;
  const today = todayIso();
  const now = new Date();
  const hhmm = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
  if (d.lastReminder === today || hhmm < r.time) return;
  store.update((x) => { x.lastReminder = today; });
  const subjects = [...new Set(d.plan.filter((p) => p.date === today && !p.done).map((p) => p.subject))];
  desktop.notify(t('reminder_title'), subjects.length ? t('reminder_plan', subjects.join(', ')) : t('reminder_generic'));
}

// ---------------------------------------------------------------- quitting
let quitting = false;
/** The tray's Quit asks here first: with Focus Guard on, the parent PIN is needed. */
export async function guardQuit() {
  if (quitting) return;
  quitting = true;
  try {
    const f = await desktop.getFocus();
    if (!f.settings.enabled || !f.hasPin || await askPin(verifyPin, t('dg_quit_needs_pin'))) await desktop.quit();
  } finally { quitting = false; }
}
