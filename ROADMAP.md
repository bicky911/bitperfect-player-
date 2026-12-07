# Roadmap

Working plan, revised as we learn. Dates assume evenings-and-weekends pace.

## Phase 0 — Recon & foundations

- [x] Capability probe on the founder's phone (Sonic Probe report → COMPATIBILITY.md row 1)
- [x] Confirm target hardware: Samsung SM-S938B (Android 17) + USB-C headphone (UAC, 44.1/48 kHz, 16/24-bit)
- [x] License & distribution decisions (GPL-3.0, GitHub Releases only)
- [ ] Acquire reference DAC dongle with rate display (FiiO KA5-class target)
- [ ] Build & run usbdac validator app on real hardware
- [ ] Kernel alt-settings dump via `adb shell cat /proc/asound/card*/stream0`
- [x] Project scaffold: this repo, issue forms, compatibility table (2026-12-05)

## Phase 1 — v0.1 tech preview (current, target: ~2 months)

- [x] Gradle/Kotlin app shell (minSdk 29) + usbdac AAR wired in (2026-12-05: AGP 9.5.3 / Gradle 9.6.0 / Kotlin 2.4.0 / Compose; AAR wiring = `app/libs` auto-detect or GitHub Packages)
- [x] USB enumeration + permission-flow UI (2026-12-05: live device list — vid:pid shown as the future quirk-DB key, UAC/HID tags, attach/detach handling, per-device grants)
- [x] Music library scan (2026-12-05: MediaStore rows + own header parser — FLAC STREAMINFO / WAV fmt incl. EXTENSIBLE / AIFF COMM; float and unreadable files counted, not hidden; full tags land with playback)
- [x] PCM playback over direct USB (2026-12-05: WAV path — engine claims the granted DAC, exact-rate/depth negotiation, live bit-perfect line from the library's payload audit, DAC hardware volume, seek; 16/24/32-bit at every rate the DAC advertises)
- [x] CI: debug APK artifact on every push/PR (2026-12-07: Actions build green — usbdac AAR SHA-256 pinned, zero secrets, `compileSdk` 37.2)
- [ ] FLAC decoding: native libFLAC via JNI vs JVM decoder — the next decision
- [ ] Per-track format switching with honest indicator (bit-perfect / resampled + why)
- [ ] MediaSession + `mediaPlayback` foreground service + notifications
- [ ] Native build: 16 KB page-size aligned from day one
- [ ] First GitHub Release: signed APK in Releases

## Phase 2 — Real player (target: +2–3 months)

- [ ] DoP (DSD64/128) and native DSD playback
- [ ] Hardware volume UI (UAC Feature Unit; catalog HID-volume quirks)
- [ ] Gapless playback incl. across sample-rate switches
- [ ] Quirk database v1 (data files, not code)
- [ ] USB hot-plug / detach / re-attach handling
- [ ] SoXR fallback path ("resampling, not bit-perfect") for fixed-rate dongles & built-in speaker use

## Phase 3 — Proof & community

- [ ] Linux verification harness (usbmon + Wireshark; packet-level sample-accuracy proof)
- [ ] Digital loopback null-test protocol (S/PDIF)
- [ ] Crowd-sourced phone x DAC matrix: issue form → CI-generated table
- [ ] Contributor docs, F-Droid packaging (reproducible builds)

---

## Decision log

| Date | Decision | Why |
|---|---|---|
| 2026-12-07 | Debug APKs ship as CI artifacts (hash-pinned AAR, zero secrets); signed Release APK stays the Phase 1 milestone | Anyone can run the app with no toolchain today; Releases keep the signed/announced weight. |
| 2026-12-05 | Playback v1: WAV-only, direct USB, exact-format negotiation, no conversion fallback | Smallest correct first leg; a DAC that cannot run the file's exact rate/depth fails with the library's own reason. Silent resampling is what this project exists to prevent (SoXR fallback is Phase 2, labeled). |
| 2026-12-05 | Engine drives `UsbDac.open` + `negotiate` directly; `OutputSelector` deferred to Phase 2 | Route choice matters once fallback routes exist; v1 has exactly one output to be honest about. |
| 2026-12-05 | Session opens with `requireHardwareVolume = false` | Fixed-level DACs still play; the UI states the DAC runs at its own level rather than refusing audio outright. |
| 2026-12-05 | WAV reader adapts packed 24-bit into 4-byte subslots (left-justified) | UAC2 DACs run 24-bit audio in 32-bit slots; the widening is value-preserving, so the wire audit still passes. |
| 2026-12-05 | Library scan parses file headers itself (FLAC STREAMINFO / WAV fmt / AIFF COMM) | MediaMetadataRetriever's lossless metadata is patchy and can misreport bit depth; a bit-perfect player shows header truth only. |
| 2026-12-05 | Toolchain: AGP 9.5.3 / Gradle 9.6.0 / Kotlin 2.4.0 / Compose BOM 2026.12.00 | Mirrors usbdac's proven AGP 9.x pattern (built-in Kotlin + compose plugin); AGP 9.5.3 officially supports API 37. |
| 2026-12-05 | License: GPL-3.0-or-later | Building on usbdac (GPL-3.0); project not business. |
| 2026-12-05 | No app store; GitHub Releases only | Free public project, no store gates, sideload audience self-selects. |
| 2026-12-05 | minSdk 29 (Android 10) | Older USB host stacks multiply quirks for near-zero users. |
| 2026-12-05 | v1 formats: PCM only (FLAC/WAV) | Smallest correct v1; DSD deferred to Phase 2. |
| 2026-12-05 | Public repo from day one | Project homepage + immediate DAC reports. |
| 2026-12-04 | Engine: usbdac (Route B, userspace UAC driver) | Founder's phone (SM-S938B): all mixer profiles DEFAULT → native bit-perfect (Route A) unavailable on Samsung. |
| 2026-12-05 | USB device screen before playback | Grants are the gate for every Route B session; also the earliest honest-signal surface (UAC vs non-audio tagging). |
