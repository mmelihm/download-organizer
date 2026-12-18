# Architecture

Canopy is a rule-driven download organizer built around a shared Rust core library with desktop, CLI, background daemon, and Android targets.

## Repository Layout

| Path | Responsibility |
| --- | --- |
| `crates/core` | Rule matching, conflict resolution, template rendering, BLAKE3 duplicate detection, undo journal, and i18n |
| `crates/cli` | Command-line interface (`init`, `plan`, `apply`, `undo`, `dupes`) |
| `crates/daemon` | Folder watcher (`--watch`), browser Native Messaging host, and localhost HTTP bridge (`--bridge`) |
| `crates/gui` | Desktop GUI built with `egui`/`eframe` |
| `crates/android-ffi` | Rust JNI bridge compiled as `liborganizer_jni.so` (`arm64-v8a`, `armeabi-v7a`) |
| `android/` | Native Android application (Kotlin, Jetpack Compose Material 3, Shizuku) |
| `extension/` | Desktop Chromium extension (MV3) |
| `extension-firefox/` | Desktop Firefox extension (MV2) |
| `extension-android-chromium/` | Android Chromium extension (Kiwi, Lemur, Quetta) |
| `extension-android-firefox/` | Android Firefox extension (Fenix, Iceraven, Mull, Fennec) |
| `locales/` | 99 localization JSON files used by `organizer-core` |
| `scripts/` | Build and installation helper scripts |

## Data Flow

1. **Input:** Files arrive in the configured Downloads directory, or a browser extension forwards completed download metadata (`file_path`, `domain`, `source_url`).
2. **Safety Checks:** Temporary download extensions (`.crdownload`, `.part`, `.tmp`, `.download`, `.opdownload`) and unstable files are skipped.
3. **Rule Evaluation:** `organizer-core` evaluates rules sorted by descending `priority` across extensions, wildcards, keywords, exclusions, domains, minimum size, and minimum age.
4. **Conflict Resolution:** Existing destination paths receive a numeric suffix instead of being overwritten.
5. **Execution & Journal:** Moves are executed via rename (with copy-and-remove fallback across filesystems) and recorded in `journal.json` for batch rollback.

## Configuration

All clients share the same `config.toml` schema:

- `locale` — Language code or `"auto"`
- `source_dir` — Primary Downloads directory
- `extra_dirs` — Additional watched directories
- `ignore_patterns` — Glob patterns excluded from processing
- `stability_wait_secs` — Minimum file age before automatic moves
- `notify_on_move` — Enable desktop/Android notifications
- `rules` — Ordered list of rule definitions
