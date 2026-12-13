// "Log in to Claude" must add Study Buddy to Claude Desktop's settings without breaking them.
const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');
const { serverEntry, addToConfig, removeFromConfig, claudeConfigTargets } = require('../src/shared/claudeConfig.js');

const entry = serverEntry('C:\\Users\\A\\AppData\\Local\\Programs\\Study Buddy\\Study Buddy.exe', 'C:\\Users\\A\\AppData\\Roaming\\Study Buddy\\claude-server\\index.js');

test('adds Study Buddy to an empty or missing config', () => {
  const cfg = JSON.parse(addToConfig('', entry));
  assert.deepEqual(cfg.mcpServers['study-buddy'].env, { ELECTRON_RUN_AS_NODE: '1' });
});

test('keeps other servers and settings', () => {
  const before = JSON.stringify({ mcpServers: { files: { command: 'npx', args: ['x'] } }, globalShortcut: 'Ctrl+Space' });
  const cfg = JSON.parse(addToConfig(before, entry));
  assert.equal(cfg.mcpServers.files.command, 'npx');
  assert.equal(cfg.globalShortcut, 'Ctrl+Space');
  assert.equal(cfg.mcpServers['study-buddy'].command, entry.command);
});

test('never overwrites a config it cannot read', () => {
  assert.throws(() => addToConfig('{ not json', entry), /config_broken/);
  assert.throws(() => addToConfig('[1,2]', entry), /config_broken/);
});

test('remove takes out only Study Buddy', () => {
  const text = addToConfig(JSON.stringify({ mcpServers: { files: {} } }), entry);
  const cfg = JSON.parse(removeFromConfig(text));
  assert.deepEqual(Object.keys(cfg.mcpServers), ['files']);
  assert.equal(removeFromConfig(JSON.stringify({ mcpServers: {} })), null);
  assert.equal(removeFromConfig('broken'), null);
});

test('finds normal and Microsoft Store installs of Claude Desktop', () => {
  const appData = 'C:\\R'; const localAppData = 'C:\\L';
  const have = (dirs) => ({ appData, localAppData, exists: (p) => dirs.includes(p), list: () => ['Microsoft.Photos_8wekyb', 'Claude_pzs8sxrjxfjjc'] });
  const none = claudeConfigTargets(have([]));
  assert.equal(none.installed, false);
  assert.deepEqual(none.files, []);
  const normal = claudeConfigTargets(have([path.join(appData, 'Claude')]));
  assert.deepEqual(normal.files, [path.join(appData, 'Claude', 'claude_desktop_config.json')]);
  const store = claudeConfigTargets(have([path.join(localAppData, 'Packages')]));
  assert.equal(store.installed, true);
  assert.equal(store.files.length, 2);
  assert.ok(store.files[1].includes('Claude_pzs8sxrjxfjjc'));
});
