# Building

## Prerequisites

- Rust toolchain (`rustup`, `cargo`)
- **Linux GUI:** `libxcb-render0-dev`, `libxcb-shape0-dev`, `libxcb-xfixes0-dev`, `libxkbcommon-dev`, `libssl-dev`, `libgtk-3-dev`
- **Android:** JDK 17, Gradle 8.7, Android SDK/NDK (API 34), `cargo-ndk`

## Desktop (`x86_64` / `aarch64`)

```bash
cargo build --release -p organizer-gui -p organizer-daemon -p organizer-cli
```

Build an AppImage:

```bash
ARCH=x86_64 ./scripts/build-appimage.sh
# or
ARCH=aarch64 ./scripts/build-appimage.sh
```

## Linux ARM32 (`armv7`)

CLI and daemon targets:

```bash
rustup target add armv7-unknown-linux-gnueabihf
CARGO_TARGET_ARMV7_UNKNOWN_LINUX_GNUEABIHF_LINKER=arm-linux-gnueabihf-gcc \
  cargo build --release --target armv7-unknown-linux-gnueabihf -p organizer-daemon -p organizer-cli
```

## Android (`arm64-v8a` & `armeabi-v7a`)

```bash
# 1. Compile Rust JNI libraries
./scripts/build-arm64.sh android-libs

# 2. Build split APKs
cd android
gradle assembleRelease --no-daemon
```

Outputs:

- `android/app/build/outputs/apk/release/*arm64-v8a*.apk`
- `android/app/build/outputs/apk/release/*armeabi-v7a*.apk`

## Browser Extensions

```bash
./scripts/build-arm64.sh extensions
```

Outputs are written to `dist/canopy-android-firefox.xpi` and `dist/canopy-android-chromium.zip`.
