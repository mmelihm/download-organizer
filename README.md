# Canopy — Download Organizer


<p align="center">
  <a href="https://github.com/mmelihm/download-organizer/releases/latest">
    <img src="https://img.shields.io/badge/Download-Latest%20Release-brightgreen?style=for-the-badge&logo=github" alt="Download Latest Release">
  </a>
</p>

## ⬇️ Download

Get the latest version of Canopy:

| Platform | Download |
|---|---|
| 🐧 Linux (x86_64) | [Download AppImage](https://github.com/mmelihm/download-organizer/releases/latest) |
| 🪟 Windows (x64) | [Download ZIP](https://github.com/mmelihm/download-organizer/releases/latest) |

**[View All Releases](https://github.com/mmelihm/download-organizer/releases)**

---


A safe, rule-driven Downloads organizer built with Rust. Canopy helps keep your Downloads folder organized through configurable rules, a desktop interface, command-line tools, background monitoring, and optional browser integrations.

## Features

- **Rule-based organization:** Create rules using file extensions, filename wildcards, domains, keywords, exclusions, minimum file size, and file age.
- **Desktop GUI:** Manage rules, preview organization, inspect logs, and review duplicate files through an `egui` interface.
- **Command-line interface:** Initialize configuration, preview planned changes, apply organization, undo moves, and find duplicates.
- **Background monitoring:** Watch your Downloads folder and organize new files automatically.
- **Safer file handling:** Skip incomplete browser downloads such as `.crdownload`, `.part`, `.tmp`, `.download`, and `.opdownload`.
- **Conflict handling:** Avoid overwriting existing files by adding a suffix to conflicting filenames.
- **Undo support:** Keep a journal of file operations so supported moves can be reversed.
- **Duplicate detection:** Find duplicate content using BLAKE3 hashes.
- **Browser integrations:** Optional Chromium- and Firefox-based extensions can forward completed downloads to the organizer.
- **Internationalization:** Includes localization support for 99 languages.

## Components

| Component | Description |
| --- | --- |
| `organizer-core` | Shared rule engine, file operations, conflict handling, duplicate scanning, undo journal, and localization |
| `organizer-gui` | Desktop graphical interface |
| `organizer-cli` | Command-line interface |
| `organizer-daemon` | Background folder watcher and browser Native Messaging host |
| `extension/` | Chromium browser extension |
| `extension-firefox/` | Firefox browser extension |

## Getting Started

### Download a Release

Prebuilt downloads are available on the [GitHub Releases](https://github.com/mmelihm/download-organizer/releases) page.

**Linux (x86_64 AppImage):**

1. Download `Canopy-x86_64.AppImage` from Releases.
2. Open a terminal in the download directory.
3. Make it executable and run it:

```bash
chmod +x Canopy-x86_64.AppImage
./Canopy-x86_64.AppImage
```

**Windows (x64):**

1. Download `Canopy-windows-x64.zip` from Releases.
2. Extract the archive.
3. Run `organizer-gui.exe`.

### Build from Source

#### Requirements

- Rust toolchain and Cargo
- A supported desktop environment for the GUI
- On Linux, the system libraries required by `eframe`/`egui` and your platform's windowing backend

Clone the repository and build the workspace:

```bash
git clone https://github.com/mmelihm/download-organizer.git
cd download-organizer
cargo build --release
```

The release binaries are created in `target/release/`.

To install the binaries into your user-local executable directory on Linux:

```bash
mkdir -p ~/.local/bin
install -Dm755 target/release/organizer-gui ~/.local/bin/organizer-gui
install -Dm755 target/release/organizer-daemon ~/.local/bin/organizer-daemon
install -Dm755 target/release/organizer-cli ~/.local/bin/organizer-cli
```

Make sure `~/.local/bin` is in your `PATH`.

## Usage

### Desktop GUI

```bash
organizer-gui
```

### Command-Line Interface

Initialize the organizer configuration:

```bash
organizer-cli init
```

Preview the planned file operations before applying them:

```bash
organizer-cli plan --verbose
```

Apply the organization:

```bash
organizer-cli apply
```

Undo supported operations recorded in the journal:

```bash
organizer-cli undo
```

Find duplicate files:

```bash
organizer-cli dupes
```

> **Tip:** Review the plan before running `apply`. File organization changes the locations of files in your Downloads folder.

### Background Watcher

Start the background watcher:

```bash
organizer-daemon --watch
```

Keep the daemon running in the background to monitor the Downloads folder. Configure your preferred service manager if you want it to start automatically when you log in.

## Browser Extensions (Optional)

Browser integration is optional. The organizer can be used without installing either browser extension.

The repository includes:

- `extension/` — Chromium extension
- `extension-firefox/` — Firefox extension

The browser extensions use a Native Messaging host to communicate with `organizer-daemon`.

On Linux, the repository includes an installation helper:

```bash
./scripts/install-browsers.sh ~/.local/bin/organizer-daemon
```

Follow the instructions printed by the script and your browser's extension-management page to complete setup.

## How Organization Rules Work

Rules can use multiple conditions, including:

- File extensions
- Filename wildcards
- Download source domains
- Keywords
- Exclusion conditions
- Minimum file size (`min_size_mb`)
- Minimum file age (`min_age_days`)
- Rule priority

The core rule engine also supports destination templates with values such as:

- `{year}`
- `{month}`
- `{day}`
- `{date}`
- `{domain}`
- `{stem}`
- `{ext}`

The exact behavior depends on the rules configured in the application.

## Safety Notes

- Incomplete browser downloads are skipped so files that are still downloading are not moved prematurely.
- Filename conflicts are handled with suffixes rather than silently overwriting an existing file.
- Use the CLI plan command to inspect proposed changes before applying them.
- Undo is based on the operation journal; do not manually delete or modify the journal if you need to reverse recorded operations.
- Keep backups of important files. No file organizer can replace a backup strategy.

## Project Structure

```text
download-organizer/
├── crates/
│   ├── core/
│   ├── cli/
│   ├── daemon/
│   └── gui/
├── extension/
├── extension-firefox/
├── locales/
├── assets/
├── scripts/
├── Cargo.toml
└── README.md
```

## Contributing

Contributions, bug reports, and feature suggestions are welcome.

1. Fork the repository.
2. Create a branch for your changes.
3. Make and test your changes.
4. Open a pull request with a clear description.

For bug reports, include your operating system, steps to reproduce the issue, and relevant logs. Do not include personal files or sensitive information in reports.

## License

This project is licensed under the [MIT License](LICENSE).

---

Built with Rust.  
Repository: [github.com/mmelihm/download-organizer](https://github.com/mmelihm/download-organizer)
