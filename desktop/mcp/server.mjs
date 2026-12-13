// Study Buddy extension for Claude Desktop (an MCP server over stdio).
// It talks to the Study Buddy app on this computer through the local link the app opens when
// "Connect Claude" is on (Settings). Nothing here goes to the internet.
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js';
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js';
import { z } from 'zod';

const VERSION = process.env.STUDYBUDDY_VERSION || '1.0.0';

/** Where the app writes {port, token}: Electron's userData folder for "Study Buddy". */
export function linkFilePath() {
  if (process.env.STUDYBUDDY_LINK_FILE) return process.env.STUDYBUDDY_LINK_FILE;
  const home = os.homedir();
  const base = process.platform === 'win32' ? (process.env.APPDATA || path.join(home, 'AppData', 'Roaming'))
    : process.platform === 'darwin' ? path.join(home, 'Library', 'Application Support')
      : (process.env.XDG_CONFIG_HOME || path.join(home, '.config'));
  return path.join(base, 'Study Buddy', 'claude-link.json');
}

const NOT_CONNECTED = 'Study Buddy is not connected. Ask the learner to open Study Buddy on this computer and turn on Settings → Claude → "Connect Claude" (a parent PIN may be needed).';

async function callApp(name, args) {
  let link;
  try { link = JSON.parse(fs.readFileSync(linkFilePath(), 'utf8')); } catch { throw new Error(NOT_CONNECTED); }
  let res;
  try {
    res = await fetch(`http://127.0.0.1:${link.port}/call`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${link.token}` },
      body: JSON.stringify({ name, args }),
      signal: AbortSignal.timeout(25_000),
    });
  } catch { throw new Error(NOT_CONNECTED); }
  const body = await res.json().catch(() => ({}));
  if (res.status === 401) throw new Error(NOT_CONNECTED);
  if (!res.ok) throw new Error(body.error || `Study Buddy error ${res.status}`);
  return body.result;
}

const TOOLS = [
  ['get_study_overview', 'Get the learner\'s study overview from Study Buddy: name, class/level, language, study minutes today and the last 7 days, streak, daily goal, quizzes done, flashcard progress, upcoming exams, today\'s plan and Focus Guard computer time. Use this first when asked how studying is going.', {}, true],
  ['list_exams', 'List the exams saved in Study Buddy\'s planner.', {}, true],
  ['add_exam', 'Add an exam to Study Buddy\'s planner. Afterwards call make_timetable to update the study plan.', {
    subject: z.string().min(1).max(60).describe('Subject or exam name, e.g. "Maths"'),
    date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).describe('Exam date as YYYY-MM-DD (today or later)'),
  }, false],
  ['remove_exam', 'Remove an exam from Study Buddy\'s planner by subject (and optionally date).', {
    subject: z.string().min(1).max(60), date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).optional(),
  }, false],
  ['make_timetable', 'Rebuild the day-by-day study timetable from the saved exams (replaces the current timetable).', {
    minutes_per_day: z.number().int().min(15).max(600).optional().describe('Free study time per day; keeps the current setting if omitted'),
  }, false],
  ['get_timetable', 'Get the study timetable from today for the next N days.', { days: z.number().int().min(1).max(60).optional() }, true],
  ['mark_task_done', 'Tick (or untick) a timetable task as done.', {
    date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/), subject: z.string().min(1), done: z.boolean().optional(),
  }, false],
  ['list_flashcard_decks', 'List flashcard decks in Study Buddy with how many cards are known.', {}, true],
  ['get_flashcard_deck', 'Get all cards of one flashcard deck.', { deck_id: z.string().min(1) }, true],
  ['create_flashcard_deck', 'Create a flashcard deck in Study Buddy (it appears under Study Tools → Flashcards). Keep fronts short and backs to one or two simple sentences, in the learner\'s language.', {
    title: z.string().min(1).max(60),
    cards: z.array(z.object({ front: z.string().min(1).max(300), back: z.string().min(1).max(600) })).min(1).max(100),
  }, false],
];

export function createServer() {
  const server = new McpServer({ name: 'study-buddy', version: VERSION });
  for (const [name, description, shape, readOnly] of TOOLS) {
    server.tool(name, description, shape, { readOnlyHint: readOnly, openWorldHint: false }, async (args) => {
      try {
        const result = await callApp(name, args);
        return { content: [{ type: 'text', text: JSON.stringify(result, null, 2) }] };
      } catch (e) {
        return { isError: true, content: [{ type: 'text', text: String(e.message || e) }] };
      }
    });
  }
  return server;
}

export const TOOL_LIST = TOOLS.map(([name, description]) => ({ name, description }));

if (process.argv[1] && /server\.(mjs|js|cjs)$|index\.js$/.test(process.argv[1]) && !process.env.STUDYBUDDY_NO_AUTOSTART) {
  createServer().connect(new StdioServerTransport());
}
