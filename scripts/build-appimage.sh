#!/usr/bin/env bash
set -euo pipefail
cargo build --release
APPDIR="build/Canopy.AppDir"
rm -rf "$APPDIR" && mkdir -p "$APPDIR/usr/bin" "$APPDIR/usr/share/applications" "$APPDIR/usr/share/icons/hicolor/256x256/apps"
cp target/release/organizer-gui target/release/organizer-daemon target/release/organizer-cli "$APPDIR/usr/bin/"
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
if command -v appimagetool >/dev/null 2>&1; then ARCH=x86_64 appimagetool "$APPDIR" Canopy-x86_64.AppImage; echo "Built Canopy-x86_64.AppImage"; else echo "AppDir prepared at $APPDIR (install appimagetool to pack .AppImage)"; fi
