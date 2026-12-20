plugins {
    id("com.android.library")
}

android {
    namespace = "dev.xenon.shared"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 25
    }

    // Matches the apps' flavors, so each compiles against the library it bundles.
    flavorDimensions += "store"
    productFlavors {
        create("side") { dimension = "store" }
        create("play") { dimension = "store" }
    }
}

dependencies {
    // Each app bundles core/libxenon itself; see app/build.gradle.kts.
    "sideCompileOnly"(files("../app/libs/xenon.aar"))
    "playCompileOnly"(files("../app/libs/xenon-store.aar"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.runtime:runtime")
    // Types used by the generated design/Look.kt.
    implementation("androidx.compose.animation:animation-core")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-unit")
    implementation("androidx.activity:activity:1.13.0")
    implementation("androidx.core:core:1.18.0")
    implementation("androidx.lifecycle:lifecycle-process:2.9.4")
    implementation("com.google.crypto.tink:tink-android:1.24.0")
}

// core/common/generate writes the look, icons, words, logo, font and licence notices from core/ before each
// build; they aren't checked in. Gradle skips it when nothing it reads has changed.
val generate = tasks.register<Exec>("generate") {
    workingDir = file("../../core/common/generate")
    commandLine("go", "run", ".")
    inputs.dir("../../core/common")
    inputs.files(
        "../../core/LICENSE",
        "../../core/THIRD_PARTY_NOTICES.md",
        "../../THIRD_PARTY_NOTICES.md",
        "../../.release-please-manifest.json"
    )
    outputs.files(
        "src/main/kotlin/dev/xenon/design/Look.kt",
        "src/main/kotlin/dev/xenon/design/Words.kt"
    )
    outputs.files("src/main/res/values/colors.xml", "src/main/res/values-night/colors.xml")
    outputs.files(fileTree("src/main/res/drawable") { include("icon_*.xml", "ic_*.xml") })
    outputs.files(
        "src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
        "src/main/res/mipmap-xxxhdpi/ic_launcher.png",
        "src/main/res/values/ic_launcher_background.xml"
    )
    outputs.files("src/main/res/font/inter.ttf", "src/main/res/raw/inter_ofl.txt")
    outputs.files("src/main/assets/LICENSE.txt", "src/main/assets/NOTICES.txt")
    outputs.files(
        fileTree("src/main/res") { include("values*/words.xml") },
        "src/main/res/xml/locales_config.xml"
    )
}
tasks.named("preBuild") { dependsOn(generate) }
