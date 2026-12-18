<p align="center">
  <img src="assets/canopy.png" alt="Canopy Logo" width="128" height="128" />
</p>

<h1 align="center">Canopy — Download Organizer</h1>

<p align="center">
  A safe, rule-driven Downloads organizer built with Rust for Linux, Windows, and Android.
</p>

<p align="center">
  <a href="https://github.com/mmelihm/download-organizer/releases/latest">
    <img src="https://img.shields.io/github/v/release/mmelihm/download-organizer?style=for-the-badge&color=16a34a&label=Release" alt="Latest Release" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-86efac?style=for-the-badge&labelColor=141917" alt="MIT License" />
  </a>
  <img src="https://img.shields.io/badge/Built%20with-Rust-orange?style=for-the-badge&logo=rust" alt="Built with Rust" />
  <img src="https://img.shields.io/badge/Android-ARM64%20%7C%20ARM32-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android ARM64 & ARM32" />
  <img src="https://img.shields.io/badge/Shizuku-Supported-16a34a?style=for-the-badge" alt="Shizuku Supported" />
  <img src="https://img.shields.io/badge/Locales-99%20Desktop%20%7C%2019%20Android-22c55e?style=for-the-badge" alt="Locales" />
</p>

## Download

Get the latest release of Canopy from [GitHub Releases](https://github.com/mmelihm/download-organizer/releases/latest):

| Platform | Architecture | Package |
| --- | --- | --- |
| Linux | `x86_64` | `Canopy-x86_64.AppImage` / `Canopy-linux-x64.tar.gz` |
| Linux | `arm64` (`aarch64`) | `Canopy-aarch64.AppImage` / `Canopy-linux-arm64.tar.gz` |
| Linux | `arm32` (`armv7`) | `Canopy-linux-arm32.tar.gz` (CLI + daemon + extensions) |
| Windows | `x64` | `Canopy-windows-x64.zip` |
| Android | `arm64-v8a` | `Canopy-android-arm64-v*.apk` |
| Android | `armeabi-v7a` (`arm32`) | `Canopy-android-arm32-v*.apk` |
| Android Browsers | Firefox / Chromium | `canopy-android-firefox.xpi` / `canopy-android-chromium.zip` |

**[View All Releases](https://github.com/mmelihm/download-organizer/releases)**

## Features

- **Rule-based organization:** Filter by file extensions, filename wildcards, download domains, keywords, exclusions, minimum size, and age.
- **Desktop GUI (`egui`):** Manage rules, preview plans, inspect logs, and scan duplicate files.
- **Android app (Kotlin + Jetpack Compose Material 3):** Compact desktop-style interface with `Plan`, `Service`, `Rules`, and `Duplicates` tabs, powered directly by the Rust core (`liborganizer_jni.so`).
- **Shizuku support (Android):** Automatically requests Shizuku permission when active and displays UID status in the header.
- **Command-line interface (`organizer-cli`):** Initialize config, dry-run plan, apply moves, undo batches, and detect duplicates.
- **Background monitoring (`organizer-daemon`):** Watches your Downloads folder, supports desktop Native Messaging, and exposes an optional localhost HTTP bridge (`--bridge --port 19742`).
- **Safer file handling:** Skips incomplete downloads (`.crdownload`, `.part`, `.tmp`, `.download`, `.opdownload`), avoids overwrites with suffix conflict handling, and keeps an undo journal (`journal.json`).
- **Duplicate detection:** Content-based scanning with BLAKE3 hashes.
- **Browser integrations:** Desktop Chromium/Firefox Native Messaging extensions plus dedicated Android Firefox and Chromium extensions.
- **Internationalization:** 99 locales on desktop core and 19 languages in the Android app with instant switching.

## Components

| Component | Description |
| --- | --- |
| `organizer-core` | Shared rule engine, file operations, conflict handling, BLAKE3 duplicates, undo journal, and i18n |
| `organizer-gui` | Desktop graphical interface (`egui`/`eframe`) |
| `organizer-cli` | Command-line interface |
| `organizer-daemon` | Background folder watcher, Native Messaging host, and localhost HTTP bridge |
| `organizer-android-ffi` | Rust JNI bridge compiled to `liborganizer_jni.so` (`arm64-v8a` & `armeabi-v7a`) |
| `android/` | Native Android app (Jetpack Compose Material 3, Foreground Service, Shizuku, 19 languages) |
| `extension/` | Desktop Chromium extension |
| `extension-firefox/` | Desktop Firefox extension |
| `extension-android-chromium/` | Android Chromium extension (Kiwi, Lemur, Quetta) |
| `extension-android-firefox/` | Android Firefox extension (Fenix, Iceraven, Mull, Fennec) |

## Getting Started

### Linux (`x86_64` / `aarch64` AppImage)

```bash
chmod +x Canopy-*.AppImage
./Canopy-*.AppImage
```

### Linux (`arm32` CLI & Daemon)

Extract `Canopy-linux-arm32.tar.gz` and run `organizer-cli` or `organizer-daemon --watch`.

### Windows (`x64`)

1. Download and extract `Canopy-windows-x64.zip`.
2. Run `organizer-gui.exe`.

### Android (`arm64-v8a` / `armeabi-v7a`)

1. Download the APK matching your device architecture (`arm64` for modern phones, `arm32` for 32-bit devices).
2. Install the APK and grant file access and notification permissions when prompted (banners hide automatically once granted).
3. Optional: install and start Shizuku for elevated status, and enable the background watcher + local HTTP bridge (`127.0.0.1:19742`).

## Documentation

- [Architecture](docs/architecture.md) — Repository layout, rule engine flow, and shared `config.toml` schema
- [Android](docs/android.md) — Mobile UI, permissions, Shizuku, HTTP bridge, and browser extensions
- [Building](docs/building.md) — Compilation instructions for Linux (`x86_64`, `arm64`, `arm32`), Android, and extensions
- [Releases](docs/releases.md) — Automated CI/CD pipeline, artifact matrix, and APK signing
- [Contributing](docs/contributing.md) — Workflow, commit conventions, and pull request guidelines

### Build from Source (Desktop)

```bash
git clone https://github.com/mmelihm/download-organizer.git
cd download-organizer
cargo build --release -p organizer-gui -p organizer-daemon -p organizer-cli
```

## Usage

```bash
organizer-gui
organizer-cli init
organizer-cli plan --verbose
organizer-cli apply
organizer-cli undo
organizer-cli dupes
organizer-daemon --watch
organizer-daemon --bridge --port 19742
```

## Automatic Releases (CI/CD)

Every pushed Git tag matching `v*` (for example `v1.0.1`, `v1.0.2`, `v1.1.0`) automatically triggers `.github/workflows/release.yml`, building and publishing:

- `Canopy-x86_64.AppImage` & `Canopy-linux-x64.tar.gz`
- `Canopy-aarch64.AppImage` & `Canopy-linux-arm64.tar.gz`
- `Canopy-linux-arm32.tar.gz`
- `Canopy-windows-x64.zip`
- `Canopy-android-arm64-<tag>.apk` & `Canopy-android-arm32-<tag>.apk`
- `canopy-android-firefox.xpi` & `canopy-android-chromium.zip`

## License

This project is licensed under the [MIT License](LICENSE).

---

<p align="center">
  Built with Rust · <a href="https://github.com/mmelihm/download-organizer">github.com/mmelihm/download-organizer</a>
</p>
