import java.net.URI

plugins {
    id("com.android.application") version "9.4.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20"
}

val productionUrl = "https://komornik.uno"
val debugUrl = providers.gradleProperty("komornikDebugUrl").orElse(productionUrl).get()
val debugUri = URI(debugUrl)
val releaseStore = providers.environmentVariable("KOMORNIK_ANDROID_KEYSTORE")
val releaseStorePassword = providers.environmentVariable("KOMORNIK_ANDROID_STORE_PASSWORD")
val releaseKeyAlias = providers.environmentVariable("KOMORNIK_ANDROID_KEY_ALIAS")
val releaseKeyPassword = providers.environmentVariable("KOMORNIK_ANDROID_KEY_PASSWORD")
val androidVersionCode = providers.environmentVariable("KOMORNIK_ANDROID_VERSION_CODE").orElse("2")
require(
    debugUri.scheme in listOf("https", "http") && debugUri.host != null &&
            debugUri.rawPath in listOf("", "/") && debugUri.rawQuery == null &&
            debugUri.rawFragment == null && debugUri.rawUserInfo == null
) { "komornikDebugUrl musi wskazywać adres HTTP(S) backendu bez ścieżki." }

android {
    namespace = "com.janis.komornikgpt.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.janis.komornikgpt.android"
        minSdk = 26
        targetSdk = 36
        versionCode = androidVersionCode.get().toInt()
        versionName = "0.2.0"
        buildConfigField("String", "BACKEND_URL", "\"$productionUrl\"")
        manifestPlaceholders["allowCleartext"] = false
    }

    if (releaseStore.isPresent) {
        signingConfigs.create("release") {
            storeFile = file(releaseStore.get())
            storePassword = releaseStorePassword.get()
            keyAlias = releaseKeyAlias.get()
            keyPassword = releaseKeyPassword.get()
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            buildConfigField("String", "BACKEND_URL", "\"$debugUrl\"")
            manifestPlaceholders["allowCleartext"] = debugUri.scheme == "http"
        }
        release {
            if (releaseStore.isPresent) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    implementation("androidx.compose.material3:material3-android:1.4.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-android:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose-android:2.11.0")
    testImplementation("junit:junit:4.13.2")
}
