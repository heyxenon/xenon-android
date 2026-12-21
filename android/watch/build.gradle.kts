plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.xenon.watch"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.xenon"
        minSdk = 30
        targetSdk = 37
        // Release builds pass -Pbuild, as the phone app's do; a lower code can't install over a release.
        // Play wants each bundle of one app to have its own code, so the watch's sits far above the phone's.
        versionCode = 1_000_000_000 + (providers.gradleProperty("build").orNull?.toInt() ?: 1)
        versionName = "0.3.0" // x-release-please-version
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildFeatures { compose = true }

    // As the phone app's: play keeps to Google Play's rules, with its own id.
    flavorDimensions += "store"
    productFlavors {
        create("side") { dimension = "store" }
        create("play") {
            dimension = "store"
            applicationIdSuffix = ".play"
        }
    }
}

dependencies {
    // The phone app's builds of core/libxenon; see app/build.gradle.kts.
    "sideImplementation"(files("../app/libs/xenon.aar"))
    "playImplementation"(files("../app/libs/xenon-store.aar"))
    implementation(project(":shared"))
    implementation("androidx.wear.compose:compose-material3:1.7.2")
    implementation("androidx.wear.compose:compose-navigation:1.7.2")
    implementation("androidx.activity:activity-compose:1.13.0")
}
