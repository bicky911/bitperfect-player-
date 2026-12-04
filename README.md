# bitperfect-player

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android%2010%2B-green.svg)](#requirements)
[![Status: Phase 0](https://img.shields.io/badge/Status-Phase%200%20%7C%20Recon-blueviolet.svg)](ROADMAP.md)

A free, open-source **bit-perfect music player for Android and USB DACs** — in the spirit of USB Audio Player PRO (UAPP), but community-built.

It sends your music to a USB DAC **byte-for-byte identical to the file**: no resampling, no system mixer, no software volume, no DSP. What the DAC receives is exactly what you stored.

> **Status: Phase 0 (recon & planning).** No app yet — this repository currently holds the roadmap, compatibility data, and issue tooling. First runnable tech preview is targeted for Phase 1. Watch the repo if you want to follow along.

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
