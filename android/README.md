# android

The Android phone app (`app/`) and the Wear OS app (`watch/`), both in Kotlin, with the code they share in `shared/`. The phone needs Android 8 (API 26), the watch Wear OS 3 (API 30).

The apps use [libxenon](../core/libxenon/README.md) as `app/libs/xenon.aar`, and the play builds as `app/libs/xenon-store.aar`. Build them first, then the apps:

```sh
../core/libxenon/build.sh android
../core/libxenon/build.sh android-store
./gradlew assembleDebug
./check-play.sh
```

Gradle generates the look, icons, words, logo and font from [`core/common/`](../core/common/README.md) on its own. For local models, `stage-llama.sh` copies `llama-server` into `app/src/main/jniLibs`; see [`core/llama`](../core/llama/README.md). It also builds the echo canceller voice uses, WebRTC's, with `build-echo.sh` (the NDK and [uv](https://docs.astral.sh/uv/), for meson).

The same app runs on Android TV and Fire TV. There it joins your network with a code typed on another device, shows your devices, and offers the TV's tools (`tools/TvTools.kt`), such as pressing the remote's buttons.

The side build presses on the phone with an accessibility service (`app/src/side`); both share its screen with MediaProjection. It serves a Bluetooth doorbell and listens for others' (`Doorbell.kt`, `Bells.kt`). xenon doesn't pair Bluetooth keyboards; the person pairs them in the OS settings.
