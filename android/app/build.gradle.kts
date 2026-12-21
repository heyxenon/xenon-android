plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.xenon"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.xenon"
        minSdk = 25
        targetSdk = 37
        // Release builds pass -Pbuild=<the release commit's time in minutes>.
        versionCode = providers.gradleProperty("build").orNull?.toInt() ?: 1
        versionName = "0.3.0" // x-release-please-version
        // 64-bit Arm phones and TVs, and 32-bit Arm for older Fire TVs. The speech, llama and echo
        // libraries are arm64 only. The library's own ABIs come from ANDROID_TARGET in core/libxenon/build.sh.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // side is the sideloaded build with everything; play keeps to Google Play's
    // rules (src/play/kotlin/dev/xenon/Flavor.kt). Each has its own id and link
    // scheme, so both install side by side and neither opens the other's links.
    flavorDimensions += "store"
    productFlavors {
        create("side") {
            dimension = "store"
            manifestPlaceholders["scheme"] = "xenon"
            buildConfigField("String", "SCHEME", "\"xenon\"")
        }
        create("play") {
            dimension = "store"
            applicationIdSuffix = ".play"
            manifestPlaceholders["scheme"] = "xenon-play"
            buildConfigField("String", "SCHEME", "\"xenon-play\"")
        }
    }

    // java.time came in Android 8; desugaring brings it to 7.1 (Fire TV).
    compileOptions { isCoreLibraryDesugaringEnabled = true }

    // llama-server for local models runs from nativeLibraryDir, beside its libraries.
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    // Built by core/libxenon/build.sh android, and android-store for play.
    // llama-server for local models: ../stage-llama.sh
    "sideImplementation"(files("libs/xenon.aar"))
    "playImplementation"(files("libs/xenon-store.aar"))
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(project(":shared"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("com.mikepenz:multiplatform-markdown-renderer-m3:0.46.0")
    implementation("org.jetbrains:markdown:0.7.18")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.browser:browser:1.10.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.core:core:1.18.0")
    // Play services bring Fragment 1.1.0, too old for the activity result API that lint checks in release builds.
    implementation("androidx.fragment:fragment:1.8.9")
    implementation("androidx.window:window:1.5.1")
    implementation("com.google.android.gms:play-services-auth-blockstore:16.4.0")
    implementation("com.google.android.gms:play-services-location:21.4.0")
    // Reads the Fire TV remote's pairing PIN on the device, with no Play services, which Fire OS lacks.
    implementation("com.google.mlkit:text-recognition:16.0.1")
    testImplementation("junit:junit:4.13.2")
    // The sideloaded build checks for updates once a day.
    "sideImplementation"("androidx.work:work-runtime:2.12.0")
}
