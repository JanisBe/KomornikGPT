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
val androidVersionCode = providers.environmentVariable("KOMORNIK_ANDROID_VERSION_CODE").orElse("2").get().toInt()
val releaseNumber = androidVersionCode - 2
require(releaseNumber >= 0) { "KOMORNIK_ANDROID_VERSION_CODE musi wynosić co najmniej 2." }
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
        testInstrumentationRunner = "com.janis.komornikgpt.android.BackendIntegration"
        minSdk = 26
        targetSdk = 36
        versionCode = androidVersionCode
        versionName = "0.3.$releaseNumber"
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
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (releaseStore.isPresent) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }
}

dependencies {
    implementation(libs.zxing)
    implementation(libs.activity.compose)
    implementation(libs.credentials.core)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    implementation(libs.material3)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.runtime)
    testImplementation(libs.junit)
}
