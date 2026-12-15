'use strict';
// Runs inside the native Nexa app (nodejs-mobile). Starts only FreeLLMAPI, in a worker, on 127.0.0.1:3001.
const path = require('path'), fs = require('fs'), crypto = require('crypto');
const { Worker } = require('worker_threads');
const data = process.env.POCKET_DATA, root = __dirname;
const log = (...a) => console.log('[engine]', ...a);
process.on('uncaughtException', (e) => log('uncaught', (e && e.stack) || e));
process.on('unhandledRejection', (e) => log('unhandled', (e && e.stack) || e));

// a stable secret for FreeLLMAPI's encrypted key storage, made once and kept
fs.mkdirSync(path.join(data, 'freellmapi'), { recursive: true });
const kf = path.join(data, 'freellmapi', 'encryption.key');
if (!fs.existsSync(kf)) fs.writeFileSync(kf, crypto.randomBytes(32).toString('hex'));
const encKey = fs.readFileSync(kf, 'utf8').trim();

const flDir = path.join(root, 'freellmapi'), entry = path.join(root, 'freellm-entry.js');
const dbPath = path.join(data, 'freellmapi', 'freellmapi.db');
const flog = (s) => { for (const ln of String(s).split('\n')) if (ln.trim()) console.log('[freellm] ' + ln.slice(0, 600)); };
let tries = 0;
const start = () => {
  log('starting FreeLLMAPI');
  const w = new Worker(entry, { env: { ...process.env, PORT: '3001', HOST: '127.0.0.1', NODE_ENV: 'production', ENCRYPTION_KEY: encKey, FREEAPI_DB_PATH: dbPath, FREELLM_DB: dbPath, FREELLM_ROOT: flDir }, stdout: true, stderr: true });
  w.stdout.on('data', flog);
  w.stderr.on('data', flog);
  w.on('error', (e) => flog('error: ' + ((e && e.stack) || e)));
  w.on('exit', (c) => { log('FreeLLMAPI stopped with code ' + c); setTimeout(start, Math.min(30000, 3000 * ++tries)); });
};
if (fs.existsSync(entry)) start(); else log('FreeLLMAPI is not bundled in this build');
// local MCP host (built-in, pinned servers only) on 127.0.0.1:3002
try { require('./mcphost.js').start({ dir: path.join(data, 'mcp'), port: 3002, log: (s) => console.log('[mcp] ' + s) }); } catch (e) { log('local MCP host failed: ' + ((e && e.message) || e)); }
setInterval(() => {}, 1 << 30); // keep the process alive
