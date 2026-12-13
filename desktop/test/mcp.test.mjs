// Runs the bundled Claude extension (dist/mcpb/server/index.js) like Claude Desktop does and
// checks it forwards tool calls to a stand-in Study Buddy link with the token.
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import http from 'node:http';
import { Client } from '@modelcontextprotocol/sdk/client/index.js';
import { StdioClientTransport } from '@modelcontextprotocol/sdk/client/stdio.js';

const server = path.resolve('dist/mcpb/server/index.js');

async function connect(linkFile) {
  const client = new Client({ name: 'test', version: '1.0.0' });
  await client.connect(new StdioClientTransport({ command: process.execPath, args: [server], env: { ...process.env, STUDYBUDDY_LINK_FILE: linkFile } }));
  return client;
}

test('extension lists tools and forwards calls with the token', { skip: !fs.existsSync(server) && 'run node mcp/build.mjs first' }, async () => {
  const calls = [];
  const app = http.createServer((req, res) => {
    let body = '';
    req.on('data', (c) => { body += c; });
    req.on('end', () => {
      if (req.headers.authorization !== 'Bearer secret') { res.writeHead(401).end('{}'); return; }
      const msg = JSON.parse(body); calls.push(msg);
      res.writeHead(200, { 'Content-Type': 'application/json' }).end(JSON.stringify({ result: { ok: true, echo: msg } }));
    });
  });
  await new Promise((r) => app.listen(0, '127.0.0.1', r));
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'sb-'));
  const linkFile = path.join(dir, 'claude-link.json');
  fs.writeFileSync(linkFile, JSON.stringify({ port: app.address().port, token: 'secret' }));
  const client = await connect(linkFile);
  try {
    const { tools } = await client.listTools();
    assert.ok(tools.some((x) => x.name === 'create_flashcard_deck'));
    assert.ok(!tools.some((x) => /focus|pin/i.test(x.name)), 'no tools touch Focus Guard or the PIN');
    const r = await client.callTool({ name: 'add_exam', arguments: { subject: 'Maths', date: '2030-01-10' } });
    assert.ok(!r.isError);
    assert.deepEqual(calls[0], { name: 'add_exam', args: { subject: 'Maths', date: '2030-01-10' } });
    const bad = await client.callTool({ name: 'add_exam', arguments: { subject: 'Maths', date: 'tomorrow' } });
    assert.ok(bad.isError, 'bad dates are rejected before reaching the app');
    fs.rmSync(linkFile);
    const off = await client.callTool({ name: 'list_exams', arguments: {} });
    assert.ok(off.isError && /Connect Claude/.test(off.content[0].text));
  } finally {
    await client.close(); app.close();
  }
});
