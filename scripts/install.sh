#!/usr/bin/env bash
set -euo pipefail

REPO="mmelihm/download-organizer"
RAW_ARCH="$(uname -m)"
OS="$(uname -s)"

if [ "$OS" != "Linux" ]; then
  echo "Unsupported OS: $OS (use scripts/install.ps1 on Windows or download an APK on Android)"
  exit 1
fi

case "$RAW_ARCH" in
  x86_64|amd64)
    ARCH_KEY="x86_64"
    ;;
  aarch64|arm64)
    ARCH_KEY="aarch64"
    ;;
  armv7*|armhf)
    ARCH_KEY="armv7"
    ;;
  *)
    echo "Unsupported architecture: $RAW_ARCH"
    exit 1
    ;;
esac

if ! command -v curl >/dev/null 2>&1; then
  echo "Error: curl is required."
  exit 1
fi

if ! command -v tar >/dev/null 2>&1; then
  echo "Error: tar is required."
  exit 1
fi

TAG="${CANOPY_VERSION:-}"
if [ -z "$TAG" ]; then
  echo "Fetching latest release version..."
  TAG="$(curl -fsSL "https://api.github.com/repos/${REPO}/releases/latest" | grep -m1 '"tag_name"' | cut -d'"' -f4)"
fi

if [ -z "$TAG" ]; then
  echo "Error: Could not resolve latest release tag from GitHub."
  exit 1
fi

ASSET="Canopy-linux-${ARCH_KEY}-${TAG}.tar.gz"
URL="https://github.com/${REPO}/releases/download/${TAG}/${ASSET}"
TMPDIR_WORK="$(mktemp -d)"
trap 'rm -rf "$TMPDIR_WORK"' EXIT

echo "Downloading ${ASSET}..."
curl -fL --progress-bar "$URL" -o "${TMPDIR_WORK}/${ASSET}"

echo "Extracting ${ASSET}..."
tar -xzf "${TMPDIR_WORK}/${ASSET}" -C "$TMPDIR_WORK"

EXTRACTED_DIR="$(find "$TMPDIR_WORK" -mindepth 1 -maxdepth 1 -type d | head -n 1)"
if [ -z "$EXTRACTED_DIR" ] || [ ! -f "${EXTRACTED_DIR}/install-canopy.sh" ]; then
  echo "Error: install-canopy.sh not found inside ${ASSET}."
  exit 1
fi

chmod +x "${EXTRACTED_DIR}/install-canopy.sh"
[ -f "${EXTRACTED_DIR}/install-browsers.sh" ] && chmod +x "${EXTRACTED_DIR}/install-browsers.sh"
bash "${EXTRACTED_DIR}/install-canopy.sh"

case ":${PATH}:" in
  *":$HOME/.local/bin:"*) ;;
  *)
    echo
    echo "Note: Add \$HOME/.local/bin to your PATH to run 'organizer-cli' and 'organizer-gui' directly."
    ;;
esac
