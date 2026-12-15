// Study Buddy for computers: app shell, onboarding, navigation and the Ask Buddy chat.
import * as store from './store.js';
import { t, setLang, getLang, LANGUAGES, languageName } from './i18n.js';
import { h, icon, button, iconButton, chip, card, toast, confirmDialog, newPinFlow, minutesLabel } from './ui.js';
import { renderMarkdown } from './md.js';
import { streamReply, generate, errorMessage, filePart, isSupportedFile } from './ai.js';
import { quickTitle, todayIso } from '../shared/logic.mjs';
import { desktop } from './bridge.js';
import { renderTools, renderTool } from './tools.js';
import { startClaudeLink } from './claude.js';
import * as parent from './parent.js';
import { renderFocus, renderReports, renderSettings, applyTheme, startBackgroundJobs, guardQuit } from './pages.js';

export const LEVELS = [...Array.from({ length: 12 }, (_, i) => `Class ${i + 1}`), 'College', 'Adult learner'];

/** Level chips plus "Other", which shows a box to type any level. Returns {el, get()}. */
export function levelPicker(initial) {
  let level = initial || '';
  let other = !!level && !LEVELS.includes(level);
  const input = h('input', { class: 'input', maxlength: 40, placeholder: t('level_other_hint'), value: other ? level : '',
    oninput: (e) => { level = e.target.value; } });
  const chips = h('div', { class: 'chips' });
  const el = h('div', { class: 'stack' }, chips, input);
  const draw = () => {
    chips.replaceChildren(...LEVELS.map((l) => chip(l, () => { other = false; level = l; draw(); }, !other && l === level)),
      chip(t('level_other'), () => { if (!other) { other = true; level = input.value; draw(); input.focus(); } }, other));
    input.hidden = !other;
  };
  draw();
  return { el, get: () => level.trim() };
}

/** Shared context the pages use to talk to Buddy. */
export const ctx = {
  profile: () => store.get().profile,
  languageName: () => languageName(getLang()),
  navigate: (hash) => { if (location.hash === hash) render(); else location.hash = hash; },
};

const root = document.getElementById('app');

function boot() {
  const d = store.get();
  if (!d.onboarded && !d.languageChosen) {
    // First run: start in the computer's language when Study Buddy has it.
    const sys = (navigator.language || 'en').slice(0, 2).toLowerCase();
    if (LANGUAGES.some((l) => l.tag === sys)) store.update((x) => { x.language = sys; });
  }
  setLang(store.get().language);
  applyTheme(d.theme);
  window.addEventListener('hashchange', render);
  desktop.onQuitRequest?.(() => guardQuit());
  desktop.onFocusChanged?.(() => { if (location.hash.startsWith('#/focus')) render(); else renderSidebarStatus(); });
  desktop.onUpdate?.((u) => { updateInfo = u; drawUpdateBox(); if (location.hash.startsWith('#/settings')) render(); });
  desktop.getUpdate?.().then((u) => { updateInfo = u; drawUpdateBox(); });
  startBackgroundJobs();
  startClaudeLink();
  parent.startParentAlerts();
  render();
}

