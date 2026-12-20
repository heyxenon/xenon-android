# Third-party notices

The Go library, words, icons, font and local-model builds come from [xenon-core](https://github.com/heyxenon/xenon-core); its [THIRD_PARTY_NOTICES.md](https://github.com/heyxenon/xenon-core/blob/main/THIRD_PARTY_NOTICES.md) lists their licences.

## Android (Gradle)

| Package | Licence |
|---|---|
| AndroidX (Compose, Activity, Core, Browser, Fragment, Window, Wear Compose, Lifecycle, SplashScreen) | Apache-2.0 |
| Kotlin standard library | Apache-2.0 |
| desugar_jdk_libs | GPL-2.0 with the Classpath Exception |
| multiplatform-markdown-renderer-m3, JetBrains markdown | Apache-2.0 |
| Tink for Android | Apache-2.0 |
| AndroidX WorkManager (sideloaded build) | Apache-2.0 |
| Google Play services (auth-blockstore, location) | Google's Play services terms, not open source |
| ML Kit text recognition | Google's [ML Kit terms](https://developers.google.com/ml-kit/terms), not open source |

## Built and shipped with the app

| What | Where it comes from | Licence |
|---|---|---|
| WebRTC audio processing (webrtc-audio-processing 2.1), with the Abseil it links in | `android/build-echo.sh`, the echo canceller voice uses | BSD-3-Clause; Abseil Apache-2.0 |
