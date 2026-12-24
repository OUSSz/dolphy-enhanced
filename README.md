# Dolphy Enhanced

An enhanced fork of [Dolphy](https://github.com/unvoiddd/Dolphy-App) — an Android
multi-tool for wireless protocol research, NFC/RFID work and hardware emulation.
No root required for most modules.

**Enhanced by [camzzz](https://github.com/cameleonnbss)** · original project by
[unvoiddd](https://github.com/unvoiddd) · GNU GPL v3.

> ⚠️ Use only on devices and networks you own or are explicitly authorised to
> test. Jamming, disrupting third-party devices or intercepting other people's
> traffic is illegal in most countries. This build **does** contain disruption
> modules (Bluetooth L2CAP stress, BLE advertising spam, IR jammer); they are
> meant for lab work on your own equipment only. See [`SECURITY.md`](SECURITY.md).

---

## What this fork adds

### 16 languages, all complete
`values/` is English (the fallback), so a partially translated locale degrades to
English instead of Russian. **All sixteen locales carry the full 1162 string
keys** — no missing key falls back to English for a user who picked another
language. A searchable language picker, native language names, RTL support for
Arabic, and a "follow the system" mode.

Some hardcoded Russian strings still live in Kotlin sources and ignore the
language picker; see the roadmap in [`docs/ENHANCED.md`](docs/ENHANCED.md).

`English · Русский · Français · Español · Deutsch · Italiano · Português ·
Türkçe · Українська · Polski · العربية · हिन्दी · Bahasa Indonesia · 中文 ·
日本語 · 한국어`

### External USB IR adapters
Phones without a built-in IR emitter can send IR through a USB-C / USB-OTG
adapter. Supported families:

- **ZaZa Remote / Tiqiaa / Tview** — VID `0x10C4` or `0x045E`, PID `0x8468`.
- **ElkSmart / Ocrustar D552 and D226** — VID `0x045C`, PIDs `0x0130`,
  `0x0131`, `0x0132`, `0x0133`, `0x0134`, `0x014A`, `0x0184`, `0x0189`,
  `0x018F`, `0x0195`, `0x02AA`.

Plug the dongle in, accept the Android USB permission prompt, and wait for the
"IR module connected" popup. Every IR screen (TV remotes, Flipper database,
universal remotes, jammer, storm and the IR widgets) then sends through the
dongle automatically; the built-in emitter is not required. Version 3.8 fixed
the ElkSmart timing prescaling, pulse-dictionary ordering and handshake ACK that
broke most real commands.

Version 3.9 makes USB IR failures visible. If you deny the USB permission, if
Android grants it but the dongle does not answer, or if the attached device is
an unsupported USB serial chip (CH340/CH341, CP2102, FT232, PL2303) or a
vendor-defined HID device, Dolphy shows a dialog with the VID:PID, the reason
and a Retry button. The handshake also accepts `FA FA FA FA` version replies,
tries every interface and endpoint pair, and spaces ElkSmart frames by 2 ms.

Generic USB-serial adapters (CH340, CP2102) cannot send IR in Dolphy: they are
different chip families with their own serial protocol, not IR dongles. HID IR
dongles are not supported either. If your adapter is not detected, open an issue
with its vendor and product ID. The app logs unsupported devices under the
`UsbIrManager` logcat tag as `vid=0x… pid=0x…`.

### Wordlists that do not blow up the phone
- Bundled packs streamed line by line (`common`, `router_defaults`).
- Imported lists are normalised once and stored as files, not in
  SharedPreferences — a 14M-line rockyou import no longer OOMs.
- **Generated patterns**: masks produce hundreds of thousands of realistic
  candidates (8-digit space with an even stride, word+year, word+4 digits,
  vendor+suffix) with zero APK weight.

### Card database
A browsable reference of 90 NFC/RFID families — MIFARE Classic/Plus/DESFire,
NTAG, ICODE, FeliCa, Calypso, EMV AIDs (Visa, Mastercard, Amex, UnionPay, JCB,
MIR), HID iCLASS/Seos, LEGIC, City Union / T-Union transit, ePassport, hotel
keys, and the 125 kHz credentials a phone *cannot* read. Searchable by name,
standard, ATQA/SAK or AID.

### Root detection
`RootDetector` reports whether the device is rooted, which manager is installed
(Magisk / KernelSU / APatch / SuperSU), the `su` path and version — cached for a
minute and bounded by a timeout, so a denied Magisk prompt cannot hang the UI.

### Developer tooling
- `tools/i18n/` — parity, generation and coverage checks for translations.
- `tools/new-module.py` — scaffolds a screen, its strings, and prints the catalog
  and nav snippets to paste.
- `docs/ADD-A-MODULE.md` — the three extension paths (plugin / native / assets).

---

## Build

```bash
# Windows
gradlew.bat assembleDebug

# Linux / macOS (no wrapper script in this repo — use a local Gradle 8.11+)
gradle assembleDebug
```

Requires JDK 17+ and Android SDK 36. The output APK lands in
`app/build/outputs/apk/debug/`. The repository has no Unix Gradle wrapper yet;
use a local Gradle 8.11+ (`gradle :app:assembleDebug`).

Release builds are signed with the debug key by default — replace
`signingConfigs` before publishing.

## Project layout

```
app/src/main/java/com/droid/dolphy/     Kotlin sources (Compose UI + engines)
app/src/main/assets/                    IR pack fallback (tv_best_remotes), BLE payloads, wordlists, NFC cards
app/src/main/res/raw/ir_pack_manifest.json  IR pack manifest: download URL, version, SHA-256
app/src/main/res/values/                English strings (default)
app/src/main/res/values-<lang>/         Translations
tools/                                  i18n pipeline + module scaffolder
docs/                                   Module guide, changelog, roadmap
plugin-examples/                        .dolphyplugin samples
```

## Documentation

- [`CHANGELOG.md`](CHANGELOG.md) — release history from 3.0 to 3.9.
- [`SECURITY.md`](SECURITY.md) — data handling, permissions, plugin trust model
  and how to verify a build. Read this first if a scanner flagged the APK.
- [`docs/ENHANCED.md`](docs/ENHANCED.md) — detailed notes for each release,
  roadmap, and what is deliberately out of scope.
- [`docs/MODULE-ROADMAP.md`](docs/MODULE-ROADMAP.md) — the full module roadmap.
- [`docs/ADD-A-MODULE.md`](docs/ADD-A-MODULE.md) — extend the app.

This README is also available in:
[Français](README-fr.md) · [Español](README-es.md) · [Deutsch](README-de.md) ·
[Русский](README-ru.md) · [中文](README-zh.md)

## Continuous integration

Every push to `main` and every pull request runs the translation checks, the
hardcoded-string guard, the unit tests and a debug build
(`.github/workflows/build.yml`).

Android lint is a **manual** job in that workflow. On this codebase it was still
analysing after 30 minutes locally and on a clean runner, so it does not gate
builds. Run it from the Actions tab (`Run workflow`) when you need it.

## Releases

Publishing a GitHub release runs `.github/workflows/release.yml`. That job builds
the APK from the tagged commit, runs the unit tests, and attaches
`Dolphy-Enhanced-<tag>-debug.apk` to the release.

## Licence

GNU GPL v3. See [`LICENSE`](LICENSE). The upstream attribution stays: it is a
licence requirement, not a courtesy.
