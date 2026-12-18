#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [ -f "$SCRIPT_DIR/Canopy-x86_64.AppImage" ]; then ROOT_DIR="$SCRIPT_DIR"; else ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"; fi
BIN_DIR="$HOME/.local/bin"
EXT_DIR="$HOME/.local/share/canopy/extensions"
SERVICE_DIR="$HOME/.config/systemd/user"

mkdir -p "$BIN_DIR" "$EXT_DIR" "$SERVICE_DIR"

if [ -f "$ROOT_DIR/Canopy-x86_64.AppImage" ]; then
  install -Dm755 "$ROOT_DIR/Canopy-x86_64.AppImage" "$BIN_DIR/canopy-gui.AppImage"
  ln -sf "$BIN_DIR/canopy-gui.AppImage" "$BIN_DIR/organizer-gui"
fi

for bin in organizer-daemon organizer-cli; do
  if [ -f "$ROOT_DIR/$bin" ]; then
    install -Dm755 "$ROOT_DIR/$bin" "$BIN_DIR/$bin"
  fi
done

for ext in extension extension-firefox; do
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

echo "Canopy Linux kurulumu tamamlandi. Eklentiler: $EXT_DIR"
