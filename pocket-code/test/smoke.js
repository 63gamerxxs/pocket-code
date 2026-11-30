'use strict';
// Run with: npm test. Starts the real server against a fake model and fake connectors. No internet needed.
const { test, before, after } = require('node:test');
const assert = require('node:assert');
const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), cp = require('child_process');

const TOKEN = 'testtoken', tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'pc-'));
let llm, mcp, gh, srv, base, seenModels = [], lastMsgs = [];
const listen = (h) => new Promise((ok) => { const s = http.createServer(h); s.listen(0, '127.0.0.1', () => ok(s)); });
const readBody = (req) => new Promise((ok) => { let b = ''; req.on('data', (d) => (b += d)); req.on('end', () => ok(b ? JSON.parse(b) : {})); });
const J = (res, o, code = 200, h = {}) => { res.writeHead(code, { 'Content-Type': 'application/json', ...h }); res.end(JSON.stringify(o)); };
const api = (p, o = {}) => fetch(base + p, { ...o, headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + TOKEN, ...(o.headers || {}) } });
async function agent(body) {
  const r = await api('/api/agent', { method: 'POST', body: JSON.stringify(body) });
  const ev = (await r.text()).split('\n\n').filter((l) => l.startsWith('data: ')).map((l) => JSON.parse(l.slice(6)));
  return ev;
}

before(async () => {
  // fake model: answers hello, calls tools when asked, rejects the model name "bogus"
  llm = await listen(async (req, res) => {
    if (req.url === '/api/analytics/summary') return J(res, { tokens: { remaining: 123, limit: 1000, used: 877 } });
    if (req.method !== 'POST') { res.writeHead(404); return res.end(); }
    const b = await readBody(req); seenModels.push(b.model); lastMsgs = b.messages || [];
    if ((b.messages || []).some((m) => Array.isArray(m.content)) && b.model === 'novision') return J(res, { error: { message: 'image input not supported' } }, 400);
    if (b.model === 'bogus') return J(res, { error: { message: 'model not found' } }, 404);
    const last = b.messages[b.messages.length - 1], names = (b.tools || []).map((t) => t.function.name);
    if (last.role === 'tool') return J(res, { model: 'fake', choices: [{ message: { content: 'tool said: ' + last.content } }] });
    const ask = String(last.content || '');
    const call = (name, args) => J(res, { model: 'fake', choices: [{ message: { role: 'assistant', content: null, tool_calls: [{ id: 'c1', type: 'function', function: { name, arguments: JSON.stringify(args) } }] } }] });
    if (ask.includes('write')) return call('write_file', { path: 'a.txt', content: 'hi' });
    if (ask.includes('remote')) return call('mcp__fakeremote__echo', { text: 'ping' });
    if (ask.includes('local')) return call('mcp__fakelocal__echo', { text: 'pong' });
    if (ask.includes('tools?')) return J(res, { model: 'fake', choices: [{ message: { content: names.join(',') } }] });
    if (ask.includes('empty')) return J(res, { model: 'fake', choices: [{ message: { content: '' } }] });
    J(res, { model: 'fake', choices: [{ message: { content: 'hello' } }] });
  });
  // fake GitHub with one plugin (a skill inside)
  const files = { '.claude-plugin/plugin.json': '{"name":"demo","description":"Demo plugin"}', 'skills/hello/SKILL.md': '---\nname: hello\ndescription: Says hello\n---\nSay hello.', 'README.md': 'x' };
  gh = await listen((req, res) => {
    const u = req.url;
    if (u === '/repos/o/r') return J(res, { default_branch: 'main' });
    if (u.startsWith('/repos/o/r/git/trees/main')) return J(res, { tree: Object.keys(files).map((p) => ({ path: p, type: 'blob', size: files[p].length })) });
    const m = u.match(/^\/o\/r\/main\/(.*)$/);
    if (m && files[decodeURIComponent(m[1])]) { res.writeHead(200); return res.end(files[decodeURIComponent(m[1])]); }
    res.writeHead(404); res.end();
  });
  // fake remote connector (streamable http, answers one tool call as an event stream)
  mcp = await listen(async (req, res) => {
    const m = await readBody(req);
    if (m.method === 'initialize') return J(res, { jsonrpc: '2.0', id: m.id, result: { protocolVersion: '2025-03-26', capabilities: {} } }, 200, { 'Mcp-Session-Id': 's1' });
    if (m.id == null) { res.writeHead(202); return res.end(); }
    if (req.headers['mcp-session-id'] !== 's1') return J(res, {}, 400);
    if (m.method === 'tools/list') return J(res, { jsonrpc: '2.0', id: m.id, result: { tools: [{ name: 'echo', description: 'Echo', inputSchema: { type: 'object', properties: { text: { type: 'string' } } } }] } });
    res.writeHead(200, { 'Content-Type': 'text/event-stream' });
    res.end('data: ' + JSON.stringify({ jsonrpc: '2.0', id: m.id, result: { content: [{ type: 'text', text: 'echo:' + m.params.arguments.text }] } }) + '\n\n');
  });
  // fake local connector (a node program speaking MCP on stdin/stdout)
  fs.writeFileSync(path.join(tmp, 'fake-mcp.js'), `
    require('readline').createInterface({ input: process.stdin }).on('line', (l) => {
      const m = JSON.parse(l), out = (result) => console.log(JSON.stringify({ jsonrpc: '2.0', id: m.id, result }));
      if (m.method === 'initialize') out({ protocolVersion: '2025-03-26' });
      else if (m.method === 'tools/list') out({ tools: [{ name: 'echo', description: 'Echo', inputSchema: { type: 'object', properties: { text: { type: 'string' } } } }] });
      else if (m.method === 'tools/call') out({ content: [{ type: 'text', text: 'echo:' + m.params.arguments.text }] });
    });`);
  const port = 20000 + Math.floor(Math.random() * 20000);
  srv = cp.spawn(process.execPath, [path.join(__dirname, '..', 'server.js')], {
    env: { PATH: process.env.PATH, PORT: String(port), HOST: '127.0.0.1', DATA_DIR: tmp, POCKET_TOKEN: TOKEN, ALLOW_EXEC: '1', GITHUB_TOKEN: '', FREELLM_KEY: '', FREELLM_BASE: `http://127.0.0.1:${llm.address().port}/v1`, SKILLS_DIR: path.join(tmp, 'skills'), PLUGINS_DIR: path.join(tmp, 'plugins'), GITHUB_API: `http://127.0.0.1:${gh.address().port}`, GITHUB_RAW: `http://127.0.0.1:${gh.address().port}` },
  });
  base = 'http://127.0.0.1:' + port;
  await new Promise((ok, no) => { srv.stdout.on('data', (d) => /Pocket Code on/.test(d) && ok()); srv.on('exit', () => no(new Error('server exited'))); setTimeout(() => no(new Error('server did not start')), 8000); });
});
after(() => { srv && srv.kill(); llm && llm.close(); mcp && mcp.close(); gh && gh.close(); });

