# Pocket Code for Android (Tauri)

One APK that runs everything: the Tauri shell opens a webview, and inside the app a bundled Node (nodejs-mobile) runs
**Pocket Code on port 8080** and **FreeLLMAPI on port 3001**. No Termux needed.

## Build the APK (needs internet, so do it on GitHub)
1. Put this folder in a GitHub repo (the `pocket-code/` folder and `.github/` must be at the root).
2. Actions tab -> "Build Android APK" -> Run workflow (about 15 minutes).
3. Download `PocketCode-apk` and install `PocketCode.apk` (allow "install unknown apps").

Or on your own Linux PC: install Rust, Node 20, JDK 17, Android SDK + NDK, set `ANDROID_HOME` and `NDK_HOME`, run `scripts/build-apk.sh`.

## First run
- The first start unpacks files and can take about a minute. The splash screen waits for the server.
- Open Settings -> Keys. FreeLLMAPI's dashboard is at `http://127.0.0.1:3001` (the app has an "Open FreeLLMAPI dashboard" button there). Add your provider keys, copy the unified key, and paste it into Pocket Code as the FreeLLMAPI key. The address is already set.
- Data lives in the app's private storage and is removed if you uninstall the app. Use Settings -> export to back up.

## Honest limits (this was written without being able to compile it)
- **Untested build.** The Gradle/CMake patching (`scripts/patch_android.py`), the nodejs-mobile glue and the native SQLite build for FreeLLMAPI could not be run where this was written. Expect to fix one or two build errors; read the Actions log.
- **Node 18.** nodejs-mobile ships Node 18. FreeLLMAPI says Node 20+. If it crashes at start, `adb logcat -s PocketNode` shows why. Set `NODEJS_MOBILE_VERSION` in `scripts/assemble-node.sh` if a newer nodejs-mobile exists.
- **SQLite.** If FreeLLMAPI uses a native SQLite module, it is cross-built in `assemble-node.sh`. If it uses something else, that step may need changes. The database path is redirected with `FREELLM_DB`.
- **Commands and local connectors are off** on Android (no shell, no npx). Remote connectors, skills, plugins (zip, md, json) and chat work.
- **Background.** Android may pause the app when it is in the background for a long time. Keep it open for long jobs.
- Only 64-bit ARM phones (arm64-v8a) are built.
