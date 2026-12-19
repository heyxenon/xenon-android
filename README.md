<!-- v0.1.0 is a prerelease, so /releases/latest/ 404s; switch the links to /releases/latest/ after the first full release. -->
<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/media/header-dark.svg">
  <img src=".github/media/header-light.svg" width="720" alt="xenon for Android phones, Fire TV, Android TV and Wear OS">
</picture>

# xenon for Android

**[xenon](https://github.com/heyxenon/heyxenon) on Android phones, Fire TV, Android TV and Wear OS.**

[![checks](https://github.com/heyxenon/xenon-android/actions/workflows/checks.yml/badge.svg)](https://github.com/heyxenon/xenon-android/actions/workflows/checks.yml)
[![licence: AGPL-3.0](https://img.shields.io/badge/licence-AGPL--3.0-3366e6)](LICENSE)
[![openssf scorecard](https://img.shields.io/ossf-scorecard/github.com/heyxenon/xenon-android)](https://scorecard.dev/viewer/?uri=github.com/heyxenon/xenon-android)
[![openssf best practices](https://www.bestpractices.dev/projects/18391/badge)](https://www.bestpractices.dev/projects/18391)

</div>

On the phone, xenon reads the screen and acts through accessibility, reads and answers notifications, sets timers, alarms, reminders and events, rings when lost, runs plugins in the background, and can act as a Bluetooth keyboard for an iPhone. On the watch you ask by voice and the device that answers chats does the work; the watch itself sets timers and alarms and reads heart rate and steps. On a TV it opens apps, reads the screen and presses remote buttons; TV support is not yet checked on the current build.

## See it

<table><tr><td align="center"><a href=".github/media/calculator.mp4"><img src=".github/media/calculator.gif" width="240" alt="xenon opens the calculator and works out 128 times 37"></a><br><sub>"Open the calculator and work out 128 times 37"</sub></td><td align="center"><a href=".github/media/timer.mp4"><img src=".github/media/timer.gif" width="240" alt="xenon sets a two-minute timer"></a><br><sub>"Set a timer for 2 minutes"</sub></td><td align="center"><a href=".github/media/plugin.mp4"><img src=".github/media/plugin.gif" width="240" alt="xenon writes a plugin that reminds you to charge"></a><br><sub>"When my battery drops below 20%, remind me to charge"</sub></td></tr></table>

<div align="center">

<a href=".github/media/phone-to-tv-youtube.mp4"><img src=".github/media/phone-to-tv-youtube.gif" width="720" alt="Asked on an Android phone, xenon opens YouTube on a Fire TV, searches for lo-fi and plays a result"></a>

<sub>From the phone to a Fire TV (sped up): "Open YouTube on the TV and search for lo-fi, then play the first result"</sub>

</div>

## What it runs on

| Device | Needs | Download |
|---|---|---|
| Android phone | Android 7.1 (API 25) | [xenon.apk](https://github.com/heyxenon/xenon-android/releases/download/v0.1.0/xenon.apk) |
| Fire TV, Android TV | Android 7.1 (API 25) | [xenon-tv.apk](https://github.com/heyxenon/xenon-android/releases/download/v0.1.0/xenon-tv.apk) |
| Wear OS watch | Wear OS 3 (API 30) | [xenon-watch.apk](https://github.com/heyxenon/xenon-android/releases/download/v0.1.0/xenon-watch.apk) |

From v0.2.0 on, every download has a `.sigstore.json` signature beside it, made by this repository's `sign-release` workflow. To check one: `cosign verify-blob <file> --bundle <file>.sigstore.json --certificate-oidc-issuer https://token.actions.githubusercontent.com --certificate-identity https://github.com/heyxenon/xenon-android/.github/workflows/sign-release.yml@refs/heads/main` ([more](https://github.com/heyxenon/heyxenon/blob/main/docs/RELEASING.md#verify-a-download)).

There is no store listing yet. All builds are on the [releases page](https://github.com/heyxenon/xenon-android/releases) and at [heyxenon.com/download](https://heyxenon.com/download/). The APKs update themselves from a signed list.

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

There are two flavours: `side`, for outside Google Play, with remote control of the phone, and `play`. For models on the phone itself, run `android/stage-llama.sh` before Gradle (needs Docker).

## The code

| Folder | What it is |
|---|---|
| [`android/app/`](android/app) | the phone and TV app |
| [`android/watch/`](android/watch) | the Wear OS app |
| [`android/shared/`](android/shared) | what both share: screens, tools, notices |
| [`core/`](https://github.com/heyxenon/xenon-core) | the shared Go library, words, icons and look |

The look, icons, words, logo and font are generated from `core/common/` during the build. Edit them there.

## Contributing

Pull requests are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). Before one, run `./gradlew :app:lintPlayDebug :app:assemblePlayDebug` in `android`. Report vulnerabilities privately, as in [SECURITY.md](https://github.com/heyxenon/.github/blob/main/SECURITY.md).

## Licence

Copyright (C) 2026 Gokul Adethya and Indresh P.

[AGPL-3.0](LICENSE). Third-party licences are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Additional permission under GNU AGPL version 3 section 7: the copyright holders also allow you to distribute this program, or a work based on it, through an app store whose terms add restrictions the AGPL would otherwise forbid (for example, limits on devices or copy protection), as long as you still offer the Corresponding Source under the AGPL. This permission covers only the code we own; third-party code keeps its own licence.
