# Compatibility matrix

Real, probed hardware data — not marketing specs. Add yours via the **DAC report** issue form.

Terms:
- **Route A (native bit-perfect)**: Android 14+ `AudioMixerAttributes` with `MIXER_BEHAVIOR_BIT_PERFECT`, as exposed by the phone's audio HAL.
- **Route B (direct driver)**: this project's userspace UAC driver (usbdac) claiming the device directly — works regardless of HAL support.
- **Verified**: proven by bus capture / loopback. **By construction**: design guarantees it, not yet capture-verified.

## Phones

| Phone | OS | Native bit-perfect (Route A) | Notes |
|---|---|---|--- |
| Samsung Galaxy S25 Ultra (SM-S938B) | Android 17 (API 37), build CP2A.260605.016.S938BXXSEDZK4 | **No** | All 8 mixer profiles report behavior `DEFAULT`; none expose `MIXER_BEHAVIOR_BIT_PERFECT`. Preferred-mixer request accepted & read-back matched — configuration evidence only. Route B required. |

## USB-C audio devices (as seen by Route B)

| Device | UAC? | Rates | Bit depths | Notes |
|---|---|---|---|---|
| Generic USB-C headphone (founder's, brand TBD) | Yes — digital UAC output, media route for USAGE_MEDIA present | 44.1 / 48 kHz | 16-bit, 24-bit packed (framework also reports PCM float) | Stereo. Four format combos exercisable for per-track switching. No display → not usable as verification target; verification via Linux harness later. |

## Legend / methodology

- Probe source: Sonic Probe / Bit-Perfect Audio Detector class tools + `adb shell cat /proc/asound/card*/stream0`.
- "Configuration evidence only" = framework responses; never equal to sample-level proof. Sample-level proof = usbmon capture or S/PDIF loopback null test.

> Want your row here? Open a [DAC report issue](https://github.com/bicky911/bitperfect-player-/issues/new?template=dac_report.yml).
