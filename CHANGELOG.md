# Changelog

All notable changes to Dolphy Enhanced are recorded here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and the project uses `versionCode = MAJOR * 10 + MINOR` (`3.8` → `38`).

## [3.8] — 2026-12-16

### Fixed

- **USB IR adapters (#8).** The ElkSmart / Ocrustar encoder had three
  protocol bugs that broke most real remotes:
  - timings above 2032 µs were written to LEB128 without the protocol's ÷16
    prescaling (9000 µs became `C0 B8 02` instead of `B3 04`, 40000 µs became
    four bytes instead of `C4 13`);
  - the top-2 pulse dictionary was ordered by frequency instead of total
    duration, and the shorter pair was not always mapped to shorthand `0x00`;
  - the handshake never sent the required `FA FA FA FA` acknowledge and treated
    a missing device reply as success.

  All three are fixed; the timing and dictionary bugs are covered by tests
  against the reverse-engineered protocol examples.
- USB IR: added the missing ElkSmart product IDs `0x045C:0x0130`, `0x0133`,
  `0x0189`, `0x018F`; accept interfaces whose bulk IN and OUT endpoints do not
  share a number; release the previous session before opening a new dongle;
  log the VID/PID of an unsupported adapter or a denied permission.
- IR pack download: unpack into a staging directory and swap it in only when the
  archive is complete and non-empty. The temporary ZIP is deleted on failure,
  truncated downloads are rejected, and a failed install no longer leaves a
  half-written pack behind.
- Three Kotlin sources were stored in Windows-1251 instead of UTF-8:
  `IrWidgetRuntime.kt`, `FlipperWidgetProvider.kt` and
  `NfcTagAnalyzer.kt`. The compiler read them as invalid UTF-8, so the IR
  jammer widget looked for a corrupted category name, the universal remote
  search regex was broken, and the NFC analyser and Flipper widget showed
  garbled Cyrillic. They are now UTF-8; a unit test rejects any non-UTF-8
  source or resource file.
- IR home-screen widgets: the storm and jammer loops checked the job field
  before the assignment had happened, so they could stop immediately. They now
  use the coroutine's own `isActive` state and clear the job only when it is
  still the current one.

### Added

- Unit tests for the USB IR codecs (`UsbIrCodecsTest`), IR pack unzip and
  zip-slip protection (`IrPackStoreTest`), and source UTF-8 encoding
  (`SourceEncodingTest`).
- README section on external USB IR adapters: supported models, how to connect
  one, and what to report when a dongle is not recognised.

### Changed

- Version `3.8-enhanced` (`versionCode 38`).
- README: the translation claim now says all 1155 string keys are translated
  in 16 locales, and that some hardcoded Russian strings still bypass the
  language picker. The USB IR feature is documented.
- Corrected the 3.7 changelog: Android lint is a manual, non-blocking job, not
  a step that runs on every push.

## [3.7] — 2026-12-11

### Added

- `SECURITY.md`: data handling, every runtime permission and its purpose,
  plugin trust model, build verification and how to report a vulnerability.
- Unit tests (first in the repository): `LanguageCatalog`, `HexUtils` and
  `WordlistGenerator`, run by `gradle :app:testDebugUnitTest`.
- `tools/i18n/check_hardcoded.py`: fails when a file adds new hardcoded
  Cyrillic UI strings, so the remaining translation debt cannot grow.
- CI now runs the unit tests and the translation/hardcoded-string checks on
  every push; Android lint is a manual, non-blocking job (#5).
- `CHANGELOG.md` (this file). The release history used to live only in
  `docs/ENHANCED.md`.

### Changed

- Version `3.7-enhanced` (`versionCode 37`).
- The README no longer claims that jamming and disruption modules are absent
  from the build. They are present; the warning now says so plainly.
- `LanguageCatalog` normalises `zh-rCN` / `zh_CN` / `zh-CN` with one rule
  instead of stripping any leading `r` from every tag.
- `HexUtils` messages and code cleaned up; oversized company codes are rejected
  with a clear error instead of an integer overflow.
- Room schema export warning removed (`exportSchema = false`).

### Fixed

- The Bluetooth permission callback reported success when only one of the
  requested permissions was granted. A denied scan permission now shows the
  "permissions denied" state instead of a UI that looks ready.
- Removed unused runtime permissions from the manifest: `CAMERA`,
  `BODY_SENSORS`, `ACTIVITY_RECOGNITION`, `READ_EXTERNAL_STORAGE`,
  `READ_MEDIA_IMAGES`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VIDEO`,
  `ACCESS_COARSE_LOCATION`, and the signature-level `WRITE_SETTINGS`,
  `WRITE_SECURE_SETTINGS` and `TETHER_PRIVILEGED`. The app never used them;
  plugins still reach the camera through the system camera intent.
- The HID keyboard activity used a hardcoded Russian label; it now uses the
  translated `@string/hid_keyboard`.
- Duplicate imports and an empty `ensureIrdbCopied()` stub removed from
  `MainActivity`.

## [3.6] — 2026-10-25

### Added

- All 16 locales complete (1155 keys each), machine-translated with protected
  format specifiers and cached batches.

## [3.5] — 2026-10-12

### Added

- Spanish complete (1155/1155).

## [3.4] — 2026-10-03

### Added

- Plugins entry in the function list.
- AI provider presets (OpenRouter, Groq, Together, Mistral, Ollama).

### Removed

- Upstream promotional link in the plugin security screen.

## [3.3] — 2026-09-21

### Added

- IR database moved to a downloadable pack (`ir-pack-v1`); APK 51 → 38 MB.
- ZIP-slip check when extracting the pack.

### Fixed

- `_Converted_` remotes and the IR jammer file were never packaged by aapt2.

## [3.2] — 2026-09-10

### Changed

- ARM-only native libraries (`armeabi-v7a`, `arm64-v8a`); APK 63 → 51 MB.
- PNG crunching enabled.

## [3.1] — 2026-08-30

### Added

- French complete (1150/1150).

## [3.0] — 2026-08-18

### Added

- NFC/RFID card database expanded from 37 to 90 entries.
- French +169 strings, multilingual READMEs.
- Based on Dolphy 2.6 (GPL v3).
