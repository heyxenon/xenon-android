<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/media/mark.svg">
  <img src=".github/media/mark-light.svg" width="96" alt="xenon">
</picture>

# xenon for Android

**[xenon](https://github.com/heyxenon/heyxenon) on Android phone, TV and Wear OS.**

[![checks](https://github.com/heyxenon/xenon-android/actions/workflows/checks.yml/badge.svg)](https://github.com/heyxenon/xenon-android/actions/workflows/checks.yml)
[![licence: AGPL-3.0](https://img.shields.io/badge/licence-AGPL--3.0-3366e6)](LICENSE)
[![openssf scorecard](https://img.shields.io/ossf-scorecard/github.com/heyxenon/xenon-android)](https://scorecard.dev/viewer/?uri=github.com/heyxenon/xenon-android)

</div>

<br>

Runs on phones, Android TV, Fire TV and Wear OS watches. It reads the screen and acts through accessibility, answers notifications, runs plugins in the background and talks to your other devices over your own private network.

<table>
  <tr>
    <td align="center" width="33%"><img src=".github/media/calculator.gif" width="240" alt="xenon opens the calculator and works out 128 times 3"></td>
    <td align="center" width="33%"><img src=".github/media/timer.gif" width="240" alt="xenon sets a two-minute timer"></td>
    <td align="center" width="33%"><img src=".github/media/plugin.gif" width="240" alt="xenon writes a plugin that reminds you to charge"></td>
  </tr>
  <tr>
    <td align="center"><sub>"Open the calculator and work out 128 times 3"</sub></td>
    <td align="center"><sub>"Set a timer for 2 minutes"</sub></td>
    <td align="center"><sub>"When my battery drops below 20%, remind me to charge"</sub></td>
  </tr>
</table>

## Get it

Signed APKs are on the [releases page](https://github.com/heyxenon/xenon-android/releases) and at [heyxenon.com/download](https://heyxenon.com/download/).

## Build

```sh
git clone --recurse-submodules https://github.com/heyxenon/xenon-android.git
```

`core/` is [xenon-core](https://github.com/heyxenon/xenon-core) as a submodule, pinned to the commit this app was built and tested with. After a pull, run `git submodule update` to follow it.

Needs the Android SDK (API 37) with the NDK, a JDK 17 or newer, Go 1.27.3 or newer and gomobile (`go install golang.org/x/mobile/cmd/gomobile@latest`, then `gomobile init`). Gradle is the wrapper.

```sh
core/libxenon/build.sh android
cd android && ./gradlew assembleSideDebug
```

There are two flavours: `side`, for outside Google Play, with remote control of the phone, and `play`. The phone needs Android 7.1 (API 25), the watch Wear OS 3. For models on the phone itself, run `android/stage-llama.sh` before Gradle (needs Docker).

## The code

| Folder | What it is |
|---|---|
| [`android/app/`](android/app) | the phone and TV app |
| [`android/watch/`](android/watch) | the Wear OS app |
| [`android/shared/`](android/shared) | what both share: screens, tools, notices |
| [`core/`](https://github.com/heyxenon/xenon-core) | the shared Go library, words, icons and look |

The look, icons, words, logo and font are generated from `core/common/` during the build. Edit them there.

Part of [xenon](https://github.com/heyxenon/heyxenon), with [core](https://github.com/heyxenon/xenon-core), [Apple](https://github.com/heyxenon/xenon-apple) and [desktop](https://github.com/heyxenon/xenon-desktop).

## Contributing

Pull requests are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). Report vulnerabilities privately, as in [SECURITY.md](SECURITY.md).

## Licence

[AGPL-3.0](LICENSE). Third-party licences are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
