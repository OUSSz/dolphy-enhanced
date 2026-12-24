# Changelog

All notable changes to Dolphy Enhanced are recorded here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and the project uses `versionCode = MAJOR * 10 + MINOR` (`3.9` → `39`).

## [Unreleased]

### Added

- **Configurable shortcut widget.** A new home-screen widget opens any module
  instead of the fixed BLE spam widget: placing it asks which module it
  should open (all 20 built-in modules, grouped by section), and the pencil
  button on the widget — or the launcher's Reconfigure action on Android
  12+ — changes the choice afterwards. Each widget keeps its own choice; a
  widget that was never configured shows a prompt and opens the picker. The
  HID keyboard opens its own activity directly, every other module opens
  through `MainActivity`'s `EXTRA_NAV_ROUTE` deep link.
- **IR pack manifest + SHA-256 verification (#2).** The downloadable IR
  pack is now described by a manifest, `app/src/main/res/raw/ir_pack_manifest.json`
  (pack URL, version `v1`, expected SHA-256, size), which `IrPackStore`
  consults on every download. After downloading, the pack's SHA-256 is
  verified against the manifest before it is unpacked; on mismatch the
  download is rejected with a clear error and never used, and the installed
  pack's version is recorded in the `.installed` marker. Covered by
  `IrPackStoreTest` (manifest parsing/validation, known-digest SHA-256,
  accept/reject verification). Docs that still described the IR database
  as bundled in the APK are corrected (README, `docs/ADD-A-MODULE.md`,
  `docs/ENHANCED.md`, `docs/IMPROVEMENTS.md`, `docs/MODULE-ROADMAP.md`).
- **Baseline profile + R8 rules for startup (#19).** `app/src/main/baseline-prof.txt`
  is a hand-written startup profile covering the launch path only:
  `DolphyApplication.onCreate` (plugin system init, `AppLocale`), `MainActivity`
  (permissions, `DolphyRepository`, `UsbIrManager`, IR index warm-up), the
  splash / consent / first-screen composition (`MainScreen`, `MainScaffold`,
  the Bluetooth first screen, or the Functions screen when that is the saved
  start destination) and the theme/backdrop code the first frame needs. The
  libraries (Compose, Material 3, Navigation, Activity) ship their own
  profiles in their AARs and AGP merges those, so this file lists app code
  only — 14 `HSP` method rules whose signatures were verified against the
  sources, plus class rules. `androidx.profileinstaller:profileinstaller:1.4.1`
  is now a dependency so the profile is installed on first launch for
  sideloaded APKs too (Google Play applies it itself); its startup
  initializer runs automatically, no code change. `proguard-rules.pro` gained
  an explicit keep for the installer and an audit note: the existing rules
  already cover every reflection/serialization user (Room, kotlinx.serialization,
  Chaquopy, Rhino, Ktor, Shizuku, plugin reflection over app classes,
  material-icons classes loaded by name), and the broad `com.droid.dolphy.**`
  keep stays because plugins reflect over app classes by name. Startup-time
  improvement was not measured — there is no device benchmark in CI; the
  deliverable is the profile plus the rules plus a green build.
- **BLE scanner: OUI/company resolution (#11).** Every discovered BLE
  device now shows its manufacturer next to it in the scanner list,
  resolved offline from the first three octets of its MAC address
  against the bundled `assets/oui/manufacturers.json` table (335
  curated prefixes) via `OuiDatabase` — in the NRF scanner card (also
  always shown in the expanded details), the Audio scanner rows, and
  the WhisperPair scanner / paired / TWS lists. Unknown prefixes show
  an explicit "Unknown" state (`oui_unknown`, EN/RU) instead of
  hiding the row. The lookup is cached after the first asset read, so
  a scan list resolves without any network. `OuiDatabaseTest` covers
  the bundled table's shape and known vendors, the pure
  prefix/lookup core, and the no-assets fallback.
- **Wordlist packs in more languages (#10).** The brute-force password
  dialog can now add bundled wordlist packs per language, from a picker
  ("Add a language pack") that lists the packs not added yet:
  Arabic (`common_ar.txt`, 223 entries), Spanish (`common_es.txt`, 235),
  French (`common_fr.txt`, 199), Japanese (`common_ja.txt`, 212),
  Russian (`common_ru.txt`, 202) and Chinese (`common_zh.txt`, 179) —
  common passwords in each language (local words and names, keyboard
  walks, and `123` / `2024` suffixed forms), declared in
  `assets/wordlists/manifest.json` with localised titles. Added packs are
  streamed from assets like imported lists, shown with a "Built-in" badge,
  and restored on the next launch (previously only imported lists were
  restored, so a bundled pack would have vanished).
- **Cyrillic and CJK keyboard patterns in `WordlistGenerator`.** Two new
  recipes walk the non-Latin keyboard rows the way `qwertyuiop` walks the
  Latin ones: `keyboard_cyrillic` (the three ЙЦУКЕН rows, 56 candidates)
  and `keyboard_cjk` (the four kana rows of the Japanese JIS keyboard, 92
  candidates). The rows are written as `\u` escapes: they are layout data,
  not user-visible text, and the i18n guard counts raw Cyrillic literals.
  The generated pack grows from 420,000 to 500,000 candidates.
- `WordlistPacksTest`: the manifest and every pack file are verified in
  CI — pack ids and title keys, no duplicate or unusable lines, at least
  50 usable (>= 8 char) entries per pack, and words in each pack's own
  script.

## [3.9] — 2026-12-17

### Fixed

- **USB IR: permission granted, then nothing (#8).** After Android's USB
  permission dialog, every failure path in `UsbIrManager` returned silently, so
  a supported dongle that could not be opened showed no popup and sent no
  signal. The manager now tells the user what happened:
  - a denied permission shows a dialog with the dongle VID:PID and a Retry
    button, and the permission prompt is not reopened on every resume;
  - a granted permission that still fails to open shows the reason (no usable
    endpoints, Android could not open the device, interface claim failed, or
    no handshake reply) with a Retry button;
  - USB serial chips (CH340/CH341, CP2102, FT232, PL2303) and vendor-defined
    HID devices show that they are not supported IR adapters.
- **ElkSmart / Ocrustar handshake was too strict.** It now scans the reply for
  the marker instead of requiring it at byte 0 (some dongles emit a leading
  iAP2 detect sequence), accepts a `FA FA FA FA <version>` reply without
  echoing `FA` back (which caused an ACK loop), reads until the reply arrives
  instead of a single 450 ms transfer, and falls back to the USB PID for the
  D552/D226 subtype.
- **Interface and endpoint selection.** Opening a dongle now tries every
  interface and endpoint pair, bulk pairs first on all interfaces and then
  interrupt pairs, including cross-numbered OUT/IN pairs. Previously only the
  first interface with any IN+OUT pair was tried.
- **USB I/O no longer blocks the UI thread.** Opening and the handshake run on
  a dedicated background thread. ElkSmart frames are spaced by 2 ms like the
  vendor app, and the IN endpoint is drained after sending.

### Added

- `UsbIrManagerLogicTest`: handshake reply parsing (device ID, `FA` version,
  leading noise, short replies), subtype fallback, endpoint pair ordering,
  candidate ranking, serial bridge/HID classification, frame delay and the
  permission gate (ask once, stop after denial, reset on retry/attach/detach).
- Seven new strings for the USB IR problem dialogs, translated in all 16
  locales (1162 keys each). The i18n coverage and escaping checks now read
  every XML file in each `values*` folder.

### Changed

- Version `3.9-enhanced` (`versionCode 39`).
- README documents the new USB IR error messages and the unsupported
  serial/HID adapters.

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
