#!/usr/bin/env node
'use strict';
/* Pocket Code backend. No dependencies, Node 18+, made for Termux.
   - serves the app from ./public
   - /v1/*        proxies to your FreeLLMAPI server (streaming works)
   - /api/agent   runs an agent loop with file and command tools inside a project folder
   - /api/files   project files (list, read, write, delete)
   - /api/run     run a command in a project folder (off unless ALLOW_EXEC=1)
   - /api/render  publish a page to GitHub Pages
   - /api/connectors   add, test and use MCP servers (+ /search in the MCP registry)
   - /api/cloud   run a project's cloud.sh (or record index.html to mp4) on GitHub Actions (+ /api/cloud/status)
   - /api/state   save and load the app's chats and settings */
const http = require('http'), https = require('https'), fs = require('fs'), path = require('path'), cp = require('child_process'), crypto = require('crypto');

function loadEnv(f) {
  try {
    for (const l of fs.readFileSync(f, 'utf8').split('\n')) {
      const m = l.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$/);
      if (m && !(m[1] in process.env)) process.env[m[1]] = /^["']/.test(m[2]) ? m[2].replace(/^["']|["']\s*(#.*)?$/g, '') : m[2].replace(/\s+#.*$/, '');
    }
  } catch (e) { /* no .env is fine */ }
}
loadEnv(path.join(__dirname, '.env'));
const E = process.env;

/* ---------- terminal log (shown in the app under Tools > Terminal) ---------- */
const LOGS = globalThis.__NEXA_LOGS || (globalThis.__NEXA_LOGS = []);
let LOGN = globalThis.__NEXA_LOGN || 0;
function LOG(src, text) {
  for (const ln of String(text).split('\n')) { if (!ln.trim()) continue; LOGS.push({ n: ++LOGN, t: Date.now(), src, ln: ln.slice(0, 600) }); }
  globalThis.__NEXA_LOGN = LOGN; while (LOGS.length > 800) LOGS.shift();
}
if (!console.__nexa) {
  const ol = console.log.bind(console), oe = console.error.bind(console);
  console.log = (...a) => { try { LOG('server', a.map(String).join(' ')); } catch (e) { /* ignore */ } ol(...a); };
  console.error = (...a) => { try { LOG('server', a.map(String).join(' ')); } catch (e) { /* ignore */ } oe(...a); };
  console.__nexa = true;
}
/* tool approvals: the agent loop waits here until the person answers in the app */
const APPROVALS = new Map();
function askApproval(emit, ac, id, info) {
  return new Promise((ok) => {
    const done = (v) => { clearTimeout(t); APPROVALS.delete(id); ok(v); };
    const t = setTimeout(() => done('deny'), 5 * 60 * 1000);
    APPROVALS.set(id, done);
    ac.signal.addEventListener('abort', () => done('deny'), { once: true });
    emit({ type: 'approval', id, ...info });
  });
}
const C = {
  host: E.HOST || '127.0.0.1',
  port: +E.PORT || 8080,
  llm: (E.FREELLM_BASE || 'http://127.0.0.1:3001/v1').replace(/\/+$/, ''),
  llmKey: E.FREELLM_KEY || '',
  token: E.POCKET_TOKEN || '',
  exec: E.ALLOW_EXEC === '1',
  pluginJs: E.ALLOW_EXEC === '1' || E.ALLOW_PLUGIN_JS === '1', // plugin.js tools only; does not allow agent shell commands
  data: path.resolve(E.DATA_DIR || path.join(__dirname, 'data')),
  skills: path.resolve(E.SKILLS_DIR || path.join(__dirname, 'skills')),
  plugins: path.resolve(E.PLUGINS_DIR || path.join(__dirname, 'plugins')),
  llmDash: E.FREELLM_DASHBOARD_TOKEN || '',
  ghToken: E.GITHUB_TOKEN || '',
  renderRepo: E.GITHUB_RENDER_REPO || 'pocket-renders',
  renderPrivate: E.GITHUB_RENDER_PRIVATE !== '0',
  runCloud: E.RUN_ON_GITHUB === '1',
  ghApi: (E.GITHUB_API || 'https://api.github.com').replace(/\/+$/, ''),
  ghRaw: (E.GITHUB_RAW || 'https://raw.githubusercontent.com').replace(/\/+$/, ''),
};
const ENV_FIELDS = [
  ['FREELLM_BASE', 'FreeLLMAPI address', false, 'http://127.0.0.1:3001/v1'],
  ['FREELLM_KEY', 'FreeLLMAPI key', true, ''],
  ['FREELLM_DASHBOARD_TOKEN', 'FreeLLMAPI dashboard token (for tokens left)', true, ''],
  ['GITHUB_TOKEN', 'GitHub token', true, ''],
  ['GITHUB_RENDER_REPO', 'GitHub render repo', false, 'pocket-renders'],
  ['SKILLSMP_API_KEY', 'SkillsMP API key', true, ''],
  ['RUN_ON_GITHUB', 'Run agent commands on GitHub (1 = on, 0 = off)', false, '0'],
];
function applyEnv() {
  C.llm = (E.FREELLM_BASE || 'http://127.0.0.1:3001/v1').replace(/\/+$/, '');
  C.llmKey = E.FREELLM_KEY || ''; C.llmDash = E.FREELLM_DASHBOARD_TOKEN || '';
  C.ghToken = E.GITHUB_TOKEN || ''; C.renderRepo = E.GITHUB_RENDER_REPO || 'pocket-renders'; C.runCloud = E.RUN_ON_GITHUB === '1';
}
function saveEnv(vals) {
  const f = path.join(__dirname, '.env'); let lines = [];
  try { lines = fs.readFileSync(f, 'utf8').split('\n'); } catch (e) { /* new file */ }
  for (const fld of ENV_FIELDS) {
    const k = fld[0]; if (typeof vals[k] !== 'string') continue;
    const v = vals[k].replace(/[\r\n]/g, '').trim(); E[k] = v;
    const i = lines.findIndex((l) => new RegExp('^\\s*' + k + '\\s*=').test(l));
    if (i >= 0) lines[i] = k + '=' + v; else lines.push(k + '=' + v);
  }
  fs.writeFileSync(f, lines.join('\n').replace(/\n*$/, '\n')); applyEnv();
}
if (!/^(127\.0\.0\.1|localhost|::1)$/.test(C.host) && !C.token) {
  console.error('Refusing to listen on ' + C.host + ' without POCKET_TOKEN. Set one in .env.');
  process.exit(1);
}
fs.mkdirSync(path.join(C.data, 'projects'), { recursive: true });
fs.mkdirSync(C.skills, { recursive: true }); fs.mkdirSync(C.plugins, { recursive: true });
try { const old = path.join(C.data, 'skills'); if (fs.existsSync(old) && !fs.readdirSync(C.skills).length) fs.cpSync(old, C.skills, { recursive: true }); } catch (e) { /* nothing to move */ }

/* ---------- helpers ---------- */
const LIM = 8000;
const cap = (t) => { t = String(t); return t.length > LIM ? t.slice(0, LIM) + '\n...(cut)' : t; };
const httpErr = (status, msg) => Object.assign(new Error(msg), { status });
const send = (res, code, obj) => { const b = JSON.stringify(obj); res.writeHead(code, { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(b) }); res.end(b); };
const fail = (res, code, msg) => send(res, code, { error: { message: msg } });
const slug = (s) => String(s).toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 60) || 'app';

function body(req, limit) {
  return new Promise((ok, no) => {
    const a = []; let n = 0, over = false;
    req.on('data', (d) => { n += d.length; if (n <= limit) a.push(d); else if (!over) { over = true; no(httpErr(413, 'Body too large')); } });
    req.on('end', () => { if (!over) ok(Buffer.concat(a)); });
    req.on('error', no);
  });
}
async function jbody(req, limit = 2e6) {
  const b = await body(req, limit);
  try { return b.length ? JSON.parse(b) : {}; } catch (e) { throw httpErr(400, 'Invalid JSON'); }
}
function authed(req) {
  if (!C.token) return true;
  if (req.method === 'GET' && req.url.startsWith('/api/file?') && new URL(req.url, 'http://x').searchParams.get('token') === C.token) return true;
  const got = Buffer.from(req.headers.authorization || ''), want = Buffer.from('Bearer ' + C.token);
  return got.length === want.length && crypto.timingSafeEqual(got, want);
}

/* ---------- project folders ---------- */
const PID = /^[\w-]{1,64}$/;
function ws(id) {
  if (!PID.test(id || '')) throw httpErr(400, 'Bad project id');
  const d = path.join(C.data, 'projects', id);
  fs.mkdirSync(d, { recursive: true });
  return d;
}
function inside(root, p) {
  const f = path.resolve(root, '.' + path.sep + String(p || '.'));
  if (f !== root && !f.startsWith(root + path.sep)) throw httpErr(400, 'Path is outside the project');
  // symlinks must not lead out either: check the nearest existing parent
  let near = f;
  while (!fs.existsSync(near) && near !== root) near = path.dirname(near);
  const real = fs.realpathSync(near), rroot = fs.realpathSync(root);
  if (real !== rroot && !real.startsWith(rroot + path.sep)) throw httpErr(400, 'Path is outside the project');
  return f;
}
function run(cwd, cmd, timeout) {
  return new Promise((ok) => {
    if (!cmd) return ok({ code: 1, out: 'No command' });
    const env = { ...E };
    ['GITHUB_TOKEN', 'FREELLM_KEY', 'POCKET_TOKEN'].forEach((k) => delete env[k]);
    const p = cp.spawn('sh', ['-c', String(cmd)], { cwd, env });
    let out = '';
    const add = (d) => { if (out.length < LIM * 2) out += d; };
    p.stdout.on('data', add); p.stderr.on('data', add);
    const t = setTimeout(() => p.kill('SIGKILL'), Math.min(+timeout || 30, 120) * 1000);
    p.on('close', (code, sig) => { clearTimeout(t); ok({ code: code == null ? sig : code, out: cap(out) }); });
    p.on('error', (e) => { clearTimeout(t); ok({ code: 1, out: e.message }); });
  });
}


/* ---------- read almost any file: text, PDF, Office, images, audio, video, archives ---------- */
const tool = (cmd, args, ms) => { try { const r = cp.spawnSync(cmd, args, { timeout: ms || 20000, maxBuffer: 8e6, encoding: 'utf8' }); return r.status === 0 ? r.stdout : ''; } catch (e) { return ''; } };
const xmlText = (x) => x.replace(/<\/(w:p|a:p|row|si)>/g, '\n').replace(/<[^>]+>/g, ' ').replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/[ \t]+/g, ' ').replace(/\n\s*\n+/g, '\n').trim();
function readAny(f) {
  const st = fs.statSync(f), ext = path.extname(f).toLowerCase(), rel = path.basename(f), kb = Math.round(st.size / 1024) + ' KB';
  if (/^\.(mp4|webm|mov|mkv|m4v|avi|mp3|wav|ogg|m4a|flac|aac)$/.test(ext)) {
    const info = tool('ffprobe', ['-v', 'error', '-show_entries', 'format=duration,size,bit_rate:stream=codec_type,codec_name,width,height,r_frame_rate', '-of', 'default=nw=1', f]);
    const isVid = /^\.(mp4|webm|mov|mkv|m4v|avi)$/.test(ext);
    let frames = '';
    if (isVid && info) {
      const d = path.join(path.dirname(f), '.frames'); fs.mkdirSync(d, { recursive: true });
      tool('ffmpeg', ['-y', '-v', 'error', '-i', f, '-vf', 'fps=1/5,scale=640:-1', '-frames:v', '6', path.join(d, rel + '-%02d.jpg')], 60000);
      frames = '\nSample frames (one every 5 s) saved in .frames/: ' + (fs.readdirSync(d).filter((x) => x.startsWith(rel + '-')).join(', ') || 'none');
    }
    return (isVid ? 'Video' : 'Audio') + ' file ' + rel + ' (' + kb + ').\n' + (info ? info + frames : 'ffprobe is not installed (pkg install ffmpeg), so only the size is known.') + '\nYou cannot watch or listen to it directly, only describe what the details show.';
  }
  if (/^\.(png|jpe?g|gif|webp|avif|bmp|svg)$/.test(ext)) {
    if (ext === '.svg') return fs.readFileSync(f, 'utf8');
    return 'Image file ' + rel + ' (' + kb + '). Attach it in the chat to let a vision model see it.' + (tool('identify', ['-format', '%wx%h', f]) ? ' Size: ' + tool('identify', ['-format', '%wx%h', f]) : '');
  }
  if (ext === '.pdf') {
    const t = tool('pdftotext', ['-layout', f, '-'], 30000);
    return t.trim() ? t : 'PDF ' + rel + ' (' + kb + '). No text could be read (scanned, or pdftotext is missing: pkg install poppler).';
  }
  if (/^\.(docx|pptx|xlsx|odt|ods|odp)$/.test(ext)) {
    const names = tool('unzip', ['-Z1', f]).split('\n').filter((n) => /(word\/document|ppt\/slides\/slide\d+|xl\/sharedStrings|xl\/worksheets\/sheet\d+|content)\.xml$/.test(n)).slice(0, 40);
    const t = names.map((n) => xmlText(tool('unzip', ['-p', f, n]))).join('\n\n');
    return t.trim() ? t : 'Office file ' + rel + ' (' + kb + '). Could not extract text (is unzip installed? pkg install unzip).';
  }
  if (/^\.(zip|jar|apk)$/.test(ext)) return 'Archive ' + rel + ' contents:\n' + (tool('unzip', ['-Z1', f]) || '(unzip is not installed)');
  if (/^\.(tar|tgz|gz)$/.test(ext) || /\.tar\.gz$/.test(rel)) return 'Archive ' + rel + ' contents:\n' + (tool('tar', ['-tf', f]) || '(cannot list)');
  const fd = fs.openSync(f, 'r'), buf = Buffer.alloc(Math.min(4096, st.size)); fs.readSync(fd, buf, 0, buf.length, 0); fs.closeSync(fd);
  if (buf.includes(0)) return 'Binary file ' + rel + ' (' + kb + '), type ' + (MIME[ext] || 'unknown') + '. It cannot be shown as text.';
  if (st.size > 3e6) return 'Text file is ' + Math.round(st.size / 1e6) + ' MB. Showing the first part:\n' + fs.readFileSync(f, 'utf8').slice(0, LIM);
  return fs.readFileSync(f, 'utf8');
}

