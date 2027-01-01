<p align="center">
  <img src="assets/canopy.png" alt="Canopy Logo" width="120" height="120" />
</p>

<h1 align="center">Canopy</h1>

<p align="center">
  Rule-driven download organizer for Linux, Windows, and Android.
</p>

<p align="center">
  <a href="https://github.com/mmelihm/download-organizer/releases/latest">
    <img src="https://img.shields.io/github/v/release/mmelihm/download-organizer?style=for-the-badge&color=16a34a&label=Release" alt="Release" />
  </a>
  <a href="https://github.com/mmelihm/download-organizer/actions/workflows/release.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/mmelihm/download-organizer/release.yml?style=for-the-badge&label=Build" alt="Build" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-86efac?style=for-the-badge&labelColor=141917" alt="License" />
  </a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Linux-x86__64%20%7C%20ARM64%20%7C%20ARM32-FCC624?style=flat-square&logo=linux&logoColor=black" alt="Linux" />
  <img src="https://img.shields.io/badge/Windows-x64-0078D6?style=flat-square&logo=windows&logoColor=white" alt="Windows" />
  <img src="https://img.shields.io/badge/Android-ARM64%20%7C%20ARM32-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android" />
  <img src="https://img.shields.io/badge/Firefox-Extension-FF7139?style=flat-square&logo=firefoxbrowser&logoColor=white" alt="Firefox" />
  <img src="https://img.shields.io/badge/Chromium-Extension-4285F4?style=flat-square&logo=googlechrome&logoColor=white" alt="Chromium" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Rust-Core%20%26%20CLI-CE412B?style=flat-square&logo=rust&logoColor=white" alt="Rust" />
  <img src="https://img.shields.io/badge/Kotlin-Compose%20M3-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Shizuku-Supported-16a34a?style=flat-square" alt="Shizuku" />
  <img src="https://img.shields.io/badge/BLAKE3-Deduplication-1f2937?style=flat-square" alt="BLAKE3" />
  <img src="https://img.shields.io/badge/Locales-99%20Languages-22c55e?style=flat-square" alt="Locales" />
</p>

## Overview

Canopy automatically sorts incoming downloads into structured folders using configurable rules stored in `config.toml`. It skips incomplete browser downloads, avoids file overwrites with numeric suffixes, records moves for rollback, and detects duplicate content with BLAKE3 hashing.

## Downloads

Latest builds are published on [GitHub Releases](https://github.com/mmelihm/download-organizer/releases/latest).

| Platform | Architecture | Package |
| --- | --- | --- |
| Linux | `x86_64` | `Canopy-linux-x86_64-<tag>.AppImage`, `Canopy-linux-x86_64-<tag>.tar.gz` |
| Linux | `aarch64` | `Canopy-linux-aarch64-<tag>.AppImage`, `Canopy-linux-aarch64-<tag>.tar.gz` |
| Linux | `armv7` | `Canopy-linux-armv7-<tag>.tar.gz` (CLI and daemon; no desktop GUI) |
| Windows | `x64` | `Canopy-windows-x64-<tag>.zip` |
| Android | `arm64-v8a` | `Canopy-android-arm64-<tag>.apk` |
| Android | `armeabi-v7a` | `Canopy-android-arm32-<tag>.apk` |
| Browser Extensions | Desktop | `canopy-chromium-<tag>.zip`, `canopy-firefox-<tag>.xpi` |
| Browser Extensions | Android | `canopy-android-chromium-<tag>.zip`, `canopy-android-firefox-<tag>.xpi` |

## Documentation

- [Architecture](docs/architecture.md) — Repository layout, rule engine, and `config.toml` schema
- [Android](docs/android.md) — Mobile interface, permissions, Shizuku, HTTP bridge, and browser extensions
- [Building](docs/building.md) — Compilation instructions for desktop, Linux ARM, Android, and extensions
- [Releases](docs/releases.md) — Automated tag-based CI/CD pipeline, artifact matrix, and APK signing
- [Contributing](docs/contributing.md) — Workflow, commit conventions, and pull request guidelines

## Install

### Linux (`x86_64` / `aarch64` / `armv7`)

```bash
curl -fsSL https://raw.githubusercontent.com/mmelihm/download-organizer/main/scripts/install.sh | bash
```

Downloads the latest prebuilt release for your architecture, installs the available binaries into `~/.local/bin`, registers the Firefox native messaging host, and enables the background watcher service. The `x86_64` and `aarch64` packages include the desktop GUI; the `armv7` package currently includes only the CLI and daemon.

To register Chromium-based browsers, first load the unpacked `extension/` folder and copy its extension ID from the browser's extension page. Then set `CANOPY_CHROME_EXT_ID` before running the installer:

```bash
export CANOPY_CHROME_EXT_ID="your-extension-id"
curl -fsSL https://raw.githubusercontent.com/mmelihm/download-organizer/main/scripts/install.sh | bash
```

### Windows (`x64`)

One-line install (PowerShell):

```powershell
irm https://raw.githubusercontent.com/mmelihm/download-organizer/main/scripts/install.ps1 | iex
```

Downloads the latest prebuilt release, installs `organizer-gui.exe`, `organizer-daemon.exe`, and `organizer-cli.exe` into `%LOCALAPPDATA%\Canopy`, registers Firefox native messaging, and creates Desktop and Startup shortcuts.

To register Chromium browsers, first load the unpacked `extension/` folder and copy its extension ID from the browser's extension page. Set the ID before running the installer; Firefox registration does not require one:

```powershell
$env:CANOPY_CHROME_EXT_ID = "your-extension-id"
irm https://raw.githubusercontent.com/mmelihm/download-organizer/main/scripts/install.ps1 | iex
```

Or install manually: download `Canopy-windows-x64-<tag>.zip` from [GitHub Releases](https://github.com/mmelihm/download-organizer/releases/latest), extract it, and run `install-canopy.ps1`.

### Android (`arm64-v8a` / `armeabi-v7a`)

Download `Canopy-android-arm64-<tag>.apk` or `Canopy-android-arm32-<tag>.apk` from [GitHub Releases](https://github.com/mmelihm/download-organizer/releases/latest).

*(To compile from source instead, see [docs/building.md](docs/building.md).)*

### Usage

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

## License

Licensed under the [MIT License](LICENSE).
