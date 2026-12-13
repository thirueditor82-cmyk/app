// Study tools: Problem Solver, Quiz Maker, Flashcards, Summariser, Study Planner, Exam Prep,
// Writing Helper and Study Tips (same prompts as the Android app).
import * as store from './store.js';
import { t, tArray, tPlural, getLang } from './i18n.js';
import { h, icon, button, iconButton, chip, chipRow, card, sectionLabel, toast, confirmDialog, prettyDate, minutesLabel } from './ui.js';
import { renderMarkdown } from './md.js';
import { generate, errorMessage, filePart, isSupportedFile } from './ai.js';
import { parseQuiz, quizPrompt, parseDeck, deckPrompt, generatePlan, todayIso, isoFromDay, dayNumber } from '../shared/logic.mjs';
import { ctx } from './app.js';

const TOOLS = [
  ['problem', 'bulb', 'tool_problem', 'tool_problem_sub'],
  ['quiz', 'quiz', 'tool_quiz', 'tool_quiz_sub'],
  ['flashcards', 'cards', 'tool_flashcards', 'tool_flashcards_sub'],
  ['summariser', 'doc', 'tool_summariser', 'tool_summariser_sub'],
  ['planner', 'calendar', 'tool_planner', 'tool_planner_sub'],
  ['exam', 'target', 'tool_exam', 'tool_exam_sub'],
  ['writing', 'pen', 'tool_writing', 'tool_writing_sub'],
  ['tips', 'leaf', 'tool_tips', 'tool_tips_sub'],
];

/** What to do for a subject `days` before its exam (shared with the Claude link). */
export const taskFor = (days) => t(days <= 1 ? 'task_final_revision' : days <= 3 ? 'task_practice_test' : days <= 7 ? 'task_practice_questions' : 'task_learn_new');

export function renderTools(view) {
  view.append(h('div', { class: 'page' },
    h('div', { class: 'page-header' }, h('h2', { class: 'page-title' }, t('study_tools'))),
    h('div', { class: 'tool-grid' }, TOOLS.map(([id, ic, title, sub]) => h('a', { class: 'tool-card', href: `#/tool/${id}` },
      h('div', { class: 'tool-icon' }, icon(ic)), h('div', {}, h('div', { class: 'tool-title' }, t(title)), h('div', { class: 'muted small' }, t(sub))))))));
}

function toolPage(view, titleKey) {
  const body = h('div', { class: 'page-body' });
  view.append(h('div', { class: 'page narrow' },
    h('div', { class: 'page-header' }, iconButton('back', () => history.back(), t('back')), h('h2', { class: 'page-title' }, t(titleKey))), body));
  return body;
}

/** Output area that streams Buddy's answer, with error + retry and copy. */
function aiOutput() {
  const el = h('div', { class: 'ai-output' });
  let last = null; let controller = null;
  const run = async (prompt, attachment, onDone) => {
    last = [prompt, attachment, onDone];
    controller?.abort();
    controller = new AbortController();
    const signal = controller.signal;
    el.replaceChildren(h('div', { class: 'thinking' }, h('span'), h('span'), h('span')));
    try {
      const text = await generate({
        profile: ctx.profile(), languageName: ctx.languageName(), prompt, attachment, signal,
        onText: (s) => { if (!signal.aborted) el.replaceChildren(h('div', { class: 'md card', html: renderMarkdown(s) })); },
      });
      if (signal.aborted) return;
      el.replaceChildren(h('div', { class: 'md card', html: renderMarkdown(text) }),
        h('div', { class: 'row-actions' }, button(t('copy'), () => { navigator.clipboard.writeText(text); toast(t('copy') + ' ✓'); }, { kind: 'text', icon: 'copy' })));
      onDone?.(text);
    } catch (e) {
      if (signal.aborted) return;
      el.replaceChildren(h('div', { class: 'error-box' }, h('span', {}, errorMessage(e)), button(t('retry'), () => run(...last), { kind: 'secondary' })));
    }
  };
  return { el, run };
}

function textArea(placeholder, rows = 5, value = '') {
  return h('textarea', { class: 'input', rows, placeholder, value });
}

