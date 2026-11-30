#!/usr/bin/env bash
# Builds the Android APK. Needs: Rust (with target aarch64-linux-android), Node 20+, JDK 17, Android SDK + NDK (ANDROID_HOME, NDK_HOME).
set -euo pipefail
cd "$(dirname "$0")/.."
rustup target add aarch64-linux-android
npm install --no-audit --no-fund
scripts/assemble-node.sh
npx tauri icon app-icon.png
[ -d src-tauri/gen/android ] || npx tauri android init
python3 scripts/patch_android.py
npx tauri android build --apk --target aarch64
find src-tauri/gen/android -name '*.apk' -print
