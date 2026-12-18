#!/usr/bin/env bash
set -euo pipefail
DAEMON_BIN="${1:-$HOME/.local/bin/organizer-daemon}"
EXT_ID_FIREFOX="canopy-organizer@local"
EXT_ID_CHROME="${2:-*}"

if [ ! -x "$DAEMON_BIN" ]; then
  echo "Error: organizer-daemon not found at $DAEMON_BIN"
  exit 1
fi

for dir in "$HOME/.mozilla/native-messaging-hosts" "$HOME/.zen/native-messaging-hosts" "$HOME/.librewolf/native-messaging-hosts" "$HOME/.floorp/native-messaging-hosts"; do
  mkdir -p "$dir"
  printf "{"name":"canopy_organizer","description":"Canopy Download Organizer Native Host","path":"%s","type":"stdio","allowed_extensions":["%s"]}
" "$DAEMON_BIN" "$EXT_ID_FIREFOX" > "$dir/canopy_organizer.json"
done

for dir in "$HOME/.config/google-chrome/NativeMessagingHosts" "$HOME/.config/chromium/NativeMessagingHosts" "$HOME/.config/BraveSoftware/Brave-Browser/NativeMessagingHosts" "$HOME/.config/microsoft-edge/NativeMessagingHosts" "$HOME/.config/vivaldi/NativeMessagingHosts" "$HOME/.config/opera/NativeMessagingHosts"; do
  mkdir -p "$dir"
  if [ "$EXT_ID_CHROME" != "*" ]; then
    printf "{"name":"canopy_organizer","description":"Canopy Download Organizer Native Host","path":"%s","type":"stdio","allowed_origins":["chrome-extension://%s/"]}
" "$DAEMON_BIN" "$EXT_ID_CHROME" > "$dir/canopy_organizer.json"
  fi
done
echo "Native messaging hosts configured."
