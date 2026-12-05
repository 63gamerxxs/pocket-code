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
  packaging { jniLibs { useLegacyPackaging = true } }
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
  implementation(platform("androidx.compose:compose-bom:2024.09.00"))
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.material:material-icons-core")
  implementation("androidx.activity:activity-compose:1.9.2")
  implementation("androidx.core:core-ktx:1.13.1")
  implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
