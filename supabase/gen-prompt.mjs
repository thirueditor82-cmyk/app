// Copies Buddy's system prompt from the Android source (single source of truth) into the
// Edge Function. Run before deploying: node supabase/gen-prompt.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '..');
const kt = fs.readFileSync(path.join(root, 'app/src/main/java/com/studybuddy/app/ai/SystemPrompt.kt'), 'utf8');
const prompt = kt.match(/const val STUDY_BUDDY = """([\s\S]*?)"""/)[1].replace(/\$\{'\$'\}/g, '$');
fs.writeFileSync(path.join(root, 'supabase/functions/ask-buddy/prompt.ts'),
  '// Generated from SystemPrompt.kt by supabase/gen-prompt.mjs. Do not edit.\nexport const STUDY_BUDDY = ' + JSON.stringify(prompt) + ';\n');
console.log('prompt.ts written');
