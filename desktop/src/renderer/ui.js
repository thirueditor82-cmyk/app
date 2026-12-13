// Tiny DOM helpers and shared widgets (buttons, chips, switch, PIN pad, dialogs, toasts).
import { t } from './i18n.js';

/** h('div', {class: 'x', onclick: fn}, child, 'text', [more]) → Element */
export function h(tag, props, ...children) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (v === undefined || v === null || v === false) continue;
    if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2).toLowerCase(), v);
    else if (k === 'class') el.className = v;
    else if (k === 'html') el.innerHTML = v;
    else if (k === 'style' && typeof v === 'object') Object.assign(el.style, v);
    else if (k in el && typeof v !== 'string') el[k] = v;
    else el.setAttribute(k, v === true ? '' : v);
  }
  append(el, children);
  return el;
}
function append(el, children) {
  for (const c of children.flat(Infinity)) {
    if (c === null || c === undefined || c === false) continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
}

const P = (d) => `<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${d}</svg>`;
export const ICONS = {
  chat: P('<path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.4A8 8 0 1 1 21 12z"/>'),
  tools: P('<path d="M14.7 6.3a4 4 0 0 0-5.4 5.4L3 18l3 3 6.3-6.3a4 4 0 0 0 5.4-5.4l-2.6 2.6-2.4-.6-.6-2.4z"/>'),
  shield: P('<path d="M12 3l8 3v6c0 4.5-3.4 8.4-8 9-4.6-.6-8-4.5-8-9V6z"/>'),
  chart: P('<path d="M4 20V10M10 20V4M16 20v-8M22 20H2"/>'),
  gear: P('<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>'),
  plus: P('<path d="M12 5v14M5 12h14"/>'),
  send: P('<path d="M22 2 11 13M22 2l-7 20-4-9-9-4z"/>'),
  stop: P('<rect x="6" y="6" width="12" height="12" rx="2"/>'),
  attach: P('<path d="m21.4 11.1-9.2 9.2a6 6 0 0 1-8.5-8.5l9.2-9.2a4 4 0 0 1 5.7 5.7l-9.2 9.2a2 2 0 0 1-2.8-2.8l8.5-8.5"/>'),
  trash: P('<path d="M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6"/>'),
  copy: P('<rect x="9" y="9" width="12" height="12" rx="2"/><path d="M5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1"/>'),
  back: P('<path d="M15 18l-6-6 6-6"/>'),
  book: P('<path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20V3H6.5A2.5 2.5 0 0 0 4 5.5z"/><path d="M4 19.5V21h16"/>'),
  bulb: P('<path d="M9 18h6M10 22h4M12 2a7 7 0 0 0-4 12.7V17h8v-2.3A7 7 0 0 0 12 2z"/>'),
  quiz: P('<circle cx="12" cy="12" r="9"/><path d="M9.1 9a3 3 0 0 1 5.8 1c0 2-3 3-3 3M12 17h.01"/>'),
  cards: P('<rect x="2" y="6" width="15" height="13" rx="2"/><path d="M7 3h13a2 2 0 0 1 2 2v11"/>'),
  doc: P('<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6M8 13h8M8 17h8"/>'),
  calendar: P('<rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/>'),
  target: P('<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1"/>'),
  pen: P('<path d="M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z"/>'),
  leaf: P('<path d="M11 20A7 7 0 0 1 9.8 6.1C15.5 5 17 4.5 19 2c1 2 2 4.2 2 8 0 5.5-4.8 10-10 10z"/><path d="M2 21c0-3 1.9-5.4 5.1-6"/>'),
  lock: P('<rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>'),
  play: P('<path d="M7 4v16l13-8z"/>'),
  pause: P('<path d="M7 4h3v16H7zM14 4h3v16h-3z"/>'),
  refresh: P('<path d="M21 12a9 9 0 1 1-2.6-6.4L21 8M21 3v5h-5"/>'),
  skip: P('<path d="M5 4l10 8-10 8zM19 5v14"/>'),
  check: P('<path d="M20 6 9 17l-5-5"/>'),
  search: P('<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>'),
  globe: P('<circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18"/>'),
  close: P('<path d="M18 6 6 18M6 6l12 12"/>'),
};
export const icon = (name, cls = 'icon') => h('span', { class: cls, html: ICONS[name] || '' });

export function button(text, onClick, { kind = 'primary', icon: ic, disabled, title } = {}) {
  return h('button', { class: `btn btn-${kind}`, onclick: onClick, disabled, title, type: 'button' }, ic ? icon(ic) : null, text ? h('span', {}, text) : null);
}
export const iconButton = (name, onClick, title) => h('button', { class: 'icon-btn', onclick: onClick, title, 'aria-label': title, type: 'button' }, icon(name));

export function chip(text, onClick, selected = false) {
  return h('button', { class: 'chip' + (selected ? ' selected' : ''), onclick: onClick, type: 'button', 'aria-pressed': String(selected) }, text);
}
export function chipRow(options, selected, onSelect, label = (x) => x) {
  return h('div', { class: 'chips' }, options.map((o) => chip(label(o), () => onSelect(o), o === selected)));
}

export function toggle(checked, onChange, labelText) {
  const input = h('input', { type: 'checkbox', checked, onchange: (e) => { e.preventDefault(); const want = input.checked; input.checked = !want; onChange(want); } });
  return h('label', { class: 'switch', title: labelText }, input, h('span', { class: 'slider' }));
}

/** Row with a label, optional subtitle and a switch. Clicking the row toggles it. */
export function switchRow(label, subtitle, checked, onChange) {
  const sw = toggle(checked, onChange, label);
  return h('div', { class: 'row clickable', onclick: (e) => { if (!e.target.closest('.switch')) onChange(!checked); } },
    h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, label), subtitle ? h('div', { class: 'row-sub' }, subtitle) : null), sw);
}

