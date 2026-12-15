'use strict';
// Shared helpers for Nexa's local MCP host: registry download, checksum, tar.gz extraction, and (for the lock generator only) npm range resolving.
// Nothing here runs a downloaded package. It only fetches and unpacks files.
const https = require('https'), fs = require('fs'), path = require('path'), zlib = require('zlib'), crypto = require('crypto');

function get(url, bin) {
  return new Promise((resolve, reject) => {
    if (!/^https:\/\/registry\.npmjs\.org\//.test(url)) return reject(new Error('Only registry.npmjs.org is allowed'));
    const req = https.get(url, { headers: { 'user-agent': 'nexa-mcp', accept: bin ? '*/*' : 'application/vnd.npm.install-v1+json' } }, (r) => {
      if (r.statusCode !== 200) { r.resume(); return reject(new Error('HTTP ' + r.statusCode + ' for ' + url)); }
      const ch = []; let size = 0;
      r.on('data', (d) => { size += d.length; if (size > 40e6) r.destroy(new Error('Download too large')); else ch.push(d); });
      r.on('end', () => resolve(Buffer.concat(ch)));
      r.on('error', reject);
    });
    req.on('error', reject); req.setTimeout(60000, () => req.destroy(new Error('Download timed out')));
  });
}

const sri = (buf) => 'sha512-' + crypto.createHash('sha512').update(buf).digest('base64');

function untar(buf, dest) {
  const tar = zlib.gunzipSync(buf); let off = 0, longName = null, pax = {}, files = 0;
  const str = (b, s, l) => { const e = b.indexOf(0, s); return b.toString('utf8', s, e >= 0 && e < s + l ? e : s + l); };
  const root = path.resolve(dest);
  while (off + 512 <= tar.length) {
    const h = tar.subarray(off, off + 512); if (h.every((x) => x === 0)) break;
    let name = str(h, 0, 100); const size = parseInt(str(h, 124, 12).trim() || '0', 8), type = String.fromCharCode(h[156] || 48), prefix = str(h, 345, 155);
    if (prefix) name = prefix + '/' + name;
    const data = tar.subarray(off + 512, off + 512 + size); off += 512 + Math.ceil(size / 512) * 512;
    if (type === 'L') { longName = str(data, 0, data.length); continue; }
    if (type === 'x') { for (const m of data.toString('utf8').matchAll(/\d+ (\w+)=([^\n]*)\n/g)) pax[m[1]] = m[2]; continue; }
    if (type === 'g') continue;
    if (longName) { name = longName; longName = null; } if (pax.path) name = pax.path; pax = {};
    const rel = name.split('/').slice(1).join('/'); if (!rel) continue;
    const out = path.resolve(root, rel); if (out !== root && !out.startsWith(root + path.sep)) continue; // never write outside
    if (type === '5') fs.mkdirSync(out, { recursive: true });
    else if (type === '0' || type === '\0' || type === '7') { fs.mkdirSync(path.dirname(out), { recursive: true }); fs.writeFileSync(out, data); files++; }
    // links and devices are ignored on purpose
  }
  return files;
}

// ---- npm ranges (lock generator only)
const parse = (v) => { const m = /^v?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?/.exec(String(v).trim()); return m ? [+m[1], +(m[2] || 0), +(m[3] || 0), m[4] || ''] : null; };
const cmp = (a, b) => { for (let i = 0; i < 3; i++) if (a[i] !== b[i]) return a[i] < b[i] ? -1 : 1; if (a[3] === b[3]) return 0; if (!a[3]) return 1; if (!b[3]) return -1; return a[3] < b[3] ? -1 : 1; };
function comp(c) {
  c = c.trim(); if (c === '' || c === '*' || c === 'x' || c === 'latest') return () => true;
  let m;
  if ((m = /^\^(.+)$/.exec(c))) { const b = parse(m[1]); return (v) => cmp(v, b) >= 0 && (b[0] > 0 ? v[0] === b[0] : b[1] > 0 ? v[0] === 0 && v[1] === b[1] : v[0] === 0 && v[1] === 0 && v[2] === b[2]); }
  if ((m = /^~(.+)$/.exec(c))) { const b = parse(m[1]); return (v) => cmp(v, b) >= 0 && v[0] === b[0] && v[1] === b[1]; }
  if ((m = /^(>=|<=|>|<|=)(.+)$/.exec(c))) { const b = parse(m[2]); return (v) => { const r = cmp(v, b); return m[1] === '>=' ? r >= 0 : m[1] === '<=' ? r <= 0 : m[1] === '>' ? r > 0 : m[1] === '<' ? r < 0 : r === 0; }; }
  const p = c.split('.'); if (p.length < 3 || p.some((x) => x === 'x' || x === '*')) return (v) => p.every((x, i) => x === 'x' || x === '*' || +x === v[i]);
  const b = parse(c); return (v) => cmp(v, b) === 0;
}
function satisfies(ver, range) {
  const v = parse(ver); if (!v) return false;
  try {
  return String(range || '*').split('||').some((alt) => {
    let a = alt.trim(); const h = /^(\S+)\s+-\s+(\S+)$/.exec(a); if (h) a = '>=' + h[1] + ' <=' + h[2];
    a = a.replace(/(>=|<=|>|<|=|\^|~)\s+/g, '$1');
    return a.split(/\s+/).filter(Boolean).every((c) => comp(c)(v));
  });
  } catch (e) { throw new Error('Cannot read version range "' + range + '"'); }
}
const packuments = new Map();
async function packument(name) {
  if (!packuments.has(name)) packuments.set(name, JSON.parse((await get('https://registry.npmjs.org/' + name.replace('/', '%2f'))).toString()));
  return packuments.get(name);
}
async function resolveVer(name, range) {
  const p = await packument(name); const tags = p['dist-tags'] || {};
  if (range && tags[range]) return p.versions[tags[range]];
  if (!range || range === '*' || range === 'latest') return p.versions[tags.latest];
  const ok = Object.keys(p.versions).filter((v) => !parse(v)[3] && satisfies(v, range)).sort((a, b) => cmp(parse(a), parse(b)));
  const v = ok.pop(); if (!v) throw new Error('No version of ' + name + ' matches ' + range); return p.versions[v];
}

module.exports = { get, sri, untar, satisfies, resolveVer };
