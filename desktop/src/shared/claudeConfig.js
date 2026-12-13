// "Log in to Claude": adds Study Buddy to Claude Desktop's settings file
// (claude_desktop_config.json → mcpServers), so it works without opening an .mcpb file.
// Claude Desktop starts the Study Buddy program in Node mode (ELECTRON_RUN_AS_NODE) with the
// small server script, so no separate Node.js install is needed.
// Pure helpers here (tested in test/claudeConfig.test.js); main.js does the file work.
const path = require('node:path');

const SERVER_NAME = 'study-buddy';

/** The mcpServers entry Claude Desktop uses to start Study Buddy's server. */
function serverEntry(exePath, scriptPath) {
  return { command: exePath, args: [scriptPath], env: { ELECTRON_RUN_AS_NODE: '1' } };
}

/**
 * Adds (or replaces) Study Buddy in a config file's text. Keeps everything else.
 * Throws 'config_broken' if the existing file isn't valid JSON, so we never wipe it.
 */
function addToConfig(text, entry) {
  let cfg = {};
  if (text && text.trim()) {
    try { cfg = JSON.parse(text); } catch { throw new Error('config_broken'); }
    if (!cfg || typeof cfg !== 'object' || Array.isArray(cfg)) throw new Error('config_broken');
  }
  if (!cfg.mcpServers || typeof cfg.mcpServers !== 'object' || Array.isArray(cfg.mcpServers)) cfg.mcpServers = {};
  cfg.mcpServers[SERVER_NAME] = entry;
  return JSON.stringify(cfg, null, 2) + '\n';
}

/** Removes Study Buddy from a config file's text; null when there is nothing to change. */
function removeFromConfig(text) {
  let cfg;
  try { cfg = JSON.parse(text); } catch { return null; }
  if (!cfg?.mcpServers?.[SERVER_NAME]) return null;
  delete cfg.mcpServers[SERVER_NAME];
  return JSON.stringify(cfg, null, 2) + '\n';
}

/**
 * Where Claude Desktop keeps its settings on Windows. The normal installer uses
 * %APPDATA%\Claude. The Microsoft Store (MSIX) version reads a private copy under
 * %LOCALAPPDATA%\Packages\Claude_…\LocalCache\Roaming\Claude, so we update that too.
 * Returns {installed, files}.
 */
function claudeConfigTargets({ appData, localAppData, exists, list }) {
  const files = [];
  const roaming = path.join(appData, 'Claude');
  let installed = exists(roaming) || exists(path.join(localAppData, 'AnthropicClaude'));
  const packages = path.join(localAppData, 'Packages');
  for (const name of exists(packages) ? list(packages) : []) {
    if (!/^(Anthropic[^_]*\.)?Claude_/i.test(name)) continue;
    installed = true;
    files.push(path.join(packages, name, 'LocalCache', 'Roaming', 'Claude', 'claude_desktop_config.json'));
  }
  if (installed) files.unshift(path.join(roaming, 'claude_desktop_config.json'));
  return { installed, files };
}

module.exports = { SERVER_NAME, serverEntry, addToConfig, removeFromConfig, claudeConfigTargets };
