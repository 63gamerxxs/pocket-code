#!/usr/bin/env node
'use strict';
// Builds android/nodejs/mcp-lock.json: the exact files (name, version, tarball URL, sha512) of every package a built-in local MCP server needs.
// The app installs ONLY what is listed here and checks every checksum. This script downloads metadata and tarballs but never runs a package.
// usage: node scripts/make-mcp-lock.js [reviewDir]
const fs = require('fs'), path = require('path');
const { get, sri, untar, resolveVer } = require('../android/nodejs/mcplib.js');

const SERVERS = require('./mcp-servers.json');
const reviewDir = process.argv[2] || '';

async function build(spec) {
  const placed = new Map(); const files = [];
  async function place(name, range, parent, depth) {
    if (depth > 10) throw new Error('too deep');
    let real = name, rng = range;
    const al = /^npm:(@?[^@]+)(?:@(.+))?$/.exec(range); if (al) { real = al[1]; rng = al[2] || 'latest'; }
    const cur = placed.get(name);
    if (cur && !al && require('../android/nodejs/mcplib.js').satisfies(cur.version, rng)) return;
    if (cur && al && cur.real === real) return;
    const meta = await resolveVer(real, rng);
    const base = cur ? parent : '';
    const dir = (base ? base + '/' : '') + 'node_modules/' + name;
    if (!meta.dist || !meta.dist.integrity || !meta.dist.integrity.startsWith('sha512-')) throw new Error('No sha512 checksum for ' + name + '@' + meta.version);
    if (!cur) placed.set(name, { version: meta.version, dir, real });
    files.push({ name, version: meta.version, path: dir, tarball: meta.dist.tarball, integrity: meta.dist.integrity, scripts: Object.keys(meta.scripts || {}).filter((s) => /^(pre|post)?install$/.test(s)), engines: (meta.engines && meta.engines.node) || '' });
    for (const [n, r] of Object.entries(meta.dependencies || {})) await place(n, r, dir, depth + 1);
  }
  await place(spec.pkg, spec.version, '', 0);
  // verify what the registry told us, and keep a copy for review
  for (const f of files) {
    const buf = await get(f.tarball, true);
    if (sri(buf) !== f.integrity) throw new Error('Checksum mismatch for ' + f.name);
    if (reviewDir) untar(buf, path.join(reviewDir, spec.id, f.path));
  }
  const top = files[0];
  return { id: spec.id, title: spec.title, desc: spec.desc, pkg: spec.pkg, version: top.version, bin: spec.bin || null, args: spec.args || [], env: spec.env || {}, fsRoots: spec.fsRoots || [], net: !!spec.net, tools: spec.tools || [], files };
}

(async () => {
  const out = { made: new Date().toISOString(), servers: {} };
  for (const s of SERVERS) { process.stderr.write('lock ' + s.pkg + '\n'); out.servers[s.id] = await build(s); }
  fs.writeFileSync(path.join(__dirname, '../android/nodejs/mcp-lock.json'), JSON.stringify(out, null, 1));
  for (const s of Object.values(out.servers)) console.log(s.id, s.version, 'needs newer node than 18: ' + (s.files.filter((f) => /(>=|\^)\s*(19|2\d)/.test(f.engines)).map((f) => f.name + ' ' + f.engines).join(', ') || 'none') + ';', s.files.length + ' packages', 'install scripts: ' + (s.files.filter((f) => f.scripts.length).map((f) => f.name).join(', ') || 'none'));
})().catch((e) => { console.error(e); process.exit(1); });
