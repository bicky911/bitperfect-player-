# Compatibility matrix

Real, probed hardware data — not marketing specs. Add yours via the **DAC report** issue form.

Terms:
- **Route A (native bit-perfect)**: Android 14+ `AudioMixerAttributes` with `MIXER_BEHAVIOR_BIT_PERFECT`, as exposed by the phone's audio HAL.
- **Route B (direct driver)**: this project's userspace UAC driver (usbdac) claiming the device directly — works regardless of HAL support.
- **Verified**: proven by bus capture / loopback. **By construction**: design guarantees it, not yet capture-verified.

## Phones

| Phone | OS | Native bit-perfect (Route A) | Notes |
|---|---|---|---|
| Samsung Galaxy S25 Ultra (SM-S938B) | Android 17 (API 37), build CP2A.260605.016.S938BXXSEDZK4 | **No** | All 8 mixer profiles report behavior `DEFAULT`; none expose `MIXER_BEHAVIOR_BIT_PERFECT`. Preferred-mixer request accepted & read-back matched — configuration evidence only. Route B required. |

## USB-C audio devices (as seen by Route B)

| Device | UAC? | Rates | Bit depths | Notes |
|---|---|---|---|---|
| JieLi USB-C digital earphones — VID:PID `3654:5678` (founder's) | Yes — UAC 1.0 (AudioControl 1.00), USB 1.10 full-speed | 44.1 / 48 kHz | 16-bit, 24-bit packed (framework also lists PCM float = Android's internal mixing format) | Stereo. Playback endpoint 0x03 OUT isochronous: alt 1 = 288 B/frame (48 kHz × 3 B × 2 ch → a real 24-bit path), alt 2 = 192 B/frame (16-bit); 44.1 kHz via UAC1 sample-rate control. Mic on IN endpoint 0x83 + HID volume buttons. Plain IT→FU→OT topology — no quirks expected. No display → verification via bus capture, not front-panel readout. [Full report](docs/device-reports/2026-12-05-sm-s938b-jieli-3654-5678.txt) |

## Device reports (raw Sonic Probe captures)

| Date | Host | Device | Report |
|---|---|---|---|
| 2026-12-05 | SM-S938B, Android 17 (API 37) | JieLi USB-C earphones, `3654:5678`, UAC 1.0 | [2026-12-05-sm-s938b-jieli-3654-5678.txt](docs/device-reports/2026-12-05-sm-s938b-jieli-3654-5678.txt) |

### 2026-12-05 — JieLi USB-C earphones on SM-S938B: what it means

- **Route A confirmed dead on this host.** The mixer-profile query returned 8 profiles — all behavior `DEFAULT`. The preferred-mixer request (44.1 kHz / 16-bit / stereo) was **accepted, read-back matched, and cleared** — yet behavior stays `DEFAULT`: Android stored the preference without committing to no-mixing / no-resampling. The probe itself labels this "configuration evidence only"; no active stream, no sample-level verification. Route B (usbdac userspace driver) is the only bit-perfect path here.
- **The cheap dongle is a real 24-bit test target, today.** Endpoint 0x03 OUT carries 288-byte isochronous frames = 48 kHz × 3 B × 2 ch (24-bit stereo) on alt 1, and 192-byte frames (16-bit) on alt 2; 44.1 kHz is selectable via the UAC1 sample-rate control. Both Phase 1 test cases — 44.1/16 (CD bit-perfect) and 48/24 — exist before the planned DAC purchase.
- **Plain UAC 1.0 topology** (IT → Feature Unit → OT on playback, capture leg, HID buttons, no feedback endpoint): no quirks expected; first Route B run will confirm. Quirk-DB candidate: `3654:5678`.

## Legend / methodology

- Probe source: Sonic Probe / Bit-Perfect Audio Detector class tools + `adb shell cat /proc/asound/card*/stream0`.
- "Configuration evidence only" = framework responses; never equal to sample-level proof. Sample-level proof = usbmon capture or S/PDIF loopback null test.

> Want your row here? Open a [DAC report issue](https://github.com/bicky911/bitperfect-player-/issues/new?template=dac_report.yml).