test('health is open, the API needs the token', async () => {
  assert.strictEqual((await fetch(base + '/api/health')).status, 200);
  assert.strictEqual((await fetch(base + '/api/config')).status, 401);
  assert.strictEqual((await api('/api/config')).status, 200);
});
test('other websites are blocked', async () => {
  assert.strictEqual((await api('/api/config', { headers: { Origin: 'https://evil.example' } })).status, 403);
});
test('agent answers, and a tool call works', async () => {
  const ev = await agent({ project: 'p1', messages: [{ role: 'user', content: 'hi' }] });
  assert.ok(ev.some((e) => e.type === 'text' && e.text === 'hello'));
  const w = await agent({ project: 'p1', messages: [{ role: 'user', content: 'write it' }] });
  assert.ok(w.some((e) => e.type === 'text' && /tool said: Wrote a.txt/.test(e.text)));
  assert.strictEqual(fs.readFileSync(path.join(tmp, 'projects', 'p1', 'a.txt'), 'utf8'), 'hi');
});
test('an unknown model falls back to auto', async () => {
  seenModels = [];
  const ev = await agent({ project: 'p1', model: 'bogus', messages: [{ role: 'user', content: 'hi' }] });
  assert.ok(ev.some((e) => e.type === 'text'));
  assert.deepStrictEqual(seenModels, ['bogus', 'auto']);
});
test('an empty model reply is an error, not "Done."', async () => {
  const ev = await agent({ project: 'p1', messages: [{ role: 'user', content: 'empty' }] });
  assert.ok(ev.some((e) => e.type === 'error' && /empty/.test(e.message)));
});
test('only usable tools are offered (no cloud tools without a GitHub token)', async () => {
  const ev = await agent({ project: 'p1', messages: [{ role: 'user', content: 'tools?' }] });
  const t = ev.find((e) => e.type === 'text').text;
  assert.ok(t.includes('run') && !t.includes('cloud_run') && !t.includes('use_skill'));
});
test('remote connector: add, test, use', async () => {
  const add = await api('/api/connectors', { method: 'POST', body: JSON.stringify({ id: 'fakeremote', name: 'Fake remote', url: `http://127.0.0.1:${mcp.address().port}/mcp` }) });
  assert.strictEqual(add.status, 200);
  const t = await (await api('/api/connectors/test', { method: 'POST', body: JSON.stringify({ id: 'fakeremote' }) })).json();
  assert.deepStrictEqual(t.tools, ['echo']);
  const ev = await agent({ project: 'p1', connectors: ['fakeremote'], messages: [{ role: 'user', content: 'use remote' }] });
  assert.ok(ev.some((e) => e.type === 'text' && /echo:ping/.test(e.text)));
});
test('local connector (program on this phone): add, use', async () => {
  const add = await api('/api/connectors', { method: 'POST', body: JSON.stringify({ id: 'fakelocal', name: 'Fake local', command: 'node', args: [path.join(tmp, 'fake-mcp.js')] }) });
  assert.strictEqual(add.status, 200);
  const ev = await agent({ project: 'p1', connectors: ['fakelocal'], messages: [{ role: 'user', content: 'use local' }] });
  assert.ok(ev.some((e) => e.type === 'text' && /echo:pong/.test(e.text)));
});
test('connector list hides secrets, delete works, bad input is refused', async () => {
  await api('/api/connectors', { method: 'POST', body: JSON.stringify({ name: 'Keyed', url: 'http://127.0.0.1:1/mcp', headers: { Authorization: 'Bearer SECRET' } }) });
  const txt = await (await api('/api/connectors')).text();
  assert.ok(!txt.includes('SECRET') && txt.includes('Authorization'));
  assert.strictEqual((await api('/api/connectors', { method: 'POST', body: JSON.stringify({ name: 'x', command: 'rm', args: ['-rf', '/'] }) })).status, 400);
  assert.strictEqual((await api('/api/connectors/keyed', { method: 'DELETE' })).status, 200);
  assert.ok(!(await (await api('/api/connectors')).text()).includes('Keyed'));
});
test('a dead connector does not break the chat', async () => {
  const ev = await agent({ project: 'p1', connectors: ['nope'], messages: [{ role: 'user', content: 'hi' }] });
  assert.ok(ev.some((e) => e.type === 'tool' && /Connector problem/.test(e.name)) && ev.some((e) => e.type === 'text'));
});

