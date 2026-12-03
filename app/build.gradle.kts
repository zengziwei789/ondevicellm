plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.ondevicellm.demo"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ondevicellm.demo"
        minSdk = 26 // GUESS: low enough for most test phones; raise if LiteRT-LM requires more.
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
        // Model selected on launch when present. Change it in gradle.properties (polish.defaultModel).
        val defaultModel = providers.gradleProperty("polish.defaultModel").getOrElse("")
        buildConfigField("String", "DEFAULT_MODEL", "\"$defaultModel\"")
        ndk {
            // LiteRT-LM ships arm64 native libraries; real phones only, no x86 emulator.
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        // Store bundled models uncompressed: faster first-run copy, and the file is already compact.
        noCompress += "litertlm"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":polish-core"))
    implementation(libs.litertlm.android)
}
