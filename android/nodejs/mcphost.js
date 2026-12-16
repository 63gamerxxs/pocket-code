'use strict';
// Nexa local MCP host. Runs in the engine process (nodejs-mobile).
// It installs ONLY the servers listed in mcp-lock.json (exact versions, sha512 checked, no install scripts, registry.npmjs.org only),
// runs each one in a worker thread and offers it to the app as JSON-RPC over HTTP on 127.0.0.1, behind a bearer token only the app can read.
// The worker is restricted (files: only its own folder and temp; no network, no child processes) but this is best effort, not an OS sandbox.
const http = require('http'), fs = require('fs'), path = require('path'), crypto = require('crypto');
const { Worker } = require('worker_threads');
const { get, sri, untar } = require('./mcplib.js');

function start(opts) {
  const dir = opts.dir, port = opts.port || 3002, log = opts.log || console.log;
  const lock = JSON.parse(fs.readFileSync(opts.lock || path.join(__dirname, 'mcp-lock.json'), 'utf8')).servers;
  const sdir = path.join(dir, 'servers'); fs.mkdirSync(sdir, { recursive: true });
  const tf = path.join(dir, 'token'); let token = ''; try { token = fs.readFileSync(tf, 'utf8').trim(); } catch (_) {}
  if (token.length < 32) { token = crypto.randomBytes(24).toString('hex'); fs.writeFileSync(tf, token); }
  const live = new Map(); // id -> running state

  const recPath = (id) => path.join(sdir, id, 'nexa.json');
  const installed = (id) => fs.existsSync(recPath(id));
  const okId = (id) => typeof id === 'string' && Object.prototype.hasOwnProperty.call(lock, id);
  const fill = (s, vars) => String(s).replace(/\$(DATA|WORK)/g, (_, k) => vars[k]);

  async function install(id, work) {
    if (!okId(id)) throw new Error('Not in the built-in list');
    const def = lock[id], base = path.join(sdir, id);
    fs.rmSync(base, { recursive: true, force: true }); fs.mkdirSync(path.join(base, 'data'), { recursive: true });
    for (const f of def.files) {
      if (f.scripts && f.scripts.length) throw new Error(f.name + ' has install scripts, refusing');
      const buf = await get(f.tarball, true);
      if (sri(buf) !== f.integrity) throw new Error('Checksum mismatch for ' + f.name + '. Nothing was installed.');
      untar(buf, path.join(base, f.path));
    }
    const top = path.join(base, def.files[0].path);
    const pkg = JSON.parse(fs.readFileSync(path.join(top, 'package.json'), 'utf8'));
    let rel = pkg.bin; if (rel && typeof rel === 'object') rel = Object.values(rel)[0]; rel = rel || pkg.main || 'index.js';
    const vars = { DATA: path.join(base, 'data'), WORK: work || path.join(dir, 'work') };
    const rec = { id, entry: path.join(top, rel), args: (def.args || []).map((a) => fill(a, vars)), env: Object.fromEntries(Object.entries(def.env || {}).map(([k, v]) => [k, fill(v, vars)])), roots: (def.fsRoots || []).map((a) => fill(a, vars)), net: !!def.net, data: vars.DATA, base };
    fs.writeFileSync(recPath(id), JSON.stringify(rec));
    return { id, version: def.version };
  }
  function remove(id) { if (!okId(id)) return; stop(id); live.delete(id); fs.rmSync(path.join(sdir, id), { recursive: true, force: true }); }

  // The preload runs first in every worker. It narrows what the server can reach, then starts the server as if it were run with node.
  const PRELOAD = path.join(dir, 'mcp-worker.js');
  fs.writeFileSync(PRELOAD, `'use strict';
const { workerData: W } = require('worker_threads'); const path = require('path'); const fs = require('fs'); const Module = require('module');
const rp = fs.realpathSync.native || fs.realpathSync; const ex = fs.existsSync;
// Android's app folder is a symlink (/data/user/0 -> /data/data), so allow both the plain and the real form of every allowed folder.
const allow = [...new Set([W.base, W.tmp, ...W.roots].flatMap((p) => { const a = path.resolve(p); let b = a; try { b = rp(a); } catch (_) {} return [a, b]; }))];
const sys = /^\\/(usr\\/|system\\/|apex\\/|etc\\/(ssl|localtime|hosts)|dev\\/(null|zero|urandom|random)|proc\\/(self|cpuinfo|meminfo))/;
const ok = (p) => { try { if (p instanceof URL) p = require('url').fileURLToPath(p); if (Buffer.isBuffer(p)) p = p.toString(); if (typeof p !== 'string') return true; const plain = path.resolve(p); const r = ex(p) ? rp(p) : plain; const hit = (x) => allow.some((a) => x === a || x.startsWith(a + path.sep)); return (ex(p) ? hit(r) : hit(plain)) || sys.test(r); } catch (_) { return false; } };
const deny = (p) => { const e = new Error('EACCES: Nexa does not let this server use ' + p); e.code = 'EACCES'; return e; };
const names = ['readFile','writeFile','appendFile','readdir','mkdir','rm','rmdir','unlink','rename','copyFile','stat','lstat','open','opendir','access','realpath','truncate','chmod','utimes','symlink','link','readlink','mkdtemp','cp'];
for (const k of names) {
  const a = fs[k], s = fs[k + 'Sync'], pr = fs.promises[k];
  if (typeof a === 'function') fs[k] = function (p, ...r) { if (!ok(p)) { const cb = r[r.length - 1]; if (typeof cb === 'function') return process.nextTick(cb, deny(p)); throw deny(p); } return a.call(this, p, ...r); };
  if (typeof s === 'function') fs[k + 'Sync'] = function (p, ...r) { if (!ok(p)) throw deny(p); return s.call(this, p, ...r); };
  if (typeof pr === 'function') fs.promises[k] = function (p, ...r) { if (!ok(p)) return Promise.reject(deny(p)); return pr.call(this, p, ...r); };
}
for (const k of ['createReadStream','createWriteStream']) { const f = fs[k]; fs[k] = function (p, ...r) { if (!ok(p)) throw deny(p); return f.call(this, p, ...r); }; }
try { require('module').syncBuiltinESMExports(); } catch (_) {}
const blocked = new Set(['child_process','cluster','dgram','dns','net','tls','http','https','http2','inspector','repl','vm','worker_threads','v8','wasi','dns/promises']);
if (!W.net) {
  const load = Module._load;
  Module._load = function (req, ...r) { const n = String(req).replace(/^node:/, ''); if (blocked.has(n)) throw deny('the module ' + n); return load.call(this, req, ...r); };
  try { Object.defineProperty(globalThis, 'fetch', { value: undefined }); } catch (_) {}
}
try { process.binding = () => { throw deny('process.binding'); }; process.dlopen = () => { throw deny('native modules'); }; } catch (_) {}
Object.assign(process.env, W.env);
process.argv = ['node', W.entry, ...W.args];
try { Module.runMain(); } catch (e) { console.error(String((e && e.stack) || e)); process.exit(1); }
`);

  function ensure(s) {
    if (s.worker) return s.worker;
    const rec = JSON.parse(fs.readFileSync(recPath(s.id), 'utf8'));
    const tmp = path.join(rec.base, 'tmp'); fs.mkdirSync(tmp, { recursive: true });
    for (const r of rec.roots) fs.mkdirSync(r, { recursive: true });
    const env = { NODE_ENV: 'production', HOME: rec.data, TMPDIR: tmp, ...rec.env };
    const w = new Worker(PRELOAD, { workerData: { base: rec.base, tmp, roots: rec.roots, entry: rec.entry, args: rec.args, env, net: rec.net }, env, stdin: true, stdout: true, stderr: true, resourceLimits: { maxOldGenerationSizeMb: 128 } });
    s.buf = '';
    w.stdout.on('data', (d) => {
      s.buf += d.toString('utf8'); let i;
      while ((i = s.buf.indexOf('\n')) >= 0) {
        const line = s.buf.slice(0, i).trim(); s.buf = s.buf.slice(i + 1); if (!line) continue;
        try { const m = JSON.parse(line); if (m.id !== undefined && m.id !== null && s.pending.has(m.id)) { s.pending.get(m.id)(m); s.pending.delete(m.id); } } catch (_) { log('[mcp ' + s.id + '] ' + line.slice(0, 200)); }
      }
    });
    s.last = '';
    w.stderr.on('data', (d) => { const t = String(d).trim(); if (t) s.last = t.split('\n')[0].slice(0, 160); log('[mcp ' + s.id + '] ' + t.slice(0, 300)); });
    w.on('exit', (code) => { s.worker = null; s.ready = false; const why = 'The server stopped' + (s.last ? ': ' + s.last : '') + ' (code ' + code + ')'; for (const [, f] of s.pending) f({ jsonrpc: '2.0', id: null, error: { code: -32000, message: why } }); s.pending.clear(); });
    w.on('error', (e) => { s.last = String((e && e.message) || e).slice(0, 160); log('[mcp ' + s.id + '] ' + s.last); });
    s.worker = w; return w;
  }
  const state = (id) => { if (!live.has(id)) live.set(id, { id, worker: null, pending: new Map(), buf: '', ready: false, init: null, timer: null, seq: 1 }); return live.get(id); };
  const send = (s, m) => ensure(s).stdin.write(JSON.stringify(m) + '\n');
  const call = (s, m, ms) => new Promise((resolve) => {
    const t = setTimeout(() => { s.pending.delete(m.id); resolve({ jsonrpc: '2.0', id: m.id, error: { code: -32001, message: 'Timed out' } }); }, ms || 60000);
    s.pending.set(m.id, (r) => { clearTimeout(t); resolve(r); }); send(s, m);
  });
  function stop(id) { const s = live.get(id); if (!s) return; clearTimeout(s.timer); if (s.worker) { s.worker.terminate(); s.worker = null; s.ready = false; } }
  function idle(s) { clearTimeout(s.timer); s.timer = setTimeout(() => stop(s.id), 10 * 60 * 1000); if (s.timer.unref) s.timer.unref(); }

  async function handle(id, msg) {
    if (!okId(id) || !installed(id)) return { code: 404, body: { error: 'Not installed' } };
    const s = state(id); idle(s);
    // The app starts every operation with initialize. Start the server once, then answer later initialize calls from what it said the first time.
    if (msg.method === 'initialize') {
      if (!s.ready) {
        const r = await call(s, Object.assign({}, msg, { id: 'init-' + s.seq++ }), 30000);
        if (r.error) return { code: 200, body: Object.assign(r, { id: msg.id }) };
        s.init = r; send(s, { jsonrpc: '2.0', method: 'notifications/initialized' }); s.ready = true;
      }
      return { code: 200, body: Object.assign({}, s.init, { id: msg.id }) };
    }
    if (msg.method === 'notifications/initialized' || msg.id === undefined || msg.id === null) { if (!s.worker && !s.ready) return { code: 202, body: null }; if (msg.method !== 'notifications/initialized') send(s, msg); return { code: 202, body: null }; }
    if (!s.ready) { const r = await handle(id, { jsonrpc: '2.0', id: 'warm-' + s.seq++, method: 'initialize', params: { protocolVersion: '2025-03-26', capabilities: {}, clientInfo: { name: 'Nexa', version: '1.0' } } }); if (r.body && r.body.error) return r; }
    const out = await call(s, Object.assign({}, msg, { id: 'c-' + s.seq++ }));
    return { code: 200, body: Object.assign({}, out, { id: msg.id }) };
  }

  const srv = http.createServer((req, res) => {
    const reply = (c, b) => { res.writeHead(c, { 'content-type': 'application/json' }); res.end(b === null ? '' : JSON.stringify(b)); };
    if (req.headers.authorization !== 'Bearer ' + token) return reply(401, { error: 'Not allowed' });
    const ch = []; let n = 0;
    req.on('data', (d) => { n += d.length; if (n > 4e6) req.destroy(); else ch.push(d); });
    req.on('end', async () => {
      try {
        const u = req.url.split('?')[0]; const body = ch.length ? JSON.parse(Buffer.concat(ch).toString()) : {};
        if (req.method === 'GET' && u === '/list') return reply(200, Object.entries(lock).map(([id, d]) => ({ id, title: d.title, desc: d.desc, version: d.version, packages: d.files.length, installed: installed(id), running: !!(live.get(id) && live.get(id).worker) })));
        if (req.method === 'POST' && u === '/install') return reply(200, await install(body.id, body.work));
        if (req.method === 'POST' && u === '/remove') { remove(body.id); return reply(200, { ok: true }); }
        const m = /^\/mcp\/([a-z0-9-]+)$/.exec(u);
        if (req.method === 'POST' && m) { const r = await handle(m[1], body); return reply(r.code, r.body); }
        reply(404, { error: 'Not found' });
      } catch (e) { reply(500, { error: String((e && e.message) || e).slice(0, 300) }); }
    });
  });
  srv.listen(port, '127.0.0.1', () => log('local MCP host on 127.0.0.1:' + port));
  return { server: srv, token, install, handle, remove };
}
module.exports = { start };