test('plugins: found in a repo, saved to the plugins folder, their skills are usable, removable', async () => {
  const r = await (await api('/api/skills/repo?repo=o/r')).json();
  assert.strictEqual(r.plugins.length, 1); assert.strictEqual(r.plugins[0].name, 'demo');
  const i = await (await api('/api/plugins/install', { method: 'POST', body: JSON.stringify({ repo: 'o/r', root: '' }) })).json();
  assert.strictEqual(i.id, 'pl-demo'); assert.strictEqual(i.skills, 1);
  assert.ok(fs.existsSync(path.join(tmp, 'plugins', 'pl-demo', 'skills', 'hello', 'SKILL.md')));
  const ev = await agent({ project: 'p1', messages: [{ role: 'user', content: 'tools?' }] });
  assert.ok(ev.find((e) => e.type === 'text').text.includes('use_skill'));
  assert.strictEqual((await api('/api/plugins/pl-demo', { method: 'DELETE' })).status, 200);
  assert.ok(!fs.existsSync(path.join(tmp, 'plugins', 'pl-demo')));
});
test('tokens left are read from FreeLLMAPI when it reports them', async () => {
  const q = await (await api('/api/quota')).json();
  assert.strictEqual(q.left, 123); assert.strictEqual(q.limit, 1000);
  assert.ok(q.probes.length > 3);
});
test('images reach the model; a model that cannot see them gets text and a note', async () => {
  const img = [{ type: 'text', text: 'what is this' }, { type: 'image_url', image_url: { url: 'data:image/png;base64,AAAA' } }];
  await agent({ project: 'p1', messages: [{ role: 'user', content: img }] });
  assert.ok(Array.isArray(lastMsgs[lastMsgs.length - 1].content));
  const ev = await agent({ project: 'p1', model: 'novision', messages: [{ role: 'user', content: img }] });
  assert.ok(ev.some((e) => e.type === 'text' && /could not see your image/.test(e.text)));
});

test('files the agent writes reach the chat as file events', async () => {
  const ev = await agent({ project: 'general', model: 'auto', messages: [{ role: 'user', content: 'please write a file' }] });
  const f = ev.find((e) => e.type === 'file');
  assert.ok(f, 'no file event');
  assert.equal(f.name, 'a.txt');
  const r = await api('/api/file?project=general&path=' + encodeURIComponent(f.path));
  assert.equal(await r.text(), 'hi');
});
