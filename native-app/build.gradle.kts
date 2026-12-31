plugins {
  id("com.android.application") version "8.9.3" apply false
  id("org.jetbrains.kotlin.android") version "2.0.20" apply false
  id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
  // Chaquopy: a real Python interpreter compiled into the app at build time (MIT licensed, free since v12).
  // Unlike a downloaded shell/rootfs, this is ordinary compiled native code shipped inside the APK, so it
  // isn't blocked by Android's W^X restriction on executing downloaded files, and it isn't dynamic code
  // execution under Google Play policy either.
  id("com.chaquo.python") version "17.2.0" apply false
}
