'use strict';
// Worker entry for FreeLLMAPI (runs in a worker thread of nodejs-mobile, which is Node 18).
// The assemble script writes the real server path into freellm-main.json.
const path = require('path');
const { pathToFileURL } = require('url');
require('./intl-lite.js');
const main = require('./freellm-main.json').main;

// FreeLLMAPI uses the built-in node:sqlite driver when process.platform is 'android'.
// That module needs Node 22.13+, and this app runs Node 18, so the server crashed on start.
// Make this worker report 'linux' so it uses the better-sqlite3 build bundled in the APK.
// This only changes the worker's own process object.
try { Object.defineProperty(process, 'platform', { value: 'linux' }); } catch (_) {}

// The server is an ES module. require() cannot load ES modules on Node 18, so use import().
import(pathToFileURL(path.join(__dirname, 'freellmapi', main)).href).catch((e) => {
  console.error('[freellm-entry] could not start FreeLLMAPI:', (e && e.stack) || e);
  process.exit(1);
});