// ---------------------------------------------------------------- onboarding
let onbStep = 'language'; // language first, so everything after it is in the learner's language
function renderOnboarding() {
  root.replaceChildren();
  const d = store.get();
  const wrap = h('div', { class: 'onboarding' });
  root.append(wrap);
  const logo = h('div', { class: 'brand' }, h('img', { class: 'logo', src: 'img/mascot.png', alt: '' }), h('span', { class: 'brand-name' }, t('app_name')));

  if (onbStep === 'intro') {
    const items = [['chat', 'intro1_title', 'intro1_body'], ['tools', 'intro2_title', 'intro2_body'], ['shield', 'intro3_title', 'dg_how_title']];
    const current = LANGUAGES.find((l) => l.tag === getLang());
    wrap.append(
      h('div', { class: 'onb-top' }, button(`${t('language')}: ${current.native}`, () => { onbStep = 'language'; render(); }, { kind: 'text', icon: 'globe' })),
      h('img', { class: 'full-logo', src: 'img/logo.png', alt: t('app_name') }), h('div', { class: 'intro-grid' }, items.map(([ic, ti, bo], i) => h('div', { class: 'intro-card' },
      h('div', { class: 'illus' }, icon(ic)), h('h2', {}, t(ti)), h('p', { class: 'muted' }, i === 2 ? t('dg_focus_off_sub') : t(bo))))),
    button(t('get_started'), () => { onbStep = 'profile'; render(); }, { kind: 'primary big' }));
  } else if (onbStep === 'language') {
    wrap.append(logo, h('h1', {}, t('choose_language')), h('p', { class: 'muted' }, t('choose_language_body')),
      h('div', { class: 'lang-grid' }, LANGUAGES.map((l) => h('button', {
        class: 'lang-card' + (l.tag === d.language ? ' selected' : ''), type: 'button',
        onclick: () => { store.update((x) => { x.language = l.tag; x.languageChosen = true; }); setLang(l.tag); desktop.setLanguage?.(l.tag); onbStep = 'intro'; render(); },
      }, h('div', { class: 'lang-native' }, l.native), l.native !== l.english ? h('div', { class: 'muted' }, l.english) : null))));
  } else if (onbStep === 'profile') {
    const name = h('input', { class: 'input', value: d.profile.name, placeholder: t('your_name'), maxlength: 40, autofocus: true });
    const levels = levelPicker(d.profile.level);
    const next = button(t('next'), () => {
      if (!name.value.trim()) { name.focus(); return; }
      store.update((x) => { x.profile = { name: name.value.trim(), level: levels.get() }; });
      onbStep = parent.needsParent(levels.get()) ? 'parent' : 'pin'; render();
    }, { kind: 'primary big' });
    name.addEventListener('keydown', (e) => { if (e.key === 'Enter') next.click(); });
    wrap.append(logo, h('h1', {}, t('about_you')), h('p', { class: 'muted' }, t('about_you_body')),
      h('label', { class: 'field-label' }, t('your_name')), name,
      h('label', { class: 'field-label' }, t('your_level')), levels.el, next);
    setTimeout(() => name.focus(), 50);
  } else if (onbStep === 'parent') {
    // School students pair with a parent's phone. No Skip: Next unlocks once a parent typed the code
    // (or when this build has no cloud to pair with).
    const next = button(t('next'), () => { panel.stop(); onbStep = 'pin'; render(); }, { kind: 'primary big', disabled: parent.available() && !parent.isPaired() });
    const panel = parent.pairingPanel({ name: d.profile.name, onPaired: () => { next.disabled = false; } });
    wrap.append(logo, h('div', { class: 'illus small' }, icon('shield')), h('h1', { class: 'center-text' }, t('pair_title')),
      h('p', { class: 'muted center-text' }, t('dg_pair_body')), panel.el,
      h('div', { class: 'row-actions' }, button(t('back'), () => { panel.stop(); onbStep = 'profile'; render(); }, { kind: 'text' }), next));
  } else if (onbStep === 'pin') {
    const padBox = h('div', { class: 'center' });
    wrap.append(logo, h('div', { class: 'illus small' }, icon('lock')), h('h1', { class: 'center-text' }, t('onb_pin_title')),
      h('p', { class: 'muted center-text' }, t('onb_pin_body')), padBox);
    newPinFlow(padBox, async (pin) => {
      await desktop.setPin(pin);
      store.update((x) => { x.onboarded = true; });
      location.hash = '#/chat';
      render();
    });
  }
}

// ---------------------------------------------------------------- shell
let sidebarStatus = null;
let updateBox = null;
export let updateInfo = { status: 'unavailable' };

/** "Version x is ready · Restart to update", shown in the sidebar once an update has downloaded. */
function drawUpdateBox() {
  if (!updateBox) return;
  if (updateInfo.status !== 'ready') { updateBox.replaceChildren(); updateBox.hidden = true; return; }
  updateBox.hidden = false;
  updateBox.replaceChildren(h('div', { class: 'row-title' }, t('dg_update_ready', updateInfo.version)),
    button(t('dg_update_restart'), () => desktop.installUpdate(), { kind: 'primary', icon: 'refresh' }));
}
let searchText = '';

let labelsLang = null;
export function render() {
  if (labelsLang !== getLang()) {
    // Tray menu and notices from the main process use the learner's language.
    labelsLang = getLang();
    desktop.setLanguage?.(labelsLang);
    desktop.setLabels?.({ open: t('dg_tray_open'), quit: t('dg_tray_quit'), stillRunning: t('dg_still_running'), title: t('app_name') });
  }
  if (!store.get().onboarded) { renderOnboarding(); return; }
  const route = (location.hash || '#/chat').slice(2).split('/');
  const [page, arg] = route;
  root.replaceChildren(sidebar(page, arg), h('main', { class: 'main', id: 'view' }));
  const view = document.getElementById('view');
  switch (page) {
    case 'tools': renderTools(view); break;
    case 'tool': renderTool(view, arg, route.slice(2)); break;
    case 'focus': renderFocus(view); break;
    case 'reports': renderReports(view); break;
    case 'settings': renderSettings(view); break;
    default: renderChat(view, arg); break;
  }
}

