#!/usr/bin/env bash
# Serves dist/ on the two preview ports. The processes do not survive a sandbox restart,
# so run this whenever the preview host answers 502.
set -u
DIR="$(cd "$(dirname "$0")/.." && pwd)/dist"
for port in 12000 12001; do
  if curl -sf -o /dev/null --max-time 2 "http://127.0.0.1:$port/"; then
    echo "port $port already serving"
    continue
  fi
  nohup python3 -m http.server "$port" --bind 0.0.0.0 --directory "$DIR" > "/tmp/srv$port.log" 2>&1 &
  echo "started port $port"
done
sleep 1
for port in 12000 12001; do
  printf "port %s " "$port"
  curl -s -o /dev/null -w "http=%{http_code}\n" --max-time 5 "http://127.0.0.1:$port/"
done
