#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RAW_ARCH="$(uname -m)"
case "$RAW_ARCH" in
  arm64|aarch64) APPIMAGE_NAME="Canopy-aarch64.AppImage" ;;
  *) APPIMAGE_NAME="Canopy-x86_64.AppImage" ;;
esac

if [ -f "$SCRIPT_DIR/$APPIMAGE_NAME" ]; then
  ROOT_DIR="$SCRIPT_DIR"
else
  ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
fi

BIN_DIR="$HOME/.local/bin"
EXT_DIR="$HOME/.local/share/canopy/extensions"
SERVICE_DIR="$HOME/.config/systemd/user"

mkdir -p "$BIN_DIR" "$EXT_DIR" "$SERVICE_DIR"

if [ -f "$ROOT_DIR/$APPIMAGE_NAME" ]; then
  install -Dm755 "$ROOT_DIR/$APPIMAGE_NAME" "$BIN_DIR/canopy-gui.AppImage"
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

if [ -x "$BIN_DIR/organizer-daemon" ] && [ -f "$ROOT_DIR/install-browsers.sh" ]; then
  bash "$ROOT_DIR/install-browsers.sh" "$BIN_DIR/organizer-daemon" "${1:-*}" || true
elif [ -x "$BIN_DIR/organizer-daemon" ] && [ -f "$ROOT_DIR/scripts/install-browsers.sh" ]; then
  bash "$ROOT_DIR/scripts/install-browsers.sh" "$BIN_DIR/organizer-daemon" "${1:-*}" || true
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
  systemctl --user daemon-reload
  systemctl --user enable --now canopy-daemon.service || true
fi

APP_DIR="$HOME/.local/share/applications"
ICON_DIR="$HOME/.local/share/icons/hicolor/256x256/apps"
mkdir -p "$APP_DIR" "$ICON_DIR"
if [ -f "$ROOT_DIR/$APPIMAGE_NAME" ]; then
  TMP_ICON="$(mktemp -d)"
  (cd "$TMP_ICON" && "$BIN_DIR/canopy-gui.AppImage" --appimage-extract >/dev/null 2>&1 || true)
  SRC_ICON="$(find "$TMP_ICON/squashfs-root" -maxdepth 4 \( -name '*.png' -o -name '*.svg' \) 2>/dev/null | grep -iE 'canopy|organizer|app' | head -n 1 || true)"
  [ -n "$SRC_ICON" ] && cp "$SRC_ICON" "$ICON_DIR/canopy.${SRC_ICON##*.}"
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
echo "Canopy Linux ($RAW_ARCH) kurulumu tamamlandi. Eklentiler: $EXT_DIR"