function sidebar(page, arg) {
  const d = store.get();
  const nav = (hash, ic, label, active) => h('a', { class: 'nav-item' + (active ? ' active' : ''), href: hash }, icon(ic), h('span', {}, label));
  const search = h('input', { class: 'input search', placeholder: t('search_chats'), value: searchText,
    oninput: (e) => { searchText = e.target.value; drawList(); } });
  const list = h('div', { class: 'conv-list' });
  const drawList = () => {
    const q = searchText.trim().toLowerCase();
    const convs = [...d.conversations].sort((a, b) => b.updatedAt - a.updatedAt)
      .filter((c) => !q || c.title.toLowerCase().includes(q) || c.messages.some((m) => m.text.toLowerCase().includes(q)));
    if (!convs.length) { list.replaceChildren(h('div', { class: 'muted small pad' }, d.conversations.length ? t('no_results') : t('no_chats_yet'))); return; }
    const today = todayIso(); const yest = todayIso(new Date(Date.now() - 86_400_000));
    const groups = [[t('today'), []], [t('yesterday'), []], [t('earlier'), []]];
    for (const c of convs) {
      const day = todayIso(new Date(c.updatedAt));
      groups[day === today ? 0 : day === yest ? 1 : 2][1].push(c);
    }
    list.replaceChildren(...groups.filter((g) => g[1].length).map(([label, items]) => h('div', {},
      h('div', { class: 'conv-group' }, label),
      items.map((c) => h('div', { class: 'conv' + (page === 'chat' && arg === c.id ? ' active' : '') },
        h('a', { href: `#/chat/${c.id}`, class: 'conv-title', title: c.title }, c.title),
        iconButton('trash', async () => {
          if (await confirmDialog(t('delete_chat_title'), c.title, t('delete'), { danger: true })) {
            store.update((x) => { x.conversations = x.conversations.filter((y) => y.id !== c.id); });
            if (arg === c.id) location.hash = '#/chat'; else render();
          }
        }, t('delete')))))));
  };
  drawList();
  sidebarStatus = h('a', { class: 'focus-pill', href: '#/focus' });
  renderSidebarStatus();
  updateBox = h('div', { class: 'update-box', hidden: true });
  drawUpdateBox();
  return h('aside', { class: 'sidebar' },
    h('div', { class: 'brand' }, h('img', { class: 'logo', src: 'img/mascot.png', alt: '' }), h('span', { class: 'brand-name' }, t('app_name'))),
    button(t('new_chat'), () => { location.hash = '#/chat'; render(); }, { kind: 'primary', icon: 'plus' }),
    h('nav', { class: 'nav' },
      nav('#/chat', 'chat', t('chat_history'), page === 'chat' || !page),
      nav('#/tools', 'tools', t('study_tools'), page === 'tools' || page === 'tool'),
      nav('#/focus', 'shield', t('focus_guard'), page === 'focus'),
      nav('#/reports', 'chart', t('reports'), page === 'reports'),
      nav('#/settings', 'gear', t('settings'), page === 'settings')),
    search, list, updateBox, sidebarStatus);
}

export async function renderSidebarStatus() {
  if (!sidebarStatus) return;
  const f = await desktop.getFocus();
  const on = f.settings.enabled;
  sidebarStatus.className = 'focus-pill' + (on ? ' on' : '');
  sidebarStatus.replaceChildren(icon('shield'), h('span', {},
    !on ? t('focus_pill_off').replace(/·.*$/, '').trim() : f.minutesLeft != null ? t('focus_pill_left', minutesLabel(f.minutesLeft)) : t('focus_pill_on')));
}

// ---------------------------------------------------------------- chat
let replying = null; // {convId, controller}

function greeting() {
  const hr = new Date().getHours();
  return t(hr < 12 ? 'good_morning' : hr < 17 ? 'good_afternoon' : 'good_evening');
}