/** Photo/PDF picker with a removable chip. */
function filePicker(labelKey, accept, onChange) {
  let file = null;
  const input = h('input', { type: 'file', accept, hidden: true });
  const chipBox = h('div');
  const draw = () => chipBox.replaceChildren(file ? chip(`${file.name}  ✕`, () => { file = null; draw(); onChange(null); }, true) : '');
  input.addEventListener('change', () => {
    const f = input.files[0]; input.value = '';
    if (!f) return;
    if (!isSupportedFile(f)) { toast(t('file_not_supported')); return; }
    file = f; draw(); onChange(f);
  });
  return { el: h('div', { class: 'picker' }, button(t(labelKey), () => input.click(), { kind: 'secondary', icon: 'attach' }), chipBox, input), get: () => file };
}

export function renderTool(view, id, args) {
  const map = { problem: problemSolver, quiz: quizMaker, flashcards, summariser, planner, exam: examPrep, writing: writingHelper, tips: studyTips };
  (map[id] || ((v) => renderTools(v)))(view, args);
}

// ---------------------------------------------------------------- Problem Solver
function problemSolver(view) {
  const body = toolPage(view, 'tool_problem');
  const problem = textArea(t('type_problem'), 4);
  let photo = null; let hintsOnly = false; let hintsSoFar = '';
  const picker = filePicker('dg_pick_photo', 'image/*', (f) => { photo = f; refresh(); });
  problem.addEventListener('paste', (e) => { const f = [...(e.clipboardData?.files || [])][0]; if (f && f.type.startsWith('image/')) { e.preventDefault(); photo = f; toast(f.name || t('photo')); refresh(); } });
  const modes = h('div');
  const go = button(t('solve_it'), () => solve(hintsOnly, false), { kind: 'primary' });
  const extra = h('div', { class: 'row-actions' });
  const out = aiOutput();
  const problemText = () => (problem.value.trim() ? `Problem: ${problem.value.trim()}` + (photo ? '\n(There is also a photo of the problem attached.)' : '') : 'The problem is in the attached photo.');
  function refresh() {
    modes.replaceChildren(chipRow([false, true], hintsOnly, (v) => { hintsOnly = v; refresh(); }, (v) => t(v ? 'hints_only' : 'full_solution')));
    go.querySelector('span').textContent = t(hintsOnly ? 'give_hint' : 'solve_it');
    go.disabled = !problem.value.trim() && !photo;
  }
  problem.addEventListener('input', refresh);
  async function solve(hints, more) {
    if (!more) hintsSoFar = '';
    extra.replaceChildren();
    const prompt = !hints
      ? 'Solve this problem step by step. Number every step and explain it briefly in simple words. Put the final answer in bold on its own line. Finish with one quick question to check I understood.\n\n' + problemText()
      : !hintsSoFar
        ? 'I want to try this problem myself. Give me ONLY the first hint (one or two sentences), not the answer.\n\n' + problemText()
        : `I'm still working on this problem. Here are the hints you already gave me:\n${hintsSoFar}\n\nGive me ONLY the next hint, a little more specific, still without the final answer.\n\n` + problemText();
    const att = photo ? await filePart(photo) : null;
    out.run(prompt, att, (text) => {
      if (!hints) return;
      hintsSoFar += (hintsSoFar ? '\n' : '') + text.trim();
      extra.replaceChildren(button(t('another_hint'), () => solve(true, true), { kind: 'secondary' }), button(t('show_solution'), () => solve(false, false), { kind: 'text' }));
    });
  }
  refresh();
  body.append(problem, picker.el, modes, go, out.el, extra);
  problem.focus();
}

