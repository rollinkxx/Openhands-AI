#!/usr/bin/env bash
# Sajikan folder ini (APK rilis) lewat HTTP; aman dijalankan berkali-kali.
set -u
cd "$(dirname "$0")" || exit 1
PORT="${1:-12000}"
if curl -sf --max-time 2 -o /dev/null "http://127.0.0.1:$PORT/"; then
  exit 0
fi
setsid nohup python3 -m http.server "$PORT" --bind 0.0.0.0 >> "/tmp/http-$PORT.log" 2>&1 < /dev/null &
sleep 1
curl -sf --max-time 3 -o /dev/null "http://127.0.0.1:$PORT/"