function renderChat(view, convId) {
  const d = store.get();
  const conv = convId ? d.conversations.find((c) => c.id === convId) : null;
  if (convId && !conv) { location.hash = '#/chat'; return; }
  let attachment = null; // {file, label}

  const messagesEl = h('div', { class: 'messages' });
  const scroller = h('div', { class: 'chat-scroll' }, messagesEl);
  const input = h('textarea', { class: 'chat-input', rows: 1, placeholder: t(conv ? 'reply_placeholder' : 'ask_placeholder') });
  const fileInput = h('input', { type: 'file', accept: 'image/*,application/pdf', hidden: true });
  const attachChip = h('div', { class: 'attach-chip', hidden: true });
  const sendBtn = h('button', { class: 'send-btn', type: 'button', title: t('send') }, icon('send'));
  const setAttachment = (file) => {
    if (!file) { attachment = null; attachChip.hidden = true; return; }
    if (!isSupportedFile(file)) { toast(t('file_not_supported')); return; }
    attachment = { file, label: file.name };
    attachChip.replaceChildren(icon(file.type === 'application/pdf' ? 'doc' : 'attach'), h('span', {}, file.name), iconButton('close', () => setAttachment(null), t('remove')));
    attachChip.hidden = false;
  };
  fileInput.addEventListener('change', () => { setAttachment(fileInput.files[0]); fileInput.value = ''; });
  input.addEventListener('input', () => { input.style.height = 'auto'; input.style.height = Math.min(input.scrollHeight, 200) + 'px'; });
  input.addEventListener('keydown', (e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); send(); } });
  input.addEventListener('paste', (e) => { const f = [...(e.clipboardData?.files || [])][0]; if (f) { e.preventDefault(); setAttachment(f); } });
  view.addEventListener('dragover', (e) => e.preventDefault());
  view.addEventListener('drop', (e) => { e.preventDefault(); setAttachment(e.dataTransfer.files[0]); });
  sendBtn.addEventListener('click', () => (replying ? stop() : send()));

  const header = h('div', { class: 'page-header' }, h('h2', { class: 'page-title' }, conv ? conv.title : t('app_name')));
  view.append(header, scroller, h('div', { class: 'composer' }, attachChip,
    h('div', { class: 'composer-row' }, iconButton('attach', () => fileInput.click(), t('dg_attach')), input, sendBtn), fileInput));

  const drawMessages = (streamText = null, error = null) => {
    const c = conv ? store.get().conversations.find((x) => x.id === conv.id) : null;
    messagesEl.replaceChildren();
    if (!c) {
      messagesEl.append(h('div', { class: 'empty-chat' },
        h('img', { class: 'mascot-hero', src: 'img/mascot.png', alt: '' }),
        h('h1', {}, `${greeting()}${d.profile.name ? ', ' + d.profile.name : ''}`),
        h('p', { class: 'muted' }, t('what_to_study')),
        h('div', { class: 'suggestions' }, [['sugg_explain_title', 'sugg_explain_example'], ['sugg_quiz_title', 'sugg_quiz_example'],
          ['sugg_summarise_title', 'sugg_summarise_example'], ['sugg_plan_title', 'sugg_plan_example']].map(([ti, ex]) =>
          h('button', { class: 'suggestion', type: 'button', onclick: () => {
            if (ti === 'sugg_summarise_title') { input.value = t(ex); input.focus(); } else send(t(ex));
          } }, h('div', { class: 'sugg-title' }, t(ti)), h('div', { class: 'muted small' }, t(ex)))))));
      return;
    }
    for (const m of c.messages) messagesEl.append(bubble(m));
    if (streamText !== null) messagesEl.append(bubble({ user: false, text: streamText || '…', streaming: true }));
    if (error) {
      messagesEl.append(h('div', { class: 'error-box' }, h('span', {}, error.text),
        error.canRetry ? button(t('retry'), () => respond(c.id, error.prompt, error.att), { kind: 'secondary' }) : null));
    }
    const last = c.messages[c.messages.length - 1];
    if (streamText === null && !error && last && !last.user) {
      messagesEl.append(h('div', { class: 'chips quick' }, ['chip_hint', 'chip_simpler', 'chip_example', 'chip_quiz'].map((k) => chip(t(k), () => send(t(k))))));
    }
    scroller.scrollTop = scroller.scrollHeight;
  };
  drawMessages();
  input.focus();

  function bubble(m) {
    if (m.user) {
      return h('div', { class: 'msg user' }, m.attachment ? h('div', { class: 'msg-attach' }, icon('attach'), m.attachment) : null, h('div', { class: 'bubble' }, m.text));
    }
    return h('div', { class: 'msg buddy' }, h('img', { class: 'avatar mascot', src: 'img/mascot.png', alt: '' }),
      h('div', { class: 'buddy-body' }, h('div', { class: 'md', html: renderMarkdown(m.text) }),
        m.streaming ? null : h('div', { class: 'msg-actions' }, iconButton('copy', () => { navigator.clipboard.writeText(m.text); toast(t('copy') + ' ✓'); }, t('copy')))));
  }

  async function send(override) {
    if (replying) return;
    const att = override ? null : attachment;
    const typed = (override ?? input.value).trim();
    if (!typed && !att) return;
    const prompt = typed || t(att.file.type === 'application/pdf' ? 'default_pdf_prompt' : 'default_photo_prompt');
    if (!override) { input.value = ''; input.style.height = 'auto'; setAttachment(null); }
    let id = conv?.id;
    const isNew = !id;
    if (!id) {
      id = store.newId();
      store.update((x) => { x.conversations.push({ id, title: quickTitle(prompt), updatedAt: Date.now(), messages: [] }); });
    }
    store.update((x) => {
      const c = x.conversations.find((y) => y.id === id);
      c.messages.push({ user: true, text: prompt, attachment: att?.label });
      c.updatedAt = Date.now();
    });
    const attPart = att ? await filePart(att.file) : null;
    if (isNew) { location.hash = `#/chat/${id}`; pendingFirst = { id, prompt, attPart }; return; }
    respond(id, prompt, attPart);
  }

  function stop() { replying?.controller.abort(); }

  async function respond(id, prompt, attPart) {
    const controller = new AbortController();
    replying = { convId: id, controller };
    sendBtn.replaceChildren(icon('stop')); sendBtn.title = t('stop');
    drawMessages('');
    const history = store.get().conversations.find((c) => c.id === id).messages.slice(0, -1);
    let text = '';
    try {
      text = await streamReply({
        profile: ctx.profile(), languageName: ctx.languageName(), history, prompt, attachment: attPart, signal: controller.signal,
        onText: (s) => { text = s; if (messagesEl.isConnected) drawMessages(s); },
      });
      saveReply(id, text);
      replying = null;
      afterReply(id);
      nameChat(id, prompt);
    } catch (e) {
      if (text.trim()) saveReply(id, text);
      replying = null;
      afterReply(id, { text: errorMessage(e), canRetry: !text.trim(), prompt, att: attPart });
    }
  }
  /** Shows the finished reply here, or re-renders if the learner left and came back to this chat. */
  function afterReply(id, error = null) {
    if (messagesEl.isConnected) { drawMessages(null, error); resetSend(); }
    else if (location.hash === `#/chat/${id}`) render();
  }
  function resetSend() { sendBtn.replaceChildren(icon('send')); sendBtn.title = t('send'); }

  // A new chat navigates to its own URL first, then the reply starts there.
  if (pendingFirst && conv && pendingFirst.id === conv.id) {
    const p = pendingFirst; pendingFirst = null;
    respond(p.id, p.prompt, p.attPart);
  }
}
let pendingFirst = null;

