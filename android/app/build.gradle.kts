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

    // llama.cpp's Snapdragon build also runs on the NPU, but needs a recent
    // Snapdragon: its CPU code uses ARMv8.7 with i8mm.
    buildFeatures { compose = true }

    // Remote control (Presser) exists only in the sideloaded build.
    flavorDimensions += "store"
    productFlavors {
        create("side") { dimension = "store" }
        create("play") { dimension = "store" }
    }
    // snapdragon adds llama.cpp's NPU code for Snapdragon phones; generic runs on any phone.
    flavorDimensions += "soc"
    productFlavors {
        create("generic") { dimension = "soc" }
        create("snapdragon") { dimension = "soc" }
    }

    // llama.cpp for local models is loaded by path from nativeLibraryDir.
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    // Built by shared/libxenon/build.sh android.
    // llama.cpp for local models, and libffi in :shared: ../stage-llama.sh
    implementation(files("libs/xenon.aar"))
    implementation(project(":shared"))
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("com.mikepenz:multiplatform-markdown-renderer-m3:0.45.0")
    implementation("org.jetbrains:markdown:0.7.9")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.core:core:1.18.0")
    implementation("androidx.window:window:1.5.1")
    implementation("com.google.android.gms:play-services-auth-blockstore:16.4.0")
    implementation("com.google.crypto.tink:tink-android:1.24.0")
}
