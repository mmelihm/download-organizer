#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RAW_ARCH="$(uname -m)"

case "$RAW_ARCH" in
  arm64|aarch64) ARCH_PATTERN="aarch64" ;;
  armv7*|armhf)  ARCH_PATTERN="armv7" ;;
  *)             ARCH_PATTERN="x86_64" ;;
esac

# Support both versioned (Canopy-linux-<arch>-<tag>.AppImage) and legacy filenames
find_appimage() {
  local dir="$1"
  find "$dir" -maxdepth 1 -type f -name "Canopy-*${ARCH_PATTERN}*.AppImage" | head -n 1 || true
}

APPIMAGE_PATH="$(find_appimage "$SCRIPT_DIR")"
if [ -n "$APPIMAGE_PATH" ]; then
  ROOT_DIR="$SCRIPT_DIR"
else
  ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
  APPIMAGE_PATH="$(find_appimage "$ROOT_DIR")"
fi

BIN_DIR="$HOME/.local/bin"
EXT_DIR="$HOME/.local/share/canopy/extensions"
SERVICE_DIR="$HOME/.config/systemd/user"

mkdir -p "$BIN_DIR" "$EXT_DIR" "$SERVICE_DIR"

if [ -n "$APPIMAGE_PATH" ] && [ -f "$APPIMAGE_PATH" ]; then
  install -Dm755 "$APPIMAGE_PATH" "$BIN_DIR/canopy-gui.AppImage"
  ln -sf "$BIN_DIR/canopy-gui.AppImage" "$BIN_DIR/organizer-gui"
fi

for bin in organizer-daemon organizer-cli; do
  if [ -f "$ROOT_DIR/$bin" ]; then
    install -Dm755 "$ROOT_DIR/$bin" "$BIN_DIR/$bin"
  fi
done

for ext in extension extension-firefox extension-android-chromium extension-android-firefox; do
  if [ -d "$ROOT_DIR/$ext" ]; then
    rm -rf "$EXT_DIR/$ext"
    cp -r "$ROOT_DIR/$ext" "$EXT_DIR/$ext"
  fi
done

CHROME_EXT_ID="${1:-${CANOPY_CHROME_EXT_ID:-}}"
if [ -x "$BIN_DIR/organizer-daemon" ] && [ -f "$ROOT_DIR/install-browsers.sh" ]; then
  bash "$ROOT_DIR/install-browsers.sh" "$BIN_DIR/organizer-daemon" "$CHROME_EXT_ID"
elif [ -x "$BIN_DIR/organizer-daemon" ] && [ -f "$ROOT_DIR/scripts/install-browsers.sh" ]; then
  bash "$ROOT_DIR/scripts/install-browsers.sh" "$BIN_DIR/organizer-daemon" "$CHROME_EXT_ID"
fi

if [ -x "$BIN_DIR/organizer-daemon" ]; then
  cat <<UNIT > "$SERVICE_DIR/canopy-daemon.service"
[Unit]
Description=Canopy Downloads Watcher Daemon
After=default.target

[Service]
ExecStart=$BIN_DIR/organizer-daemon --watch
Restart=on-failure
RestartSec=5

[Install]
WantedBy=default.target
UNIT
  systemctl --user daemon-reload >/dev/null 2>&1 || true
  systemctl --user enable --now canopy-daemon.service >/dev/null 2>&1 || true
fi

APP_DIR="$HOME/.local/share/applications"
ICON_DIR="$HOME/.local/share/icons/hicolor/256x256/apps"
if [ -x "$BIN_DIR/organizer-gui" ]; then
  mkdir -p "$APP_DIR" "$ICON_DIR"
  if [ -x "$BIN_DIR/canopy-gui.AppImage" ]; then
    TMP_ICON="$(mktemp -d)"
    if (cd "$TMP_ICON" && "$BIN_DIR/canopy-gui.AppImage" --appimage-extract >/dev/null 2>&1); then
      SRC_ICON="$(find "$TMP_ICON/squashfs-root" -maxdepth 4 \( -name '*.png' -o -name '*.svg' \) 2>/dev/null | grep -iE 'canopy|organizer|app' | head -n 1 || true)"
      if [ -n "$SRC_ICON" ]; then
        cp "$SRC_ICON" "$ICON_DIR/canopy.${SRC_ICON##*.}"
      fi
    fi
    rm -rf "$TMP_ICON"
  fi
  cat <<DESKTOP > "$APP_DIR/canopy.desktop"
[Desktop Entry]
Name=Canopy
Exec=$BIN_DIR/organizer-gui
Icon=canopy
StartupWMClass=canopy
Terminal=false
Type=Application
Categories=Utility;
DESKTOP
  update-desktop-database "$APP_DIR" 2>/dev/null || true
else
  echo "This architecture package does not include the desktop GUI; CLI and daemon are installed."
fi
echo "Canopy ($RAW_ARCH) installed successfully. Extensions: $EXT_DIR"