function saveReply(id, text) {
  if (!text.trim()) return;
  store.update((x) => {
    const c = x.conversations.find((y) => y.id === id);
    if (c) { c.messages.push({ user: false, text: text.trim() }); c.updatedAt = Date.now(); }
  });
}

/** Asks Buddy for a short chat title (keeps the quick title if it fails). */
async function nameChat(id, prompt) {
  const c = store.get().conversations.find((x) => x.id === id);
  if (!c || c.named || c.messages.length > 2) return;
  try {
    const raw = await generate({
      profile: ctx.profile(), languageName: ctx.languageName(),
      prompt: 'Give a short title (2 to 5 words) for a study chat that begins with this message. Use the same language as the message. ' +
        `Reply with the title only, no quotes or punctuation at the end.\n\nMessage: "${prompt}"`,
    });
    const title = raw.split('\n').find((l) => l.trim())?.trim().replace(/^["*#\s]+|["*#.\s]+$/g, '');
    if (title && title.length <= 60) {
      store.update((x) => { const y = x.conversations.find((z) => z.id === id); if (y) { y.title = title; y.named = true; } });
      document.querySelectorAll('.conv-title').forEach((a) => { if (a.getAttribute('href') === `#/chat/${id}`) a.textContent = title; });
      if (location.hash === `#/chat/${id}`) { const el = document.querySelector('.page-title'); if (el) el.textContent = title; }
    }
  } catch { /* keep the quick title */ }
}

boot();
