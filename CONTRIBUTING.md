# Contributing

You don't need to be an Android or audio expert — most of the value this project needs right now comes from people who are neither.

## The three easiest ways to help

1. **File a DAC report** (no coding): plug your USB DAC / USB-C headphones into your phone and open a [DAC report issue](https://github.com/bicky911/bitperfect-player-/issues/new?template=dac_report.yml). Install the [Bit-Perfect Audio Detector](https://github.com/branches78/Bit-Perfect-Audio-Detector) app, paste its output. Every phone x DAC combination is real data nobody has at scale.
2. **Test pre-release APKs** (no coding): when Phase 1 builds exist, install them, play music, report what works and what doesn't on your specific gear.
3. **Fix docs**: typos, unclear explanations, translations — PRs welcome.

## Coding contributions

- **Player app** — Kotlin + Jetpack Compose, Media3/MediaSession. Good first tasks will be labeled `good first issue`.
- **Engine** — Rust (the usbdac core). Deep work happens upstream at [usbdac](https://github.com/johnneerdael/usbdac); this repo tracks quirks and integrations.
- **Quirk database** — YAML/JSON data files describing device-specific misbehavior and workarounds.

## Ground rules

- Be kind; this is a learning-friendly project.
- Discussions in issues; decisions recorded in `ROADMAP.md` (decision log).
- All code GPL-3.0-or-later, like the whole project.
