// Pure study logic shared by the desktop app and its unit tests (ported from the Android app).

/** Gemini sometimes wraps JSON in ```json fences or adds text around it; this keeps just the JSON. */
export function cleanJson(raw) {
  let s = String(raw ?? '').trim();
  if (s.startsWith('```')) {
    const nl = s.indexOf('\n');
    s = (nl >= 0 ? s.slice(nl + 1) : s);
    const fence = s.lastIndexOf('```');
    if (fence >= 0) s = s.slice(0, fence);
    s = s.trim();
  }
  const starts = [s.indexOf('{'), s.indexOf('[')].filter((i) => i >= 0);
  const start = starts.length ? Math.min(...starts) : -1;
  const end = Math.max(s.lastIndexOf('}'), s.lastIndexOf(']'));
  return start >= 0 && end > start ? s.slice(start, end + 1) : s;
}

/** Quiz JSON → [{question, options[], answerIndex, explanation}]; malformed questions are skipped. */
export function parseQuiz(raw) {
  const data = JSON.parse(cleanJson(raw));
  const list = Array.isArray(data) ? data : (data && Array.isArray(data.questions) ? data.questions : []);
  const out = [];
  for (const o of list) {
    if (!o || typeof o !== 'object') continue;
    const question = String(o.question ?? '').trim();
    const options = Array.isArray(o.options) ? o.options.map((x) => String(x ?? '').trim()).filter(Boolean) : [];
    const answerIndex = Number.isInteger(o.answerIndex) ? o.answerIndex : -1;
    if (!question || options.length < 2 || answerIndex < 0 || answerIndex >= options.length) continue;
    out.push({ question, options, answerIndex, explanation: String(o.explanation ?? '').trim() });
  }
  return out;
}

export function quizPrompt(topic, level, count) {
  return `Create a multiple-choice quiz with exactly ${count} questions about "${topic}" for a learner at ${level} difficulty. ` +
    'Each question has 4 options and exactly one correct answer. Vary the questions (facts, understanding, application). ' +
    'Write the quiz in the same language as the topic text. ' +
    'Return ONLY JSON in this shape: {"questions":[{"question":"...","options":["...","...","...","..."],' +
    '"answerIndex":0,"explanation":"one or two friendly sentences explaining the right answer"}]}';
}

/** Flashcard JSON → {title, cards:[{front, back}]}. */
export function parseDeck(raw, fallbackTitle) {
  const data = JSON.parse(cleanJson(raw));
  const obj = Array.isArray(data) ? { cards: data } : (data || {});
  const cards = (Array.isArray(obj.cards) ? obj.cards : [])
    .map((o) => ({ front: String(o?.front ?? '').trim(), back: String(o?.back ?? '').trim() }))
    .filter((c) => c.front && c.back);
  const title = (String(obj.title ?? '').trim() || fallbackTitle).slice(0, 60);
  return { title, cards };
}

export function deckPrompt(source, fromNotes, count = 12) {
  const what = fromNotes ? `these notes:\n"""\n${source}\n"""` : `the topic "${source}"`;
  return `Make ${count} study flashcards from ${what}\n` +
    'Each card has a short question or term on the front and a clear, short answer (max 2 sentences) on the back. ' +
    'Use the same language as the source. Return ONLY JSON: ' +
    '{"title":"short deck title","cards":[{"front":"...","back":"..."}]}';
}

// ---------- Study planner (works offline, no AI) ----------
const BLOCK = 15;
const MAX_DAYS = 60;
const DAY_MS = 86_400_000;

