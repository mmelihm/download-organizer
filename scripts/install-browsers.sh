#!/usr/bin/env bash
set -euo pipefail

DAEMON_BIN="${1:-$HOME/.local/bin/organizer-daemon}"
EXT_ID_CHROME="${2:-${CANOPY_CHROME_EXT_ID:-}}"
EXT_ID_FIREFOX="canopy-organizer@local"

for dir in \
  "$HOME/.mozilla/native-messaging-hosts" \
  "$HOME/.zen/native-messaging-hosts" \
  "$HOME/.librewolf/native-messaging-hosts" \
  "$HOME/.floorp/native-messaging-hosts"; do
  mkdir -p "$dir"
  printf '{"name":"canopy_organizer","description":"Canopy Native Host","path":"%s","type":"stdio","allowed_extensions":["%s"]}\n' \
    "$DAEMON_BIN" "$EXT_ID_FIREFOX" > "$dir/canopy_organizer.json"
done

if [ -n "$EXT_ID_CHROME" ]; then
  for dir in \
    "$HOME/.config/google-chrome/NativeMessagingHosts" \
    "$HOME/.config/chromium/NativeMessagingHosts" \
    "$HOME/.config/BraveSoftware/Brave-Browser/NativeMessagingHosts" \
    "$HOME/.config/microsoft-edge/NativeMessagingHosts" \
    "$HOME/.config/vivaldi/NativeMessagingHosts" \
    "$HOME/.config/opera/NativeMessagingHosts"; do
    mkdir -p "$dir"
    printf '{"name":"canopy_organizer","description":"Canopy Native Host","path":"%s","type":"stdio","allowed_origins":["chrome-extension://%s/"]}\n' \
      "$DAEMON_BIN" "$EXT_ID_CHROME" > "$dir/canopy_organizer.json"
  done
else
  echo "Chromium native host not registered: set CANOPY_CHROME_EXT_ID or pass the unpacked extension ID." >&2
fi

echo "Firefox native host registered."