// ---------------------------------------------------------------- Quiz Maker
function quizMaker(view, args) {
  const body = toolPage(view, 'tool_quiz');
  const topic = h('input', { class: 'input', placeholder: t('quiz_topic'), value: args?.[0] ? decodeURIComponent(args[0]) : '' });
  let level = 'medium'; let count = 5;
  const setup = h('div', { class: 'stack' });
  const area = h('div');
  const drawSetup = () => setup.replaceChildren(topic,
    h('div', { class: 'field-label' }, t('difficulty')), chipRow(['easy', 'medium', 'hard'], level, (v) => { level = v; drawSetup(); }, t),
    h('div', { class: 'field-label' }, t('questions_count')), chipRow([5, 10, 15], count, (v) => { count = v; drawSetup(); }),
    button(t('start_quiz'), start, { kind: 'primary' }));
  async function start() {
    if (!topic.value.trim()) { topic.focus(); return; }
    setup.hidden = true;
    area.replaceChildren(h('div', { class: 'card center-text' }, h('div', { class: 'thinking' }, h('span'), h('span'), h('span')), h('p', { class: 'muted' }, t('making_quiz'))));
    try {
      const raw = await generate({ profile: ctx.profile(), languageName: ctx.languageName(), prompt: quizPrompt(topic.value.trim(), level, count) });
      let qs = [];
      try { qs = parseQuiz(raw); } catch { qs = []; }
      if (!qs.length) throw Object.assign(new Error('quiz'), { quizFailed: true });
      play(qs);
    } catch (e) {
      setup.hidden = false;
      area.replaceChildren(h('div', { class: 'error-box' }, e.quizFailed ? t('quiz_failed') : errorMessage(e)));
    }
  }
  function play(qs) {
    let i = 0; let score = 0;
    const draw = () => {
      const q = qs[i]; let chosen = null; let checked = false;
      const opts = h('div', { class: 'options' });
      const feedback = h('div');
      const action = button(t('check_answer'), () => {
        if (chosen === null) return;
        if (!checked) {
          checked = true;
          if (chosen === q.answerIndex) score++;
          drawOpts();
          feedback.replaceChildren(h('div', { class: 'feedback ' + (chosen === q.answerIndex ? 'good' : 'bad') },
            h('strong', {}, t(chosen === q.answerIndex ? 'correct' : 'not_quite')), q.explanation ? h('div', { html: renderMarkdown(q.explanation) }) : null));
          action.querySelector('span').textContent = t(i + 1 < qs.length ? 'next_question' : 'see_score');
        } else if (i + 1 < qs.length) { i++; draw(); } else finish();
      }, { kind: 'primary' });
      const drawOpts = () => opts.replaceChildren(...q.options.map((o, k) => h('button', {
        type: 'button', disabled: checked,
        class: 'option' + (chosen === k ? ' chosen' : '') + (checked && k === q.answerIndex ? ' right' : '') + (checked && chosen === k && k !== q.answerIndex ? ' wrong' : ''),
        onclick: () => { chosen = k; drawOpts(); },
      }, h('span', { class: 'opt-letter' }, 'ABCD'[k] || k + 1), h('span', { html: renderMarkdown(o).replace(/^<p>|<\/p>$/g, '') }))));
      drawOpts();
      area.replaceChildren(h('div', { class: 'card' },
        h('div', { class: 'muted small' }, t('question_x_of_y', i + 1, qs.length)),
        h('div', { class: 'progress' }, h('div', { style: { width: `${(i / qs.length) * 100}%` } })),
        h('h3', { html: renderMarkdown(q.question).replace(/^<p>|<\/p>$/g, '') }), opts, feedback, action));
    };
    const finish = () => {
      store.update((d) => { d.quizzesDone += 1; });
      const pct = score / qs.length;
      area.replaceChildren(h('div', { class: 'card center-text' },
        h('div', { class: 'score' }, `${score} / ${qs.length}`),
        h('p', {}, t(pct >= 0.8 ? 'score_great' : pct >= 0.5 ? 'score_good' : 'score_keep_going')),
        h('div', { class: 'row-actions center' }, button(t('try_again'), () => play(qs), { kind: 'secondary' }),
          button(t('new_quiz'), () => { area.replaceChildren(); setup.hidden = false; drawSetup(); }, { kind: 'primary' }))));
    };
    draw();
  }
  drawSetup();
  body.append(setup, area);
  if (args?.[0]) start(); else topic.focus();
}

// ---------------------------------------------------------------- Flashcards
let notesHandoff = null; // text passed from the Summariser

