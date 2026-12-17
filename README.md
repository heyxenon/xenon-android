<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/media/mark.svg">
  <img src=".github/media/mark-light.svg" width="96" alt="xenon">
</picture>

# xenon for Android

**[xenon](https://github.com/heyxenon/heyxenon) on Android phone, TV and Wear OS.**

[![checks](https://github.com/heyxenon/xenon-android/actions/workflows/checks.yml/badge.svg)](https://github.com/heyxenon/xenon-android/actions/workflows/checks.yml)
[![release](https://img.shields.io/github/v/release/heyxenon/xenon-android?color=3366e6&label=release)](https://github.com/heyxenon/xenon-android/releases)
[![licence: AGPL-3.0](https://img.shields.io/badge/licence-AGPL--3.0-3366e6)](LICENSE)

</div>

<br>

xenon on Android phones, Android TV and Fire TV, and Wear OS watches. It reads the screen and acts through accessibility, answers notifications, runs plugins in the background and talks to your other devices over your own private network.

<table>
  <tr>
    <td align="center" width="33%"><img src=".github/media/calculator.gif" width="240"></td>
    <td align="center" width="33%"><img src=".github/media/timer.gif" width="240"></td>
    <td align="center" width="33%"><img src=".github/media/plugin.gif" width="240"></td>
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
| [`core/`](https://github.com/heyxenon/xenon-core) | xenon-core: the Go library, words, icons and look, as a submodule |

The look, icons, words, logo and font are generated from `core/common/` during the build and are gitignored.

## The xenon repositories

| Repository | What it is |
|---|---|
| [heyxenon](https://github.com/heyxenon/heyxenon) | start here: what xenon is, install, and links |
| [xenon-core](https://github.com/heyxenon/xenon-core) | the Go library every app runs, plus words, icons, look and local-model builds |
| [xenon-android](https://github.com/heyxenon/xenon-android) | Android phone, TV and Wear OS, in Kotlin and Compose |
| [xenon-apple](https://github.com/heyxenon/xenon-apple) | Mac, iPhone and Apple Watch, in Swift and SwiftUI |
| [xenon-desktop](https://github.com/heyxenon/xenon-desktop) | Windows and Linux, in C# and Avalonia |

## Contributing

Pull requests are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md). To report a vulnerability, see [SECURITY.md](SECURITY.md). Everyone here follows the [code of conduct](CODE_OF_CONDUCT.md).

## Licence

Free software under the [GNU Affero General Public License v3.0](LICENSE). The software it builds on, and their licences, are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
