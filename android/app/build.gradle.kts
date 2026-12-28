plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val apiBaseUrl = providers.environmentVariable("VOICE_API_BASE_URL")
    .orElse(providers.gradleProperty("VOICE_API_BASE_URL"))
    .orNull?.trim()?.trimEnd('/') ?: "https://eldzit-full-code.onrender.com"
val escapedApiBaseUrl = apiBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.studyvoice.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.studyvoice.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "API_BASE_URL", "\"$escapedApiBaseUrl\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }
        release { isMinifyEnabled = false }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
}

// Release APKs must not silently ship with an unset or non-HTTPS endpoint.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
        val parsed = runCatching { java.net.URI(apiBaseUrl) }.getOrNull()
        if (parsed == null || !parsed.scheme.equals("https", ignoreCase = true) || parsed.host.isNullOrBlank() || parsed.rawUserInfo != null || parsed.rawQuery != null || parsed.rawFragment != null || parsed.host.endsWith(".invalid")) {
            throw GradleException("VOICE_API_BASE_URL must be configured as a public HTTPS URL before building a release APK")
        }
    }
}
