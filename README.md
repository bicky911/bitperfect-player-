# bitperfect-player

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android%2010%2B-green.svg)](#requirements)
[![Status: Phase 1](https://img.shields.io/badge/Status-Phase%201%20%7C%20In%20progress-orange.svg)](ROADMAP.md)

A free, open-source **bit-perfect music player for Android and USB DACs** — in the spirit of USB Audio Player PRO (UAPP), but community-built.

It sends your music to a USB DAC **byte-for-byte identical to the file**: no resampling, no system mixer, no software volume, no DSP. What the DAC receives is exactly what you stored.

> **Status: Phase 1 (tech preview build-out).** The app shell, usbdac wiring, the USB device screen (enumeration + permission flow), the music library screen (FLAC/WAV/AIFF scan — sample formats read from each file's header, not the media scanner), and USB-direct PCM playback (WAV path — live bit-perfect indicator, DAC hardware volume, seek) are in the repo — and every push to `main` compiles a debug APK on GitHub Actions (see [Zero-setup APK](#zero-setup-apk-ci-build)). FLAC decoding, the MediaSession foreground service, and the first signed Release APK are the next milestones; watch the repo to follow along.

---

## The problem

Stock Android routes **all** audio through the system mixer (AudioFlinger): it resamples everything to a fixed rate (often 48 kHz), mixes it with system sounds, and applies volume in software. Your 44.1 kHz / 24-bit FLAC never reaches the DAC intact.

Android 14 added an official escape hatch (`AudioMixerAttributes` / `MIXER_BEHAVIOR_BIT_PERFECT`), but it depends on the phone manufacturer's audio HAL — and most OEMs (Samsung included) have not enabled it. See real-world results in [COMPATIBILITY.md](COMPATIBILITY.md).

## The solution

This player bypasses the entire Android audio stack and speaks **USB Audio Class (UAC)** directly to the DAC, through a userspace driver built on the [usbdac](https://github.com/johnneerdael/usbdac) engine (Rust core + Kotlin API):

```
FLAC/WAV file ──> decode (FLAC lib) ──> PCM bytes ──> UAC driver ──> isochronous USB ──> DAC
                                               (no AudioFlinger, no AAudio, no mixer, no resampling)
```

The driver claims the DAC's audio-streaming interface, negotiates the exact sample rate and bit depth the file needs, and pumps isochronous packets itself — the same approach UAPP, FiiO Music and HiBy Music have shipped for years.

## Principles

1. **Honesty above all.** The on-screen indicator states exactly what is known: *bit-perfect by construction* vs *verified by bus capture* vs *resampled (not bit-perfect)*. No fake badges. Configuration responses are never presented as proof.
2. **No silent DSP.** If you enable EQ / ReplayGain / software volume, the app tells you that you've left bit-perfect mode.
3. **Bit-perfect mode**: volume via the DAC's own hardware volume control (Feature Unit) where available, otherwise fixed 100%.
4. **Not-bit-perfect fallback** (built-in DAC, fixed-rate USB dongles): a good resampler (SoXR), clearly labeled as resampling.
5. **Free, forever.** GPL-3.0, distributed via GitHub Releases only. No app store, no ads, no telemetry by default.

## Requirements (planned)

- Android 10+ (API 29+)
- A **digital USB-C audio device** (DAC dongle or USB-C headphone with a built-in UAC chip)
- FLAC / WAV files, PCM 16/24/32-bit (DSD in Phase 2)

## Zero-setup APK (CI build)

You don't need Android Studio to run the app: every push to `main` (and
every PR) builds a debug APK on GitHub Actions.

1. Open the **Actions** tab -> pick the latest **Android Build** run on `main`.
2. Scroll to **Artifacts** -> download **bitperfect-player-debug-apk**.
3. Unzip; inside is `app-debug.apk`. Install it (allow "install unknown apps"
   once), plug in your USB DAC, play a WAV.

The CI build fetches the usbdac 0.2.6 AAR from upstream and verifies it
against a pinned SHA-256 digest before compiling -- no secrets, no local
toolchain; the repo alone reproduces the APK. Signed Release APKs remain a
Phase 1 milestone (ROADMAP.md).

## Development setup (Phase 1 skeleton)

The app shell builds with **Android Studio** (or plain Gradle). Toolchain: **AGP 9.5.3 / Gradle 9.6.0 / Kotlin 2.4.0 / Compose BOM 2026.12.00**, mirroring the setup usbdac itself builds with (AGP 9.x line, built-in Kotlin).

1. **Requirements**: Android Studio (current stable), JDK 17, Android SDK Platform 37 (the `android-37.2` package) — the IDE offers to install missing pieces on first sync.

2. **One-time wrapper restore.** The Gradle wrapper JAR is intentionally not committed (binary, generated locally). After cloning:

   ```sh
   git clone https://github.com/bicky911/bitperfect-player-.git   # repo rename pending; old URLs redirect
   cd bitperfect-player-
   curl -L -o gradle/wrapper/gradle-wrapper.jar \
        https://raw.githubusercontent.com/gradle/gradle/v9.6.0/gradle/wrapper/gradle-wrapper.jar
   git add gradle/wrapper/gradle-wrapper.jar
   git commit -m "build: commit gradle wrapper jar"
   ```

   (Alternative: run `gradle wrapper` once with any local Gradle.)

3. **Open in Android Studio** → sync → Run ▶ on your phone. Command line: `./gradlew assembleDebug`, then install `app/build/outputs/apk/debug/app-debug.apk`.

4. **Add the usbdac engine** (the shell builds without it; wire it before the Phase 1 driver code):
   - **Local AAR (quick start)** — download `usbdac-0.2.6.aar` from the [usbdac v0.2.6 release](https://github.com/johnneerdael/usbdac/releases/tag/v0.2.6) into `app/libs/`. The build script detects and wires it automatically (see `app/build.gradle.kts`). Commit the file so the repo stays self-contained.
   - **GitHub Packages (canonical, auto-updating)** — create a classic GitHub PAT with `read:packages`, put `gpr.user=<username>` and `gpr.token=<token>` into `~/.gradle/gradle.properties`, then uncomment the `maven.pkg.github.com` repository in `settings.gradle.kts` and the `implementation(libs.usbdac)` line in `app/build.gradle.kts`.

5. **16 KB page-size**: `.so` files are packed uncompressed and page-aligned for 16 KB-page devices; usbdac's native libs are built with the NDK r28 line. On-device verification is a Phase 1 checklist item.

If the Gradle sync fails, paste the error into an issue — the toolchain (AGP 9.5.3 / Gradle 9.6.0 / Kotlin 2.4.0 / Compose BOM 2026.12.00) is the machine-checked part of this skeleton.

## Roadmap

Phase 0 (recon) → Phase 1 (PCM tech preview) → Phase 2 (DSD, quirk DB) → Phase 3 (verification harness, crowd matrix). Full detail in [ROADMAP.md](ROADMAP.md).

## Compatibility

Phone x DAC capability results live in [COMPATIBILITY.md](COMPATIBILITY.md). If you have a USB DAC, add your data with the **DAC report** issue form — that's the single most useful way to contribute right now.

## Contributing

You don't need to code to help: DAC reports, testing APKs, and documentation fixes all count. See [CONTRIBUTING.md](CONTRIBUTING.md).

## Acknowledgments

- [**usbdac**](https://github.com/johnneerdael/usbdac) — the GPL-3.0 USB Audio Class engine this player is built on, by johnneerdael
- [**Bit-Perfect Audio Detector**](https://github.com/branches78/Bit-Perfect-Audio-Detector) — the capability-probing approach (and inspiration for our honesty standards)
- USB Audio Player PRO / eXtreamSD — for proving this architecture works on Android since 2012

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).
