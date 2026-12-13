// Builds the Claude Desktop extension: release/StudyBuddy-Claude.mcpb
import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { build } from 'esbuild';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.join(here, '..');
const out = path.join(root, 'dist', 'mcpb');
const pkg = JSON.parse(fs.readFileSync(path.join(root, 'package.json'), 'utf8'));
process.env.STUDYBUDDY_NO_AUTOSTART = '1';
const { TOOL_LIST } = await import('./server.mjs');
delete process.env.STUDYBUDDY_NO_AUTOSTART;

fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(path.join(out, 'server'), { recursive: true });
await build({
  entryPoints: [path.join(here, 'server.mjs')],
  outfile: path.join(out, 'server', 'index.js'),
  bundle: true, platform: 'node', target: 'node18', format: 'esm',
  define: { 'process.env.STUDYBUDDY_VERSION': JSON.stringify(pkg.version) },
  banner: { js: "import { createRequire } from 'module'; const require = createRequire(import.meta.url);" },
  logLevel: 'warning',
});
fs.writeFileSync(path.join(out, 'server', 'package.json'), '{"type":"module"}\n');
fs.copyFileSync(path.join(root, 'assets', 'icon.png'), path.join(out, 'icon.png'));
const manifest = {
  manifest_version: '0.3',
  name: 'study-buddy',
  display_name: 'Study Buddy',
  version: pkg.version,
  description: 'Lets Claude see your Study Buddy progress and add exams, timetables and flashcards.',
  long_description: 'Connects Claude Desktop to the Study Buddy app on this computer. Claude can read study time, exams, the timetable and flashcards, add exams, rebuild the timetable and create flashcard decks. It cannot read chats with Buddy or change Focus Guard, limits or the parent PIN. Turn on Settings → Claude → "Connect Claude" in Study Buddy first. Everything stays on this computer: the extension talks to Study Buddy over a local connection only.',
  author: { name: 'Study Buddy' },
  repository: { type: 'git', url: 'https://github.com/thirueditor82-cmyk/app' },
  icon: 'icon.png',
  server: {
    type: 'node',
    entry_point: 'server/index.js',
    mcp_config: { command: 'node', args: ['${__dirname}/server/index.js'] },
  },
  tools: TOOL_LIST,
  keywords: ['study', 'education', 'flashcards', 'planner'],
  compatibility: { platforms: ['win32', 'darwin', 'linux'], runtimes: { node: '>=18.0.0' } },
};
fs.writeFileSync(path.join(out, 'manifest.json'), JSON.stringify(manifest, null, 2));
const cli = path.join(root, 'node_modules', '@anthropic-ai', 'mcpb', 'dist', 'cli', 'cli.js');
execFileSync(process.execPath, [cli, 'validate', path.join(out, 'manifest.json')], { stdio: 'inherit' });
fs.mkdirSync(path.join(root, 'release'), { recursive: true });
execFileSync(process.execPath, [cli, 'pack', out, path.join(root, 'release', 'StudyBuddy-Claude.mcpb')], { stdio: 'inherit' });