/* ---------- agent tools ---------- */
const fn = (name, description, properties, required = []) => ({ type: 'function', function: { name, description, parameters: { type: 'object', properties, required } } });
const S = { type: 'string' };
const TOOLS = [
  fn('list_files', 'List the files in a folder of the project', { path: S }),
  fn('read_file', 'Read a file. Works on text, code, PDF, Word/Excel/PowerPoint, and gives details for images, audio, video and archives', { path: S }, ['path']),
  fn('write_file', 'Create or replace a file', { path: S, content: S }, ['path', 'content']),
  fn('edit_file', 'Replace one exact piece of text in a file', { path: S, old: S, new: S }, ['path', 'old', 'new']),
  fn('web_search', 'Search the web. Returns titles, links and short snippets. Then use fetch_url to read a page', { query: S }, ['query']),
  fn('fetch_url', 'Download a web page and return its text', { url: S }, ['url']),
  fn('make_image', 'Generate a picture from a text prompt and save it in the project. Give a detailed prompt. Returns the saved path', { prompt: S, path: S }, ['prompt']),
  fn('run', 'Run a shell command in the project folder', { cmd: S }, ['cmd']),
  fn('use_skill', 'Load an installed skill by name. Returns its instructions and copies its files to .skills/<id>/ in the project', { name: S }, ['name']),
  fn('cloud_run', 'Run this project on GitHub Actions in the cloud. If the project has cloud.sh it runs it (write results into $OUTDIR; ffmpeg, python3, node 20 and google-chrome are installed, but Playwright is not: run npm i playwright or pip install playwright in cloud.sh if you need it; service keys are environment variables). Otherwise index.html is recorded to video.mp4. Takes a few minutes. Afterwards call cloud_status.', { seconds: { type: 'number' }, width: { type: 'number' }, height: { type: 'number' } }),
  fn('cloud_status', 'Wait for the cloud job. Pass wait (seconds, up to 100) and call again until status is completed. The result files are saved to outputs/ in the project and shown in the chat.', { wait: { type: 'number' } }),
];
const UA = { 'User-Agent': 'Mozilla/5.0 (Linux; Android 13) PocketCode' };
const unhtml = (s) => String(s).replace(/<[^>]+>/g, '').replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#x27;|&#39;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/\s+/g, ' ').trim();
function ddgParse(t) {
  const links = [...t.matchAll(/class="result__a"[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/g)];
  const snips = [...t.matchAll(/class="result__snippet"[^>]*>([\s\S]*?)<\/a>/g)];
  return links.slice(0, 8).map((m, i) => {
    let u = m[1].replace(/&amp;/g, '&'); const q = u.match(/[?&]uddg=([^&]+)/); if (q) u = decodeURIComponent(q[1]);
    return unhtml(m[2]) + '\n' + u + '\n' + (snips[i] ? unhtml(snips[i][1]) : '');
  }).join('\n\n');
}
async function webSearch(q) {
  const r = await fetch('https://html.duckduckgo.com/html/?q=' + encodeURIComponent(String(q || '').slice(0, 300)), { headers: UA, signal: AbortSignal.timeout(15000) });
  if (!r.ok) return 'Search failed (' + r.status + ')';
  return ddgParse(await r.text()) || 'No results. The search page may have blocked this request; try other words.';
}
async function fetchUrl(u) {
  const url = new URL(String(u || ''));
  if (!/^https?:$/.test(url.protocol)) return 'Error: only http and https links work';
  if (/^(localhost|127\.|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|169\.254\.|0\.|\[?::1)/i.test(url.hostname)) return 'Error: local addresses are blocked';
  const r = await fetch(url, { headers: UA, redirect: 'follow', signal: AbortSignal.timeout(15000) });
  const ct = r.headers.get('content-type') || '';
  if (!/text|json|xml/i.test(ct)) return 'Not a text page (' + ct + ')';
  let t = await r.text();
  if (/html/i.test(ct)) t = t.replace(/<(script|style|noscript)[\s\S]*?<\/\1>/gi, ' ');
  return cap(unhtml(t));
}
async function makeImage(root, a) {
  const prompt = String(a.prompt || '').slice(0, 800); if (!prompt) return 'Error: give a prompt';
  const rel = String(a.path || 'images/' + slug(prompt).slice(0, 40) + '.jpg').replace(/^\.?\//, ''), f = inside(root, rel);
  const r = await fetch('https://image.pollinations.ai/prompt/' + encodeURIComponent(prompt) + '?width=1024&height=1024&nologo=true', { headers: UA, signal: AbortSignal.timeout(90000) });
  if (!r.ok || !/^image\//.test(r.headers.get('content-type') || '')) return 'Error: the image service answered ' + r.status;
  fs.mkdirSync(path.dirname(f), { recursive: true }); fs.writeFileSync(f, Buffer.from(await r.arrayBuffer()));
  return 'Saved ' + rel;
}
async function runTool(root, name, a, mcp) {
  a = a || {};
  try {
    if (name.startsWith('plg__')) { const t = mcp && mcp[name]; if (!t || !t.run) return 'Error: unknown tool ' + name; const out = await Promise.race([t.run(a, { root, data: C.data }), new Promise((_, no) => setTimeout(() => no(new Error('timed out after 60 s')), 60000))]); return cap(typeof out === 'string' ? out : JSON.stringify(out == null ? '(no output)' : out)); }
    if (name.startsWith('mcp__')) return cap(await mcpCall(mcp, name, a));
    if (name === 'list_files') return fs.readdirSync(inside(root, a.path || '.'), { withFileTypes: true }).map((e) => e.name + (e.isDirectory() ? '/' : '')).join('\n') || '(empty)';
    if (name === 'read_file') {
      const f = inside(root, a.path);
      return cap(readAny(f));
    }
    if (name === 'write_file') {
      const f = inside(root, a.path);
      fs.mkdirSync(path.dirname(f), { recursive: true });
      fs.writeFileSync(f, String(a.content == null ? '' : a.content));
      return 'Wrote ' + a.path;
    }
    if (name === 'use_skill') {
      const all = installedSkills(), q = slug(a.name || ''), flat = (v) => String(v || '').toLowerCase().replace(/[^a-z0-9]/g, '');
      const want = flat(String(a.name || '').replace(/^\//, '').split(':').pop());
      const s = all.find((x) => x.id === a.name || x.id === 'x-' + q || slug(x.name) === q) || all.find((x) => flat(x.name) === want || flat(x.cmd) === want) || all.find((x) => flat(x.plugin) === want) || all.find((x) => want.length > 3 && flat(x.name).includes(want));
      if (!s) return 'Error: no installed skill named ' + a.name + '. Installed: ' + (all.map((x) => x.name).join(', ') || 'none');
      stageSkill(root, s.id);
      return s.body.slice(0, 30000) + '\n\n(Files of this skill are in .skills/' + s.id + '/ in the project. Use that path for scripts and references.)';
    }
    if (name === 'cloud_run') return JSON.stringify(await startVideo({ project: path.basename(root), ...a }));
    if (name === 'cloud_status') return JSON.stringify(await videoStatus(path.basename(root), a.wait));
    if (name === 'edit_file') {
      const f = inside(root, a.path), t = fs.readFileSync(f, 'utf8'), n = a.old ? t.split(a.old).length - 1 : 0;
      if (n !== 1) return 'Error: the old text must match exactly once, found ' + n;
      fs.writeFileSync(f, t.replace(a.old, () => String(a.new == null ? '' : a.new)));
      return 'Edited ' + a.path;
    }
    if (name === 'web_search') return cap(await webSearch(a.query));
    if (name === 'fetch_url') return await fetchUrl(a.url);
    if (name === 'make_image') return await makeImage(root, a);
    if (name === 'run') {
      if (C.runCloud && C.ghToken) return await runCloud(root, a.cmd);
      if (!C.exec) return 'Error: running commands is turned off. Set ALLOW_EXEC=1 in .env.';
      const r = await run(root, a.cmd, a.timeout);
      return 'exit ' + r.code + '\n' + r.out;
    }
    return 'Error: unknown tool ' + name;
  } catch (e) { return 'Error: ' + e.message; }
}

function rate(h) {
  const g = (k) => { const v = h && (h.get ? h.get(k) : h[k]); return v == null || v === '' ? null : +v; };
  const v = g('x-ratelimit-remaining-tokens'); if (v == null || isNaN(v)) return;
  C.remTok = v; const l = g('x-ratelimit-limit-tokens'); if (l != null && !isNaN(l)) C.limTok = l;
}
async function llm(payload, signal, auth) {
  for (let i = 0; ; i++) {
    const ctl = new AbortController(), onAb = () => ctl.abort();
    if (signal) signal.addEventListener('abort', onAb);
    const tm = setTimeout(() => ctl.abort(), 120000);
    try {
      const r = await fetch(C.llm + '/chat/completions', {
        method: 'POST', signal: ctl.signal,
        headers: { 'Content-Type': 'application/json', ...(C.llmKey ? { Authorization: 'Bearer ' + C.llmKey } : auth ? { Authorization: auth } : {}) },
        body: JSON.stringify(payload),
      });
      rate(r.headers);
      const t = await r.text(); let j; try { j = JSON.parse(t); } catch (e) { /* not json */ }
      if ((r.status === 429 || r.status >= 502) && i < 2) { await sleep(2000 * (i + 1)); continue; } // free models hit limits: wait and retry
      return { ok: r.ok, status: r.status, j, t, via: r.headers.get('x-routed-via') || '' };
    } catch (e) {
      if (signal && signal.aborted) throw e;
      if (ctl.signal.aborted) throw httpErr(504, 'The model took longer than 2 minutes to answer. Try again or pick another model.');
      throw e;
    } finally { clearTimeout(tm); if (signal) signal.removeEventListener('abort', onAb); }
  }
}
const STEPS = { low: 8, medium: 20, high: 40, max: 80 };
const AUTO = 'auto';
const RUNCLOUD_NOTE = '\nThe run tool executes commands on a GitHub cloud computer (Ubuntu), not on the phone. Each run starts from a fresh copy of the project files and takes about a minute, so batch several commands into one run. Files a command creates or changes in the project folder are copied back to the project afterwards (deleted files are not), so work carries over between runs. Extra results can go in $OUTDIR.';
const FILE_NOTE = '\nFiles you create with write_file or edit_file appear in the chat as cards the user can preview, download and share. When the user asks for a file, a page, code or a document, create it with write_file instead of only pasting it. Do not paste the whole file again in your reply; say briefly what you made.';
const CLOUD_NOTE = '\nYou can run jobs in the cloud on GitHub: write a cloud.sh in the project (it writes results into $OUTDIR), call cloud_run, then call cloud_status with wait until it is completed. Result files appear in this chat automatically.';
async function agent(req, res) {
  const b = await jbody(req, 5e6);
  const root = ws(b.project);
  const fwd = !C.llmKey && !C.token ? req.headers.authorization || '' : '';
  const msgs = (b.messages || []).map((m) => ({ role: m.role, content: m.content }));
  const sks = installedSkills();
  let sys = (b.system || '') + FILE_NOTE + (C.ghToken ? CLOUD_NOTE : '') + (C.runCloud && C.ghToken ? RUNCLOUD_NOTE : '');
  if (sks.length) sys += '\n\nInstalled skills. When a task matches one, or the user types /name, call use_skill with its exact name first and follow it. Never say a skill is missing if it is in this list:\n' + sks.map((x) => '- ' + x.name + (x.cmd ? ' (/' + x.cmd + ')' : '') + ': ' + x.description.slice(0, 200)).join('\n');
  const pre = b.skill && sks.find((x) => x.id === b.skill);
  if (pre) { sys += '\n\nYou have this skill loaded. Follow it:\n' + pre.body.slice(0, 20000); stageSkill(root, pre.id); }
  if (sys) msgs.unshift({ role: 'system', content: sys });
  if (!msgs.length) throw httpErr(400, 'No messages');
  let model = b.model && b.model !== 'auto' ? b.model : AUTO;
  const max = STEPS[b.effort] || STEPS.medium;
  res.writeHead(200, { 'Content-Type': 'text/event-stream', 'Cache-Control': 'no-cache', Connection: 'keep-alive' });
  const emit = (o) => { if (!res.writableEnded) res.write('data: ' + JSON.stringify(o) + '\n\n'); };
  const ac = new AbortController();
  res.on('close', () => ac.abort());
  let dropped = false, useTools = true, tin = 0, tout = 0, steps = 0, used = model;
  try {
    const mc = await mcpTools(Array.isArray(b.connectors) ? b.connectors.filter((x) => typeof x === 'string').slice(0, 8) : []);
    const pj = pluginJsTools(); Object.assign(mc.map, pj.map);
    pj.notes.forEach((n) => { if (/^pl-/.test(n)) emit({ type: 'tool', name: 'Plugin problem: ' + n, args: {} }); else msgs[0] && msgs[0].role === 'system' && (msgs[0].content += '\n\nPlugin notes: ' + n); });
    mc.notes.forEach((n) => {
      const id = String(n).split(': ')[0], cfgc = cload().find((x) => x.id === id);
      LOG('server', 'connector ' + n);
      if (/sign in/i.test(n) && cfgc) emit({ type: 'auth', id, name: cfgc.name });
    });
    // only offer the tools that can work: fewer tools means fewer tokens on every call
    const tools = TOOLS.filter((t) => { const n = t.function.name; return (C.exec || (C.runCloud && C.ghToken) || n !== 'run') && (C.ghToken || !/^cloud_/.test(n)) && (sks.length || n !== 'use_skill'); }).concat(mc.defs, pj.defs);
    for (; steps < max; steps++) {
      emit({ type: 'status', step: steps + 1, max, text: steps ? ['Weighing the result', 'Checking what came back', 'Planning the next step'][steps % 3] : 'Thinking' });
      const call = () => llm({ model, messages: msgs, ...(useTools ? { tools } : {}) }, ac.signal, fwd);
      let r = await call();
      if (!r.ok && model !== AUTO && [400, 404, 422].includes(r.status) && /model/i.test(r.t)) { model = used = AUTO; r = await call(); }
      if (!r.ok && !dropped && [400, 415, 422].includes(r.status) && msgs.some((m) => Array.isArray(m.content))) {
        dropped = true;
        msgs.forEach((m) => { if (Array.isArray(m.content)) m.content = String((m.content.find((x) => x.type === 'text') || {}).text || '') + '\n[Image removed: this model cannot see images]'; });
        r = await call();
      }
      if (!r.ok && useTools && r.status >= 400 && r.status < 500 && r.status !== 429 && /tool|function/i.test(r.t)) { useTools = false; r = await call(); }
      if (!r.ok) { emit({ type: 'error', message: 'Model server answered ' + r.status + ': ' + cap(r.t).slice(0, 300) }); break; }
      const msg = r.j && r.j.choices && r.j.choices[0] && r.j.choices[0].message;
      if (!msg) { emit({ type: 'error', message: 'Model server sent an empty reply' }); break; }
      used = r.via || r.j.model || used;
      const u = r.j.usage || {};
      tin += u.prompt_tokens || 0; tout += u.completion_tokens || 0;
      if (msg.tool_calls && msg.tool_calls.length) {
        msgs.push(msg);
        if (String(msg.content || '').trim()) emit({ type: 'thought', text: String(msg.content).trim().slice(0, 400) });
        for (const tc of msg.tool_calls) {
          let args = {}; try { args = JSON.parse(tc.function.arguments || '{}'); } catch (e) { /* bad args */ }
          emit({ type: 'tool', id: tc.id, name: tc.function.name, args });
          let out;
          if (tc.function.name.startsWith('mcp__') && mc.map[tc.function.name]) {
            const ent = mc.map[tc.function.name], cc = cload().find((x) => x.id === ent.id) || {};
            let verdict = cc.perm === 'always' ? 'always' : cc.perm === 'deny' ? 'deny' : null;
            if (!verdict) {
              verdict = await askApproval(emit, ac, 'ap_' + tc.id, { connector: ent.id, name: cc.name || ent.id, tool: ent.tool });
              if (verdict === 'always') { const l = cload(), x = l.find((y) => y.id === ent.id); if (x) { x.perm = 'always'; csave(l); } }
            }
            out = verdict === 'deny' ? 'Error: the user did not allow this connector tool. Do not retry it; tell the user what you could not do.' : await runTool(root, tc.function.name, args, mc.map);
          } else out = await runTool(root, tc.function.name, args, mc.map);
          emit({ type: 'tool_result', id: tc.id, name: tc.function.name, out: cap(out).slice(0, 2000) });
          const wf = tc.function.name === 'write_file' || tc.function.name === 'edit_file', mi = tc.function.name === 'make_image' && /^Saved /.test(out), ap = mi ? out.replace(/^Saved /, '').split('\n')[0].trim() : args.path;
          if (((wf && /^(Wrote|Edited) /.test(out)) || mi) && ap && !/^\.?\/?\.skills\//.test(String(ap))) { try { const fp = inside(root, ap); emit({ type: 'file', project: b.project, name: path.basename(fp), path: String(ap).replace(/^\.?\//, ''), size: fs.statSync(fp).size }); } catch (e) { /* ignore */ } }
          if (tc.function.name === 'cloud_status') { try { for (const f of (JSON.parse(out).files || [])) if (f.path) emit({ type: 'file', project: b.project, name: f.name, path: f.path, size: f.size }); } catch (e) { /* not json */ } }
          msgs.push({ role: 'tool', tool_call_id: tc.id, content: out });
        }
        continue;
      }
      if (!String(msg.content || '').trim()) { emit({ type: 'error', message: 'The model sent an empty reply. Try again or pick another model.' }); break; }
      emit({ type: 'text', text: (dropped ? 'Note: this model could not see your image. Pick a model that supports images in the model menu.\n\n' : '') + msg.content });
      break;
    }
    if (steps >= max) {
      msgs.push({ role: 'user', content: 'Step limit reached. Do not call tools. Tell the user briefly what is finished and what is left, and that they can say "continue".' });
      const w = await llm({ model, messages: msgs }, ac.signal, fwd).catch(() => null);
      const wt = w && w.ok && w.j && w.j.choices && w.j.choices[0] && w.j.choices[0].message && w.j.choices[0].message.content;
      emit({ type: 'text', text: wt || 'I reached my step limit for this turn. Say "continue" and I will carry on.' });
    }
    emit({ type: 'done', model: used, steps: steps + 1, usage: { in: tin, out: tout } });
  } catch (e) {
    if (!ac.signal.aborted) { LOG('server', 'agent: ' + e.message); emit({ type: 'error', message: e.status ? e.message : 'Cannot reach the model server at ' + C.llm + ': ' + e.message }); }
  }
  res.end();
}

/* ---------- /v1 proxy ---------- */
function proxy(req, res, target) {
  const u = new URL(target), lib = u.protocol === 'https:' ? https : http;
  const h = {};
  ['content-type', 'accept'].forEach((k) => { if (req.headers[k]) h[k] = req.headers[k]; });
  if (C.llmKey) h.authorization = 'Bearer ' + C.llmKey;
  else if (!C.token && req.headers.authorization) h.authorization = req.headers.authorization;
  const up = lib.request(u, { method: req.method, headers: h }, (r) => { rate(r.headers); res.writeHead(r.statusCode, r.headers); r.pipe(res); });
  up.on('error', (e) => { if (!res.headersSent) fail(res, 502, 'Cannot reach the model server at ' + C.llm + ': ' + e.message); else res.end(); });
  res.on('close', () => up.destroy());
  req.pipe(up);
}

/* ---------- GitHub Pages ---------- */
async function gh(method, p, b) {
  const r = await fetch(C.ghApi + p, {
    method,
    headers: { ...(C.ghToken ? { Authorization: 'Bearer ' + C.ghToken } : {}), Accept: 'application/vnd.github+json', 'User-Agent': 'pocket-code', 'X-GitHub-Api-Version': '2022-11-28' },
    body: b ? JSON.stringify(b) : undefined,
  });
  const t = await r.text(); let j; try { j = JSON.parse(t); } catch (e) { /* not json */ }
  return { status: r.status, j };
}
async function render(a) {
  if (!C.ghToken) throw httpErr(400, 'GitHub is not set up. Put GITHUB_TOKEN (repo scope) in .env.');
  let html = a.html;
  if (html == null && a.project && a.path) html = fs.readFileSync(inside(ws(a.project), a.path), 'utf8');
  if (!html) throw httpErr(400, 'Nothing to publish');
  const me = await gh('GET', '/user');
  if (me.status !== 200) throw httpErr(502, 'GitHub refused the token (' + me.status + ')');
  const login = me.j.login, repo = slug(a.name || 'pocket-page');
  const mk = await gh('POST', '/user/repos', { name: repo, auto_init: true, description: 'Made with Pocket Code' });
  if (mk.status !== 201 && mk.status !== 422) throw httpErr(502, 'Could not create the repository (' + mk.status + ')');
  const info = await gh('GET', `/repos/${login}/${repo}`);
  if (info.status !== 200) throw httpErr(502, 'Repository is not available (' + info.status + ')');
  const cur = await gh('GET', `/repos/${login}/${repo}/contents/index.html`);
  const put = await gh('PUT', `/repos/${login}/${repo}/contents/index.html`, {
    message: 'Update from Pocket Code', content: Buffer.from(html).toString('base64'), ...(cur.status === 200 ? { sha: cur.j.sha } : {}),
  });
  if (put.status >= 300) throw httpErr(502, 'Could not upload the page (' + put.status + ')');
  const pg = await gh('POST', `/repos/${login}/${repo}/pages`, { source: { branch: info.j.default_branch || 'main', path: '/' } });
  return { url: `https://${login}.github.io/${repo}/`, repo: `https://github.com/${login}/${repo}`, pages: pg.status === 201 || pg.status === 409 ? 'on' : 'check repo settings (' + pg.status + ')' };
}


/* ---------- cloud jobs on GitHub Actions (video, images, PDFs, anything a script can make) ---------- */
const RENDER_YML = `name: render
on:
  workflow_dispatch:
    inputs:
      project: { required: true }
      seconds: { default: '10' }
      width: { default: '1280' }
      height: { default: '720' }
permissions:
  contents: write
jobs:
  render:
    runs-on: ubuntu-latest
    timeout-minutes: 25
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with: { node-version: 20 }
      - name: Run
        env:
          PROJECT: \${{ inputs.project }}
          SECONDS_LEN: \${{ inputs.seconds }}
          WIDTH: \${{ inputs.width }}
          HEIGHT: \${{ inputs.height }}
          SECRETS_JSON: \${{ toJSON(secrets) }}
        run: |
          set -e
          D="projects/$PROJECT"
          test -d "$D"
          node .pocket/env.js > /tmp/sec.sh
          unset SECRETS_JSON
          . /tmp/sec.sh
          export OUTDIR="$PWD/outputs/$PROJECT"
          rm -rf "$OUTDIR"
          mkdir -p "$OUTDIR"
          export OUT="$OUTDIR/video.mp4"
          if [ -f "$D/cloud.sh" ]; then
            (cd "$D" && bash cloud.sh)
          elif [ -f "$D/render.sh" ]; then
            (cd "$D" && bash render.sh)
          else
            npm init -y >/dev/null
            npm i playwright@1.48.0 >/dev/null
            npx playwright install --with-deps chromium >/dev/null
            rm -rf /tmp/vid
            node .pocket/render.js "$D" "$SECONDS_LEN" "$WIDTH" "$HEIGHT"
            ffmpeg -y -i /tmp/vid/*.webm -vf "scale=trunc(iw/2)*2:trunc(ih/2)*2" -c:v libx264 -pix_fmt yuv420p -movflags +faststart "$OUT"
          fi
          test -n "$(ls -A "$OUTDIR")"
          git config user.name "pocket-code"
          git config user.email "pocket-code@users.noreply.github.com"
          git add outputs
          if ! git diff --cached --quiet; then
            git commit -m "Output of $PROJECT"
            git pull --rebase
            git push
          fi
`;
const ENV_JS = `const s = JSON.parse(process.env.SECRETS_JSON || '{}');
const q = String.fromCharCode(39), dq = String.fromCharCode(34);
for (const k of Object.keys(s)) {
  if (k === 'github_token' || !/^[A-Za-z_][A-Za-z0-9_]*$/.test(k)) continue;
  console.log('export ' + k + '=' + q + String(s[k]).split(q).join(q + dq + q + dq + q) + q);
}
`;
const RENDER_JS = `const { chromium } = require('playwright');
const path = require('path');
(async () => {
  const [, , dir, secs, w, h] = process.argv;
  const b = await chromium.launch();
  const size = { width: +w, height: +h };
  const ctx = await b.newContext({ viewport: size, recordVideo: { dir: '/tmp/vid', size } });
  const pg = await ctx.newPage();
  await pg.goto('file://' + path.resolve(dir, 'index.html'));
  await pg.waitForTimeout(Math.min(+secs || 10, 120) * 1000);
  await ctx.close();
  await b.close();
})();
`;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function renderRepo() {
  if (!C.ghToken) throw httpErr(400, 'GitHub is not set up. Put GITHUB_TOKEN in .env.');
  let owner, repo = C.renderRepo;
  if (repo.includes('/')) [owner, repo] = repo.split('/');
  else {
    const me = await gh('GET', '/user');
    if (me.status !== 200) throw httpErr(502, 'GitHub refused the token (' + me.status + ')');
    owner = me.j.login;
  }
  let info = await gh('GET', `/repos/${owner}/${repo}`);
  if (info.status === 404) {
    const mk = await gh('POST', '/user/repos', { name: repo, private: C.renderPrivate, auto_init: true, description: 'Cloud jobs from Pocket Code' });
    if (mk.status !== 201) throw httpErr(502, `Repository ${owner}/${repo} does not exist and could not be created (${mk.status}). Create it on github.com (private, with a README) and try again.`);
    info = await gh('GET', `/repos/${owner}/${repo}`);
  }
  if (info.status !== 200) throw httpErr(502, 'Repository is not available (' + info.status + ')');
  return { owner, repo, branch: info.j.default_branch || 'main' };
}
const enc = (p) => p.split('/').map(encodeURIComponent).join('/');
async function putFile(R, p, buf) {
  const cur = await gh('GET', `/repos/${R.owner}/${R.repo}/contents/${enc(p)}?ref=${R.branch}`);
  if (cur.status === 200 && cur.j.size === buf.length && cur.j.sha === crypto.createHash('sha1').update(Buffer.concat([Buffer.from('blob ' + buf.length + '\0'), buf])).digest('hex')) return false;
  let put;
  for (let i = 0; i < 3; i++) {
    put = await gh('PUT', `/repos/${R.owner}/${R.repo}/contents/${enc(p)}`, {
      message: 'Pocket Code: ' + p, branch: R.branch, content: buf.toString('base64'), ...(cur.status === 200 ? { sha: cur.j.sha } : {}),
    });
    if (put.status !== 403 && put.status !== 429) break;
    await sleep(15000); // secondary rate limit: wait and try again
  }
  await sleep(200);
  if (put.status >= 300) throw httpErr(502, `Could not upload ${p} (${put.status}${put.j && put.j.message ? ': ' + put.j.message : ''}). Check the token permissions.`);
  return true;
}
function projectFiles(root) {
  const out = []; let total = 0;
  (function walk(d) {
    for (const e of fs.readdirSync(d, { withFileTypes: true })) {
      if (e.name.startsWith('.') || e.name === 'node_modules' || e.name === 'renders' || e.name === 'outputs') continue;
      const f = path.join(d, e.name);
      if (e.isSymbolicLink()) continue;
      if (e.isDirectory()) { walk(f); continue; }
      const sz = fs.statSync(f).size;
      if (sz > 5e6) throw httpErr(400, `${path.relative(root, f)} is larger than 5 MB`);
      total += sz;
      if (out.length >= 60 || total > 25e6) throw httpErr(400, 'Project has too many or too large files (max 60 files, 25 MB)');
      out.push(path.relative(root, f).split(path.sep).join('/'));
    }
  })(root);
  return out;
}
const vstate = (id) => path.join(C.data, 'video-' + id + '.json');
async function startVideo(a) {
  const id = a.project, root = ws(id), R = await renderRepo();
  const has = (f) => fs.existsSync(path.join(root, f));
  if (!has('index.html') && !has('cloud.sh') && !has('render.sh')) throw httpErr(400, 'Add a cloud.sh (a shell script that writes its results into $OUTDIR) or an index.html to record as a video.');
  await putFile(R, '.github/workflows/render.yml', Buffer.from(RENDER_YML));
  await putFile(R, '.pocket/render.js', Buffer.from(RENDER_JS));
  await putFile(R, '.pocket/env.js', Buffer.from(ENV_JS));
  let n = 0;
  for (const rel of projectFiles(root)) { await putFile(R, `projects/${id}/${rel}`, fs.readFileSync(path.join(root, rel))); n++; }
  const inputs = { project: id, seconds: String(Math.max(1, Math.min(+a.seconds || 10, 120))), width: String(Math.max(320, Math.min(+a.width || 1280, 1920))), height: String(Math.max(240, Math.min(+a.height || 720, 1080))) };
  const prev = await gh('GET', `/repos/${R.owner}/${R.repo}/actions/workflows/render.yml/runs?event=workflow_dispatch&per_page=1`);
  const after = (prev.status === 200 && prev.j.workflow_runs && prev.j.workflow_runs[0] && prev.j.workflow_runs[0].id) || 0;
  let d;
  for (let i = 0; i < 6; i++) {
    d = await gh('POST', `/repos/${R.owner}/${R.repo}/actions/workflows/render.yml/dispatches`, { ref: R.branch, inputs });
    if (d.status === 204) break;
    await sleep(2500);
  }
  if (!d || d.status !== 204) throw httpErr(502, `Could not start the job (${d && d.status}${d && d.j && d.j.message ? ': ' + d.j.message : ''}). The token needs the workflow permission.`);
  fs.writeFileSync(vstate(id), JSON.stringify({ after, owner: R.owner, repo: R.repo, branch: R.branch }));
  return { started: true, files_uploaded: n, repo: `https://github.com/${R.owner}/${R.repo}`, note: 'Now call cloud_status (with wait) until it is completed.' };
}
async function runCloud(root, cmd) {
  const id = path.basename(root), f = path.join(root, 'cloud.sh');
  if (fs.existsSync(f) && !/^# pocket-run/.test(fs.readFileSync(f, 'utf8'))) fs.copyFileSync(f, path.join(root, 'cloud.user.sh'));
  fs.writeFileSync(path.join(root, 'pocket-cmd.sh'), String(cmd || 'true') + '\n');
  fs.writeFileSync(f, '# pocket-run\nbash pocket-cmd.sh > "$OUTDIR/log.txt" 2>&1\necho "exit $?" >> "$OUTDIR/log.txt"\ntar czf "$OUTDIR/ws.tgz" --exclude=./cloud.sh --exclude=./pocket-cmd.sh --exclude=./cloud.user.sh --exclude=./outputs --exclude=./node_modules --exclude=./.git . >/dev/null 2>&1 || true\nexit 0\n');
  await startVideo({ project: id });
  let st = { status: 'queued' };
  for (let i = 0; i < 6 && st.status !== 'completed'; i++) st = await videoStatus(id, 100);
  if (st.status !== 'completed') return 'The GitHub job is still running (' + st.status + '). Call cloud_status with wait to check again.';
  if (st.conclusion !== 'success') return 'The GitHub job failed. Log: ' + (st.url || '');
  const wsf = path.join(root, 'outputs', 'ws.tgz');
  if (fs.existsSync(wsf)) { try { cp.execFileSync('tar', ['xzf', wsf, '-C', root], { timeout: 60000 }); } catch (e) { /* keep going */ } fs.rmSync(wsf, { force: true }); }
  let log = ''; try { log = fs.readFileSync(path.join(root, 'outputs', 'log.txt'), 'utf8'); } catch (e) { /* no log */ }
  return (log || '(no output)') + '\n[ran on GitHub: ' + (st.url || '') + ']';
}
async function videoStatus(id, wait) {
  ws(id);
  let st; try { st = JSON.parse(fs.readFileSync(vstate(id), 'utf8')); } catch (e) { throw httpErr(404, 'No job was started for this project'); }
  const t0 = Date.now(), maxWait = Math.min(+wait || 0, 100) * 1000;
  let run;
  for (;;) {
    const r = await gh('GET', `/repos/${st.owner}/${st.repo}/actions/workflows/render.yml/runs?event=workflow_dispatch&per_page=10`);
    if (r.status !== 200) throw httpErr(502, 'Could not read the job status (' + r.status + ')');
    run = (r.j.workflow_runs || []).filter((x) => x.id > (st.after || 0)).sort((x, y) => y.id - x.id)[0];
    if ((run && run.status === 'completed') || Date.now() - t0 >= maxWait) break;
    await sleep(5000);
  }
  if (!run) return { status: 'queued', note: 'GitHub has not picked it up yet. Call again with wait.' };
  const out = { status: run.status, conclusion: run.conclusion, url: run.html_url };
  if (run.status !== 'completed') return out;
  if (run.conclusion !== 'success') { out.note = 'The job failed. Open the url to read the log, fix cloud.sh, and run again.'; return out; }
  if (st.done && st.done.run === run.id) { out.files = st.done.files; return out; }
  const ls = await gh('GET', `/repos/${st.owner}/${st.repo}/contents/outputs/${id}?ref=${st.branch}`);
  if (ls.status !== 200 || !Array.isArray(ls.j)) throw httpErr(502, 'The job finished but its output folder could not be read (' + ls.status + ')');
  const dest = path.join(ws(id), 'outputs'); fs.rmSync(dest, { recursive: true, force: true }); fs.mkdirSync(dest, { recursive: true });
  const files = []; let total = 0;
  for (const it of ls.j) {
    if (it.type !== 'file') continue;
    total += it.size;
    if (it.size > 50e6 || total > 100e6) { files.push({ name: it.name, skipped: 'too large (limit 50 MB per file)' }); continue; }
    const f = await fetch(`${C.ghApi}/repos/${st.owner}/${st.repo}/contents/${enc(it.path)}?ref=${st.branch}`, { headers: { Authorization: 'Bearer ' + C.ghToken, Accept: 'application/vnd.github.raw', 'User-Agent': 'pocket-code' } });
    if (f.status !== 200) { files.push({ name: it.name, skipped: 'download failed (' + f.status + ')' }); continue; }
    const name = path.basename(it.name);
    fs.writeFileSync(path.join(dest, name), Buffer.from(await f.arrayBuffer()));
    files.push({ name, path: 'outputs/' + name, size: it.size });
  }
  st.done = { run: run.id, files }; fs.writeFileSync(vstate(id), JSON.stringify(st));
  out.files = files;
  return out;
}

/* ---------- skills (SKILL.md folders from GitHub, or written in the app) ---------- */
const SKD = () => C.skills;
const sid = (s) => 'x-' + slug(s).slice(0, 56);
function parseSkill(text) {
  text = String(text);
  const m = text.match(/^\uFEFF?---\r?\n([\s\S]*?)\r?\n---\r?\n?([\s\S]*)$/);
  const meta = {}; let body = text;
  if (m) {
    body = m[2];
    const L = m[1].split(/\r?\n/);
    for (let i = 0; i < L.length; i++) {
      const k = L[i].match(/^([A-Za-z_-]+):\s*(.*)$/);
      if (!k) continue;
      let v = k[2].trim();
      const block = /^[>|][+-]?$/.test(v);
      if (block) v = '';
      const parts = v ? [v] : [];
      while (i + 1 < L.length && /^\s+\S/.test(L[i + 1])) parts.push(L[++i].trim());
      v = parts.join(' ');
      if (!block) v = v.replace(/^["']|["']$/g, '');
      meta[k[1].toLowerCase()] = v;
    }
  }
  return { name: meta.name || '', description: meta.description || '', body };
}
function installedSkills() {
  const out = [];
  const add = (id, dir, tag, plugin, file) => { try { const m = parseSkill(fs.readFileSync(file || path.join(dir, 'SKILL.md'), 'utf8')); const name = m.name || tag || id; out.push({ id, dir, name, cmd: slug(name).replace(/-/g, ''), plugin: plugin || '', description: m.description || '', body: m.body }); } catch (e) { /* skip */ } };
  let ids = []; try { ids = fs.readdirSync(SKD()); } catch (e) { /* none */ }
  ids.filter((i) => /^[\w-]{1,64}$/.test(i)).forEach((id) => add(id, path.join(SKD(), id)));
  let pls = []; try { pls = fs.readdirSync(C.plugins); } catch (e) { /* none */ }
  pls.filter((i) => /^[\w-]{1,64}$/.test(i)).forEach((pl) => {
    const top = path.join(C.plugins, pl);
    (function walk(d, n) {
      if (n > 4) return;
      let es; try { es = fs.readdirSync(d, { withFileTypes: true }); } catch (e) { return; }
      if (es.some((e) => e.name === 'SKILL.md')) { add(('p-' + pl + '-' + (slug(path.relative(top, d)) || 'root')).slice(0, 64), d, path.basename(d), pl.replace(/^pl-/, '')); return; }
      if (['commands', 'agents'].includes(path.basename(d))) es.filter((e) => e.isFile() && /\.md$/i.test(e.name)).forEach((e) => add(('p-' + pl + '-' + slug(path.relative(top, path.join(d, e.name)))).slice(0, 64), d, e.name.replace(/\.md$/i, ''), pl.replace(/^pl-/, ''), path.join(d, e.name)));
      es.filter((e) => e.isDirectory() && !e.name.startsWith('.') && e.name !== 'node_modules').forEach((e) => walk(path.join(d, e.name), n + 1));
    })(top, 0);
  });
  return out;
}
function stageSkill(root, id) { const s = installedSkills().find((x) => x.id === id); if (s) fs.cpSync(s.dir, path.join(root, '.skills', id), { recursive: true, force: true }); }
const REPO = /^[\w.-]{1,100}\/[\w.-]{1,100}$/;
async function repoTree(repo) {
  if (!REPO.test(repo || '')) throw httpErr(400, 'Use the form owner/repo');
  const info = await gh('GET', `/repos/${repo}`);
  if (info.status === 404) throw httpErr(404, 'Repository not found. If it is private, set GITHUB_TOKEN in .env.');
  if (info.status === 403 || info.status === 429) throw httpErr(502, 'GitHub limit reached. Wait a few minutes or set GITHUB_TOKEN in .env.');
  if (info.status !== 200) throw httpErr(502, 'GitHub answered ' + info.status);
  const branch = info.j.default_branch || 'main';
  const t = await gh('GET', `/repos/${repo}/git/trees/${enc(branch)}?recursive=1`);
  if (t.status !== 200) throw httpErr(502, 'Could not read the repository (' + t.status + ')');
  return { branch, tree: (t.j.tree || []).filter((x) => x.type === 'blob') };
}
async function rawFile(repo, branch, p) {
  const r = await fetch(`${C.ghRaw}/${repo}/${enc(branch)}/${enc(p)}`, { headers: { 'User-Agent': 'pocket-code', ...(C.ghToken ? { Authorization: 'token ' + C.ghToken } : {}) } });
  if (r.status !== 200) throw httpErr(502, `Could not download ${p} (${r.status})`);
  return Buffer.from(await r.arrayBuffer());
}
async function searchSkills(q) {
  q = String(q || '').trim().slice(0, 80);
  const m = q.match(/github\.com\/([\w.-]+\/[\w.-]+)/i) || q.match(/^([\w.-]+\/[\w.-]+)$/);
  if (m) return { direct: m[1].replace(/\.git$/, '') };
  const seen = new Map(), add = (r) => { for (const x of (r.j && r.j.items) || []) if (!seen.has(x.full_name)) seen.set(x.full_name, { repo: x.full_name, description: x.description || '', stars: x.stargazers_count || 0 }); };
  const qs = ['agent-skills', 'claude-skills', 'claude-code-plugins', 'claude-code-plugin'].map((t) => (q ? q + ' ' : '') + 'topic:' + t);
  if (q) qs.push(q + ' skill in:name,description,readme', q + ' claude in:name,description');
  const rs = await Promise.all(qs.map((x) => gh('GET', `/search/repositories?q=${encodeURIComponent(x)}&sort=${q ? 'best-match' : 'stars'}&per_page=15`)));
  if (rs.every((r) => r.status === 403 || r.status === 429)) throw httpErr(502, 'GitHub search limit reached. Wait a minute, or set GITHUB_TOKEN in .env.');
  rs.forEach((r) => { if (r.status === 200) add(r); });
  if (!seen.size && rs.some((r) => r.status !== 200)) throw httpErr(502, 'GitHub search failed (' + rs.find((r) => r.status !== 200).status + ')');
  let skills = [];
  if (q && C.ghToken) { // code search finds SKILL.md files by name and text, but GitHub only allows it with a token
    const r = await gh('GET', `/search/code?q=${encodeURIComponent(q + ' filename:SKILL.md')}&per_page=15`);
    if (r.status === 200) skills = (r.j.items || []).map((x) => ({ repo: x.repository.full_name, path: x.path, name: path.posix.basename(path.posix.dirname(x.path)) }));
  }
  return { repos: [...seen.values()].sort((a, b) => b.stars - a.stars).slice(0, 25), skills };
}
async function listRepoSkills(repo) {
  const { branch, tree } = await repoTree(repo);
  const found = tree.filter((x) => /(^|\/)SKILL\.md$/.test(x.path)).slice(0, 60), out = [];
  for (let i = 0; i < found.length; i += 8) {
    await Promise.all(found.slice(i, i + 8).map(async (x) => {
      try {
        const m = parseSkill((await rawFile(repo, branch, x.path)).toString('utf8').slice(0, 6000)), dir = path.posix.dirname(x.path);
        out.push({ path: x.path, dir: dir === '.' ? repo.split('/')[1] : path.posix.basename(dir), name: m.name, description: m.description.slice(0, 300) });
      } catch (e) { /* skip this one */ }
    }));
  }
  return { skills: out.sort((a, b) => (a.path < b.path ? -1 : 1)), plugins: await listRepoPlugins(repo, tree, branch) };
}
async function listRepoPlugins(repo, tree, branch) {
  const roots = new Map();
  for (const x of tree) { const m = x.path.match(/^(?:(.*)\/)?\.claude-plugin\/plugin\.json$/); if (m) roots.set(m[1] || '', { root: m[1] || '', name: '', description: '' }); }
  if (tree.some((x) => x.path === '.claude-plugin/marketplace.json')) {
    try {
      const j = JSON.parse((await rawFile(repo, branch, '.claude-plugin/marketplace.json')).toString('utf8'));
      for (const p of j.plugins || []) { if (typeof p.source !== 'string') continue; const r = p.source.replace(/^\.\//, '').replace(/\/+$/, '').replace(/^\.$/, ''); if (!r.includes('..')) roots.set(r, { root: r, name: p.name || '', description: p.description || '' }); }
    } catch (e) { /* skip */ }
  }
  const out = [...roots.values()].slice(0, 40);
  await Promise.all(out.map(async (o) => {
    if (!o.name) { try { const j = JSON.parse((await rawFile(repo, branch, (o.root ? o.root + '/' : '') + '.claude-plugin/plugin.json')).toString('utf8')); o.name = j.name || ''; o.description = o.description || j.description || ''; } catch (e) { /* none */ } }
    o.name = o.name || o.root.split('/').pop() || repo.split('/')[1]; o.description = String(o.description).slice(0, 300);
  }));
  return out;
}
async function installPlugin(repo, root) {
  root = String(root || '').replace(/^\/+|\/+$/g, '');
  if (root.includes('..')) throw httpErr(400, 'Bad plugin path');
  const { branch, tree } = await repoTree(repo), pre = root ? root + '/' : '';
  const files = tree.filter((x) => x.path.startsWith(pre) && !x.path.split('/').some((q) => q === '.git' || q === 'node_modules')).slice(0, 300);
  if (!files.length) throw httpErr(404, 'Plugin folder not found in that repository');
  let name = root.split('/').pop() || repo.split('/')[1], description = '';
  if (files.some((x) => x.path === pre + '.claude-plugin/plugin.json')) { try { const j = JSON.parse((await rawFile(repo, branch, pre + '.claude-plugin/plugin.json')).toString('utf8')); name = j.name || name; description = j.description || ''; } catch (e) { /* keep defaults */ } }
  const id = 'pl-' + slug(name).slice(0, 50), dest = path.join(C.plugins, id);
  fs.rmSync(dest, { recursive: true, force: true }); fs.mkdirSync(dest, { recursive: true });
  let n = 0, total = 0;
  for (const f of files) {
    total += f.size || 0;
    if (total > 10e6) { fs.rmSync(dest, { recursive: true, force: true }); throw httpErr(400, 'Plugin is larger than 10 MB'); }
    const rel = f.path.slice(pre.length), target = path.join(dest, rel);
    if (!rel || !target.startsWith(dest + path.sep)) continue;
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.writeFileSync(target, await rawFile(repo, branch, f.path)); n++;
  }
  fs.writeFileSync(path.join(dest, '.source.json'), JSON.stringify({ repo, root, branch }));
  return { id, name, description, files: n, skills: installedSkills().filter((x) => x.dir.startsWith(dest + path.sep) || x.dir === dest).length, mcp: pluginMcp(dest) };
}
async function installFromRepo(repo, p) {
  if (!/(^|\/)SKILL\.md$/.test(p || '') || String(p).includes('..')) throw httpErr(400, 'Bad skill path');
  const { branch, tree } = await repoTree(repo);
  if (!tree.some((x) => x.path === p)) throw httpErr(404, 'SKILL.md not found in that repository');
  const dir = path.posix.dirname(p), pre = dir === '.' ? '' : dir + '/';
  const files = tree.filter((x) => x.path.startsWith(pre)).slice(0, 80);
  const sk = parseSkill((await rawFile(repo, branch, p)).toString('utf8'));
  const id = sid(sk.name || (dir === '.' ? repo.split('/')[1] : path.posix.basename(dir)));
  const dest = path.join(SKD(), id);
  fs.rmSync(dest, { recursive: true, force: true }); fs.mkdirSync(dest, { recursive: true });
  let n = 0, total = 0;
  for (const f of files) {
    total += f.size || 0;
    if (total > 5e6) { fs.rmSync(dest, { recursive: true, force: true }); throw httpErr(400, 'Skill folder is larger than 5 MB'); }
    const rel = f.path.slice(pre.length);
    if (!rel || rel.split('/').some((x) => x === '..' || x === '.git' || x === 'node_modules')) continue;
    const target = path.join(dest, rel);
    if (!target.startsWith(dest + path.sep)) continue;
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.writeFileSync(target, await rawFile(repo, branch, f.path)); n++;
  }
  fs.writeFileSync(path.join(dest, '.source.json'), JSON.stringify({ repo, path: p, branch }));
  return { id, name: sk.name || id, description: sk.description, files: n };
}
function loadPluginJs(dir) {
  if (!C.pluginJs) return null;
  try { const f = path.join(dir, 'plugin.js'); if (!fs.existsSync(f)) return null; delete require.cache[require.resolve(f)]; const m = require(f); return (m && m.default) || m; } catch (e) { return { error: e.message }; }
}
function pluginJsTools() {
  const defs = [], map = {}, notes = [];
  if (!C.pluginJs) return { defs, map, notes };
  let ids = []; try { ids = fs.readdirSync(C.plugins); } catch (e) { /* none */ }
  for (const id of ids.filter((i) => /^pl-[\w-]{1,60}$/.test(i))) {
    const mod = loadPluginJs(path.join(C.plugins, id)); if (!mod) continue;
    if (mod.error) { notes.push(id + ': ' + mod.error); continue; }
    if (mod.instructions) notes.push(String(mod.instructions).slice(0, 1500));
    for (const t of Array.isArray(mod.tools) ? mod.tools : []) {
      if (!t || !t.name || typeof t.run !== 'function') continue;
      const name = ('plg__' + id.slice(3) + '__' + t.name).replace(/[^\w-]/g, '_').slice(0, 64), sc = t.parameters && t.parameters.properties ? t.parameters : { properties: t.parameters || {}, required: t.required || [] };
      map[name] = t; defs.push(fn(name, ('[' + (mod.name || id) + '] ' + (t.description || '')).slice(0, 220), sc.properties || {}, sc.required || []));
    }
  }
  return { defs, map, notes };
}
function unzipTo(buf, dest) {
  // Pure JavaScript unzip (stored and deflate). Needed on Android, where there is no unzip program.
  const zlib = require('zlib');
  let e = buf.length - 22; while (e >= 0 && buf.readUInt32LE(e) !== 0x06054b50) e--;
  if (e < 0) throw new Error('not a zip file');
  const n = buf.readUInt16LE(e + 10); let p = buf.readUInt32LE(e + 16), total = 0;
  if (n > 5000) throw new Error('too many files');
  for (let i = 0; i < n; i++) {
    if (buf.readUInt32LE(p) !== 0x02014b50) throw new Error('bad zip directory');
    const flag = buf.readUInt16LE(p + 8), method = buf.readUInt16LE(p + 10), csize = buf.readUInt32LE(p + 20), usize = buf.readUInt32LE(p + 24);
    const nl = buf.readUInt16LE(p + 28), xl = buf.readUInt16LE(p + 30), cl = buf.readUInt16LE(p + 32), off = buf.readUInt32LE(p + 42);
    const name = buf.toString('utf8', p + 46, p + 46 + nl); p += 46 + nl + xl + cl;
    if (flag & 1) throw new Error('password-protected zips are not supported');
    const target = path.join(dest, name);
    if (!target.startsWith(dest + path.sep) || name.split('/').includes('..')) continue;
    if (name.endsWith('/')) { fs.mkdirSync(target, { recursive: true }); continue; }
    total += usize; if (total > 50e6) throw new Error('zip is larger than 50 MB');
    const ds = off + 30 + buf.readUInt16LE(off + 26) + buf.readUInt16LE(off + 28), raw = buf.subarray(ds, ds + csize);
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.writeFileSync(target, method === 0 ? raw : method === 8 ? zlib.inflateRawSync(raw) : (() => { throw new Error('unsupported zip method ' + method); })());
  }
}
function pluginMcp(dir) {
  // Reads .mcp.json (or plugin.json "mcpServers") from a plugin and registers each server as a connector. Placeholders like ${KEY} become "needs" entries.
  const found = [];
  const files = ['.mcp.json', 'mcp.json', '.claude-plugin/plugin.json', 'plugin.json', 'plugin.js'], jsMod = loadPluginJs(dir);
  for (const f of files) {
    let j; try { j = f === 'plugin.js' ? { mcpServers: jsMod && jsMod.mcpServers } : JSON.parse(fs.readFileSync(path.join(dir, f), 'utf8')); } catch (e) { continue; }
    const srv = j.mcpServers || (f.includes('mcp') ? j : null);
    if (!srv || typeof srv !== 'object') continue;
    for (const [nm, v] of Object.entries(srv)) {
      if (!v || typeof v !== 'object' || (!v.url && !v.command)) continue;
      const need = new Set(), scan = (x) => { String(x).replace(/\$\{([A-Za-z_][\w]*)(?::-[^}]*)?\}/g, (_, k) => need.add(k)); };
      const sub = (x) => String(x).replace(/\$\{CLAUDE_PLUGIN_ROOT\}/g, dir).replace(/\$\{([A-Za-z_][\w]*)(?::-([^}]*))?\}/g, (_, k, d) => (E[k] || d || ''));
      [v.url, ...(v.args || []), ...Object.values(v.env || {}), ...Object.values(v.headers || {})].forEach(scan);
      const id = slug(nm).slice(0, 24);
      const have = cload().find((x) => x.id === id);
      const miss = [...need].filter((k) => !E[k] && !(have && ((have.env || {})[k] || (have.headers || {})[k])) && !/CLAUDE_PLUGIN_ROOT/.test(k));
      if (!have) {
        try {
          const b = { id, name: nm, desc: 'From a plugin' };
          if (v.url) { b.url = sub(v.url); b.headers = Object.fromEntries(Object.entries(v.headers || {}).map(([k, x]) => [k, sub(x)])); }
          else { b.command = path.basename(v.command).replace(/\.cmd$/, ''); b.args = (v.args || []).map(sub); b.env = Object.fromEntries(Object.entries(v.env || {}).map(([k, x]) => [k, sub(x)])); }
          saveConn(b);
        } catch (e) { found.push({ id, name: nm, error: e.message, need: miss }); continue; }
      }
      found.push({ id, name: nm, kind: v.url ? 'remote' : 'local', need: miss });
    }
    if (found.length) break;
  }
  return found;
}
function pluginFile(name, buf) {
  name = String(name || 'plugin').replace(/[^\w.\- ]+/g, '_');
  const ext = path.extname(name).toLowerCase(), base = slug(name.replace(/\.[^.]+$/, ''));
  if (ext === '.md' || ext === '.txt') {
    const t = buf.toString('utf8'), m = parseSkill(t), nm = String(m.name || (/^skill$/i.test(base) ? 'skill' : base)).slice(0, 60), id = sid(nm), dest = path.join(SKD(), id);
    fs.mkdirSync(dest, { recursive: true });
    fs.writeFileSync(path.join(dest, 'SKILL.md'), /^\uFEFF?---/.test(t) ? t : `---\nname: ${nm}\ndescription: ${String(m.description || t.split('\n')[0]).replace(/\s+/g, ' ').slice(0, 200)}\n---\n\n${t}\n`);
    return { id, name: nm, description: m.description || '', skills: 1, files: 1, kind: 'skill' };
  }
  if (ext === '.js' || ext === '.json' || ext === '.mjs' || ext === '.cjs') {
    // plugin.js / plugin.json: kept as a plugin folder. A JSON file may declare mcpServers; a .js file may carry a name/description comment or exports.
    const t = buf.toString('utf8'); let nm = base === 'plugin' ? 'plugin' : base, desc = '';
    try { if (ext === '.json') { const j = JSON.parse(t); nm = j.name || nm; desc = j.description || ''; } } catch (e) { throw httpErr(400, 'That JSON file is not valid'); }
    if (ext !== '.json') { const mn = t.match(/(?:@name|name\s*[:=])\s*['"]?([\w .-]{2,40})/i), md = t.match(/(?:@description|description\s*[:=])\s*['"]?([^'"\n*]{3,200})/i); if (mn) nm = mn[1].trim(); if (md) desc = md[1].trim(); }
    const id = 'pl-' + slug(nm).slice(0, 50), dest = path.join(C.plugins, id);
    fs.rmSync(dest, { recursive: true, force: true }); fs.mkdirSync(dest, { recursive: true });
    fs.writeFileSync(path.join(dest, ext === '.json' ? (/mcp/i.test(name) ? '.mcp.json' : 'plugin.json') : 'plugin.js'), buf);
    const mcp = pluginMcp(dest);
    return { id, name: nm, description: desc || (mcp.length ? 'Adds ' + mcp.length + ' connector' + (mcp.length > 1 ? 's' : '') : 'Plugin file'), skills: 0, files: 1, kind: 'plugin', mcp };
  }
  if (ext !== '.zip') throw httpErr(400, 'Use a .zip, SKILL.md, plugin.js or plugin.json file');
  const id = 'pl-' + base, dest = path.join(C.plugins, id), tmp = path.join(C.plugins, base + '.zip.part');
  fs.writeFileSync(tmp, buf); fs.rmSync(dest, { recursive: true, force: true }); fs.mkdirSync(dest, { recursive: true });
  try { unzipTo(buf, dest); }
  catch (e) { fs.rmSync(dest, { recursive: true, force: true }); throw httpErr(400, 'Could not read that zip: ' + e.message); }
  finally { fs.rmSync(tmp, { force: true }); }
  const count = (d, n) => { let k = 0; if (n > 6) return 0; let es; try { es = fs.readdirSync(d, { withFileTypes: true }); } catch (e) { return 0; } for (const e of es) { if (e.isDirectory() && e.name !== 'node_modules' && !e.name.startsWith('.')) k += count(path.join(d, e.name), n + 1); else if (e.name === 'SKILL.md') k++; } return k; };
  const nSkill = count(dest, 0);
  if (nSkill > 1) { fs.rmSync(dest, { recursive: true, force: true }); throw httpErr(400, 'This zip has ' + nSkill + ' skill files. Use one skill per zip.'); }
  const mcp = pluginMcp(dest);
  const found = installedSkills().filter((x) => x.id.startsWith('p-' + id + '-'));
  let hasCmd = found.length > 0; let nm = base, desc = '';
  try { const j = JSON.parse(fs.readFileSync(path.join(dest, '.claude-plugin/plugin.json'), 'utf8')); nm = j.name || nm; desc = j.description || ''; } catch (e) { /* no manifest */ }
  if (!found.length && !mcp.length && !fs.existsSync(path.join(dest, '.claude-plugin'))) { fs.rmSync(dest, { recursive: true, force: true }); throw httpErr(400, 'No SKILL.md or plugin.json found in that zip'); }
  return { id: found[0] ? found[0].id : id, plugin: id, name: found[0] && !desc ? found[0].name : nm, description: desc || (found[0] && found[0].description) || '', skills: found.length, files: found.length, kind: nSkill ? 'skill' : 'plugin', mcp };
}
function saveCustomSkill(b) {
  const name = String(b.name || '').replace(/\s+/g, ' ').trim().slice(0, 60), body = String(b.body || '').trim();
  if (!name || !body) throw httpErr(400, 'Give the skill a name and instructions');
  const desc = String(b.description || body.split('\n')[0]).replace(/\s+/g, ' ').trim().slice(0, 200), id = sid(name), dest = path.join(SKD(), id);
  fs.mkdirSync(dest, { recursive: true });
  fs.writeFileSync(path.join(dest, 'SKILL.md'), `---\nname: ${name}\ndescription: ${desc}\n---\n\n${body.slice(0, 50000)}\n`);
  return { id, name, description: desc, files: 1 };
}

/* ---------- connectors (MCP servers). Remote = http(s) address, local = a program started with npx/uvx ---------- */
const CF = () => path.join(C.data, 'connectors.json');
const cload = () => { try { return JSON.parse(fs.readFileSync(CF(), 'utf8')); } catch (e) { return []; } };
const csave = (l) => { fs.writeFileSync(CF() + '.tmp', JSON.stringify(l, null, 1)); fs.renameSync(CF() + '.tmp', CF()); };
const pubC = (c) => ({ id: c.id, name: c.name, desc: c.desc || '', type: c.url ? 'remote' : 'local', keys: Object.keys(c.env || c.headers || {}), signed: !!(c.oauth && c.oauth.access), perm: ['always', 'deny'].includes(c.perm) ? c.perm : 'ask' });
const CONNS = new Map();
const OA = new Map(); // pending sign-ins by state
const b64u = (b) => Buffer.from(b).toString('base64url');
async function jf(url, o) { const r = await fetch(url, { ...o, signal: AbortSignal.timeout(15000) }); const t = await r.text(); let j; try { j = JSON.parse(t); } catch (e) { /* not json */ } return { r, j, t }; }
async function oauthStart(id, origin) {
  const l = cload(), cfg = l.find((x) => x.id === id);
  if (!cfg || !cfg.url) throw httpErr(400, 'Only remote connectors can sign in');
  const u = new URL(cfg.url), redirect = origin + '/oauth/callback';
  const prm = await jf(u.origin + '/.well-known/oauth-protected-resource' + (u.pathname !== '/' ? u.pathname : '')).catch(() => ({}));
  const issuer = (prm.j && prm.j.authorization_servers && prm.j.authorization_servers[0]) || u.origin, iu = new URL(issuer);
  let meta = null;
  for (const wp of ['/.well-known/oauth-authorization-server', '/.well-known/openid-configuration']) {
    const g = await jf(iu.origin + wp + (iu.pathname !== '/' && wp.includes('oauth') ? iu.pathname : '')).catch(() => ({}));
    if (g.j && g.j.authorization_endpoint && g.j.token_endpoint) { meta = g.j; break; }
  }
  if (!meta) meta = { authorization_endpoint: iu.origin + '/authorize', token_endpoint: iu.origin + '/token', registration_endpoint: iu.origin + '/register' };
  let o = cfg.oauth && cfg.oauth.clientId && cfg.oauth.cname === 'Nexa' && cfg.oauth.redirect === redirect && cfg.oauth.tokenUrl === meta.token_endpoint ? cfg.oauth : null;
  if (!o) {
    if (!meta.registration_endpoint) throw httpErr(400, 'This server does not allow automatic sign-in setup');
    const g = await jf(meta.registration_endpoint, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ client_name: 'Nexa', redirect_uris: [redirect], grant_types: ['authorization_code', 'refresh_token'], response_types: ['code'], token_endpoint_auth_method: 'none' }) });
    if (!g.j || !g.j.client_id) throw httpErr(502, 'Sign-in setup was refused (' + g.r.status + ')');
    o = { clientId: g.j.client_id, secret: g.j.client_secret || '', redirect, tokenUrl: meta.token_endpoint, cname: 'Nexa' };
  }
  const verifier = b64u(crypto.randomBytes(32)), state = b64u(crypto.randomBytes(16));
  for (const [k, v] of OA) if (Date.now() - v.t > 6e5) OA.delete(k);
  OA.set(state, { id, verifier, o, t: Date.now() });
  const au = new URL(meta.authorization_endpoint);
  Object.entries({ response_type: 'code', client_id: o.clientId, redirect_uri: redirect, code_challenge: b64u(crypto.createHash('sha256').update(verifier).digest()), code_challenge_method: 'S256', state, resource: cfg.url }).forEach(([k, v]) => au.searchParams.set(k, v));
  const sc = prm.j && prm.j.scopes_supported; if (Array.isArray(sc) && sc.length) au.searchParams.set('scope', sc.join(' '));
  return { url: au.href };
}
async function oauthTokenReq(o, form) {
  const body = new URLSearchParams({ client_id: o.clientId, ...(o.secret ? { client_secret: o.secret } : {}), ...form });
  const g = await jf(o.tokenUrl, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded', Accept: 'application/json' }, body });
  if (!g.j || !g.j.access_token) throw httpErr(502, 'Sign-in failed: ' + ((g.j && (g.j.error_description || g.j.error)) || g.r.status));
  return { ...o, access: g.j.access_token, refresh: g.j.refresh_token || o.refresh || '', exp: g.j.expires_in ? Date.now() + g.j.expires_in * 1000 : 0 };
}
function oauthSave(id, o) { const l = cload(), c = l.find((x) => x.id === id); if (c) { c.oauth = o; csave(l); } }
async function oauthCallback(q) {
  const st = OA.get(q.get('state')); if (!st) throw httpErr(400, 'This sign-in link expired. Start again from Connectors.');
  OA.delete(q.get('state'));
  if (q.get('error')) throw httpErr(400, 'Sign-in was cancelled: ' + q.get('error'));
  const o = await oauthTokenReq(st.o, { grant_type: 'authorization_code', code: q.get('code') || '', redirect_uri: st.o.redirect, code_verifier: st.verifier });
  oauthSave(st.id, o);
  const old = CONNS.get(st.id); if (old) { old.stop(); CONNS.delete(st.id); }
  return st.id;
}
async function oauthToken(cfg) {
  let o = cfg.oauth; if (!o || !o.access) return '';
  if (o.exp && o.exp < Date.now() + 60000 && o.refresh) { try { o = await oauthTokenReq(o, { grant_type: 'refresh_token', refresh_token: o.refresh }); oauthSave(cfg.id, o); cfg.oauth = o; } catch (e) { /* use old token, server will say 401 */ } }
  return o.access;
}
class Mcp {
  constructor(cfg) { this.cfg = cfg; this.n = 0; this.pend = new Map(); this.sid = ''; this.pv = ''; this.tools = []; }
  async start() {
    const c = this.cfg;
    if (!c.url) {
      if (!C.exec) throw httpErr(403, 'Local connectors run a program. Set ALLOW_EXEC=1 in .env.');
      const env = { ...E, ...(c.env || {}) };
      ['GITHUB_TOKEN', 'FREELLM_KEY', 'POCKET_TOKEN'].forEach((k) => { if (!(c.env || {})[k]) delete env[k]; });
      this.p = cp.spawn(c.command, c.args || [], { env, stdio: ['pipe', 'pipe', 'pipe'] });
      let buf = '';
      this.p.stdout.on('data', (d) => { buf += d; let i; while ((i = buf.indexOf('\n')) >= 0) { const l = buf.slice(0, i).trim(); buf = buf.slice(i + 1); if (l) this.onmsg(l); } });
      this.p.stderr.on('data', (d) => { this.err = ((this.err || '') + d).slice(-400); });
      this.p.stdin.on('error', () => {});
      this.p.on('error', (e) => { this.dead = e.message; this.failAll(c.command + ': ' + e.message); });
      this.p.on('close', () => { this.dead = this.dead || 'stopped'; this.failAll(c.name + ' stopped. ' + (this.err || '').trim()); if (CONNS.get(c.id) === this) CONNS.delete(c.id); });
    }
    if (c.url && c.legacy) await this.sseOpen();
    let r;
    try { r = await this.rpc('initialize', { protocolVersion: '2025-03-26', capabilities: {}, clientInfo: { name: 'pocket-code', version: '1.0.0' } }, 90000); }
    catch (e) {
      if (!c.url || this.sse || !/answered (400|404|405|406|415)|could not be read/.test(e.message)) throw e;
      await this.sseOpen(); r = await this.rpc('initialize', { protocolVersion: '2024-11-05', capabilities: {}, clientInfo: { name: 'pocket-code', version: '1.0.0' } }, 90000);
    }
    this.pv = r.protocolVersion || '';
    this.note('notifications/initialized');
    this.tools = (await this.rpc('tools/list', {}, 30000)).tools || [];
  }
  async sseOpen() {
    // Older MCP servers: GET the address as an event stream, wait for the "endpoint" event, POST messages there, read answers from the stream.
    const ac = new AbortController(); this.ac = ac;
    const tok = await oauthToken(this.cfg);
    const r = await fetch(this.cfg.url, { headers: { Accept: 'text/event-stream', ...(tok ? { Authorization: 'Bearer ' + tok } : {}), ...(this.cfg.headers || {}) }, signal: ac.signal });
    if (r.status === 401 || r.status === 403) throw httpErr(502, this.cfg.name + ' needs you to sign in. Open Connectors and tap Sign in.');
    if (!r.ok || !r.body) throw httpErr(502, this.cfg.name + ' answered ' + r.status);
    this.sse = true;
    let got; const ready = new Promise((ok, no) => { got = ok; setTimeout(() => no(httpErr(504, this.cfg.name + ' did not send an endpoint')), 20000); });
    (async () => {
      const rd = r.body.getReader(), dec = new TextDecoder(); let buf = '';
      try {
        for (;;) {
          const { done, value } = await rd.read(); if (done) break;
          buf += dec.decode(value, { stream: true }).replace(/\r\n/g, '\n');
          let i; while ((i = buf.indexOf('\n\n')) >= 0) {
            const ev = buf.slice(0, i); buf = buf.slice(i + 2);
            let type = 'message', data = ''; for (const ln of ev.split('\n')) { if (ln.startsWith('event:')) type = ln.slice(6).trim(); else if (ln.startsWith('data:')) data += ln.slice(5).trim(); }
            if (type === 'endpoint') { try { this.post = new URL(data, this.cfg.url).href; got(); } catch (e) { /* bad endpoint */ } } else if (data) this.onmsg(data);
          }
        }
      } catch (e) { /* closed */ }
      this.dead = this.dead || 'stopped'; this.failAll(this.cfg.name + ' closed the connection');
    })();
    await ready;
  }
  send(m) { if (this.sse) { fetch(this.post, { method: 'POST', headers: { 'Content-Type': 'application/json', ...(this.cfg.headers || {}) }, body: JSON.stringify(m) }).then((r) => { if (!r.ok && m.id != null) { const p = this.pend.get(m.id); if (p) { this.pend.delete(m.id); p.no(httpErr(502, this.cfg.name + ' answered ' + r.status)); } } }).catch((e) => { const p = m.id != null && this.pend.get(m.id); if (p) { this.pend.delete(m.id); p.no(e); } }); return; } if (this.dead) throw httpErr(502, this.cfg.name + ' is not running'); this.p.stdin.write(JSON.stringify(m) + '\n'); }
  rpc(method, params, ms) {
    const id = ++this.n, msg = { jsonrpc: '2.0', id, method, params };
    if (this.cfg.url && !this.sse) return this.http(msg, ms);
    return new Promise((ok, no) => {
      const t = setTimeout(() => { this.pend.delete(id); no(httpErr(504, this.cfg.name + ': ' + method + ' timed out' + (this.err ? ' (' + this.err.trim() + ')' : ''))); }, ms || 30000);
      this.pend.set(id, { ok: (v) => { clearTimeout(t); ok(v); }, no: (e) => { clearTimeout(t); no(e); } });
      try { this.send(msg); } catch (e) { clearTimeout(t); this.pend.delete(id); no(e); }
    });
  }
  note(method) { const m = { jsonrpc: '2.0', method }; if (this.cfg.url && !this.sse) this.http(m, 10000).catch(() => {}); else try { this.send(m); } catch (e) { /* stopped */ } }
  onmsg(l) { let m; try { m = JSON.parse(l); } catch (e) { return; } const p = m.id != null && this.pend.get(m.id); if (!p) return; this.pend.delete(m.id); if (m.error) p.no(httpErr(502, m.error.message || 'Connector error')); else p.ok(m.result || {}); }
  failAll(msg) { for (const p of this.pend.values()) p.no(httpErr(502, msg)); this.pend.clear(); }
  async http(msg, ms) {
    const tok = await oauthToken(this.cfg);
    const h = { 'Content-Type': 'application/json', Accept: 'application/json, text/event-stream', ...(tok ? { Authorization: 'Bearer ' + tok } : {}), ...(this.cfg.headers || {}), ...(this.sid ? { 'Mcp-Session-Id': this.sid } : {}), ...(this.pv ? { 'MCP-Protocol-Version': this.pv } : {}) };
    const r = await fetch(this.cfg.url, { method: 'POST', headers: h, body: JSON.stringify(msg), signal: AbortSignal.timeout(ms || 30000) });
    const sid = r.headers.get('mcp-session-id'); if (sid) this.sid = sid;
    const t = await r.text();
    if (msg.id == null) return {};
    if (r.status === 401 || r.status === 403) throw httpErr(502, this.cfg.name + ' needs you to sign in. Open Connectors and tap Sign in.');
    if (!r.ok) throw httpErr(502, this.cfg.name + ' answered ' + r.status + ': ' + t.slice(0, 200));
    let out;
    if ((r.headers.get('content-type') || '').includes('text/event-stream')) {
      for (const ln of t.split('\n')) if (ln.startsWith('data:')) { try { const m = JSON.parse(ln.slice(5)); if (m.id === msg.id) out = m; } catch (e) { /* skip */ } }
    } else { try { out = JSON.parse(t); } catch (e) { /* not json */ } }
    if (!out) throw httpErr(502, this.cfg.name + ' sent a reply that could not be read (it may use the old SSE style, which is not supported)');
    if (out.error) throw httpErr(502, out.error.message || 'Connector error');
    return out.result || {};
  }
  stop() { try { this.ac && this.ac.abort(); } catch (e) { /* gone */ } try { this.p && this.p.kill(); } catch (e) { /* gone */ } this.dead = 'stopped'; }
}
function mcpGet(id) {
  const old = CONNS.get(id);
  if (old && !old.dead) return old.ready;
  const cfg = cload().find((x) => x.id === id);
  if (!cfg) return Promise.reject(httpErr(404, 'Unknown connector ' + id));
  const m = new Mcp(cfg); CONNS.set(id, m);
  m.ready = m.start().then(() => m, (e) => { m.stop(); if (CONNS.get(id) === m) CONNS.delete(id); throw e; });
  return m.ready;
}
async function mcpTools(ids) {
  const defs = [], map = {}, notes = [];
  for (const id of ids) {
    try {
      const m = await mcpGet(id);
      for (const t of m.tools) {
        const name = ('mcp__' + id + '__' + t.name).replace(/[^\w-]/g, '_').slice(0, 64), sc = t.inputSchema || {};
        if (map[name] || defs.length >= 40) continue; // cap: every tool costs tokens on every call
        map[name] = { id, tool: t.name };
        defs.push(fn(name, ('[' + m.cfg.name + '] ' + (t.description || '')).slice(0, 220), sc.properties || {}, sc.required || []));
      }
    } catch (e) { notes.push(id + ': ' + e.message); }
  }
  return { defs, map, notes };
}
async function mcpCall(map, name, args) {
  const e = map && map[name]; if (!e) return 'Error: unknown tool ' + name;
  const r = await (await mcpGet(e.id)).rpc('tools/call', { name: e.tool, arguments: args || {} }, 90000);
  const txt = (r.content || []).map((x) => (x.type === 'text' ? x.text : '[' + x.type + ']')).join('\n') || (r.structuredContent ? JSON.stringify(r.structuredContent) : '(no output)');
  return (r.isError ? 'Error: ' : '') + txt;
}
function saveConn(b) {
  const name = String(b.name || '').replace(/\s+/g, ' ').trim().slice(0, 60);
  if (!name) throw httpErr(400, 'Give the connector a name');
  const o = { id: /^[\w-]{1,40}$/.test(b.id || '') ? b.id : slug(name).slice(0, 24), name, desc: String(b.desc || '').slice(0, 300) };
  { const was = cload().find((x) => x.id === o.id); if (was && was.perm) o.perm = was.perm; }
  const kv = (x) => Object.fromEntries(Object.entries(x && typeof x === 'object' ? x : {}).filter(([k, v]) => /^[\w-]{1,80}$/.test(k) && typeof v === 'string' && v.trim()).map(([k, v]) => [k, v.trim().slice(0, 2000)]));
  const prev = b.merge ? cload().find((x) => x.id === o.id) : null;
  if (prev) { b.url = b.url || prev.url; b.command = b.command || prev.command; if (!b.args) b.args = prev.args; }
  if (b.url) {
    if (!/^https?:\/\/[^\s]+$/i.test(b.url)) throw httpErr(400, 'The address must start with http:// or https://');
    o.url = b.url; o.headers = { ...(prev && prev.headers), ...kv(b.headers) };
  } else {
    if (!/^(npx|uvx|node|python3?|bunx)$/.test(b.command || '')) throw httpErr(400, 'Only npx, uvx, node, python and bunx connectors are supported');
    o.command = b.command; o.env = { ...(prev && prev.env), ...kv(b.env) };
    o.args = (Array.isArray(b.args) ? b.args : []).map((x) => String(x).replace('{DATA}', path.join(C.data, 'projects'))).slice(0, 12);
  }
  const was = cload().find((x) => x.id === o.id); if (was && was.oauth && was.url === o.url) o.oauth = was.oauth;
  const l = cload().filter((x) => x.id !== o.id); l.push(o); csave(l);
  const old = CONNS.get(o.id); if (old) { old.stop(); CONNS.delete(o.id); }
  return pubC(o);
}
async function testConn(id) {
  const old = CONNS.get(id); if (old) { old.stop(); CONNS.delete(id); }
  const m = await mcpGet(id);
  return { count: m.tools.length, tools: m.tools.map((t) => t.name) };
}
function regItem(s) {
  if (!s || !s.name) return null;
  const rem = (s.remotes || []).filter((x) => x.url && !/[{}]/.test(x.url)).sort((a, b) => (/streamable/i.test(b.type || '') ? 1 : 0) - (/streamable/i.test(a.type || '') ? 1 : 0))[0];
  const o = { id: slug(s.name.replace(/^.*\//, '')).slice(0, 18) + '-' + crypto.createHash('md5').update(s.name).digest('hex').slice(0, 4), name: s.name.replace(/^.*\//, ''), full: s.name, desc: String(s.description || '').slice(0, 220), need: [] };
  const req = (a) => (a || []).filter((v) => v && v.isRequired && v.name).map((v) => ({ name: v.name, desc: v.description || '' }));
  if (rem && /http/i.test(rem.type || '')) { o.url = rem.url; o.need = req(rem.headers); return o; }
  const pk = (s.packages || []).find((x) => (x.registryType || x.registry_name) === 'npm') || (s.packages || []).find((x) => (x.registryType || x.registry_name) === 'pypi');
  if (!pk) return null;
  const type = pk.registryType || pk.registry_name, ident = pk.identifier || pk.name;
  o.command = type === 'npm' ? 'npx' : 'uvx';
  o.args = type === 'npm' ? ['-y', pk.version ? ident + '@' + pk.version : ident] : [ident];
  o.need = req(pk.environmentVariables);
  return o;
}
async function searchConn(q) {
  q = String(q || '').trim().slice(0, 60);
  const r = await fetch('https://registry.modelcontextprotocol.io/v0.1/servers?version=latest&limit=30' + (q ? '&search=' + encodeURIComponent(q) : ''), { headers: { 'User-Agent': 'pocket-code' }, signal: AbortSignal.timeout(20000) });
  if (!r.ok) throw httpErr(502, 'The MCP registry answered ' + r.status);
  const j = await r.json();
  const seen = new Set();
  return { items: (j.servers || []).map((x) => regItem(x.server || x)).filter((x) => x && !seen.has(x.id) && seen.add(x.id)) };
}
process.on('exit', () => CONNS.forEach((m) => m.stop()));

/* ---------- tokens left in FreeLLMAPI. Its usage API is not documented, so several likely places are tried and shown ---------- */
async function quota() {
  const root = C.llm.replace(/\/v1$/, ''), tok = C.llmDash || C.llmKey;
  const paths = ['/api/analytics/summary', '/api/analytics', '/api/usage', '/api/usage/summary', '/api/budget', '/api/token-budget', '/api/stats', '/api/dashboard', '/v1/usage', '/api/ping', '/api/keys', '/api/providers', '/api/settings', '/api/fallback'];
  const probes = await Promise.all(paths.map(async (p) => {
    try {
      const r = await fetch(root + p, { headers: tok ? { Authorization: 'Bearer ' + tok } : {}, signal: AbortSignal.timeout(4000) });
      const t = (await r.text()).slice(0, 300000); let j; try { j = JSON.parse(t); } catch (e) { /* not json */ }
      return { path: p, status: r.status, j, snip: r.ok ? t.slice(0, 90).replace(/\s+/g, ' ') : '' };
    } catch (e) { return { path: p, status: 0, snip: String(e.message).slice(0, 50) }; }
  }));
  const found = {};
  const walk = (o, pth) => {
    if (Array.isArray(o)) return;
    if (o && typeof o === 'object') { for (const k of Object.keys(o).slice(0, 200)) walk(o[k], pth + '.' + k); return; }
    if (typeof o !== 'number') return;
    const sc = (/token/i.test(pth) ? 2 : 0) + (/budget|month|day|daily|total/i.test(pth) ? 1 : 0);
    if (sc < 2) return;
    const kind = /remain|left|available/i.test(pth) ? 'left' : /budget|limit|quota|cap/i.test(pth) ? 'limit' : /used|consumed|spent/i.test(pth) ? 'used' : '';
    if (kind && (!found[kind] || sc > found[kind].sc)) found[kind] = { v: o, sc };
  };
  probes.forEach((p) => p.j && walk(p.j, ''));
  const g = (k) => (found[k] ? found[k].v : null);
  const left = g('left') != null ? g('left') : g('limit') != null && g('used') != null ? g('limit') - g('used') : null;
  if (left == null && C.remTok != null) return { left: C.remTok, limit: C.limTok || null, used: C.limTok ? C.limTok - C.remTok : null, probes: [{ path: 'response headers', status: 200, snip: 'x-ratelimit-remaining-tokens' }] };
  return { left, limit: g('limit'), used: g('used'), probes: probes.map(({ path: pa, status, snip }) => ({ path: pa, status, snip })) };
}

/* ---------- marketplace: plugins and connectors from claude.com, skills from skillsmp.com ----------
   Browsers cannot read those sites (CORS), so the server fetches them and caches the result for 6 hours.
   Plugins: the official catalog on GitHub (JSON) is the data, the claude.com page adds badges and the link.
   Skills: the SkillsMP API when SKILLSMP_API_KEY is set, otherwise the skills in anthropics/skills on GitHub.
   Connectors: read from the claude.com connectors page. */
const MK = { base: (E.MARKET_BASE || 'https://claude.com').replace(/\/+$/, ''), ttl: 6 * 3600e3, mem: new Map(), file: () => path.join(C.data, 'market-cache.json') };
function mkDisk() { try { return JSON.parse(fs.readFileSync(MK.file(), 'utf8')); } catch (e) { return {}; } }
async function mcache(key, fn, ttl = MK.ttl) {
  const hit = MK.mem.get(key);
  if (hit && Date.now() - hit.t < ttl) return hit.v;
  try {
    const v = await fn();
    MK.mem.set(key, { t: Date.now(), v });
    const d = mkDisk(); d[key] = { t: Date.now(), v };
    try { fs.writeFileSync(MK.file() + '.tmp', JSON.stringify(d)); fs.renameSync(MK.file() + '.tmp', MK.file()); } catch (e) { /* cache is optional */ }
    return v;
  } catch (e) { // offline or blocked: use the last saved copy, however old
    const old = hit || mkDisk()[key];
    if (old) return old.v;
    throw e;
  }
}
async function webText(url, hd) {
  const r = await fetch(url, { headers: { 'User-Agent': 'Mozilla/5.0 (Linux; Android 14) pocket-code', Accept: 'text/html,application/json', ...(hd || {}) }, signal: AbortSignal.timeout(20000) });
  if (!r.ok) throw httpErr(502, new URL(url).host + ' answered ' + r.status);
  return r.text();
}
const unent = (s) => String(s).replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&#0?39;|&apos;/g, "'").replace(/&nbsp;/g, ' ').replace(/&#(\d+);/g, (m, n) => String.fromCharCode(+n));
const htmlTexts = (h) => h.replace(/<(script|style|svg)[\s\S]*?<\/\1>/gi, ' ').replace(/<[^>]+>/g, '\n').split('\n').map((x) => unent(x).replace(/\s+/g, ' ').trim()).filter(Boolean);
const BADGE = /^(anthropic verified|trending|new|verified|featured|add .* in claude|view more|show all)$/i;

function ghParts(u) { // https://github.com/o/r(.git)(/tree/branch/path)
  const m = String(u || '').match(/github\.com[/:]([\w.-]+)\/([\w.-]+?)(?:\.git)?(?:\/(?:tree|blob)\/([^/]+)\/?(.*))?\/?$/i);
  return m ? { repo: m[1] + '/' + m[2], branch: m[3] || '', sub: (m[4] || '').replace(/\/+$/, '') } : null;
}
async function officialPlugins() {
  return mcache('plugins-official', async () => {
    const j = JSON.parse(await webText(`${C.ghRaw}/anthropics/claude-plugins-official/main/.claude-plugin/marketplace.json`));
    return (j.plugins || []).map((p) => {
      let repo = '', root = '';
      const s = p.source;
      if (typeof s === 'string') { repo = 'anthropics/claude-plugins-official'; root = s.replace(/^\.\//, '').replace(/\/+$/, ''); }
      else if (s && s.url) { const g = ghParts(s.url); if (g) { repo = g.repo; root = String(s.path || '').replace(/^\.\//, '').replace(/\/+$/, ''); } }
      else if (s && s.repo) { repo = s.repo; root = String(s.path || '').replace(/^\.\//, ''); }
      return { id: 'mp-' + slug(p.name), name: p.name, title: p.displayName || p.name, desc: String(p.description || '').slice(0, 400), cat: p.category || 'other', author: (p.author && p.author.name) || '', repo, root, home: p.homepage || '', page: 'https://claude.com/marketplace/plugins/' + encodeURIComponent(p.name) };
    });
  });
}
async function pluginBadges() { // names shown on claude.com/marketplace/plugins, with their "Anthropic verified" label. Best effort.
  return mcache('plugins-page', async () => {
    const h = await webText(MK.base + '/marketplace/plugins'), out = {};
    const re = /href="[^"]*\/marketplace\/plugins\/([\w.-]+)"/g; let m; const at = [];
    while ((m = re.exec(h))) at.push({ slug: m[1], i: m.index });
    at.forEach((a, k) => { if (out[a.slug]) return; const chunk = h.slice(a.i, (at.find((b, j) => j > k && b.slug !== a.slug) || { i: a.i + 3000 }).i); const t = htmlTexts(chunk); out[a.slug] = { verified: /anthropic verified/i.test(chunk), desc: t.find((x) => !BADGE.test(x) && x.length > 25) || '' }; });
    return out;
  });
}
async function marketPlugins(q, cat, page) {
  let all = await officialPlugins(), badges = {};
  try { badges = await pluginBadges(); } catch (e) { /* page is optional */ }
  all = all.map((p) => ({ ...p, verified: !!(badges[p.name] && badges[p.name].verified), onSite: !!badges[p.name] }));
  const cats = [...new Set(all.map((p) => p.cat))].sort();
  q = String(q || '').toLowerCase().trim(); cat = String(cat || '');
  let r = all.filter((p) => (!cat || p.cat === cat) && (!q || [p.name, p.title, p.desc, p.author, p.cat].join(' ').toLowerCase().includes(q)));
  r.sort((a, b) => (b.verified - a.verified) || (b.onSite - a.onSite) || (a.name < b.name ? -1 : 1));
  const per = 30, pg = Math.max(1, +page || 1);
  return { total: r.length, cats, items: r.slice((pg - 1) * per, pg * per).map(({ repo, root, ...p }) => ({ ...p, ok: !!repo })), more: r.length > pg * per };
}
// Does this plugin ship code that would run on the phone? (plugin.js, hooks, scripts or any script file)
async function inspectPlugin(repo, root, name) {
  if (!repo && name) { const p = (await officialPlugins()).find((x) => x.name === name); if (!p || !p.repo) return { code: false, files: [] }; repo = p.repo; root = p.root; }
  root = String(root || '').replace(/^\/+|\/+$/g, '');
  if (root.includes('..')) throw httpErr(400, 'Bad plugin path');
  const { tree } = await repoTree(repo), pre = root ? root + '/' : '';
  const hits = tree.filter((x) => x.path.startsWith(pre) && !x.path.split('/').some((q) => q === '.git' || q === 'node_modules')).map((x) => x.path.slice(pre.length))
    .filter((f) => /(^|\/)plugin\.js$/.test(f) || /^(hooks|scripts|bin)\//.test(f) || /\.(sh|bash|py|js|mjs|cjs|ts|rb|ps1)$/i.test(f));
  return { code: hits.length > 0, files: hits.slice(0, 6) };
}
async function installMarketPlugin(name) {
  const p = (await officialPlugins()).find((x) => x.name === name);
  if (!p || !p.repo) throw httpErr(404, 'That plugin has no GitHub source to install from. Open its page instead.');
  return installPlugin(p.repo, p.root);
}
async function marketSkills(q, page) {
  q = String(q || '').trim().slice(0, 80);
  const key = E.SKILLSMP_API_KEY || '';
  if (key) {
    const base = (E.SKILLSMP_API || 'https://skillsmp.com/api/v1').replace(/\/+$/, '');
    const url = q ? `${base}/skills/search?q=${encodeURIComponent(q)}&page=${+page || 1}&limit=24&sortBy=stars` : `${base}/skills/search?q=${encodeURIComponent('skill')}&page=${+page || 1}&limit=24&sortBy=stars`;
    const j = JSON.parse(await mcache('smp:' + url, () => webText(url, { Authorization: 'Bearer ' + key, Accept: 'application/json' }), 30 * 60e3));
    const list = (j.data && (j.data.skills || j.data.results)) || j.skills || [];
    return { source: 'skillsmp', more: list.length >= 24, items: list.map((s) => ({ id: 'sm-' + slug(s.name || s.id || ''), name: s.name, desc: String(s.description || '').slice(0, 300), author: s.author || '', stars: s.stars || s.githubStars || 0, github: s.githubUrl || s.github_url || '', page: s.skillUrl || s.url || 'https://skillsmp.com' })).filter((s) => s.name) };
  }
  const r = await mcache('skills-anthropic', () => listRepoSkills('anthropics/skills'));
  const ql = q.toLowerCase();
  const items = r.skills.filter((s) => !ql || [s.name, s.description, s.dir].join(' ').toLowerCase().includes(ql)).map((s) => ({ id: 'sm-' + slug(s.name || s.dir), name: s.name || s.dir, desc: s.description, author: 'anthropics', stars: 0, github: `https://github.com/anthropics/skills/tree/main/${path.posix.dirname(s.path)}`, page: 'https://skillsmp.com/search?q=' + encodeURIComponent(q || s.dir) }));
  return { source: 'github', needKey: true, more: false, items };
}
async function installMarketSkill(github) {
  const g = ghParts(github);
  if (!g) throw httpErr(400, 'This skill has no GitHub address');
  let p = g.sub;
  if (!/(^|\/)SKILL\.md$/.test(p)) {
    const { tree } = await repoTree(g.repo);
    const pre = p ? p + '/' : '';
    const hit = tree.find((x) => x.path === pre + 'SKILL.md') || tree.find((x) => x.path.startsWith(pre) && /(^|\/)SKILL\.md$/.test(x.path));
    if (!hit) throw httpErr(404, 'No SKILL.md found at that address');
    p = hit.path;
  }
  return installFromRepo(g.repo, p);
}
async function marketConnectors(q, page) {
  const all = await mcache('connectors-page', async () => {
    const h = await webText(MK.base + '/marketplace/connectors-plugins'), out = new Map();
    const re = /href="([^"]*\/marketplace\/connectors\/([\w.-]+))"/g; let m; const at = [];
    while ((m = re.exec(h))) at.push({ slug: m[2], i: m.index });
    at.forEach((a, k) => {
      if (out.has(a.slug)) return;
      const nx = at.find((b, j) => j > k && b.slug !== a.slug), chunk = h.slice(h.indexOf('>', a.i) + 1, nx ? nx.i : a.i + 3000), bf = h.slice(Math.max(0, a.i - 300), a.i), before = bf.includes('</a>') ? '' : bf;
      const t = htmlTexts(chunk).filter((x) => !BADGE.test(x)), name = t.find((x) => x.length < 60) || a.slug, desc = t.find((x) => x !== name && x.length > 12) || '';
      const lg = /https:\/\/assets\.claude\.com\/[^"'\s)]+/g, logo = ((chunk.match(lg) || before.match(lg) || ['']).slice(-1)[0] || '').replace(/&amp;/g, '&'), dir = (chunk.match(/https:\/\/claude\.ai\/directory\/[\w-]+/) || [''])[0];
      out.set(a.slug, { id: 'mc-' + a.slug, name, desc: desc.slice(0, 220), logo, verified: /anthropic verified/i.test(chunk), page: 'https://claude.com/marketplace/connectors/' + a.slug, add: dir });
    });
    if (!out.size) throw httpErr(502, 'Could not read the connectors page');
    return [...out.values()];
  });
  q = String(q || '').toLowerCase().trim();
  const r = all.filter((c) => !q || (c.name + ' ' + c.desc).toLowerCase().includes(q)), per = 30, pg = Math.max(1, +page || 1);
  return { total: r.length, items: r.slice((pg - 1) * per, pg * per), more: r.length > pg * per };
}

/* ---------- static files ---------- */
const MIME = { '.mp4': 'video/mp4', '.webm': 'video/webm', '.mov': 'video/quicktime', '.mkv': 'video/x-matroska', '.m4v': 'video/mp4', '.mp3': 'audio/mpeg', '.wav': 'audio/wav', '.ogg': 'audio/ogg', '.m4a': 'audio/mp4', '.flac': 'audio/flac', '.pdf': 'application/pdf', '.gif': 'image/gif', '.webp': 'image/webp', '.avif': 'image/avif', '.bmp': 'image/bmp', '.txt': 'text/plain; charset=utf-8', '.md': 'text/plain; charset=utf-8', '.csv': 'text/csv; charset=utf-8', '.xml': 'text/xml; charset=utf-8', '.zip': 'application/zip', '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.png': 'image/png', '.jpg': 'image/jpeg', '.svg': 'image/svg+xml', '.ico': 'image/x-icon', '.woff2': 'font/woff2', '.webmanifest': 'application/manifest+json' };
function serveStatic(req, res, p) {
  if (req.method !== 'GET' && req.method !== 'HEAD') return fail(res, 405, 'Method not allowed');
  const root = path.join(__dirname, 'public');
  let rel; try { rel = decodeURIComponent(p); } catch (e) { return fail(res, 400, 'Bad path'); }
  if (rel.endsWith('/')) rel += 'index.html';
  const f = path.resolve(root, '.' + path.sep + rel);
  if (!f.startsWith(root + path.sep)) return fail(res, 403, 'Forbidden');
  let st; try { st = fs.statSync(f); } catch (e) { return fail(res, 404, 'Not found'); }
  if (!st.isFile()) return fail(res, 404, 'Not found');
  const ext = path.extname(f).toLowerCase();
  res.writeHead(200, { 'Content-Type': MIME[ext] || 'application/octet-stream', 'Content-Length': st.size, 'Cache-Control': ext === '.html' ? 'no-cache' : 'public, max-age=86400' });
  if (req.method === 'HEAD') return res.end();
  fs.createReadStream(f).pipe(res);
}

/* ---------- routes ---------- */
async function route(req, res) {
  const u = new URL(req.url, 'http://x'), p = u.pathname, q = u.searchParams, m = req.method;
  if (p === '/api/health') return send(res, 200, { ok: true });
  if (p.startsWith('/api/') && !/^\/api\/(logs|state|health)/.test(p)) LOG('web', m + ' ' + p);
  if (req.headers.origin && (p.startsWith('/api/') || p.startsWith('/v1'))) { // block other websites from using your server
    let same = false; try { same = new URL(req.headers.origin).host === req.headers.host; } catch (e) { /* bad origin */ }
    if (!same) return fail(res, 403, 'Cross-site request blocked');
  }
  if (p === '/oauth/callback') {
    const page = (t, m) => { res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' }); res.end('<!doctype html><meta name=viewport content="width=device-width,initial-scale=1"><body style="font:16px system-ui;background:#0b1220;color:#e8edf7;display:grid;place-items:center;height:100vh;margin:0;text-align:center"><div><h2>' + t + '</h2><p>' + m + '</p><script>setTimeout(function(){try{window.close()}catch(e){}},1500)</script></div>'); };
    try { await oauthCallback(new URL(req.url, 'http://x').searchParams); return page('Connected', 'You can go back to Pocket Code and tap the lightning button to test it.'); }
    catch (e) { return page('Could not sign in', String(e.message).replace(/[<>&]/g, ' ')); }
  }
  if (p === '/api/connectors/oauth' && req.method === 'POST' && authed(req)) { const b = await jbody(req); return send(res, 200, await oauthStart(b.id, 'http://' + req.headers.host)); }
  if (p.startsWith('/api/') || p === '/v1' || p.startsWith('/v1/')) {
    if (!authed(req)) return fail(res, 401, 'Wrong or missing token. Put POCKET_TOKEN in Settings, API, Key.');
    if (p.startsWith('/v1/')) return proxy(req, res, C.llm + req.url.slice(3));
    if (p === '/api/env' && m === 'GET') return send(res, 200, { keys: ENV_FIELDS.map(([k, label, secret, ph]) => ({ k, label, secret, ph, set: !!E[k], value: secret ? '' : (E[k] || '') })) });
    if (p === '/api/env' && m === 'POST') {
      const vals = (await jbody(req)).values || {};
      if (vals.FREELLM_BASE && !/^https?:\/\//.test(vals.FREELLM_BASE)) return fail(res, 400, 'Address must start with http:// or https://');
      saveEnv(vals); return send(res, 200, { ok: true });
    }
    if (p === '/api/config') return send(res, 200, { model_server: C.llm, exec: C.exec, github: !!C.ghToken, auth: !!C.token });
    if (p === '/api/state') {
      const f = path.join(C.data, 'state.json');
      if (m === 'GET') { try { res.writeHead(200, { 'Content-Type': 'application/json' }); return res.end(fs.readFileSync(f)); } catch (e) { return send(res, 200, {}); } }
      if (m === 'PUT') {
        const b = await body(req, 20e6);
        try { JSON.parse(b); } catch (e) { throw httpErr(400, 'Invalid JSON'); }
        fs.writeFileSync(f + '.tmp', b); fs.renameSync(f + '.tmp', f);
        return send(res, 200, { ok: true });
      }
      return fail(res, 405, 'Method not allowed');
    }
    if (p === '/api/projects' && m === 'GET') return send(res, 200, { projects: fs.readdirSync(path.join(C.data, 'projects')).filter((x) => PID.test(x)) });
    if (p === '/api/files' && m === 'GET') {
      const d = inside(ws(q.get('project')), q.get('path') || '.');
      let items; try { items = fs.readdirSync(d, { withFileTypes: true }); } catch (e) { throw httpErr(404, 'Folder not found'); }
      return send(res, 200, { files: items.map((e) => ({ name: e.name, type: e.isDirectory() ? 'dir' : 'file', size: e.isFile() ? fs.statSync(path.join(d, e.name)).size : 0 })) });
    }
    if (p === '/api/file') {
      const root = ws(q.get('project')), f = inside(root, q.get('path'));
      if (f === root) throw httpErr(400, 'Give a file path');
      if (m === 'GET') {
        let st; try { st = fs.statSync(f); } catch (e) { throw httpErr(404, 'File not found'); }
        if (!st.isFile()) throw httpErr(400, 'Not a file');
        const ct = MIME[path.extname(f).toLowerCase()] || 'application/octet-stream', rg = /^bytes=(\d*)-(\d*)$/.exec(req.headers.range || '');
        if (rg && st.size) { // video and audio need ranges to play and seek
          let a = rg[1] === '' ? Math.max(0, st.size - +rg[2]) : +rg[1], z = rg[1] === '' || rg[2] === '' ? st.size - 1 : Math.min(+rg[2], st.size - 1);
          if (a > z || a >= st.size) { res.writeHead(416, { 'Content-Range': 'bytes */' + st.size }); return res.end(); }
          res.writeHead(206, { 'Content-Type': ct, 'Accept-Ranges': 'bytes', 'Content-Range': `bytes ${a}-${z}/${st.size}`, 'Content-Length': z - a + 1 });
          return fs.createReadStream(f, { start: a, end: z }).pipe(res);
        }
        res.writeHead(200, { 'Content-Type': ct, 'Accept-Ranges': 'bytes', 'Content-Length': st.size });
        return fs.createReadStream(f).pipe(res);
      }
      if (m === 'PUT') { // streamed to disk so big videos work (limit 300 MB)
        fs.mkdirSync(path.dirname(f), { recursive: true });
        const tmp = f + '.part', out = fs.createWriteStream(tmp); let n = 0, bad = false;
        await new Promise((ok, no) => {
          req.on('data', (d) => { n += d.length; if (n > 300e6 && !bad) { bad = true; out.destroy(); req.destroy(); no(httpErr(413, 'File is larger than 300 MB')); } });
          req.pipe(out); out.on('finish', ok); out.on('error', no); req.on('error', no);
        }).catch((e) => { fs.rmSync(tmp, { force: true }); throw e; });
        fs.renameSync(tmp, f); return send(res, 200, { ok: true, size: n });
      }
      if (m === 'DELETE') { try { fs.rmSync(f, { recursive: true }); } catch (e) { throw httpErr(404, 'Not found'); } return send(res, 200, { ok: true }); }
      return fail(res, 405, 'Method not allowed');
    }
    if (p === '/api/run' && m === 'POST') {
      if (!C.exec) return fail(res, 403, 'Running commands is turned off. Set ALLOW_EXEC=1 in .env.');
      const b = await jbody(req);
      return send(res, 200, await run(ws(b.project), b.cmd, b.timeout));
    }
    if (p === '/api/skills' && m === 'GET') return send(res, 200, { skills: installedSkills().map(({ id, name, description, cmd, plugin }) => ({ id, name, description, cmd, plugin })) });
    if (p === '/api/skills/search' && m === 'GET') return send(res, 200, await searchSkills(q.get('q')));
    if (p === '/api/skills/repo' && m === 'GET') return send(res, 200, await listRepoSkills(q.get('repo')));
    if (p === '/api/plugins/file' && m === 'POST') return send(res, 200, pluginFile(q.get('name'), await body(req, 30e6)));
    if (p === '/api/plugins/inspect' && m === 'POST') { const b = await jbody(req); return send(res, 200, await inspectPlugin(b.repo, b.root, b.name)); }
    if (p === '/api/plugins/install' && m === 'POST') { const b = await jbody(req); return send(res, 200, await installPlugin(b.repo, b.root)); }
    if (p.startsWith('/api/plugins/') && m === 'DELETE') {
      const id = decodeURIComponent(p.slice(13));
      const pid = /^p-(pl-[\w]+?)-/.test(id) ? id.match(/^p-(pl-[\w]+?)-/)[1] : id;
      if (!/^pl-[\w-]{1,60}$/.test(pid)) throw httpErr(400, 'Bad plugin id');
      fs.rmSync(path.join(C.plugins, pid), { recursive: true, force: true });
      return send(res, 200, { ok: true });
    }
    if (p === '/api/market/plugins' && m === 'GET') return send(res, 200, await marketPlugins(q.get('q'), q.get('cat'), q.get('page')));
    if (p === '/api/market/skills' && m === 'GET') return send(res, 200, await marketSkills(q.get('q'), q.get('page')));
    if (p === '/api/market/connectors' && m === 'GET') return send(res, 200, await marketConnectors(q.get('q'), q.get('page')));
    if (p === '/api/market/plugin-install' && m === 'POST') return send(res, 200, await installMarketPlugin((await jbody(req)).name));
    if (p === '/api/market/skill-install' && m === 'POST') return send(res, 200, await installMarketSkill((await jbody(req)).github));
    if (p === '/api/quota' && m === 'GET') return send(res, 200, await quota());
    if (p === '/api/skills/install' && m === 'POST') { const b = await jbody(req); return send(res, 200, await installFromRepo(b.repo, b.path)); }
    if (p === '/api/skills/custom' && m === 'POST') return send(res, 200, saveCustomSkill(await jbody(req)));
    if (p.startsWith('/api/skills/') && m === 'DELETE') {
      const id = decodeURIComponent(p.slice(12));
      if (!/^x-[\w-]{1,60}$/.test(id)) throw httpErr(400, 'Bad skill id');
      fs.rmSync(path.join(SKD(), id), { recursive: true, force: true });
      return send(res, 200, { ok: true });
    }
    if (p === '/api/logs' && m === 'GET') {
      const since = +q.get('since') || 0; let up = false;
      try { const r = await fetch(C.llm + '/models', { signal: AbortSignal.timeout(1500) }); up = r.status < 500; } catch (e) { up = false; }
      return send(res, 200, { lines: LOGS.filter((x) => x.n > since && (!q.get('src') || x.src === q.get('src'))), next: LOGN, freellm: up });
    }
    if (p === '/api/approve' && m === 'POST') { const b = await jbody(req), f = APPROVALS.get(String(b.id)); if (f) f(b.verdict === 'always' ? 'always' : b.verdict === 'once' ? 'once' : 'deny'); return send(res, 200, { ok: !!f }); }
    if (p === '/api/connectors/perm' && m === 'POST') {
      const b = await jbody(req), l = cload(), x = l.find((y) => y.id === b.id);
      if (!x) return fail(res, 404, 'Unknown connector');
      x.perm = ['always', 'deny'].includes(b.perm) ? b.perm : 'ask'; csave(l); return send(res, 200, pubC(x));
    }
    if (p === '/api/connectors' && m === 'GET') return send(res, 200, { connectors: cload().map(pubC) });
    if (p === '/api/connectors' && m === 'POST') return send(res, 200, saveConn(await jbody(req)));
    if (p === '/api/connectors/search' && m === 'GET') return send(res, 200, await searchConn(q.get('q')));
    if (p === '/api/connectors/test' && m === 'POST') return send(res, 200, await testConn((await jbody(req)).id));
    if (p.startsWith('/api/connectors/') && m === 'DELETE') {
      const id = decodeURIComponent(p.slice(16)), old = CONNS.get(id); if (old) { old.stop(); CONNS.delete(id); }
      csave(cload().filter((x) => x.id !== id));
      return send(res, 200, { ok: true });
    }
    if (p === '/api/agent' && m === 'POST') return agent(req, res);
    if (p === '/api/video' && m === 'POST') return send(res, 200, await startVideo(await jbody(req)));
    if (p === '/api/video/status' && m === 'GET') return send(res, 200, await videoStatus(q.get('project'), q.get('wait')));
    if (p === '/api/cloud' && m === 'POST') return send(res, 200, await startVideo(await jbody(req)));
    if (p === '/api/cloud/status' && m === 'GET') return send(res, 200, await videoStatus(q.get('project'), q.get('wait')));
    if (p === '/api/render' && m === 'POST') return send(res, 200, await render(await jbody(req, 10e6)));
    return fail(res, 404, 'Unknown API route');
  }
  return serveStatic(req, res, p);
}
const server = http.createServer(async (req, res) => {
  try { await route(req, res); } catch (e) { if (res.headersSent) return res.end(); fail(res, e.status || 500, e.message); }
});
let listenTries = 0;
server.on('error', (e) => {
  // port still held by a previous run: wait and retry instead of silently never serving
  if (e && e.code === 'EADDRINUSE' && listenTries++ < 30) {
    console.error('Port ' + C.port + ' is busy, retrying in 2s (' + listenTries + '/30)');
    setTimeout(() => server.listen(C.port, C.host), 2000);
  } else { console.error('Server error: ' + (e && e.stack || e)); }
});
server.on('listening', () => {
  console.log('Pocket Code on http://' + C.host + ':' + C.port);
  console.log('Models: ' + C.llm + ' | commands: ' + (C.exec ? 'on' : 'off') + ' | GitHub: ' + (C.ghToken ? 'on' : 'off') + ' | token: ' + (C.token ? 'on' : 'off'));
});
server.listen(C.port, C.host);
