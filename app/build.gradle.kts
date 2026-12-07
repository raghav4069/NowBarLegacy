import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ksFile = rootProject.file("keystore.properties")

android {
    namespace = "com.nowbar.legacy"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.nowbar.legacy"
        minSdk = 29
        targetSdk = 29          // matches the Galaxy J8 (Android 10); sideload only
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (ksFile.exists()) {
            create("release") {
                val p = Properties().apply { ksFile.inputStream().use { load(it) } }
                storeFile = file(p["storeFile"] as String)
                storePassword = p["storePassword"] as String
                keyAlias = p["keyAlias"] as String
                keyPassword = p["keyPassword"] as String
            }
        }
    }

    buildTypes {
        debug { isDebuggable = true }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Falls back to the debug key if no keystore.properties, so the APK is still installable.
            signingConfig = if (ksFile.exists()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

// Deliberately no third-party dependencies: framework APIs only, to keep RAM/APK size small.
