plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.xenon"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.xenon"
        minSdk = 26
        targetSdk = 37
        versionName = "0.1"
    }

    buildFeatures { compose = true }

    // side is installed from a file and presses on this phone through Presser,
    // its Accessibility service; play leaves Presser out (see play/Presser.kt).
    flavorDimensions += "store"
    productFlavors {
        create("side") { dimension = "store" }
        create("play") { dimension = "store" }
    }
}

dependencies {
    // Built by shared/libxenon/build.sh android.
    implementation(files("libs/xenon.aar"))
    implementation(project(":shared"))
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core:1.18.0")
    implementation("androidx.window:window:1.5.1")
    implementation("com.google.crypto.tink:tink-android:1.24.0")
}
