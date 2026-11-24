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
}