function flashcards(view, args) {
  const body = toolPage(view, 'tool_flashcards');
  let fromNotes = args?.[0] === 'notes';
  const draw = () => {
    body.replaceChildren();
    const source = fromNotes ? textArea(t('paste_notes'), 6, notesHandoff || '') : h('input', { class: 'input', placeholder: t('flashcard_topic') });
    notesHandoff = null;
    const status = h('div');
    const make = button(t('make_flashcards'), async () => {
      const text = source.value.trim();
      if (!text) { source.focus(); return; }
      make.disabled = true;
      status.replaceChildren(h('div', { class: 'thinking' }, h('span'), h('span'), h('span')));
      try {
        const raw = await generate({ profile: ctx.profile(), languageName: ctx.languageName(), prompt: deckPrompt(text, fromNotes) });
        let deck;
        try { deck = parseDeck(raw, fromNotes ? t('my_notes') : text); } catch { deck = { cards: [] }; }
        if (!deck.cards.length) throw Object.assign(new Error('cards'), { cardsFailed: true });
        const id = store.newId();
        store.update((d) => { d.decks.unshift({ id, title: deck.title, cards: deck.cards.map((c) => ({ ...c, known: false })) }); });
        study(id);
      } catch (e) {
        make.disabled = false;
        status.replaceChildren(h('div', { class: 'error-box' }, e.cardsFailed ? t('flashcards_failed') : errorMessage(e)));
      }
    }, { kind: 'primary' });
    body.append(chipRow([false, true], fromNotes, (v) => { fromNotes = v; draw(); }, (v) => t(v ? 'from_notes' : 'from_topic')), source, make, status);
    const decks = store.get().decks;
    if (decks.length) {
      body.append(sectionLabel(t('my_decks')), h('div', { class: 'deck-list' }, decks.map((d) => {
        const known = d.cards.filter((c) => c.known).length;
        return h('div', { class: 'deck' },
          h('button', { class: 'deck-open', type: 'button', onclick: () => study(d.id) }, h('div', { class: 'tool-title' }, d.title),
            h('div', { class: 'muted small' }, t('deck_progress', known, d.cards.length)),
            h('div', { class: 'progress' }, h('div', { style: { width: `${(known / Math.max(1, d.cards.length)) * 100}%` } }))),
          iconButton('trash', async () => {
            if (await confirmDialog(t('dg_delete_deck'), d.title, t('delete'), { danger: true })) { store.update((x) => { x.decks = x.decks.filter((y) => y.id !== d.id); }); draw(); }
          }, t('dg_delete_deck')));
      })));
    }
    source.focus();
  };
  function study(deckId, onlyLearning = false) {
    const deck = store.get().decks.find((d) => d.id === deckId);
    if (!deck) { draw(); return; }
    const order = deck.cards.map((c, i) => i).filter((i) => !onlyLearning || !deck.cards[i].known);
    let pos = 0; let knewThisRound = 0;
    const show = () => {
      if (pos >= order.length) {
        body.replaceChildren(h('div', { class: 'card center-text' }, h('h3', {}, t('round_done')), h('p', {}, t('round_summary', knewThisRound, order.length)),
          h('div', { class: 'row-actions center' },
            deck.cards.some((c) => !c.known) ? button(t('study_learning_again'), () => study(deckId, true), { kind: 'primary' }) : null,
            button(t('reset_deck'), () => { store.update((d) => { d.decks.find((x) => x.id === deckId).cards.forEach((c) => { c.known = false; }); }); study(deckId); }, { kind: 'secondary' }),
            button(t('dg_back_to_decks'), draw, { kind: 'text' }))));
        return;
      }
      const c = deck.cards[order[pos]];
      let flipped = false;
      const face = h('div', { class: 'flashcard', tabindex: 0, role: 'button', 'aria-label': t('dg_flip') });
      const drawFace = () => { face.classList.toggle('back', flipped); face.innerHTML = renderMarkdown(flipped ? c.back : c.front); };
      face.addEventListener('click', () => { flipped = !flipped; drawFace(); });
      face.addEventListener('keydown', (e) => { if (e.key === ' ' || e.key === 'Enter') { e.preventDefault(); flipped = !flipped; drawFace(); } });
      drawFace();
      const mark = (known) => {
        store.update((d) => { d.decks.find((x) => x.id === deckId).cards[order[pos]].known = known; });
        if (known) knewThisRound++;
        pos++; show();
      };
      body.replaceChildren(h('div', { class: 'row-between' }, h('h3', {}, deck.title), button(t('dg_back_to_decks'), draw, { kind: 'text' })),
        h('div', { class: 'muted small' }, t('card_x_of_y', pos + 1, order.length) + ' · ' + t('tap_to_flip')), face,
        h('div', { class: 'row-actions center' }, button(t('still_learning'), () => mark(false), { kind: 'secondary' }), button(t('know_it'), () => mark(true), { kind: 'primary', icon: 'check' })));
      face.focus();
    };
    show();
  }
  draw();
}

