<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/media/header-dark.svg">
  <img src=".github/media/header-light.svg" width="720" alt="xenon for Android phones, TVs and Wear OS watches">
</picture>

# xenon for Android

**[xenon](https://github.com/heyxenon/heyxenon) on Android phones and tablets, TVs and Wear OS watches.**

[![checks](https://github.com/heyxenon/xenon-android/actions/workflows/checks.yml/badge.svg)](https://github.com/heyxenon/xenon-android/actions/workflows/checks.yml)
[![licence: AGPL-3.0](https://img.shields.io/badge/licence-AGPL--3.0-3366e6)](LICENSE)
[![openssf scorecard](https://img.shields.io/ossf-scorecard/github.com/heyxenon/xenon-android)](https://scorecard.dev/viewer/?uri=github.com/heyxenon/xenon-android)
[![openssf best practices](https://www.bestpractices.dev/projects/18391/badge)](https://www.bestpractices.dev/projects/18391)

</div>

This is the xenon app for Android: phones and tablets, TVs (Android TV, Google TV and Fire TV) and Wear OS watches. New to xenon? Start with the [overview](https://github.com/heyxenon/heyxenon).

The iPhone, iPad, Apple Watch and Mac app is in [xenon-apple](https://github.com/heyxenon/xenon-apple); Linux and Windows are in [xenon-desktop](https://github.com/heyxenon/xenon-desktop). The shared Go code and its tests are in [xenon-core](https://github.com/heyxenon/xenon-core).

## What it does here

- **On a phone**, xenon uses your apps the way you would: it reads the screen, taps, types and swipes. It reads and answers notifications, sets timers, alarms and reminders, rings when the phone is lost, runs plugins, and can be another device's Bluetooth keyboard, such as your iPhone's.
- **On a TV**, your other devices do the asking, and xenon works on the TV for them: it opens apps, reads the screen and presses the remote's buttons. You don't type or talk to xenon on the TV itself. From its Devices page, the TV can also add a device and see your other devices' screens, though that isn't confirmed yet.
- **On a watch**, you talk, and another device answers and does the work. While xenon is open on the watch, it can also set timers and alarms and open apps there. It reads your heart rate and steps, too.

<table><tr><td align="center"><a href=".github/media/calculator.mp4"><img src=".github/media/calculator.gif" width="240" alt="xenon opens the calculator and works out 128 times 37"></a><br><sub>"Open the calculator and work out 128 times 37"</sub></td><td align="center"><a href=".github/media/timer.mp4"><img src=".github/media/timer.gif" width="240" alt="xenon sets a two-minute timer"></a><br><sub>"Set a timer for 2 minutes"</sub></td><td align="center"><a href=".github/media/plugin.mp4"><img src=".github/media/plugin.gif" width="240" alt="xenon writes a plugin that reminds you to charge"></a><br><sub>"When my battery drops below 20%, remind me to charge"</sub></td></tr></table>

<div align="center">

<a href=".github/media/phone-to-tv-youtube.mp4"><img src=".github/media/phone-to-tv-youtube.gif" width="720" alt="Asked on an Android phone, xenon opens YouTube on a Fire TV, searches for lo-fi and plays a result"></a>

<sub>From the phone to a Fire TV (sped up): "Open YouTube on the TV and search for lo-fi, then play the first result"</sub>

</div>

## Get it

| Device | Needs | Direct download | Google Play build |
|---|---|---|---|
| Phone or tablet | Android 7.1 | [releases](https://github.com/heyxenon/xenon-android/releases) | coming |
| TV: Android TV, Google TV, Fire TV | Android 7.1 | [releases](https://github.com/heyxenon/xenon-android/releases) | coming, not for Fire TV |
| Wear OS watch | Wear OS 3 | [releases](https://github.com/heyxenon/xenon-android/releases) | coming |

Or pick your devices at [heyxenon.com/download](https://heyxenon.com/download/).

Every file on a release page has a `.sigstore.json` signature beside it. [How to check it](https://github.com/heyxenon/heyxenon/blob/main/docs/RELEASING.md#verify-a-download).

A phone joins your network when you sign in. A TV or watch shows a short join code instead, and you type it on a device that's already in.

The direct download checks for its own updates, except on a Wear OS watch. When an update is ready, you press Restart on the General page to update. A TV has no General page, so no Restart button; whether it updates on its own isn't confirmed yet. On Android 12 and later, once xenon has updated itself one time, later updates install by themselves while xenon isn't open.

The **Google Play build** is coming. It's a separate app, so it never updates into the direct download, or back. The main difference: it doesn't read or tap the screen of the device it's installed on. You can still show that screen to your other devices, and it still works on them as usual ([what changes](https://github.com/heyxenon/heyxenon/blob/main/docs/platforms.md#store-builds-coming)).

So far, the `play` build in this repo leaves out what's marked ⊘ below, updating itself, all-files access (it uses folders you choose and the photo picker), location all the time with place plugins, the full-screen ring and usage counts; on the watch, heart rate and steps. The watch has a Google Play build too.

## What works here

✓ works · S needs a setup or permission from you first · F only while xenon is open · B needs another device of yours · ⊘ left out of store builds · — not built yet (not an OS limit) · ? not confirmed yet

Which permission each S needs is in [permissions](https://github.com/heyxenon/heyxenon/blob/main/docs/platforms.md#permissions). Fire TV and Wear OS haven't been tried on 0.2.1 yet.

| Feature | Phone | Phone, Google Play (coming) | TV | TV, Google Play (coming) | Wear OS |
|---|:-:|:-:|:-:|:-:|:-:|
| Your other devices can act on it | ✓ | ✓ | ✓ | ✓ | ✓ |
| Type to ask | ✓ | ✓ | — | — | — |
| Quick-ask panel | S | S | — | — | — |
| Talk | S¹ | S¹ | — | — | B |
| "Hey xenon" | S² | S² | — | — | — |
| Answer only my voice | ✓¹ | ✓¹ | — | — | — |
| Natural voice | ✓¹ | ✓¹ | — | — | — |
| Model on this device | ✓¹ | ✓¹ | — | — | — |
| Another device answers | ✓ | ✓ | — | — | B |
| Use another device's model, or lend this one | ?²¹ | ?²¹ | — | — | — |
| Use apps | S³ | ⊘ | S⁴ | ⊘ | — |
| Open an app | S | F⁵ | S⁶ | F⁵ | F |
| Be controlled by your other devices | S | ⊘⁷ | ?⁸ | ⊘ | — |
| Show this screen | S⁹ | S¹⁰ | ? | ? | — |
| See a screen | ✓ | ✓ | ?¹¹ | ?¹¹ | — |
| Take control | ✓ | ✓ | ?¹¹ | ?¹¹ | — |
| Be a Bluetooth keyboard | S¹² | S¹² | ? | ? | ? |
| Wake xenon on a nearby iPhone (Bluetooth doorbell) | ?²⁰ | ?²⁰ | ? | ? | ? |
| Read and answer notifications | S | S²² | — | — | — |
| Post a notification | S | S | — | — | — |
| Plugins | ✓ | S¹³ | ?¹⁴ | ?¹⁴ | — |
| Timers and alarms | S | F | — | — | F |
| Calendar and reminders | S | S | — | — | — |
| Where am I | S | ?¹⁵ | — | — | — |
| Ring when lost | S | S | — | — | — |
| Lock the screen | S | ⊘ | — | — | — |
| Media | ✓ | ✓ | — | — | — |
| Vibrate | ✓ | ✓ | — | — | ✓ |
| Do Not Disturb | S | S | — | — | — |
| Heart rate and steps | — | — | — | — | S |
| TV remote | — | — | S¹⁶ | ⊘¹⁷ | — |
| Send files | S¹⁸ | S²³ | ✓¹⁹ | S²³ | — |
| Starts with the device | ✓ | ✓ | ✓ | ✓ | ✓ |

1. Phones with a 64-bit Arm chip.
2. Phones with a 64-bit Arm chip. After the phone restarts, tap xenon's notification once so it starts listening again.
3. Turn on Accessibility for xenon. On Android 13 and later, a direct download first needs "Allow restricted settings" in xenon's app info.
4. On a TV, xenon reads the screen, types and presses the remote's buttons; it doesn't tap or swipe. Android TV and Google TV: turn on Accessibility. Fire TV: allow screen capture once, and xenon then pairs itself with Fire TV's remote service, the one Amazon's phone remote app uses. On Fire TV, xenon gets a picture of the screen, not its buttons and fields.
5. Only while xenon is open, for any of your devices.
6. Android TV and Google TV: Accessibility. Fire TV: no setup.
7. Not confirmed yet: whether another device's Bluetooth keyboard can still control it.
8. Android TV and Google TV, with Accessibility on; not confirmed yet. Not Fire TV.
9. Android asks each time. With Accessibility on, xenon opens itself and answers for you; without it, you open xenon and allow.
10. Android asks each time. xenon can't answer for you here: you open xenon and allow.
11. From the TV's Devices page. Not yet tried with a TV remote.
12. Android 9 and later, with the Nearby devices permission.
13. A plugin turns on only on its own device, after xenon shows you its code or prompt, its tools and its triggers. Other devices can't turn it on, and Run now works only while it's on. No place plugins.
14. Written to run on a TV, but not confirmed yet. The TV has no Plugins page of its own; its plugins show up on your other devices' Plugins pages.
15. Probably only while xenon is in use; not confirmed yet.
16. The buttons need Accessibility on Android TV and Google TV, and the screen capture above on Fire TV. The volume needs nothing.
17. The buttons are left out; the volume stays.
18. All-files access. Without it, only files in xenon's own folder.
19. Only files in xenon's own folder.
20. Not tried on a real device yet. Needs the Nearby devices permission.
21. Coming in the next release.
22. xenon asks you before it answers or dismisses one.
23. Files in folders you choose once, and a photo you pick.

The Google Play build for Wear OS (coming) has no heart rate or steps. Your other devices can open apps on the watch only while xenon is open there.

Every device side by side, and every permission: [what works where](https://github.com/heyxenon/heyxenon/blob/main/docs/platforms.md).

## Why some things are limited

- **The Google Play build (coming)** leaves out what Google Play limits: Accessibility (so xenon doesn't use apps on the phone it's installed on), Location "all the time", all-files access and full-screen alerts, and on the watch, body sensors and physical activity.
- **Fire TV** keeps Accessibility off for other apps, so xenon sees its screen as a picture and acts through the TV's remote service. There's no Google Play on Fire TV.
- **A Wear OS watch** talks only through another device. xenon doesn't share or control a watch's screen, and the watch doesn't update itself. Neither is built yet; neither is an OS limit.
- **Voice and a model on the phone** are built only for phones with a 64-bit Arm chip.
- **Showing the screen** needs Android's own prompt every time. xenon answers it by itself when Accessibility is on, but not in the Google Play build.

## How it works inside

The app does what only Android can: the screen, Accessibility, notifications, screen capture and Bluetooth. Everything else, from your network to chats, tools, plugins, voice and the model calls, is [xenon-core](https://github.com/heyxenon/xenon-core), the shared library, built into the app. How the parts fit together across devices is in [architecture](https://github.com/heyxenon/heyxenon/blob/main/docs/architecture.md).

## Build

```sh
git clone --recurse-submodules https://github.com/heyxenon/xenon-android.git
```

`core/` is [xenon-core](https://github.com/heyxenon/xenon-core), pinned to the commit this app was built and tested with. After a pull, run `git submodule update`.

You'll need the Android SDK (API 37) with the NDK, JDK 17 or newer, Go 1.27.4 or newer, and gomobile (`go install golang.org/x/mobile/cmd/gomobile@latest`, then `gomobile init`).

```sh
core/libxenon/build.sh android
cd android && ./gradlew assembleSideDebug
```

`side` is the direct download and has everything. `play` is the Google Play build ([`Flavor.kt`](android/app/src/play/kotlin/dev/xenon/Flavor.kt)): the phone takes taps and typing only from another of your devices acting as its Bluetooth keyboard, and reaches files through folders you pick. Build its library with `core/libxenon/build.sh android-store`, then `./gradlew assemblePlayDebug`; `android/check-play.sh` checks it has nothing Play forbids. Each has its own app id (`dev.xenon`, `dev.xenon.play`) and link scheme (`xenon`, `xenon-play`), so both install side by side. `dev.xenon.play` is fixed by the first Play upload; [`docs/play-declarations.md`](docs/play-declarations.md) has what Play Console asks for it. For voice and a model on the phone, run `android/stage-llama.sh` before Gradle. It adds the model runner, the speech libraries and the echo canceller, for 64-bit Arm phones only, and needs Docker, the NDK and uv.

## The code

| Folder | What it is |
|---|---|
| [`android/app/`](android/app) | the phone, tablet and TV app |
| [`android/watch/`](android/watch) | the Wear OS app |
| [`android/shared/`](android/shared) | what both share: screens, tools, notifications |
| [`core/`](https://github.com/heyxenon/xenon-core) | xenon-core: the shared library, and the app's text, icons and look |

The app's text, icons and look are written in from `core/common/` during the build, so that's where you change them.

## Contributing

Pull requests are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). Report a bug or an idea in this repo's [issues](https://github.com/heyxenon/xenon-android/issues/new/choose); a problem that isn't only about Android goes to the [xenon tracker](https://github.com/heyxenon/heyxenon/issues/new/choose). Please report vulnerabilities privately, as in [SECURITY.md](SECURITY.md).

## Licence

Copyright (C) 2026 Gokul Adethya and Indresh P.

[AGPL-3.0](LICENSE). Third-party licences are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
