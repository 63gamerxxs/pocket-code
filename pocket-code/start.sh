#!/data/data/com.termux/files/usr/bin/sh
# Keeps Pocket Code alive when you switch apps. Run: sh start.sh
command -v termux-wake-lock >/dev/null && termux-wake-lock
cd "$(dirname "$0")"
while true; do
  node server.js
  echo "Server stopped. Restarting in 2 seconds (Ctrl+C to quit)..."
  sleep 2
done
