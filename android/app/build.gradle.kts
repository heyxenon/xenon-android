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
    // Built from shared/libxenon: gomobile bind -target=android -androidapi 26 -tags ts_omit_peerapiserver -ldflags=-checklinkname=0 -o ../../android/app/libs/xenon.aar ./bind
    // (pion reads Android network interfaces through anet, which needs that flag: anet README, "Go 1.23.0 or later";
    // the tag leaves out tsnet's peer API, which xenon doesn't use and which listens on a real port on Apple devices)
    implementation(files("libs/xenon.aar"))
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
}
