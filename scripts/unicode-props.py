#!/usr/bin/env python3
"""The phone's Node (nodejs-mobile) has no Unicode property tables, so any regex with \\p{...} fails to parse.
Rewrites every \\p{X} / \\P{X} in the JavaScript files under a folder into plain character ranges (close approximations)."""
import os, re, sys

LET = r'A-Za-z\u00AA\u00B5\u00BA\u00C0-\u00D6\u00D8-\u00F6\u00F8-\u02FF\u0370-\u1FFF\u2C00-\uD7FF\uF900-\uFFDC'
SETS = {
  'L': LET, 'Lu': r'A-Z\u00C0-\u00D6\u00D8-\u00DE', 'Ll': r'a-z\u00DF-\u00F6\u00F8-\u00FF',
  'N': r'0-9\u0660-\u0669', 'Nl': r'\u2160-\u2188',
  'IDC': LET + r'0-9_\u0300-\u036F',
  'Z': r'\u0020\u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000',
  'P': r'\x21-\x2F\x3A-\x40\x5B-\x60\x7B-\x7E\u00A1-\u00BF\u2010-\u2027\u2030-\u205E\u3001-\u3003',
  'S': r'\x24\x2B\x3C-\x3E\x5E\x60\x7C\x7E\u00A2-\u00A9\u00AC\u00AE-\u00B1\u00B4\u00B8\u00D7\u00F7\u02C2-\u02C5\u20A0-\u20BF\u2100-\u214F\u2190-\u23FF\u2500-\u27BF\u2900-\u2BFF',
  'C': r'\x00-\x1F\x7F-\x9F\u200B-\u200F\u202A-\u202E\u2060-\u2064\uFEFF',
  'M': r'\u0300-\u036F\u1AB0-\u1AFF\u20D0-\u20FF\uFE00-\uFE0F',
  'E': r'\u00A9\u00AE\u203C\u2049\u2122\u2139\u2190-\u21FF\u231A-\u23FF\u24C2\u25AA-\u25FE\u2600-\u27BF\u2934\u2935\u2B05-\u2B55\u3030\u303D\u3297\u3299\uFE0F\u200D\u{1F000}-\u{1FAFF}',
  'EC': r'0-9#*\u200D\u20E3\uFE0F\u{1F1E6}-\u{1F1FF}\u{1F3FB}-\u{1F3FF}\u{E0020}-\u{E007F}',
  'HAN': r'\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF',
}
ALIAS = {}
for k, names in {
  'L': 'L Letter Alphabetic Alpha ID_Start XID_Start Lo Lm Lt Cased_Letter Script=Latin sc=Latin Script_Extensions=Latin scx=Latin Latin',
  'Lu': 'Lu Uppercase_Letter Uppercase Upper', 'Ll': 'Ll Lowercase_Letter Lowercase Lower',
  'N': 'N Number Nd Decimal_Number digit No', 'Nl': 'Nl Letter_Number',
  'IDC': 'ID_Continue XID_Continue IDC XIDC',
  'Z': 'Z Separator Zs Space_Separator Zl Zp White_Space space',
  'P': 'P Punctuation punct Pd Ps Pe Pi Pf Pc Po', 'S': 'S Symbol Sm Sc Sk So',
  'C': 'C Other Cc Control cntrl Cf Format Cn Co Cs', 'M': 'M Mark Mn Mc Me Combining_Mark',
  'E': 'Extended_Pictographic Emoji Emoji_Presentation Emoji_Modifier Emoji_Modifier_Base', 'EC': 'Emoji_Component',
  'HAN': 'Script=Han sc=Han Script_Extensions=Han scx=Han Han',
}.items():
  for n in names.split(): ALIAS[n] = k

def norm(name):
  n = name.replace('General_Category=', '').replace('gc=', '').replace('Script_Extensions=', 'Script_Extensions=')
  return ALIAS.get(n) or ALIAS.get(n.split('=')[-1]) or 'L'

PROP = re.compile(r'(\\{1,2})([pP])\{([^}]*)\}')

def inside_class(s, pos):
  # count unescaped [ and ] on the current line before pos
  start = s.rfind('\n', 0, pos) + 1
  depth = 0; i = start
  while i < pos:
    c = s[i]
    if c == '\\': i += 2; continue
    if c == '[': depth = 1
    elif c == ']': depth = 0
    i += 1
  return depth == 1

def fix(s):
  out = []; last = 0; n = 0
  for m in PROP.finditer(s):
    bs, neg, name = m.group(1), m.group(2) == 'P', m.group(3)
    body = SETS[norm(name)]
    # emit backslash sequences with the same number of backslashes as the source (string vs literal form)
    body = re.sub(r'\\(x[0-9A-Fa-f]{2}|u\{[0-9A-Fa-f]+\}|u[0-9A-Fa-f]{4})', lambda k: bs + k.group(1), body)
    if inside_class(s, m.start()): rep = body
    else: rep = ('[^' if neg else '[') + body + ']'
    out.append(s[last:m.start()]); out.append(rep); last = m.end(); n += 1
  out.append(s[last:])
  return ''.join(out), n

def main(root):
  files = total = 0
  for d, _, fs in os.walk(root):
    for f in fs:
      if f.endswith(('.js', '.mjs', '.cjs')):
        p = os.path.join(d, f)
        try: s = open(p, encoding='utf8').read()
        except Exception: continue
        if '\\p{' not in s and '\\P{' not in s: continue
        t, n = fix(s)
        if n: open(p, 'w', encoding='utf8').write(t); files += 1; total += n
  print('rewrote %d property escapes in %d files' % (total, files))

if __name__ == '__main__':
  main(sys.argv[1])