export function card(...children) { return h('div', { class: 'card' }, ...children); }
export const sectionLabel = (text) => h('div', { class: 'section-label' }, text);

export function toast(text) {
  const el = h('div', { class: 'toast', role: 'status' }, text);
  document.body.append(el);
  setTimeout(() => el.classList.add('show'), 10);
  setTimeout(() => { el.classList.remove('show'); setTimeout(() => el.remove(), 300); }, 3200);
}

/** Modal dialog. Returns {close}. */
export function dialog({ title, body, actions = [], onClose, dismissible = true }) {
  const backdrop = h('div', { class: 'backdrop' });
  const close = () => { backdrop.remove(); document.removeEventListener('keydown', onKey); onClose?.(); };
  const onKey = (e) => { if (e.key === 'Escape' && dismissible) close(); };
  document.addEventListener('keydown', onKey);
  const box = h('div', { class: 'dialog', role: 'dialog', 'aria-modal': 'true' },
    title ? h('h3', {}, title) : null, body,
    actions.length ? h('div', { class: 'dialog-actions' }, actions.map((a) => button(a.text, () => a.onClick(close), { kind: a.kind || 'text' }))) : null);
  backdrop.append(box);
  if (dismissible) backdrop.addEventListener('mousedown', (e) => { if (e.target === backdrop) close(); });
  document.body.append(backdrop);
  return { close, box };
}

export function confirmDialog(title, text, confirmText, { danger = false } = {}) {
  return new Promise((resolve) => {
    let answered = false;
    dialog({
      title, body: h('p', { class: 'muted' }, text),
      actions: [
        { text: t('cancel'), onClick: (close) => { answered = true; close(); resolve(false); } },
        { text: confirmText, kind: danger ? 'danger' : 'primary', onClick: (close) => { answered = true; close(); resolve(true); } },
      ],
      onClose: () => { if (!answered) resolve(false); },
    });
  });
}

/** Four dots + number pad; calls onComplete(pin) after 4 digits. Keyboard digits work too. */
export function pinPad(title, onComplete) {
  let pin = '';
  const dots = h('div', { class: 'pin-dots' }, [0, 1, 2, 3].map(() => h('span', { class: 'pin-dot' })));
  const titleEl = h('div', { class: 'pin-title' }, title);
  const errorEl = h('div', { class: 'pin-error', 'aria-live': 'polite' }, ' ');
  const render = () => [...dots.children].forEach((d, i) => d.classList.toggle('filled', i < pin.length));
  const press = (k) => {
    if (k === '⌫') pin = pin.slice(0, -1);
    else if (pin.length < 4) {
      pin += k;
      if (pin.length === 4) { const p = pin; pin = ''; setTimeout(render, 120); render(); onComplete(p); return; }
    }
    render();
  };
  const keys = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '', '0', '⌫'];
  const pad = h('div', { class: 'pin-pad' }, keys.map((k) => (k ? h('button', { class: 'pin-key', type: 'button', onclick: () => press(k), 'aria-label': k === '⌫' ? t('delete') : k }, k) : h('span'))));
  const el = h('div', { class: 'pin' }, titleEl, dots, errorEl, pad);
  const onKey = (e) => {
    if (!el.isConnected) { document.removeEventListener('keydown', onKey); return; }
    if (/^[0-9]$/.test(e.key)) press(e.key);
    else if (e.key === 'Backspace') press('⌫');
  };
  document.addEventListener('keydown', onKey);
  return {
    el,
    setTitle: (s) => { titleEl.textContent = s; },
    setError: (s) => { errorEl.textContent = s || ' '; },
  };
}

/** Choose a new PIN (enter twice). Resolves to the PIN, or null if cancelled. */
export function newPinFlow(container, onSet) {
  let first = null;
  const pad = pinPad(t('choose_pin'), (p) => {
    if (first === null) { first = p; pad.setTitle(t('confirm_pin')); pad.setError(''); }
    else if (first === p) onSet(p);
    else { first = null; pad.setTitle(t('choose_pin')); pad.setError(t('pins_dont_match')); }
  });
  container.append(pad.el);
  return pad;
}

export function askNewPin() {
  return new Promise((resolve) => {
    let done = false;
    const body = h('div');
    const d = dialog({ body, actions: [{ text: t('cancel'), onClick: (close) => close() }], onClose: () => { if (!done) resolve(null); } });
    newPinFlow(body, (p) => { done = true; d.close(); resolve(p); });
  });
}

/** Asks for the parent PIN; `verify(pin)` → Promise<boolean>. Resolves true when correct. */
export function askPin(verify, title = t('enter_parent_pin')) {
  return new Promise((resolve) => {
    let done = false;
    const body = h('div');
    const d = dialog({ body, actions: [{ text: t('cancel'), onClick: (close) => close() }], onClose: () => { if (!done) resolve(false); } });
    const pad = pinPad(title, async (p) => {
      if (await verify(p)) { done = true; d.close(); resolve(true); } else pad.setError(t('wrong_pin'));
    });
    body.append(pad.el);
  });
}

export function minutesLabel(min) {
  const m = Math.max(0, Math.round(min));
  const hrs = Math.floor(m / 60); const r = m % 60;
  if (hrs === 0) return `${r}m`;
  return r === 0 ? `${hrs}h` : `${hrs}h ${r}m`;
}

export function prettyDate(iso, lang) {
  const d = new Date(iso + 'T12:00:00');
  return d.toLocaleDateString(lang === 'en' ? undefined : lang, { weekday: 'short', day: 'numeric', month: 'short' });
}
