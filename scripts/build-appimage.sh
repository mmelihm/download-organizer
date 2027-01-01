#!/usr/bin/env bash
set -euo pipefail

RAW_ARCH="${ARCH:-$(uname -m)}"
case "$RAW_ARCH" in
  arm64|aarch64)
    APPIMAGE_ARCH="aarch64"
    DEFAULT_TARGET="aarch64-unknown-linux-gnu"
    ;;
  x86_64|amd64)
    APPIMAGE_ARCH="x86_64"
    DEFAULT_TARGET=""
    ;;
  *)
    APPIMAGE_ARCH="$RAW_ARCH"
    DEFAULT_TARGET=""
    ;;
esac

TARGET="${CARGO_TARGET:-$DEFAULT_TARGET}"
if [ -n "$TARGET" ] && [ "$TARGET" != "$(rustc -vV | sed -n 's/host: //p')" ]; then
  cargo build --release --target "$TARGET" -p organizer-gui -p organizer-daemon -p organizer-cli
  BIN_SRC="target/$TARGET/release"
else
  cargo build --release -p organizer-gui -p organizer-daemon -p organizer-cli
  BIN_SRC="target/release"
fi

APPDIR="build/Canopy-${APPIMAGE_ARCH}.AppDir"
rm -rf "$APPDIR"
mkdir -p "$APPDIR/usr/bin" "$APPDIR/usr/share/applications" "$APPDIR/usr/share/icons/hicolor/256x256/apps"
cp "$BIN_SRC/organizer-gui" "$BIN_SRC/organizer-daemon" "$BIN_SRC/organizer-cli" "$APPDIR/usr/bin/"
cp assets/canopy.png "$APPDIR/usr/share/icons/hicolor/256x256/apps/canopy.png"
cp assets/canopy.png "$APPDIR/canopy.png"
cat << 'DESK' > "$APPDIR/canopy.desktop"
[Desktop Entry]
Type=Application
Name=Canopy
Exec=organizer-gui
Icon=canopy
Categories=Utility;FileManager;
Terminal=false
DESK
cp "$APPDIR/canopy.desktop" "$APPDIR/usr/share/applications/canopy.desktop"
cat << 'RUN' > "$APPDIR/AppRun"
#!/usr/bin/env bash
HERE="$(dirname "$(readlink -f "${0}")")"
export PATH="$HERE/usr/bin:$PATH"
exec "$HERE/usr/bin/organizer-gui" "$@"
RUN
chmod +x "$APPDIR/AppRun"

OUT_IMAGE="${OUT_IMAGE:-Canopy-${APPIMAGE_ARCH}.AppImage}"
if command -v appimagetool >/dev/null 2>&1; then
  ARCH="$APPIMAGE_ARCH" appimagetool "$APPDIR" "$OUT_IMAGE"
  echo "Built $OUT_IMAGE"
else
  echo "AppDir prepared at $APPDIR (install appimagetool to pack $OUT_IMAGE)"
fi
