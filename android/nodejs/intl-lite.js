'use strict';
// nodejs-mobile is built without ICU, so the global Intl object does not exist and FreeLLMAPI crashes
// at start ("Intl is not defined"). This adds the small part FreeLLMAPI uses: DateTimeFormat with a
// time zone, giving year, month, day and hour. It knows UTC and a few common zones; others throw
// RangeError, which FreeLLMAPI treats as "unknown time zone" and falls back to UTC.
if (typeof globalThis.Intl === 'undefined') {
  const US = { 'America/Los_Angeles': -8, 'America/Denver': -7, 'America/Chicago': -6, 'America/New_York': -5 };
  const FIXED = { UTC: 0, GMT: 0, 'Etc/UTC': 0, 'Asia/Manila': 8, 'Asia/Shanghai': 8, 'Asia/Singapore': 8, 'Asia/Hong_Kong': 8, 'Asia/Tokyo': 9, 'Asia/Seoul': 9, 'Asia/Kolkata': 5.5, 'Asia/Dubai': 4 };
  const nthSunday = (y, m, n) => { const first = new Date(Date.UTC(y, m, 1)).getUTCDay(); return 1 + ((7 - first) % 7) + (n - 1) * 7; };
  const offsetHours = (zone, ms) => {
    if (zone in FIXED) return FIXED[zone];
    if (zone in US) {
      const std = US[zone], y = new Date(ms).getUTCFullYear();
      const start = Date.UTC(y, 2, nthSunday(y, 2, 2), 2 - std);
      const end = Date.UTC(y, 10, nthSunday(y, 10, 1), 2 - (std + 1));
      return ms >= start && ms < end ? std + 1 : std;
    }
    throw new RangeError('Invalid time zone specified: ' + zone);
  };
  class DateTimeFormat {
    constructor(locale, opts) {
      this.o = opts || {};
      this.zone = this.o.timeZone || 'UTC';
      offsetHours(this.zone, 0); // throws for unknown zones
    }
    formatToParts(d) {
      const ms = d instanceof Date ? d.getTime() : (d === undefined ? Date.now() : Number(d));
      const t = new Date(ms + offsetHours(this.zone, ms) * 3600000);
      const parts = [];
      const o = this.o;
      if (o.year) parts.push({ type: 'year', value: String(t.getUTCFullYear()) });
      if (o.month) parts.push({ type: 'month', value: String(t.getUTCMonth() + 1) });
      if (o.day) parts.push({ type: 'day', value: String(t.getUTCDate()) });
      if (o.hour) parts.push({ type: 'hour', value: String(t.getUTCHours()) });
      if (!parts.length) parts.push({ type: 'year', value: String(t.getUTCFullYear()) }, { type: 'month', value: String(t.getUTCMonth() + 1) }, { type: 'day', value: String(t.getUTCDate()) });
      return parts;
    }
    format(d) { return this.formatToParts(d).map((p) => p.value).join('/'); }
    resolvedOptions() { return { locale: 'en-US', timeZone: this.zone }; }
  }
  class NumberFormat { constructor(l, o) { this.o = o || {}; } format(n) { return String(n); } }
  class Collator { compare(a, b) { return a < b ? -1 : a > b ? 1 : 0; } }
  globalThis.Intl = { DateTimeFormat, NumberFormat, Collator, getCanonicalLocales: (l) => [].concat(l || []) };
}

// Node without ICU rejects `new TextDecoder(enc, { fatal: true })`, which the jose library does on start.
// Accept the option and decode leniently instead (invalid bytes become U+FFFD rather than throwing).
try {
  const Native = globalThis.TextDecoder;
  let needs = false;
  try { new Native('utf-8', { fatal: true }); } catch (_) { needs = true; }
  if (needs) {
    const Lenient = class TextDecoder extends Native {
      constructor(enc, opts) { super(enc, opts ? Object.assign({}, opts, { fatal: false }) : opts); }
    };
    globalThis.TextDecoder = Lenient;
    try { require('util').TextDecoder = Lenient; } catch (_) {}
  }
} catch (_) {}
