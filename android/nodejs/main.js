'use strict';
// Runs inside the app (nodejs-mobile). Starts FreeLLMAPI in a worker (port 3001) and Pocket Code (port 8080).
const path = require('path'), fs = require('fs'), crypto = require('crypto');
const { Worker } = require('worker_threads');
const data = process.env.POCKET_DATA, root = __dirname;
const log = (...a) => console.log('[app]', ...a);
process.on('uncaughtException', (e) => log('uncaught', e && e.stack || e));
process.on('unhandledRejection', (e) => log('unhandled', e && e.stack || e));

// a stable secret for FreeLLMAPI's encrypted key storage, made once and kept
fs.mkdirSync(path.join(data, 'freellmapi'), { recursive: true });
const kf = path.join(data, 'freellmapi', 'encryption.key');
if (!fs.existsSync(kf)) fs.writeFileSync(kf, crypto.randomBytes(32).toString('hex'));
const encKey = fs.readFileSync(kf, 'utf8').trim();

// 1. FreeLLMAPI (own worker so it keeps its own environment and port)
const flDir = path.join(root, 'freellmapi'), entry = path.join(root, 'freellm-entry.js');
if (fs.existsSync(entry)) {
  const start = () => {
    const w = new Worker(entry, { env: { ...process.env, PORT: '3001', HOST: '127.0.0.1', NODE_ENV: 'production', ENCRYPTION_KEY: encKey, FREELLM_DB: path.join(data, 'freellmapi', 'freellmapi.db'), FREELLM_ROOT: flDir }, stdout: false, stderr: false });
    w.on('error', (e) => log('FreeLLMAPI error', e && e.message));
    w.on('exit', (c) => { log('FreeLLMAPI stopped', c); setTimeout(start, 3000); });
  };
  start();
} else log('FreeLLMAPI is not bundled in this build');

// 2. Pocket Code
process.env.PORT = '8080'; process.env.HOST = '127.0.0.1';
process.env.DATA_DIR = path.join(data, 'pocket'); process.env.ALLOW_EXEC = '0'; process.env.ALLOW_PLUGIN_JS = '1';
process.env.SKILLS_DIR = path.join(data, 'pocket', 'skills'); process.env.PLUGINS_DIR = path.join(data, 'pocket', 'plugins');
process.env.FREELLM_BASE = 'http://127.0.0.1:3001/v1';
fs.mkdirSync(process.env.DATA_DIR, { recursive: true });
process.chdir(path.join(root, 'pocket-code'));
require(path.join(root, 'pocket-code', 'server.js'));
