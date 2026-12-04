#!/usr/bin/env bash
# Builds build/nodejs-project.zip (Pocket Code + FreeLLMAPI) and downloads libnode for Android.
# Needs: node/npm, git, curl, unzip, zip, python3. For native modules also the Android NDK (ANDROID_NDK_HOME).
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$PWD"
NODEJS_MOBILE_VERSION="${NODEJS_MOBILE_VERSION:-v18.20.4}"
FREELLM_REPO="${FREELLM_REPO:-https://github.com/tashfeenahmed/freellmapi.git}"
rm -rf build && mkdir -p build/nodejs-project

echo "== libnode ($NODEJS_MOBILE_VERSION)"
curl -fsSL -o build/libnode.zip "https://github.com/nodejs-mobile/nodejs-mobile/releases/download/${NODEJS_MOBILE_VERSION}/nodejs-mobile-${NODEJS_MOBILE_VERSION}-android.zip"
mkdir -p build/libnode && unzip -q build/libnode.zip -d build/libnode
# release layout: bin/<abi>/libnode.so and include/node/*.h (flatten one level if zipped inside a folder)
[ -d build/libnode/bin ] || { d=$(find build/libnode -maxdepth 2 -type d -name bin | head -1); mv "$(dirname "$d")"/* build/libnode/; }
ls build/libnode/bin

if [ -n "${NATIVE:-}" ]; then
  echo "== native app: FreeLLMAPI engine only"
  cp android/nodejs/main-native.js build/nodejs-project/main.js
  cp android/nodejs/freellm-entry.js build/nodejs-project/
else
  echo "== Pocket Code"
  cp -r pocket-code build/nodejs-project/pocket-code
  cp app-icon.png build/nodejs-project/pocket-code/public/logo.png
  cp android/nodejs/main.js android/nodejs/freellm-entry.js build/nodejs-project/
fi

echo "== FreeLLMAPI"
git clone --depth 1 "$FREELLM_REPO" build/freellm-src
cd build/freellm-src
npm install --no-audit --no-fund
npm run build --if-present
# find the compiled server entry
MAIN=""
for c in server/dist/index.js server/dist/server.js server/dist/app.js dist/index.js dist/server.js; do [ -f "$c" ] && MAIN="$c" && break; done
if [ -z "$MAIN" ]; then echo "Could not find the built FreeLLMAPI server. Files in server/:"; ls server server/dist 2>/dev/null || true; exit 1; fi
echo "server entry: $MAIN"
# let the app choose where the SQLite file lives (FREELLM_DB)
python3 - <<'PY'
import re,glob
hit=0
for f in glob.glob('server/dist/**/*.js',recursive=True):
    s=open(f,encoding='utf8').read()
    n=re.sub(r'new (\w+(?:\.default)?)\(((?:[^()]|\([^()]*\))*?)\)', lambda m: m.group(0) if 'FREELLM_DB' in m.group(0) or not re.search(r'(sqlite|Database)',m.group(1)) else 'new %s(process.env.FREELLM_DB || %s)'%(m.group(1),m.group(2)), s)
    if n!=s: open(f,'w',encoding='utf8').write(n); hit+=1; print('patched db path in',f)
if not hit: print('WARNING: could not find the database constructor. The database will use its default location, which may not be writable on Android.')
PY
npm prune --omit=dev --no-audit --no-fund || true

# native modules (better-sqlite3 etc) must be built for Android. UNVERIFIED recipe from the nodejs-mobile docs.
if [ -n "${ANDROID_NDK_HOME:-}" ]; then
  TC="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
  # sharp is optional in FreeLLMAPI (lazy-loaded, falls back to pass-through) and its src/binding.gyp needs node-addon-api, so skip it.
  for m in $(find . -name binding.gyp -not -path '*/node_modules/node-gyp/*' -not -path '*/node_modules/sharp/*' -exec dirname {} \;); do
    echo "building native module for android arm64: $m"
    ( cd "$m" && CC="$TC/aarch64-linux-android24-clang" CXX="$TC/aarch64-linux-android24-clang++" AR="$TC/llvm-ar" LINK="$TC/aarch64-linux-android24-clang++" \
      GYP_DEFINES="OS=android target_arch=arm64 host_os=linux android_ndk_path=$ANDROID_NDK_HOME" \
      npx --yes node-gyp rebuild --arch=arm64 --target_arch=arm64 --nodedir="$ROOT/build/libnode" --target="${NODEJS_MOBILE_VERSION#v}" ) || { echo "native build failed in $m"; exit 1; }
  done
fi
cd "$ROOT"
echo "{\"main\":\"$MAIN\"}" > build/nodejs-project/freellm-main.json
mkdir -p build/nodejs-project/freellmapi
( cd build/freellm-src && tar --exclude=.git --exclude='./test' --exclude='./server/test' --exclude='./server/src' --exclude=./docs --exclude=./desktop --exclude=client/src -cf - . ) | tar -xf - -C build/nodejs-project/freellmapi

P=build/nodejs-project/freellmapi
# ---- The phone's Node has no Unicode property tables: /[\p{L}\p{N}_]/u throws "Invalid property name". Rewrite to plain ranges.
echo "== Unicode property escapes found (before)"
grep -rhoE '\\{1,2}[pP]\{[A-Za-z_=]+\}' "$P" --include='*.js' --include='*.mjs' --include='*.cjs' 2>/dev/null | sort | uniq -c | sort -rn | head -20 || true
grep -rlE '\\{1,2}p\{' "$P" --include='*.js' --include='*.mjs' --include='*.cjs' 2>/dev/null | xargs -r perl -pi -e '
  1 while s/(\[[^\]\n]*?)\\{1,2}p\{(?:L|Letter|Alphabetic)\}/${1}A-Za-z\\u00C0-\\uFFFF/;
  1 while s/(\[[^\]\n]*?)\\{1,2}p\{(?:N|Nd|Number)\}/${1}0-9/;
  1 while s/(\[[^\]\n]*?)\\{1,2}p\{Lu\}/${1}A-Z\\u00C0-\\u00DE/;
  1 while s/(\[[^\]\n]*?)\\{1,2}p\{Ll\}/${1}a-z\\u00DF-\\u00FF/;
  s/\\{1,2}p\{(?:L|Letter|Alphabetic)\}/[A-Za-z\\u00C0-\\uFFFF]/g;
  s/\\{1,2}p\{(?:N|Nd|Number)\}/[0-9]/g;
' || true
echo "== Unicode property escapes left (after)"
grep -rhoE '\\{1,2}[pP]\{[A-Za-z_=]+\}' "$P" --include='*.js' --include='*.mjs' --include='*.cjs' 2>/dev/null | sort | uniq -c | sort -rn | head -10 || true

# ---- Trim what the phone never uses (same behaviour, smaller APK). Each step is safe to skip if it matches nothing.
P=build/nodejs-project/freellmapi; NM="$P/node_modules"
echo "== size before trimming"; du -sh build/nodejs-project; du -k -d4 "$P" | sort -rn | sed -n '1,30p'
# docs, type definitions, source maps inside node_modules
find "$NM" -type f \( -name '*.map' -o -name '*.d.ts' -o -name '*.d.mts' -o -name '*.d.cts' -o -name '*.md' -o -name '*.markdown' -o -name '*.tsbuildinfo' \) -delete || true
# test/docs/example folders that sit directly inside a package
find "$NM" -type d -regex '.*/node_modules/\(@[^/]*/\)?[^/]*/\(test\|tests\|__tests__\|docs\|example\|examples\|benchmark\|\.github\)' -prune -exec rm -rf {} + 2>/dev/null || true
# sharp (image resizing) ships a desktop libvips that cannot load on Android; the server already works without it
rm -rf "$NM/sharp" "$NM/@img"
# better-sqlite3: keep only the compiled .node file, drop the SQLite sources and build leftovers
for d in $(find "$NM" -type d -name better-sqlite3 -path '*node_modules/better-sqlite3'); do
  rm -rf "$d/deps" "$d/src" "$d/build/Release/obj" "$d/build/Release/obj.target" "$d/build/Release/.deps" "$d/build/deps" "$d/build/Release/test_extension.node"
done
# strip debug symbols from native modules
if [ -n "${ANDROID_NDK_HOME:-}" ]; then
  find "$P" -name '*.node' -exec "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded {} + 2>/dev/null || true
fi
echo "== size after trimming"; du -sh build/nodejs-project; du -k -d4 "$P" | sort -rn | sed -n '1,15p'
( cd build/nodejs-project && zip -qr9 ../nodejs-project.zip . )
ls -la build/nodejs-project.zip