// ---------------------------------------------------------------- Summariser
function summariser(view) {
  const body = toolPage(view, 'tool_summariser');
  const text = textArea(t('paste_text'), 8);
  let file = null;
  const picker = filePicker('pick_pdf', 'application/pdf,image/*', (f) => { file = f; });
  const after = h('div');
  const out = aiOutput();
  const go = button(t('summarise'), async () => {
    if (!text.value.trim() && !file) { text.focus(); return; }
    after.replaceChildren();
    const prompt = 'Summarise the study material below for a learner. Use exactly this Markdown layout:\n' +
      '## Summary\n(3 to 5 short sentences in simple words)\n## Key points\n(5 to 8 bullet points with the **key words** in bold)\n' +
      '## Remember\n(one memory trick or analogy)\n\n' + (text.value.trim() ? `Material:\n${text.value.trim()}` : 'The material is in the attached file.');
    out.run(prompt, file ? await filePart(file) : null, (summary) => {
      after.replaceChildren(button(t('make_flashcards_from_this'), () => { notesHandoff = text.value.trim() || summary; location.hash = '#/tool/flashcards/notes'; }, { kind: 'secondary', icon: 'cards' }));
    });
  }, { kind: 'primary' });
  body.append(text, picker.el, go, out.el, after);
  text.focus();
}

// ---------------------------------------------------------------- Study Planner
function planner(view) {
  const body = toolPage(view, 'tool_planner');
  const draw = (scrollToPlan = false) => {
    const d = store.get();
    body.replaceChildren();
    const subject = h('input', { class: 'input', placeholder: t('subject') });
    const date = h('input', { class: 'input date', type: 'date', min: isoFromDay(dayNumber(todayIso()) + 1), value: isoFromDay(dayNumber(todayIso()) + 14) });
    const add = () => {
      if (!subject.value.trim() || !date.value) { subject.focus(); return; }
      store.update((x) => { x.exams.push({ subject: subject.value.trim(), date: date.value }); x.exams.sort((a, b) => a.date.localeCompare(b.date)); });
      draw();
    };
    subject.addEventListener('keydown', (e) => { if (e.key === 'Enter') add(); });
    body.append(sectionLabel(t('your_exams')), card(
      d.exams.map((e, i) => h('div', { class: 'row' }, h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, e.subject), h('div', { class: 'row-sub' }, prettyDate(e.date, getLang()))),
        iconButton('close', () => { store.update((x) => { x.exams.splice(i, 1); }); draw(); }, t('remove')))),
      h('div', { class: 'inline-form' }, subject, date, button(t('add_exam'), add, { kind: 'secondary', icon: 'plus' }))));
    body.append(sectionLabel(t('free_time_per_day')), chipRow([30, 60, 90, 120, 180, 240], d.planMinutes, (m) => { store.update((x) => { x.planMinutes = m; }); draw(); }, minutesLabel));
    body.append(button(t('make_timetable'), () => {
      const plan = generatePlan(store.get().exams, todayIso(), store.get().planMinutes, taskFor).map((p) => ({ ...p, done: false }));
      store.update((x) => { x.plan = plan; });
      draw(true);
    }, { kind: 'primary', disabled: !d.exams.length }));
    const planEl = h('div', { class: 'plan' });
    if (!d.plan.length) planEl.append(h('p', { class: 'muted' }, t('dg_no_plan')));
    else {
      planEl.append(sectionLabel(t('your_timetable')));
      const days = [...new Set(d.plan.map((p) => p.date))].filter((day) => day >= todayIso());
      for (const day of days) {
        planEl.append(card(h('div', { class: 'plan-day' }, day === todayIso() ? t('today') : prettyDate(day, getLang())),
          d.plan.map((p, idx) => (p.date !== day ? null : h('label', { class: 'plan-item' + (p.done ? ' done' : '') },
            h('input', { type: 'checkbox', checked: p.done, onchange: (e) => { store.update((x) => { x.plan[idx].done = e.target.checked; }); draw(); } }),
            h('div', { class: 'row-text' }, h('div', { class: 'row-title' }, p.subject), h('div', { class: 'row-sub' }, p.task)),
            h('span', { class: 'pill' }, minutesLabel(p.minutes)))))));
      }
    }
    body.append(planEl);
    if (scrollToPlan) planEl.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };
  draw();
}

