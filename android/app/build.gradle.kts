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
    flavorDimensions += "soc"
    productFlavors {
        create("generic") { dimension = "soc" }
        create("snapdragon") { dimension = "soc" }
    }

    buildFeatures { compose = true }

    // llama.cpp for local models is loaded by path from nativeLibraryDir.
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    // Built from shared/libxenon: gomobile bind -target=android -androidapi 26
    //   -ldflags "-X github.com/jupiterrider/ffi.filename=libffi.so" -o ../../android/app/libs/xenon.aar ./bind
    // llama.cpp and libffi for local models: ../stage-llama.sh
    implementation(files("libs/xenon.aar"))
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("com.google.crypto.tink:tink-android:1.24.0")
}
