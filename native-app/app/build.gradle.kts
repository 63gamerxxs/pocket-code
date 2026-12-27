plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
  id("org.jetbrains.kotlin.plugin.compose")
}
android {
  namespace = "com.nexaai.app"
  compileSdk = 36
  defaultConfig { applicationId = "com.nexaai.app"; minSdk = 26; targetSdk = 36; versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1; versionName = "1.0" }
  // The built-in FreeLLMAPI engine is added only when CI has prepared libnode (see .github/workflows/native.yml).
  val libnode = File(rootDir.parentFile, "build/libnode")
  if (File(libnode, "bin/arm64-v8a/libnode.so").exists()) {
    ndkVersion = "26.1.10909125"
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    defaultConfig { ndk { abiFilters += listOf("arm64-v8a") }; externalNativeBuild { cmake { arguments += listOf("-DLIBNODE=${libnode.absolutePath}", "-DANDROID_STL=c++_shared") } } }
  }
  packaging {
    jniLibs { useLegacyPackaging = true }
    resources { excludes += setOf("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST", "META-INF/AL2.0", "META-INF/LGPL2.1", "plugin.properties", "about.html", "META-INF/versions/**") }
  }
  buildFeatures { compose = true }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
  signingConfigs {
    create("release") {
      val ks = System.getenv("KEYSTORE_FILE")
      if (ks != null) { storeFile = file(ks); storePassword = System.getenv("KEYSTORE_PASS"); keyAlias = System.getenv("KEY_ALIAS"); keyPassword = System.getenv("KEY_PASS") }
    }
  }
  buildTypes {
    release {
      isMinifyEnabled = false
      if (System.getenv("KEYSTORE_FILE") != null) signingConfig = signingConfigs.getByName("release")
    }
  }
}
dependencies {
  implementation(platform("androidx.compose:compose-bom:2024.12.01"))
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.material:material-icons-core")
  implementation("androidx.activity:activity-compose:1.9.2")
  implementation("androidx.core:core-ktx:1.13.1")
  implementation("com.squareup.okhttp3:okhttp:4.12.0")
  implementation("androidx.camera:camera-core:1.3.4")
  implementation("androidx.camera:camera-camera2:1.3.4")
  implementation("androidx.camera:camera-lifecycle:1.3.4")
  implementation("androidx.camera:camera-view:1.3.4")
  implementation("com.alphacephei:vosk-android:0.3.47@aar")
  implementation("net.java.dev.jna:jna:5.13.0@aar")
  implementation("org.eclipse.jgit:org.eclipse.jgit:5.13.3.202401111512-r")
  implementation("org.slf4j:slf4j-nop:1.7.36")
}
