import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val configuredApiBaseUrl = providers.gradleProperty("TANDEM_API_BASE_URL")
    .orElse(providers.environmentVariable("TANDEM_API_BASE_URL")).orElse("")
val firebaseAppId = providers.gradleProperty("TANDEM_FIREBASE_APP_ID")
    .orElse(providers.environmentVariable("TANDEM_FIREBASE_APP_ID")).orElse("")
val firebaseApiKey = providers.gradleProperty("TANDEM_FIREBASE_API_KEY")
    .orElse(providers.environmentVariable("TANDEM_FIREBASE_API_KEY")).orElse("")
val firebaseProjectId = providers.gradleProperty("TANDEM_FIREBASE_PROJECT_ID")
    .orElse(providers.environmentVariable("TANDEM_FIREBASE_PROJECT_ID")).orElse("")
val firebaseSenderId = providers.gradleProperty("TANDEM_FIREBASE_SENDER_ID")
    .orElse(providers.environmentVariable("TANDEM_FIREBASE_SENDER_ID")).orElse("")
val androidKeystorePath = providers.gradleProperty("TANDEM_ANDROID_KEYSTORE_PATH")
    .orElse(providers.environmentVariable("TANDEM_ANDROID_KEYSTORE_PATH")).orElse("")
val androidKeystorePassword = providers.gradleProperty("TANDEM_ANDROID_KEYSTORE_PASSWORD")
    .orElse(providers.environmentVariable("TANDEM_ANDROID_KEYSTORE_PASSWORD")).orElse("")
val androidKeyAlias = providers.gradleProperty("TANDEM_ANDROID_KEY_ALIAS")
    .orElse(providers.environmentVariable("TANDEM_ANDROID_KEY_ALIAS")).orElse("")
val androidKeyPassword = providers.gradleProperty("TANDEM_ANDROID_KEY_PASSWORD")
    .orElse(providers.environmentVariable("TANDEM_ANDROID_KEY_PASSWORD")).orElse("")
// Staged auto-update needs a version code that only ever climbs: Android
// only installs an APK over the existing app when its versionCode is
// higher. CI passes -PTANDEM_VERSION_CODE=<commit count on main> and
// -PTANDEM_VERSION_NAME=1.0.<count> for every published build; local builds
// keep the 1 / 1.0.0 defaults and are never published.
val tandemVersionCode = providers.gradleProperty("TANDEM_VERSION_CODE")
    .orElse(providers.environmentVariable("TANDEM_VERSION_CODE"))
    .map { raw ->
        val parsed = raw.trim().toIntOrNull()
        require(parsed != null && parsed > 0) { "TANDEM_VERSION_CODE must be a positive integer, was: $raw" }
        parsed
    }
    .orElse(1)
val tandemVersionName = providers.gradleProperty("TANDEM_VERSION_NAME")
    .orElse(providers.environmentVariable("TANDEM_VERSION_NAME"))
    .map { it.trim() }
    .orElse("1.0.0")
val productionApiDefault = "https://tandem-35h5.onrender.com/"
val releaseApiBaseUrl = providers.provider { configuredApiBaseUrl.get().trim().ifBlank { productionApiDefault } }
// Debug builds must opt in to a non-production endpoint. A placeholder keeps
// Gradle configuration and IDE sync possible, while the debug build tasks
// below reject it unless TANDEM_API_BASE_URL is explicitly configured.
val debugApiBaseUrl = providers.provider {
    configuredApiBaseUrl.get().trim().ifBlank { "https://debug-api-required.invalid/" }
}
val escapedDebugApiBaseUrl = debugApiBaseUrl.get().replace("\\", "\\\\").replace("\"", "\\\"")
val escapedReleaseApiBaseUrl = releaseApiBaseUrl.get().replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.tandem.mobile"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.tandem.mobile"
        minSdk = 26
        targetSdk = 35
        versionCode = tandemVersionCode.get()
        versionName = tandemVersionName.get()
        buildConfigField("String", "API_BASE_URL", "\"$escapedReleaseApiBaseUrl\"")
        buildConfigField("String", "FIREBASE_APP_ID", "\"${firebaseAppId.get()}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${firebaseApiKey.get()}\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${firebaseProjectId.get()}\"")
        buildConfigField("String", "FIREBASE_SENDER_ID", "\"${firebaseSenderId.get()}\"")
    }
    signingConfigs {
        create("release") {
            if (androidKeystorePath.get().isNotBlank()) storeFile = file(androidKeystorePath.get())
            storePassword = androidKeystorePassword.get().takeIf(String::isNotBlank)
            keyAlias = androidKeyAlias.get().takeIf(String::isNotBlank)
            keyPassword = androidKeyPassword.get().takeIf(String::isNotBlank)
        }
    }
    buildTypes {
        debug { buildConfigField("String", "API_BASE_URL", "\"$escapedDebugApiBaseUrl\"") }
        release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"); signingConfig = signingConfigs.getByName("release"); buildConfigField("String", "API_BASE_URL", "\"$escapedReleaseApiBaseUrl\"") }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

