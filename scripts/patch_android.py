#!/usr/bin/env python3
"""Patches the project made by `tauri android init` so it can run Node inside the app."""
import re, shutil, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
gen = root / 'src-tauri' / 'gen' / 'android'
app = gen / 'app'
if not app.exists(): sys.exit('Run `npx tauri android init` first')
pkg = root / 'android'
java = app / 'src/main/java/com/pocketcode/app'; java.mkdir(parents=True, exist_ok=True)
shutil.copy(pkg / 'MainActivity.kt', java / 'MainActivity.kt'); shutil.copy(pkg / 'NodeBridge.kt', java / 'NodeBridge.kt')
cpp = app / 'src/main/cpp'; cpp.mkdir(parents=True, exist_ok=True)
for f in ('CMakeLists.txt', 'native-lib.cpp'): shutil.copy(pkg / 'native' / f, cpp / f)
lib = app / 'libnode'; shutil.rmtree(lib, ignore_errors=True); shutil.copytree(root / 'build/libnode', lib)
assets = app / 'src/main/assets'; assets.mkdir(parents=True, exist_ok=True); shutil.copy(root / 'build/nodejs-project.zip', assets / 'nodejs-project.zip')

m = app / 'src/main/AndroidManifest.xml'; t = m.read_text()
# The app loads its own server over http://127.0.0.1. Tauri's template sets this to a placeholder that is "false" in release builds, so overwrite it.
t, n = re.subn(r'android:usesCleartextTraffic="[^"]*"', 'android:usesCleartextTraffic="true"', t)
if not n: t = t.replace('<application', '<application android:usesCleartextTraffic="true"', 1)
m.write_text(t)

g = app / 'build.gradle.kts'; t = g.read_text()
if 'externalNativeBuild' not in t:
    t = re.sub(r'defaultConfig\s*\{', 'defaultConfig {\n        ndk { abiFilters += listOf("arm64-v8a") }\n        externalNativeBuild { cmake { arguments += listOf("-DANDROID_STL=c++_shared") } }', t, 1)
    t = re.sub(r'android\s*\{', 'android {\n    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }\n    sourceSets["main"].jniLibs.srcDir("libnode/bin")\n    packaging { jniLibs { useLegacyPackaging = true } }', t, 1)
    g.write_text(t)
print('patched', gen)
