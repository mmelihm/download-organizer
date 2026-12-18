#!/usr/bin/env bash
set -euo pipefail

# Build helper for ARM64 Linux and Android (arm64-v8a + armeabi-v7a)
MODE="${1:-all}"

build_linux_arm64() {
  echo "==> Building Linux ARM64 (aarch64-unknown-linux-gnu)"
  rustup target add aarch64-unknown-linux-gnu
  cargo build --release --target aarch64-unknown-linux-gnu \
    -p organizer-cli -p organizer-daemon -p organizer-gui
  echo "Binaries ready in target/aarch64-unknown-linux-gnu/release/"
}

build_android_libs() {
  echo "==> Building Android JNI libs (arm64-v8a, armeabi-v7a)"
  if ! command -v cargo-ndk >/dev/null 2>&1; then
    echo "Installing cargo-ndk..."
    cargo install cargo-ndk
  fi
  rustup target add aarch64-linux-android armv7-linux-androideabi
  cargo ndk -t arm64-v8a -t armeabi-v7a \
    -o android/app/src/main/jniLibs \
    build --release -p organizer-android-ffi
  echo "JNI libraries placed in android/app/src/main/jniLibs/"
}

build_browser_extensions() {
  echo "==> Packaging Android browser extensions"
  mkdir -p dist
  (cd extension-android-firefox && zip -r ../dist/canopy-android-firefox.xpi .)
  (cd extension-android-chromium && zip -r ../dist/canopy-android-chromium.zip .)
  echo "Packages ready in dist/"
}

case "$MODE" in
  linux-arm64)
    build_linux_arm64
    ;;
  android-libs)
    build_android_libs
    ;;
  extensions)
    build_browser_extensions
    ;;
  all)
    build_linux_arm64
    build_android_libs
    build_browser_extensions
    ;;
  *)
    echo "Usage: $0 [linux-arm64|android-libs|extensions|all]"
    exit 1
    ;;
esac
