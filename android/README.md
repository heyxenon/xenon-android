# android

The Android phone app (`app/`) and the Wear OS app (`watch/`), both in Kotlin, with the code they share in `shared/`. The phone and TV need Android 7.1 (API 25), the watch Wear OS 3 (API 30).

The apps use [libxenon](https://github.com/heyxenon/xenon-core/blob/main/libxenon/README.md) as `app/libs/xenon.aar`, and the play builds as `app/libs/xenon-store.aar`. Build them first, then the apps:

```sh
../core/libxenon/build.sh android
../core/libxenon/build.sh android-store
./gradlew assembleDebug
./check-play.sh
```

Gradle generates the look, icons, words, logo, font and licence notices from [`core/common/`](https://github.com/heyxenon/xenon-core/blob/main/common/README.md) on its own.

A TV or phone release needs the library for every ABI: build it with the default `ANDROID_TARGET`, never `android/arm` alone, or the APK fails to install on 64-bit devices. After `assemble`, `ABIS="arm64-v8a armeabi-v7a x86_64" ./check-play.sh` checks the play APKs.

For voice and an on-device model, run `./stage-llama.sh` first. It adds the model runner (`llama-server`, see [`core/llama`](https://github.com/heyxenon/xenon-core/blob/main/llama/README.md)), the speech libraries and WebRTC's echo canceller, built by `build-echo.sh`. It puts them in `app/src/main/jniLibs/arm64-v8a`, so voice and local models work only on 64-bit Arm phones. You need Docker, the NDK and [uv](https://docs.astral.sh/uv/), for meson.

The same app runs on Android TV, Google TV and Fire TV. There it joins your network with a code typed on another device, shows your devices, and offers the TV's tools ([`app/src/main/kotlin/dev/xenon/tools/TvTools.kt`](app/src/main/kotlin/dev/xenon/tools/TvTools.kt)), such as pressing the remote's buttons.

On a phone, the side build taps and types through Android's Accessibility service (`app/src/side`); the play build is driven only by another of your devices acting as its Bluetooth keyboard. Both share the screen through Android's screen-capture prompt. xenon also sends and listens for a short Bluetooth signal, the doorbell (`Doorbell.kt`, `Bells.kt`), that tells a nearby device xenon needs it. You pair Bluetooth devices once in the OS settings; xenon only uses devices that are already paired.
