plugins {
    id("com.android.library")
}

android {
    namespace = "dev.xenon.shared"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }
}

dependencies {
    // Each app bundles shared/libxenon itself; see app/build.gradle.kts.
    compileOnly(files("../app/libs/xenon.aar"))
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.activity:activity:1.13.0")
    implementation("androidx.core:core:1.18.0")
    implementation("androidx.lifecycle:lifecycle-process:2.9.4")
}
