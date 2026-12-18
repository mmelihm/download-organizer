# Canopy (`download-organizer`)

Rust-based multi-component Downloads organizer with a desktop GUI (`organizer-gui`), CLI (`organizer-cli`), background watcher & Native Messaging host (`organizer-daemon`), and browser extensions (`extension/`, `extension-firefox/`).

## Architecture
- **organizer-core** (`crates/core`): Rule engine, wildcard & template renderer (`{year}`, `{month}`, `{day}`, `{date}`, `{domain}`, `{stem}`, `{ext}`), conflict resolver, Blake3 duplicate scanner, undo journal (`journal.json`), and 99-language `i18n`.
- **organizer-gui**: `eframe`/`egui` desktop interface with preview cards, rule builder, duplicate cleaner, logs, and searchable 99-language selector.
- **organizer-daemon**: `--watch` folder monitor with Linux `xattr` (`user.xdg.origin.url` / `user.xdg.referrer.url`) detection and `notify-send` alerts; default stdio Native Messaging host for browsers.
- **organizer-cli**: Terminal commands for `init`, `plan`, `apply`, `undo`, and `dupes`.
- **Browser Extensions**: Chromium (`extension/`) and Firefox (`extension-firefox/`) extensions forwarding completed downloads to `canopy_organizer`.

## Key Features
- Multi-criteria rules by priority, extensions, wildcards, domains, keywords, exclusions, `min_size_mb`, and `min_age_days`.
- Safe moves skipping incomplete browser downloads (`.crdownload`, `.part`, `.tmp`, `.download`, `.opdownload`) with automatic conflict suffixes (`file (1).ext`) and full `undo` support.
- Blake3 content hashing for duplicate detection and cleanup.
- 99-language localization with Unicode font fallback.

## Build & Browser Setup
```bash
cargo build --release
install -Dm755 target/release/organizer-gui ~/.local/bin/organizer-gui
install -Dm755 target/release/organizer-daemon ~/.local/bin/organizer-daemon
install -Dm755 target/release/organizer-cli ~/.local/bin/organizer-cli
./scripts/install-browsers.sh ~/.local/bin/organizer-daemon
```

## Usage
- GUI: `organizer-gui`
- Daemon: `organizer-daemon --watch`
- CLI: `organizer-cli init | plan --verbose | apply | undo | dupes`


## Downloads & Install
- **Single-Layer Usage (Recommended):** No browser extension or Native Messaging setup is required. Run the GUI (`Canopy-x86_64.AppImage` on Linux or `organizer-gui.exe` on Windows), run `organizer-cli apply`, or start `organizer-daemon --watch` in the background to organize your `Downloads` folder automatically.
- **Linux (AppImage):** Download `Canopy-x86_64.AppImage` from [Releases](https://github.com/mmelihm/download-organizer/releases/latest), then run `chmod +x Canopy-x86_64.AppImage && ./Canopy-x86_64.AppImage`.
- **Windows (x64):** Download `Canopy-windows-x64.zip` from Releases, extract the archive, and run `organizer-gui.exe` or `organizer-daemon.exe --watch`.


## License
MIT