val debugEndpointRequiredTasks = setOf(
    "preDebugBuild",
    "testDebugUnitTest",
    "lintDebug",
    "connectedDebugAndroidTest",
    "assembleDebug",
    "bundleDebug"
)
tasks.configureEach {
    if (name in debugEndpointRequiredTasks) {
        doFirst {
            val endpoint = configuredApiBaseUrl.get().trim()
            val uri = runCatching { URI(endpoint) }.getOrNull()
            require(uri != null && !uri.host.isNullOrBlank()) {
                "Debug builds require an explicit non-production TANDEM_API_BASE_URL. Use a test/staging HTTPS URL or a local development URL."
            }
            val host = uri!!.host.lowercase()
            val isLocalHttp = uri.scheme.equals("http", ignoreCase = true) &&
                (host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2" ||
                    host.matches(Regex("192\\.168\\.0\\.(?:[0-9]{1,3})")))
            require(uri.scheme.equals("https", ignoreCase = true) || isLocalHttp) {
                "Debug API URLs must use HTTPS, except for supported local development hosts."
            }
            require(!host.equals(URI(productionApiDefault).host, ignoreCase = true)) {
                "Debug builds cannot target the production TANDEM API. Configure a test/staging or local API URL."
            }
        }
    }
}

tasks.configureEach {
    if (name == "assembleRelease" || name == "bundleRelease") {
        doFirst {
            val endpoint = releaseApiBaseUrl.get().trim()
            val uri: URI? = runCatching { URI(endpoint) }.getOrNull()
            require(uri != null && uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
                "Release builds require a deployed HTTPS backend URL (default: tandem-production-68310957.up.railway.app); override with TANDEM_API_BASE_URL when needed."
            }
            require(!uri!!.host.equals("localhost", ignoreCase = true)
                    && !uri.host.equals("configuration-required.invalid", ignoreCase = true)
                    && !uri.host.matches(Regex("(?:127\\.|10\\.|192\\.168\\.|172\\.(?:1[6-9]|2[0-9]|3[01])\\.).*"))) {
                "Release builds cannot target localhost, a placeholder, or a private LAN address."
            }
            require(firebaseAppId.get().isNotBlank() && firebaseApiKey.get().isNotBlank()
                    && firebaseProjectId.get().isNotBlank() && firebaseSenderId.get().isNotBlank()) {
                "Release builds require TANDEM_FIREBASE_APP_ID, TANDEM_FIREBASE_API_KEY, TANDEM_FIREBASE_PROJECT_ID, and TANDEM_FIREBASE_SENDER_ID."
            }
            require(androidKeystorePath.get().isNotBlank() && androidKeystorePassword.get().isNotBlank()
                    && androidKeyAlias.get().isNotBlank() && androidKeyPassword.get().isNotBlank()) {
                "Release APKs must be signed with TANDEM_ANDROID_KEYSTORE_PATH, TANDEM_ANDROID_KEYSTORE_PASSWORD, TANDEM_ANDROID_KEY_ALIAS, and TANDEM_ANDROID_KEY_PASSWORD."
            }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.8")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.3")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("com.google.firebase:firebase-messaging:24.1.1")
    // Free live-location stack (no key, no billing): MapLibre vector map
    // with OpenFreeMap tiles, and the Fused Location Provider for steadier
    // fixes with a LocationManager fallback when Play services is absent.
    // Versions are pinned for this project's Kotlin 2.0.21 compiler:
    // play-services-location 21.4.0 ships Kotlin 2.3 metadata and broke
    // the build, while 21.3.0 carries Kotlin 1.9 metadata; MapLibre
    // 11.11.0 depends on kotlin-stdlib 2.0.20.
    implementation("org.maplibre.gl:android-sdk:11.11.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