/** "2026-12-13" → days since epoch (UTC), so date maths has no time-zone surprises. */
export const dayNumber = (iso) => Math.round(Date.parse(iso + 'T00:00:00Z') / DAY_MS);
export const isoFromDay = (n) => new Date(n * DAY_MS).toISOString().slice(0, 10);
export function todayIso(d = new Date()) {
  const p = (x) => String(x).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

/** Largest-remainder split of `total` blocks by `weights`; everyone gets ≥1 block when possible. */
export function allocate(weights, total) {
  const n = weights.length;
  if (n === 0 || total <= 0) return weights.map(() => 0);
  const result = new Array(n).fill(0);
  let remaining = total;
  if (total >= n) { result.fill(1); remaining -= n; }
  const sum = weights.reduce((a, b) => a + b, 0);
  const exact = weights.map((w) => (w / sum) * remaining);
  for (let i = 0; i < n; i++) result[i] += Math.floor(exact[i]);
  let left = total - result.reduce((a, b) => a + b, 0);
  const order = exact.map((_, i) => i).sort((a, b) => (exact[b] - Math.floor(exact[b])) - (exact[a] - Math.floor(exact[a])));
  let k = 0;
  while (left > 0) { result[order[k % n]]++; left--; k++; }
  return result;
}

/**
 * Day-by-day timetable. Subjects whose exams are sooner get more time; the day before an exam is
 * for that subject only. `taskFor(daysUntilExam)` gives the task text.
 * @returns [{date, subject, task, minutes}]
 */
export function generatePlan(exams, startIso, minutesPerDay, taskFor) {
  const start = dayNumber(startIso);
  const upcoming = exams.map((e) => ({ subject: e.subject, day: dayNumber(e.date) })).filter((e) => e.day > start);
  if (!upcoming.length || minutesPerDay < BLOCK) return [];
  const lastDay = Math.min(Math.max(...upcoming.map((e) => e.day)) - 1, start + MAX_DAYS - 1);
  const totalBlocks = Math.floor(minutesPerDay / BLOCK);
  const items = [];
  for (let day = start; day <= lastDay; day++) {
    const active = upcoming.filter((e) => e.day > day);
    if (!active.length) continue;
    const tomorrow = active.filter((e) => e.day - day === 1);
    const todays = tomorrow.length ? tomorrow : active;
    const blocks = allocate(todays.map((e) => 1 / (e.day - day)), totalBlocks);
    todays.forEach((e, i) => {
      if (blocks[i] > 0) items.push({ date: isoFromDay(day), subject: e.subject, task: taskFor(e.day - day), minutes: blocks[i] * BLOCK });
    });
  }
  return items;
}

/** Short title for a new chat from its first message (until Buddy names it). */
export function quickTitle(text) {
  const t = String(text).replace(/\s+/g, ' ').trim();
  return t.length <= 40 ? t : t.slice(0, 40).replace(/\s+\S*$/, '') + '…';
}

/** Current and best streak of study days. `days` is a Set of ISO dates with study time. */
export function streak(days, today = todayIso()) {
  let n = 0;
  let d = dayNumber(today);
  if (!days.has(isoFromDay(d))) d -= 1; // today not studied yet: count up to yesterday
  while (days.has(isoFromDay(d))) { n++; d--; }
  return n;
}

// ---------- Maths: simple LaTeX → readable Unicode ----------
const SYMBOLS = {
  '\\times': '×', '\\cdot': '·', '\\div': '÷', '\\pm': '±', '\\mp': '∓', '\\leq': '≤', '\\le': '≤', '\\geq': '≥',
  '\\ge': '≥', '\\neq': '≠', '\\ne': '≠', '\\approx': '≈', '\\equiv': '≡', '\\infty': '∞', '\\rightarrow': '→',
  '\\to': '→', '\\leftarrow': '←', '\\Rightarrow': '⇒', '\\iff': '⇔', '\\degree': '°', '\\circ': '°', '\\sum': '∑',
  '\\prod': '∏', '\\int': '∫', '\\partial': '∂', '\\nabla': '∇', '\\in': '∈', '\\notin': '∉', '\\subset': '⊂',
  '\\cup': '∪', '\\cap': '∩', '\\forall': '∀', '\\exists': '∃', '\\angle': '∠', '\\perp': '⊥', '\\parallel': '∥',
  '\\therefore': '∴', '\\ldots': '…', '\\dots': '…', '\\alpha': 'α', '\\beta': 'β', '\\gamma': 'γ', '\\delta': 'δ',
  '\\epsilon': 'ε', '\\theta': 'θ', '\\lambda': 'λ', '\\mu': 'μ', '\\pi': 'π', '\\rho': 'ρ', '\\sigma': 'σ',
  '\\tau': 'τ', '\\phi': 'φ', '\\omega': 'ω', '\\Delta': 'Δ', '\\Sigma': 'Σ', '\\Omega': 'Ω', '\\Pi': 'Π',
  '\\Theta': 'Θ', '\\left': '', '\\right': '', '\\,': ' ', '\\;': ' ', '\\!': '', '\\quad': '  ', '\\{': '{',
  '\\}': '}', '\\%': '%',
};
const SUP = { 0: '⁰', 1: '¹', 2: '²', 3: '³', 4: '⁴', 5: '⁵', 6: '⁶', 7: '⁷', 8: '⁸', 9: '⁹', '+': '⁺', '-': '⁻', '=': '⁼', '(': '⁽', ')': '⁾', n: 'ⁿ', i: 'ⁱ', x: 'ˣ', y: 'ʸ', a: 'ᵃ', b: 'ᵇ', c: 'ᶜ', d: 'ᵈ', e: 'ᵉ', k: 'ᵏ', m: 'ᵐ', t: 'ᵗ' };
const SUB = { 0: '₀', 1: '₁', 2: '₂', 3: '₃', 4: '₄', 5: '₅', 6: '₆', 7: '₇', 8: '₈', 9: '₉', '+': '₊', '-': '₋', '=': '₌', '(': '₍', ')': '₎', a: 'ₐ', e: 'ₑ', o: 'ₒ', x: 'ₓ', n: 'ₙ', i: 'ᵢ', k: 'ₖ', m: 'ₘ', t: 'ₜ' };
const escapeRe = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
const SYMBOL_RES = Object.keys(SYMBOLS).sort((a, b) => b.length - a.length)
  .map((k) => [new RegExp(escapeRe(k) + '(?![a-zA-Z])', 'g'), SYMBOLS[k]]);

function matchingBrace(s, open) {
  let depth = 0;
  for (let i = open; i < s.length; i++) {
    if (s[i] === '{') depth++;
    if (s[i] === '}') { depth--; if (depth === 0) return i; }
  }
  return -1;
}

function withArgs(input, cmd, argCount, build) {
  let s = input;
  let idx = s.indexOf(cmd);
  while (idx >= 0) {
    let pos = idx + cmd.length;
    if (pos < s.length && /[a-zA-Z]/.test(s[pos])) { idx = s.indexOf(cmd, pos); continue; }
    const args = [];
    while (args.length < argCount) {
      while (pos < s.length && s[pos] === ' ') pos++;
      if (pos >= s.length) break;
      if (s[pos] === '{') {
        const end = matchingBrace(s, pos);
        if (end < 0) break;
        args.push(s.slice(pos + 1, end)); pos = end + 1;
      } else { args.push(s[pos]); pos++; }
    }
    if (args.length < argCount) break;
    const rep = build(args);
    s = s.slice(0, idx) + rep + s.slice(pos);
    idx = s.indexOf(cmd, idx + rep.length);
  }
  return s;
}

function scripts(input, marker, table) {
  let out = '';
  let i = 0;
  while (i < input.length) {
    const c = input[i];
    if (c === marker && i + 1 < input.length) {
      let body; let next;
      if (input[i + 1] === '{') {
        let end = matchingBrace(input, i + 1);
        if (end < 0) end = input.length - 1;
        body = input.slice(i + 2, end); next = end + 1;
      } else { body = input[i + 1]; next = i + 2; }
      const mapped = [...body].map((ch) => table[ch]);
      out += mapped.every(Boolean) ? mapped.join('') : marker + (body.length > 1 ? `(${body})` : body);
      i = next;
    } else { out += c; i++; }
  }
  return out;
}

const wrap = (s) => (s.length <= 1 || /^[\p{L}\p{N}]+$/u.test(s) ? s : `(${s})`);

/** Converts one LaTeX expression (no $ delimiters) to Unicode. */
export function latexToUnicode(latex) {
  let s = String(latex).trim();
  for (const cmd of ['\\frac', '\\dfrac']) s = withArgs(s, cmd, 2, ([a, b]) => `${wrap(latexToUnicode(a))}⁄${wrap(latexToUnicode(b))}`);
  s = withArgs(s, '\\sqrt', 1, ([a]) => '√' + wrap(latexToUnicode(a)));
  for (const cmd of ['\\text', '\\mathrm', '\\mathbf']) s = withArgs(s, cmd, 1, ([a]) => a);
  for (const [re, v] of SYMBOL_RES) s = s.replace(re, v);
  s = scripts(s, '^', SUP);
  s = scripts(s, '_', SUB);
  return s.replace(/[{}]/g, '');
}

/** Converts every maths span ($…$, $$…$$, \(…\), \[…\]) inside ordinary text. */
export function convertMathInText(text) {
  return String(text).replace(/\$\$([\s\S]+?)\$\$|\$([^$\n]+?)\$|\\\(([\s\S]+?)\\\)|\\\[([\s\S]+?)\\\]/g,
    (_, a, b, c, d) => latexToUnicode(a ?? b ?? c ?? d ?? ''));
}
