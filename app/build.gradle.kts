import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.bicky911.bitperfectplayer"
    // Stable API-37 platform is android-37.2; Compose 1.13 AAR metadata
    // requires compiling against android-37.1 or later.
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.bicky911.bitperfectplayer"
        // Route B needs a modern, well-behaved USB host stack; see ROADMAP.md decision log.
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-dev"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            // Uncompressed .so files keep their 16 KB page alignment in the APK.
            // Required for Android 15+ devices with 16 KB page sizes.
            useLegacyPackaging = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.kotlinx.coroutines.android)

    // Route B engine: usbdac (GPL-3.0), Rust USB Audio Class driver + Kotlin API.
    // Two ways to wire it — see README "Development setup":
    // 1) GitHub Packages (canonical): uncomment after adding gpr.user / gpr.token
    //    to ~/.gradle/gradle.properties and the repo block in settings.gradle.kts.
    // implementation(libs.usbdac)
    // 2) Local AAR: download usbdac-0.2.6.aar from the usbdac releases into
    //    app/libs/ — it is picked up automatically when present.
    if (file("libs/usbdac-0.2.6.aar").exists()) {
        implementation(files("libs/usbdac-0.2.6.aar"))
    }
}