// ---------------------------------------------------------------- Exam Prep
function examPrep(view) {
  const body = toolPage(view, 'tool_exam');
  const subject = h('input', { class: 'input', placeholder: t('subject_or_chapter') });
  let days = 7;
  const daysRow = h('div');
  const drawDays = () => daysRow.replaceChildren(chipRow([1, 3, 7, 14, 30], days, (v) => { days = v; drawDays(); }, (v) => tPlural('days_n', v)));
  drawDays();
  const out = aiOutput();
  body.append(subject, h('div', { class: 'field-label' }, t('exam_in')), daysRow,
    h('div', { class: 'row-actions' },
      button(t('topics_and_tips'), () => {
        if (!subject.value.trim()) { subject.focus(); return; }
        const s = subject.value.trim();
        out.run(`I have an exam on "${s}" in ${days} day(s). Help me prepare. Use this Markdown layout:\n` +
          '## Most important topics\n(numbered, most likely to be asked first, one line on why each matters)\n' +
          `## Revision plan\n(a short plan that fits ${days} day(s))\n## Revision tips\n(4 to 6 practical tips for this subject)\n## Common mistakes\n(3 to 5 bullets)\nEnd with one encouraging sentence.`);
      }, { kind: 'primary' }),
      button(t('practice_test'), () => { if (!subject.value.trim()) { subject.focus(); return; } location.hash = `#/tool/quiz/${encodeURIComponent(subject.value.trim())}`; }, { kind: 'secondary', icon: 'quiz' })),
    out.el);
  subject.focus();
}

// ---------------------------------------------------------------- Writing Helper
function writingHelper(view) {
  const body = toolPage(view, 'tool_writing');
  const MODES = {
    brainstorm: ['mode_brainstorm', 'hint_brainstorm', (x) => `Help me brainstorm ideas for this piece of writing. Give 6 to 8 varied ideas as bullets, each with a one-line angle, then ask which one I like.\n\nTopic / assignment: ${x}`],
    outline: ['mode_outline', 'hint_outline', (x) => `Make a clear outline for this piece of writing: introduction, 3 to 5 body sections with bullet points for what to cover, and a conclusion. Keep it simple.\n\nTopic / assignment: ${x}`],
    grammar: ['mode_grammar', 'hint_grammar', (x) => `Fix the grammar, spelling and punctuation in my text. First show the corrected text, then a short list of what you changed and why, so I learn. Keep my voice and meaning.\n\nMy text:\n${x}`],
    clarity: ['mode_clarity', 'hint_clarity', (x) => `Help me make my text clearer and easier to read. Show an improved version, then 3 to 5 tips explaining the changes. Keep my ideas and voice.\n\nMy text:\n${x}`],
  };
  let mode = 'brainstorm';
  const text = textArea(t('hint_brainstorm'), 6);
  const modes = h('div');
  const drawModes = () => { modes.replaceChildren(chipRow(Object.keys(MODES), mode, (m) => { mode = m; drawModes(); }, (m) => t(MODES[m][0]))); text.placeholder = t(MODES[mode][1]); };
  drawModes();
  const out = aiOutput();
  body.append(modes, text, button(t('help_me_write'), () => { if (!text.value.trim()) { text.focus(); return; } out.run(MODES[mode][2](text.value.trim())); }, { kind: 'primary' }), out.el);
  text.focus();
}

// ---------------------------------------------------------------- Study Tips
function studyTips(view) {
  const body = toolPage(view, 'tool_tips');
  const groups = [['tips_memory', 'bulb', 'memory tricks'], ['tips_focus', 'target', 'focus techniques'], ['tips_procrastination', 'calendar', 'beating procrastination'], ['tips_stress', 'leaf', 'handling exam stress']];
  for (const [key, ic, topic] of groups) {
    const out = aiOutput();
    body.append(card(h('div', { class: 'tips-head' }, h('div', { class: 'tool-icon' }, icon(ic)), h('h3', {}, t(key))),
      h('ul', { class: 'tips' }, tArray(key).map((tip) => h('li', {}, tip))),
      button(t('ask_buddy_more'), () => out.run(`Give me 5 fresh, practical study tips about ${topic} that suit my level. Number them, keep each to two sentences, and add a tiny example for each.`), { kind: 'text' }),
      out.el));
  }
}
